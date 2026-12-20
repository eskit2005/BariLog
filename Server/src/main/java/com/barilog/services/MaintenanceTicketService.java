package com.barilog.services;

import com.barilog.dtos.request.MaintenanceStatusRequest;
import com.barilog.dtos.request.MaintenanceTicketRequest;
import com.barilog.dtos.response.MaintenancePhotoResponse;
import com.barilog.dtos.response.MaintenanceStaffResponse;
import com.barilog.dtos.response.MaintenanceTicketResponse;
import com.barilog.entities.*;
import com.barilog.exceptions.ResourceNotFoundException;
import com.barilog.repositories.ApartmentRepository;
import com.barilog.repositories.BuildingRepository;
import com.barilog.repositories.MaintenanceTicketPhotoDataRepository;
import com.barilog.repositories.MaintenanceTicketPhotoRepository;
import com.barilog.repositories.MaintenanceTicketRepository;
import com.barilog.repositories.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * Maintenance Complaint and Ticketing System (Feature 09).
 *
 *  - RESIDENT:         raises tickets for their own flat or a common area of their building,
 *                      sees their own tickets, closes a resolved ticket and reopens a resolved or
 *                      closed ticket.
 *  - MANAGER / ADMIN:  see every ticket in the buildings they manage, assign tickets to maintenance
 *                      staff and move them through the status lifecycle.
 *  - STAFF:            see tickets assigned to them and move them in progress / resolved.
 *
 * Status lifecycle: OPEN -> ASSIGNED -> IN_PROGRESS -> RESOLVED -> CLOSED -> REOPENED
 */
@Service
@RequiredArgsConstructor
public class MaintenanceTicketService {

    private static final long MAX_PHOTO_BYTES = 5L * 1024 * 1024;
    private static final int MAX_PHOTOS_PER_TICKET = 6;
    private static final Set<String> ALLOWED_PHOTO_TYPES = Set.of("image/png", "image/jpeg", "image/webp");

    private static final Map<MaintenanceStatus, Set<MaintenanceStatus>> MANAGER_TRANSITIONS = Map.of(
            MaintenanceStatus.OPEN, Set.of(MaintenanceStatus.ASSIGNED),
            MaintenanceStatus.ASSIGNED, Set.of(MaintenanceStatus.IN_PROGRESS),
            MaintenanceStatus.IN_PROGRESS, Set.of(MaintenanceStatus.RESOLVED),
            MaintenanceStatus.RESOLVED, Set.of(MaintenanceStatus.CLOSED, MaintenanceStatus.REOPENED),
            MaintenanceStatus.CLOSED, Set.of(MaintenanceStatus.REOPENED),
            MaintenanceStatus.REOPENED, Set.of(MaintenanceStatus.ASSIGNED, MaintenanceStatus.IN_PROGRESS)
    );

    private static final Map<MaintenanceStatus, Set<MaintenanceStatus>> STAFF_TRANSITIONS = Map.of(
            MaintenanceStatus.ASSIGNED, Set.of(MaintenanceStatus.IN_PROGRESS),
            MaintenanceStatus.IN_PROGRESS, Set.of(MaintenanceStatus.RESOLVED),
            MaintenanceStatus.REOPENED, Set.of(MaintenanceStatus.IN_PROGRESS)
    );

    private static final Map<MaintenanceStatus, Set<MaintenanceStatus>> CREATOR_TRANSITIONS = Map.of(
            MaintenanceStatus.RESOLVED, Set.of(MaintenanceStatus.CLOSED, MaintenanceStatus.REOPENED),
            MaintenanceStatus.CLOSED, Set.of(MaintenanceStatus.REOPENED)
    );

    private final MaintenanceTicketRepository ticketRepository;
    private final MaintenanceTicketPhotoRepository photoRepository;
    private final MaintenanceTicketPhotoDataRepository photoDataRepository;
    private final ApartmentRepository apartmentRepository;
    private final BuildingRepository buildingRepository;
    private final UserRepository userRepository;
    private final DirectoryAccessService access;
    private final NotificationService notificationService;

    /** The photo returned for preview or download. */
    public record PhotoData(String fileName, String contentType, byte[] data) {
    }

    // ---------------------------------------------------------------------
    // List and read tickets (scoped by role)
    // ---------------------------------------------------------------------

    @Transactional(readOnly = true)
    public List<MaintenanceTicketResponse> listTickets() {
        return listTickets(false, false);
    }

    @Transactional(readOnly = true)
    public List<MaintenanceTicketResponse> listTickets(boolean overdueOnly, boolean escalatedOnly) {
        User actor = access.currentActor();
        List<MaintenanceTicket> tickets;

        if (isRole(actor, "RESIDENT")) {
            tickets = ticketRepository.findByRaisedByIdOrderByCreatedAtDescIdDesc(actor.getId());
        } else if (isManagement(actor)) {
            List<Long> buildingIds = access.accessibleBuildings(actor).stream()
                    .filter(b -> access.canManageBuilding(actor, b))
                    .map(Building::getId)
                    .toList();
            tickets = buildingIds.isEmpty() ? List.of()
                    : ticketRepository.findByBuildingIdInOrderByCreatedAtDescIdDesc(buildingIds);
        } else if (isRole(actor, "STAFF")) {
            tickets = ticketRepository.findByAssignedToIdOrderByCreatedAtDescIdDesc(actor.getId());
        } else {
            throw new AccessDeniedException("Maintenance tickets are not available for your role");
        }

        return tickets.stream()
                .map(this::toResponse)
                .filter(r -> !overdueOnly || r.isOverdue())
                .filter(r -> !escalatedOnly || Boolean.TRUE.equals(r.getEscalated()))
                .toList();
    }

    @Transactional(readOnly = true)
    public MaintenanceTicketResponse getTicket(Long id) {
        User actor = access.currentActor();
        MaintenanceTicket ticket = findTicket(id);
        requireView(actor, ticket);
        return toResponse(ticket);
    }

    // ---------------------------------------------------------------------
    // Create a ticket (resident)
    // ---------------------------------------------------------------------

    @Transactional
    public MaintenanceTicketResponse createTicket(MaintenanceTicketRequest request) {
        User actor = access.currentActor();
        if (!isRole(actor, "RESIDENT")) {
            throw new AccessDeniedException("Only residents can raise maintenance complaints");
        }
        if (request.getCategory() == null) {
            throw new IllegalArgumentException("Choose a complaint category");
        }
        if (request.getPriority() == null) {
            throw new IllegalArgumentException("Choose a priority");
        }
        if (request.getLocationType() == null) {
            throw new IllegalArgumentException("Choose flat or common area");
        }
        String description = request.getDescription() == null ? "" : request.getDescription().trim();
        if (description.isEmpty()) {
            throw new IllegalArgumentException("Describe the problem");
        }
        if (description.length() > 1000) {
            throw new IllegalArgumentException("Description must be at most 1000 characters");
        }

        MaintenanceTicket ticket = new MaintenanceTicket();
        ticket.setRaisedBy(actor);
        ticket.setCategory(request.getCategory());
        ticket.setPriority(request.getPriority());
        ticket.setDescription(description);
        ticket.setStatus(MaintenanceStatus.OPEN);
        ticket.setSlaDeadline(defaultSlaDeadline(request.getPriority(), Instant.now()));
        ticket.setEscalated(false);
        ticket.setEscalationLevel(0);
        ticket.setLocationType(request.getLocationType());
        ticket.setLocationDetails(blankToNull(request.getLocationDetails()));

        if (request.getLocationType() == MaintenanceLocationType.FLAT) {
            Apartment apartment = apartmentRepository.findByCurrentResidentId(actor.getId()).stream()
                    .filter(access::eligible)
                    .findFirst()
                    .orElseThrow(() -> new IllegalArgumentException(
                            "Your account is not linked to a current flat, so a flat ticket cannot be raised. Contact your manager."));
            if (request.getBuildingId() != null
                    && !Objects.equals(request.getBuildingId(), apartment.getBuilding().getId())) {
                throw new AccessDeniedException("This flat is not in the selected building");
            }
            ticket.setBuilding(apartment.getBuilding());
            ticket.setApartment(apartment);
            ticket.setUnitNumberSnapshot(apartment.getUnitNumber());
        } else {
            if (request.getBuildingId() == null) {
                throw new IllegalArgumentException("Building is required for a common-area complaint");
            }
            Building building = access.requireReadAccess(actor, request.getBuildingId());
            if (ticket.getLocationDetails() == null) {
                throw new IllegalArgumentException("Tell the manager where the problem is, for example: 3rd-floor corridor");
            }
            ticket.setBuilding(building);
        }

        return toResponse(ticketRepository.save(ticket));
    }

    // ---------------------------------------------------------------------
    // Status lifecycle
    // ---------------------------------------------------------------------

    @Transactional
    public MaintenanceTicketResponse updateStatus(Long id, MaintenanceStatusRequest request) {
        User actor = access.currentActor();
        MaintenanceTicket ticket = findTicket(id);
        MaintenanceStatus from = ticket.getStatus();
        MaintenanceStatus to = request.getStatus();

        boolean management = isManagement(actor) && access.canManageBuilding(actor, ticket.getBuilding());
        boolean creator = isRole(actor, "RESIDENT") && isRaisedBy(ticket, actor);
        boolean assignedStaff = isRole(actor, "STAFF")
                && ticket.getAssignedTo() != null
                && Objects.equals(ticket.getAssignedTo().getId(), actor.getId());

        if (!management && !creator && !assignedStaff) {
            throw new AccessDeniedException("You cannot change this ticket");
        }

        Map<MaintenanceStatus, Set<MaintenanceStatus>> allowed =
                management ? MANAGER_TRANSITIONS : assignedStaff ? STAFF_TRANSITIONS : CREATOR_TRANSITIONS;
        if (!allowed.getOrDefault(from, Set.of()).contains(to)) {
            throw new IllegalArgumentException("Cannot change ticket status from " + from + " to " + to);
        }

        if (to == MaintenanceStatus.ASSIGNED) {
            Long assigneeId = request.getAssignedToUserId() != null
                    ? request.getAssignedToUserId()
                    : (ticket.getAssignedTo() != null ? ticket.getAssignedTo().getId() : null);
            if (assigneeId == null) {
                throw new IllegalArgumentException("Choose a staff member to assign this ticket to");
            }
            User staff = userRepository.findById(assigneeId)
                    .orElseThrow(() -> new ResourceNotFoundException("Staff member not found with ID: " + assigneeId));
            if (!"STAFF".equals(staff.getRole()) || !Boolean.TRUE.equals(staff.getIsActive())) {
                throw new IllegalArgumentException("Tickets can only be assigned to an active maintenance staff account");
            }
            ticket.setAssignedTo(staff);
        }
        if (to == MaintenanceStatus.IN_PROGRESS) {
            if (request.getAssignedToUserId() != null) {
                if (!management) {
                    throw new AccessDeniedException("Only managers can change the assignee");
                }
                User staff = userRepository.findById(request.getAssignedToUserId())
                        .orElseThrow(() -> new ResourceNotFoundException("Staff member not found with ID: " + request.getAssignedToUserId()));
                if (!"STAFF".equals(staff.getRole()) || !Boolean.TRUE.equals(staff.getIsActive())) {
                    throw new IllegalArgumentException("Tickets can only be assigned to an active maintenance staff account");
                }
                ticket.setAssignedTo(staff);
            }
            if (ticket.getAssignedTo() == null) {
                throw new IllegalArgumentException("Assign the ticket to a staff member before starting work");
            }
            if (assignedStaff && !Objects.equals(ticket.getAssignedTo().getId(), actor.getId())) {
                throw new AccessDeniedException("This ticket is assigned to another staff member");
            }
        }

        Instant now = Instant.now();
        if (to == MaintenanceStatus.ASSIGNED) {
            if (ticket.getAssignedAt() == null) {
                ticket.setAssignedAt(now);
            }
            if (request.getSlaDeadline() != null) {
                ticket.setSlaDeadline(request.getSlaDeadline());
            } else if (ticket.getSlaDeadline() == null) {
                ticket.setSlaDeadline(defaultSlaDeadline(ticket.getPriority(), now));
            }
        }
        if (to == MaintenanceStatus.RESOLVED) {
            ticket.setResolvedAt(now);
        } else if (to == MaintenanceStatus.CLOSED) {
            ticket.setClosedAt(now);
            ticket.setClosedBy(actor);
        } else if (to == MaintenanceStatus.REOPENED) {
            ticket.setReopenedAt(now);
            ticket.setReopenedCount((ticket.getReopenedCount() == null ? 0 : ticket.getReopenedCount()) + 1);
            ticket.setResolvedAt(null);
            ticket.setClosedAt(null);
            ticket.setClosedBy(null);
            if (ticket.getSlaDeadline() == null || now.isAfter(ticket.getSlaDeadline())) {
                ticket.setSlaDeadline(defaultSlaDeadline(ticket.getPriority(), now));
            }
        }

        ticket.setStatus(to);
        ticket.setStatusNote(blankToNull(request.getNote()));
        MaintenanceTicket saved = ticketRepository.save(ticket);
        if (to == MaintenanceStatus.ASSIGNED && saved.getAssignedTo() != null) {
            notificationService.notifyUser(
                    saved.getAssignedTo(),
                    saved.getBuilding(),
                    NotificationCategory.UNRESOLVED_COMPLAINT,
                    "New maintenance assignment #" + saved.getId(),
                    "You were assigned a " + saved.getPriority() + " " + saved.getCategory()
                            + " ticket in " + saved.getBuilding().getName() + ".",
                    "/maintenance",
                    saved.getPriority() == MaintenancePriority.EMERGENCY ? NotificationPriority.URGENT : NotificationPriority.HIGH,
                    null
            );
        }
        return toResponse(saved);
    }

    // ---------------------------------------------------------------------
    // SLA deadline & escalation (Feature 10)
    // ---------------------------------------------------------------------

    @Transactional
    public MaintenanceTicketResponse updateSlaDeadline(Long id, Instant slaDeadline) {
        User actor = access.currentActor();
        MaintenanceTicket ticket = findTicket(id);
        if (!isManagement(actor) || !access.canManageBuilding(actor, ticket.getBuilding())) {
            throw new AccessDeniedException("Only building managers or admins can update SLA deadlines");
        }
        if (ticket.getStatus() == MaintenanceStatus.CLOSED) {
            throw new IllegalArgumentException("Cannot change SLA deadline on a closed ticket");
        }
        if (slaDeadline == null) {
            throw new IllegalArgumentException("SLA deadline is required");
        }
        ticket.setSlaDeadline(slaDeadline);
        return toResponse(ticketRepository.save(ticket));
    }

    @Transactional
    public MaintenanceTicketResponse escalateTicket(Long id, String note) {
        User actor = access.currentActor();
        MaintenanceTicket ticket = findTicket(id);
        if (!isManagement(actor) || !access.canManageBuilding(actor, ticket.getBuilding())) {
            throw new AccessDeniedException("Only building managers or admins can escalate tickets");
        }
        return toResponse(applyEscalation(ticket, blankToNull(note), "Escalated by " + actor.getName()));
    }

    @Transactional
    public int autoEscalateOverdueCriticalTickets() {
        return escalateOverdueCriticalInTickets(ticketRepository.findByStatusIn(Set.of(
                MaintenanceStatus.OPEN,
                MaintenanceStatus.ASSIGNED,
                MaintenanceStatus.IN_PROGRESS,
                MaintenanceStatus.REOPENED
        )));
    }

    @Transactional
    public int escalateOverdueCriticalForManager() {
        User actor = access.currentActor();
        if (!isManagement(actor)) {
            throw new AccessDeniedException("Only managers and admins can run escalation checks");
        }
        List<Long> buildingIds = access.accessibleBuildings(actor).stream()
                .filter(b -> access.canManageBuilding(actor, b))
                .map(Building::getId)
                .toList();
        if (buildingIds.isEmpty()) {
            return 0;
        }
        return escalateOverdueCriticalInTickets(
                ticketRepository.findByBuildingIdInOrderByCreatedAtDescIdDesc(buildingIds)
        );
    }

    private int escalateOverdueCriticalInTickets(List<MaintenanceTicket> candidates) {
        Instant now = Instant.now();
        int count = 0;
        for (MaintenanceTicket ticket : candidates) {
            boolean active = ticket.getStatus() != MaintenanceStatus.RESOLVED
                    && ticket.getStatus() != MaintenanceStatus.CLOSED;
            if (active
                    && ticket.getPriority() == MaintenancePriority.EMERGENCY
                    && !Boolean.TRUE.equals(ticket.getEscalated())
                    && ticket.getSlaDeadline() != null
                    && now.isAfter(ticket.getSlaDeadline())) {
                applyEscalation(ticket, null, "Auto-escalated: emergency SLA deadline breached");
                count++;
            }
        }
        return count;
    }

    private MaintenanceTicket applyEscalation(MaintenanceTicket ticket, String note, String fallbackNote) {
        if (ticket.getStatus() == MaintenanceStatus.RESOLVED || ticket.getStatus() == MaintenanceStatus.CLOSED) {
            throw new IllegalArgumentException("Resolved or closed tickets cannot be escalated");
        }
        ticket.setEscalated(true);
        ticket.setEscalatedAt(Instant.now());
        ticket.setEscalationLevel((ticket.getEscalationLevel() == null ? 0 : ticket.getEscalationLevel()) + 1);
        ticket.setEscalationNote(note != null ? note : fallbackNote);
        MaintenanceTicket saved = ticketRepository.save(ticket);

        if (saved.getBuilding().getManager() != null) {
            notificationService.notifyUser(
                    saved.getBuilding().getManager(),
                    saved.getBuilding(),
                    NotificationCategory.UNRESOLVED_COMPLAINT,
                    "Escalated ticket #" + saved.getId() + " (" + saved.getPriority() + ")",
                    saved.getEscalationNote(),
                    "/maintenance",
                    NotificationPriority.URGENT,
                    null
            );
        }
        if (saved.getAssignedTo() != null) {
            notificationService.notifyUser(
                    saved.getAssignedTo(),
                    saved.getBuilding(),
                    NotificationCategory.UNRESOLVED_COMPLAINT,
                    "Urgent escalation on ticket #" + saved.getId(),
                    saved.getEscalationNote(),
                    "/maintenance",
                    NotificationPriority.URGENT,
                    null
            );
        }
        return saved;
    }

    // ---------------------------------------------------------------------
    // Delete a closed ticket (and its history)
    // ---------------------------------------------------------------------

    @Transactional
    public void deleteTicket(Long id) {
        User actor = access.currentActor();
        MaintenanceTicket ticket = findTicket(id);

        boolean management = isManagement(actor) && access.canManageBuilding(actor, ticket.getBuilding());
        if (!management) {
            throw new AccessDeniedException("You cannot delete this ticket");
        }
        if (ticket.getStatus() != MaintenanceStatus.CLOSED) {
            throw new IllegalArgumentException("Only closed tickets can be deleted");
        }

        for (MaintenanceTicketPhoto photo : photoRepository.findByTicketIdOrderByIdAsc(ticket.getId())) {
            photoDataRepository.deleteById(photo.getId());
            photoRepository.delete(photo);
        }
        ticketRepository.delete(ticket);
    }

    // ---------------------------------------------------------------------
    // Photos
    // ---------------------------------------------------------------------

    @Transactional
    public MaintenancePhotoResponse addPhoto(Long ticketId, MultipartFile file) {
        User actor = access.currentActor();
        MaintenanceTicket ticket = findTicket(ticketId);
        requireView(actor, ticket);

        if (file == null || file.isEmpty()) {
            throw new IllegalArgumentException("Please choose a photo to upload");
        }
        if (photoRepository.countByTicketId(ticketId) >= MAX_PHOTOS_PER_TICKET) {
            throw new IllegalArgumentException("A ticket can have at most " + MAX_PHOTOS_PER_TICKET + " photos");
        }
        if (file.getSize() > MAX_PHOTO_BYTES) {
            throw new IllegalArgumentException("Photo must be 5 MB or smaller");
        }
        String contentType = file.getContentType() == null ? "" : file.getContentType().toLowerCase(Locale.ROOT);
        if (!ALLOWED_PHOTO_TYPES.contains(contentType)) {
            throw new IllegalArgumentException("Unsupported photo type. Upload a PNG, JPG or WEBP image");
        }

        byte[] bytes;
        try {
            bytes = file.getBytes();
        } catch (IOException e) {
            throw new IllegalArgumentException("Could not read the uploaded photo");
        }

        MaintenanceTicketPhoto photo = new MaintenanceTicketPhoto();
        photo.setTicket(ticket);
        photo.setFileName(sanitizeFileName(file.getOriginalFilename(), contentType));
        photo.setContentType(contentType);
        photo.setFileSize(file.getSize());
        photo.setUploadedBy(actor);
        photo = photoRepository.save(photo);

        MaintenanceTicketPhotoData stored = new MaintenanceTicketPhotoData();
        stored.setPhotoId(photo.getId());
        stored.setData(bytes);
        photoDataRepository.save(stored);

        return toPhotoResponse(photo);
    }

    @Transactional(readOnly = true)
    public PhotoData getPhoto(Long ticketId, Long photoId) {
        User actor = access.currentActor();
        MaintenanceTicket ticket = findTicket(ticketId);
        requireView(actor, ticket);

        MaintenanceTicketPhoto photo = photoRepository.findByIdAndTicketId(photoId, ticketId)
                .orElseThrow(() -> new ResourceNotFoundException("Photo not found with ID: " + photoId));
        MaintenanceTicketPhotoData data = photoDataRepository.findById(photoId)
                .orElseThrow(() -> new ResourceNotFoundException("Photo file not found for ID: " + photoId));
        return new PhotoData(photo.getFileName(), photo.getContentType(), data.getData());
    }

    // ---------------------------------------------------------------------
    // Staff options for assignment (manager)
    // ---------------------------------------------------------------------

    @Transactional(readOnly = true)
    public List<MaintenanceStaffResponse> listStaff() {
        User actor = access.currentActor();
        if (!isManagement(actor)) {
            throw new AccessDeniedException("Only managers and admins can list maintenance staff");
        }
        return userRepository.findAll().stream()
                .filter(u -> "STAFF".equals(u.getRole()) && Boolean.TRUE.equals(u.getIsActive()))
                .map(u -> new MaintenanceStaffResponse(
                        u.getId(),
                        u.getName(),
                        u instanceof Staff s ? s.getSpecialization() : null))
                .sorted(Comparator.comparing(MaintenanceStaffResponse::name, String.CASE_INSENSITIVE_ORDER))
                .toList();
    }

    // ---------------------------------------------------------------------
    // Helpers
    // ---------------------------------------------------------------------

    private MaintenanceTicket findTicket(Long id) {
        return ticketRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Maintenance ticket not found with ID: " + id));
    }

    private void requireView(User actor, MaintenanceTicket ticket) {
        boolean management = isManagement(actor) && access.canManageBuilding(actor, ticket.getBuilding());
        boolean creator = isRole(actor, "RESIDENT") && isRaisedBy(ticket, actor);
        boolean assignedStaff = isRole(actor, "STAFF")
                && ticket.getAssignedTo() != null
                && Objects.equals(ticket.getAssignedTo().getId(), actor.getId());
        if (!management && !creator && !assignedStaff) {
            throw new AccessDeniedException("You do not have access to this maintenance ticket");
        }
    }

    private boolean isRaisedBy(MaintenanceTicket ticket, User actor) {
        return ticket.getRaisedBy() != null && Objects.equals(ticket.getRaisedBy().getId(), actor.getId());
    }

    private MaintenanceTicketResponse toResponse(MaintenanceTicket ticket) {
        MaintenanceTicketResponse response = new MaintenanceTicketResponse();
        response.setId(ticket.getId());
        response.setBuildingId(ticket.getBuilding().getId());
        response.setBuildingName(ticket.getBuilding().getName());
        if (ticket.getApartment() != null) {
            response.setApartmentId(ticket.getApartment().getId());
            response.setFloorNumber(ticket.getApartment().getFloor() != null
                    ? ticket.getApartment().getFloor().getFloorNumber() : null);
        }
        response.setUnitNumber(ticket.getUnitNumberSnapshot());
        response.setLocationType(ticket.getLocationType());
        response.setLocationDetails(ticket.getLocationDetails());
        response.setCategory(ticket.getCategory());
        response.setDescription(ticket.getDescription());
        response.setPriority(ticket.getPriority());
        response.setStatus(ticket.getStatus());
        response.setStatusNote(ticket.getStatusNote());
        response.setRaisedById(ticket.getRaisedBy().getId());
        response.setRaisedByName(ticket.getRaisedBy().getName());
        if (ticket.getAssignedTo() != null) {
            response.setAssignedToId(ticket.getAssignedTo().getId());
            response.setAssignedToName(ticket.getAssignedTo().getName());
        }
        response.setCreatedAt(ticket.getCreatedAt());
        response.setUpdatedAt(ticket.getUpdatedAt());
        response.setResolvedAt(ticket.getResolvedAt());
        response.setClosedAt(ticket.getClosedAt());
        response.setClosedByName(ticket.getClosedBy() != null ? ticket.getClosedBy().getName() : null);
        response.setReopenedAt(ticket.getReopenedAt());
        response.setReopenedCount(ticket.getReopenedCount());
        Instant effectiveDeadline = ticket.getSlaDeadline() != null
                ? ticket.getSlaDeadline()
                : defaultSlaDeadline(ticket.getPriority(), ticket.getCreatedAt() != null ? ticket.getCreatedAt() : Instant.now());
        response.setSlaDeadline(effectiveDeadline);
        response.setAssignedAt(ticket.getAssignedAt());
        response.setEscalated(Boolean.TRUE.equals(ticket.getEscalated()));
        response.setEscalatedAt(ticket.getEscalatedAt());
        response.setEscalationLevel(ticket.getEscalationLevel() != null ? ticket.getEscalationLevel() : 0);
        response.setEscalationNote(ticket.getEscalationNote());
        boolean active = ticket.getStatus() != MaintenanceStatus.RESOLVED && ticket.getStatus() != MaintenanceStatus.CLOSED;
        Instant now = Instant.now();
        response.setOverdue(active && effectiveDeadline != null && now.isAfter(effectiveDeadline));
        response.setSlaHoursRemaining(effectiveDeadline != null ? Duration.between(now, effectiveDeadline).toHours() : null);
        response.setPhotos(photoRepository.findByTicketIdOrderByIdAsc(ticket.getId()).stream()
                .map(this::toPhotoResponse)
                .toList());
        return response;
    }

    private MaintenancePhotoResponse toPhotoResponse(MaintenanceTicketPhoto photo) {
        return new MaintenancePhotoResponse(
                photo.getId(),
                photo.getFileName(),
                photo.getContentType(),
                photo.getFileSize(),
                photo.getUploadedBy() != null ? photo.getUploadedBy().getName() : null,
                photo.getCreatedAt());
    }

    private boolean isManagement(User user) {
        return isRole(user, "MANAGER") || isRole(user, "ADMIN");
    }

    private boolean isRole(User user, String role) {
        return role.equals(user.getRole());
    }

    private String sanitizeFileName(String original, String contentType) {
        String name = original == null ? "" : original.replaceAll("[\\\\/:*?\"<>|\\r\\n]", "_").trim();
        if (name.isEmpty()) {
            name = "photo" + switch (contentType) {
                case "image/png" -> ".png";
                case "image/webp" -> ".webp";
                default -> ".jpg";
            };
        }
        return name.length() > 255 ? name.substring(name.length() - 255) : name;
    }

    private Instant defaultSlaDeadline(MaintenancePriority priority, Instant from) {
        long hours = switch (priority != null ? priority : MaintenancePriority.MEDIUM) {
            case EMERGENCY -> 4L;
            case HIGH -> 24L;
            case MEDIUM -> 72L;
            case LOW -> 120L;
        };
        return from.plus(hours, ChronoUnit.HOURS);
    }

    private String blankToNull(String value) {
        return (value == null || value.isBlank()) ? null : value.trim();
    }
}
