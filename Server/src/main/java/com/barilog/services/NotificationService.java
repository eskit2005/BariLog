package com.barilog.services;

import com.barilog.dtos.request.NotificationPreferenceRequest;
import com.barilog.dtos.response.NotificationFeedResponse;
import com.barilog.dtos.response.NotificationPreferenceResponse;
import com.barilog.dtos.response.NotificationResponse;
import com.barilog.entities.*;
import com.barilog.exceptions.ResourceNotFoundException;
import com.barilog.repositories.*;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * Smart Notifications and Reminders (Feature 18).
 * Delivers real-time event alerts and scheduled/on-demand reminders while
 * respecting each user's notification preferences.
 */
@Service
@RequiredArgsConstructor
public class NotificationService {

    private static final Set<MaintenanceStatus> ACTIVE_TICKET_STATUSES = Set.of(
            MaintenanceStatus.OPEN,
            MaintenanceStatus.ASSIGNED,
            MaintenanceStatus.IN_PROGRESS,
            MaintenanceStatus.REOPENED
    );

    private final NotificationRepository notificationRepository;
    private final NotificationPreferenceRepository preferenceRepository;
    private final ServiceChargeRepository serviceChargeRepository;
    private final PreventiveScheduleRepository preventiveScheduleRepository;
    private final MaintenanceTicketRepository maintenanceTicketRepository;
    private final DirectoryAccessService access;

    // ---------------------------------------------------------------------
    // Event-driven & reminder emission (preference-aware + deduplicated)
    // ---------------------------------------------------------------------

    @Transactional
    public boolean notifyUser(
            User recipient,
            Building building,
            NotificationCategory category,
            String title,
            String message,
            String actionUrl,
            NotificationPriority priority,
            String referenceKey) {
        if (recipient == null || recipient.getId() == null) {
            return false;
        }
        NotificationPreference pref = getOrCreatePreference(recipient);
        if (!isCategoryEnabled(pref, category)) {
            return false;
        }
        if (referenceKey != null && notificationRepository.existsByUserIdAndReferenceKey(recipient.getId(), referenceKey)) {
            return false;
        }

        Notification notification = new Notification();
        notification.setUser(recipient);
        notification.setBuilding(building);
        notification.setCategory(category);
        notification.setTitle(truncate(title, 180));
        notification.setMessage(truncate(message, 600));
        notification.setActionUrl(actionUrl);
        notification.setReferenceKey(referenceKey);
        notification.setPriority(priority != null ? priority : NotificationPriority.NORMAL);
        notification.setIsRead(false);
        notificationRepository.save(notification);
        return true;
    }

    /**
     * Scans live system state for unpaid bills, upcoming preventive maintenance (next 7 days),
     * and overdue unresolved maintenance complaints, generating deduplicated smart reminders.
     */
    @Transactional
    public int generateSmartReminders(LocalDate today) {
        int created = 0;
        Instant now = Instant.now();

        // 1. Unpaid bills
        for (ServiceCharge charge : serviceChargeRepository.findByStatus(ServiceChargeStatus.PENDING)) {
            User billedUser = charge.getBilledUser();
            if (billedUser == null || charge.getApartment() == null) {
                continue;
            }
            Building building = charge.getApartment().getBuilding();
            String unit = charge.getApartment().getUnitNumber();
            String refKey = "UNPAID_BILL:" + charge.getId() + ":" + today.withDayOfMonth(1);
            if (notifyUser(
                    billedUser,
                    building,
                    NotificationCategory.UNPAID_BILL,
                    "Unpaid service charge for Unit " + unit,
                    "Your service charge of BDT " + charge.getTotalAmount() + " for "
                            + charge.getBillingMonth().getMonth() + " " + charge.getBillingMonth().getYear()
                            + " is still pending.",
                    "/finance",
                    NotificationPriority.HIGH,
                    refKey
            )) {
                created++;
            }
        }

        // 2. Upcoming preventive maintenance (due within 7 days)
        LocalDate horizon = today.plusDays(7);
        for (PreventiveSchedule schedule : preventiveScheduleRepository
                .findByIsActiveTrueAndNextDueDateLessThanEqualOrderByNextDueDateAscIdAsc(horizon)) {
            Building building = schedule.getBuilding();
            String refKey = "UPCOMING_MAINT:" + schedule.getId() + ":" + schedule.getNextDueDate();
            String title = "Upcoming maintenance: " + schedule.getTitle();
            String msg = schedule.getEquipmentName() + " in " + building.getName()
                    + " is scheduled for " + schedule.getNextDueDate() + ".";

            if (building.getManager() != null && notifyUser(
                    building.getManager(),
                    building,
                    NotificationCategory.UPCOMING_MAINTENANCE,
                    title,
                    msg,
                    "/preventive-maintenance",
                    NotificationPriority.NORMAL,
                    refKey
            )) {
                created++;
            }
            if (schedule.getAssignedStaff() != null && notifyUser(
                    schedule.getAssignedStaff(),
                    building,
                    NotificationCategory.UPCOMING_MAINTENANCE,
                    title,
                    msg,
                    "/preventive-maintenance",
                    NotificationPriority.NORMAL,
                    refKey
            )) {
                created++;
            }
        }

        // 3. Unresolved complaints past SLA deadline
        for (MaintenanceTicket ticket : maintenanceTicketRepository.findByStatusIn(ACTIVE_TICKET_STATUSES)) {
            if (ticket.getSlaDeadline() == null || !now.isAfter(ticket.getSlaDeadline())) {
                continue;
            }
            Building building = ticket.getBuilding();
            String refKey = "OVERDUE_TICKET:" + ticket.getId() + ":" + today;
            String title = "Overdue complaint #" + ticket.getId() + " (" + ticket.getPriority() + ")";
            String msg = "Ticket \"" + truncate(ticket.getDescription(), 80) + "\" in "
                    + building.getName() + " has breached its SLA deadline.";

            if (building.getManager() != null && notifyUser(
                    building.getManager(),
                    building,
                    NotificationCategory.UNRESOLVED_COMPLAINT,
                    title,
                    msg,
                    "/maintenance",
                    NotificationPriority.URGENT,
                    refKey
            )) {
                created++;
            }
            if (ticket.getAssignedTo() != null && notifyUser(
                    ticket.getAssignedTo(),
                    building,
                    NotificationCategory.UNRESOLVED_COMPLAINT,
                    title,
                    msg,
                    "/maintenance",
                    NotificationPriority.HIGH,
                    refKey
            )) {
                created++;
            }
        }

        return created;
    }

    // ---------------------------------------------------------------------
    // User inbox & preferences API
    // ---------------------------------------------------------------------

    @Transactional(readOnly = true)
    public NotificationFeedResponse getFeed(boolean unreadOnly, NotificationCategory category) {
        User actor = access.currentActor();
        List<Notification> list;
        if (unreadOnly) {
            list = notificationRepository.findByUserIdAndIsReadFalseOrderByCreatedAtDescIdDesc(actor.getId());
            if (category != null) {
                list = list.stream().filter(n -> n.getCategory() == category).toList();
            }
        } else if (category != null) {
            list = notificationRepository.findByUserIdAndCategoryOrderByCreatedAtDescIdDesc(actor.getId(), category);
        } else {
            list = notificationRepository.findByUserIdOrderByCreatedAtDescIdDesc(actor.getId());
        }
        long unreadCount = notificationRepository.countByUserIdAndIsReadFalse(actor.getId());
        return new NotificationFeedResponse(unreadCount, list.stream().map(this::toResponse).toList());
    }

    @Transactional(readOnly = true)
    public long getUnreadCount() {
        User actor = access.currentActor();
        return notificationRepository.countByUserIdAndIsReadFalse(actor.getId());
    }

    @Transactional
    public NotificationResponse markRead(Long id) {
        User actor = access.currentActor();
        Notification notification = notificationRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Notification not found with ID: " + id));
        if (!Objects.equals(notification.getUser().getId(), actor.getId())) {
            throw new AccessDeniedException("You cannot modify another user's notification");
        }
        if (!Boolean.TRUE.equals(notification.getIsRead())) {
            notification.setIsRead(true);
            notification.setReadAt(Instant.now());
            notification = notificationRepository.save(notification);
        }
        return toResponse(notification);
    }

    @Transactional
    public int markAllRead() {
        User actor = access.currentActor();
        List<Notification> unread = notificationRepository.findByUserIdAndIsReadFalseOrderByCreatedAtDescIdDesc(actor.getId());
        Instant now = Instant.now();
        for (Notification n : unread) {
            n.setIsRead(true);
            n.setReadAt(now);
        }
        notificationRepository.saveAll(unread);
        return unread.size();
    }

    @Transactional
    public void deleteNotification(Long id) {
        User actor = access.currentActor();
        Notification notification = notificationRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Notification not found with ID: " + id));
        if (!Objects.equals(notification.getUser().getId(), actor.getId())) {
            throw new AccessDeniedException("You cannot delete another user's notification");
        }
        notificationRepository.delete(notification);
    }

    @Transactional
    public NotificationPreferenceResponse getPreferences() {
        User actor = access.currentActor();
        return toPreferenceResponse(getOrCreatePreference(actor));
    }

    @Transactional
    public NotificationPreferenceResponse updatePreferences(NotificationPreferenceRequest request) {
        User actor = access.currentActor();
        NotificationPreference pref = getOrCreatePreference(actor);
        pref.setUnpaidBills(Boolean.TRUE.equals(request.getUnpaidBills()));
        pref.setUpcomingMaintenance(Boolean.TRUE.equals(request.getUpcomingMaintenance()));
        pref.setBookingConfirmations(Boolean.TRUE.equals(request.getBookingConfirmations()));
        pref.setVisitorArrivals(Boolean.TRUE.equals(request.getVisitorArrivals()));
        pref.setUnresolvedComplaints(Boolean.TRUE.equals(request.getUnresolvedComplaints()));
        pref.setEmailDigest(Boolean.TRUE.equals(request.getEmailDigest()));
        return toPreferenceResponse(preferenceRepository.save(pref));
    }

    // ---------------------------------------------------------------------
    // Helpers
    // ---------------------------------------------------------------------

    private NotificationPreference getOrCreatePreference(User user) {
        return preferenceRepository.findByUserId(user.getId())
                .orElseGet(() -> {
                    NotificationPreference pref = new NotificationPreference();
                    pref.setUser(user);
                    return preferenceRepository.save(pref);
                });
    }

    private boolean isCategoryEnabled(NotificationPreference pref, NotificationCategory category) {
        return switch (category) {
            case UNPAID_BILL -> Boolean.TRUE.equals(pref.getUnpaidBills());
            case UPCOMING_MAINTENANCE -> Boolean.TRUE.equals(pref.getUpcomingMaintenance());
            case BOOKING_CONFIRMATION -> Boolean.TRUE.equals(pref.getBookingConfirmations());
            case VISITOR_ARRIVAL -> Boolean.TRUE.equals(pref.getVisitorArrivals());
            case UNRESOLVED_COMPLAINT -> Boolean.TRUE.equals(pref.getUnresolvedComplaints());
            case GENERAL -> true;
        };
    }

    private NotificationResponse toResponse(Notification n) {
        return new NotificationResponse(
                n.getId(),
                n.getBuilding() != null ? n.getBuilding().getId() : null,
                n.getBuilding() != null ? n.getBuilding().getName() : null,
                n.getCategory(),
                n.getTitle(),
                n.getMessage(),
                n.getActionUrl(),
                n.getPriority(),
                Boolean.TRUE.equals(n.getIsRead()),
                n.getReadAt(),
                n.getCreatedAt()
        );
    }

    private NotificationPreferenceResponse toPreferenceResponse(NotificationPreference p) {
        return new NotificationPreferenceResponse(
                Boolean.TRUE.equals(p.getUnpaidBills()),
                Boolean.TRUE.equals(p.getUpcomingMaintenance()),
                Boolean.TRUE.equals(p.getBookingConfirmations()),
                Boolean.TRUE.equals(p.getVisitorArrivals()),
                Boolean.TRUE.equals(p.getUnresolvedComplaints()),
                Boolean.TRUE.equals(p.getEmailDigest()),
                p.getUpdatedAt()
        );
    }

    private String truncate(String value, int maxLen) {
        if (value == null) return "";
        String trimmed = value.trim();
        return trimmed.length() <= maxLen ? trimmed : trimmed.substring(0, maxLen - 3) + "...";
    }
}
