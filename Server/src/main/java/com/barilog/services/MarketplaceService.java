package com.barilog.services;

import com.barilog.dtos.request.ListingModerationRequest;
import com.barilog.dtos.request.ListingResponseRequest;
import com.barilog.dtos.request.MarketplaceListingRequest;
import com.barilog.dtos.response.ListingReplyResponse;
import com.barilog.dtos.response.MarketplaceActivityResponse;
import com.barilog.dtos.response.MarketplaceListingResponse;
import com.barilog.entities.*;
import com.barilog.exceptions.ResourceNotFoundException;
import com.barilog.mappers.MarketplaceMapper;
import com.barilog.repositories.ApartmentRepository;
import com.barilog.repositories.ListingResponseRepository;
import com.barilog.repositories.MarketplaceListingRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.*;
import java.util.stream.Collectors;

/**
 * Resident Community Marketplace (F21).
 *
 * TUTORING (request only):
 *  - A resident posts a tutor request: class level, preferred universities (BRACU, NSU, DU, BUET), monthly salary.
 *  - Other residents of the building apply once, choosing their university (must be one of the preferred ones).
 *  - The poster reads the applications and selects one tutor; the others are marked not selected
 *    and the request closes. Applicants see whether they were selected.
 *
 * USED_FURNITURE:
 *  - A resident lists an item with a description and price.
 *  - Any other resident of the building can book it (one booking at a time).
 *  - The booker or the seller can cancel the booking; the seller marks it sold (closed).
 *
 * MANAGER / ADMIN: see every listing and its applications/booking, hide or restore listings.
 * Contact details are never shown; only names and flat numbers.
 */
@Service
@RequiredArgsConstructor
public class MarketplaceService {

    /** Class levels a tutoring request can choose from. */
    public static final List<String> CLASS_LEVELS = List.of(
            "Class 1", "Class 2", "Class 3", "Class 4", "Class 5", "Class 6", "Class 7", "Class 8",
            "Class 9", "Class 10", "SSC Candidate", "HSC (Class 11-12)", "O Level", "A Level", "University Admission");

    private final MarketplaceListingRepository listingRepository;
    private final ListingResponseRepository responseRepository;
    private final ApartmentRepository apartmentRepository;
    private final MarketplaceMapper marketplaceMapper;
    private final DirectoryAccessService access;

    // ---------------------------------------------------------------------
    // Browse
    // ---------------------------------------------------------------------

    @Transactional(readOnly = true)
    public List<MarketplaceListingResponse> listListings(Long buildingId, ListingCategory category, String search,
                                                         boolean mineOnly) {
        User actor = access.currentActor();
        Building building = access.requireReadAccess(actor, buildingId);
        boolean manager = requireParticipant(actor, building);
        Long me = actor.getId();

        String query = search == null ? "" : search.trim().toLowerCase(Locale.ROOT);
        Map<Long, String> unitCache = new HashMap<>();
        // Tutor requests I applied to also count as "mine", so I can see the result after they close
        Set<Long> appliedTo = responseRepository.findByResponderId(me).stream()
                .map(r -> r.getListing().getId())
                .collect(Collectors.toSet());

        return listingRepository.findByBuildingIdOrderByCreatedAtDesc(buildingId).stream()
                .filter(l -> {
                    if (manager) return true;
                    boolean mine = Objects.equals(l.getOwner().getId(), me) || isBooker(l, me) || appliedTo.contains(l.getId());
                    if (mineOnly) return mine;
                    // Browse: open and booked items (so others can see an item is taken)
                    return l.getStatus() == ListingStatus.ACTIVE || l.getStatus() == ListingStatus.BOOKED;
                })
                .filter(l -> category == null || l.getCategory() == category)
                .filter(l -> query.isEmpty()
                        || l.getTitle().toLowerCase(Locale.ROOT).contains(query)
                        || (l.getDescription() != null && l.getDescription().toLowerCase(Locale.ROOT).contains(query))
                        || (l.getClassLevel() != null && l.getClassLevel().toLowerCase(Locale.ROOT).contains(query)))
                .map(l -> toResponse(l, actor, manager, unitCache))
                .toList();
    }

    public List<String> classLevels() {
        return CLASS_LEVELS;
    }

    // ---------------------------------------------------------------------
    // Resident: post a listing
    // ---------------------------------------------------------------------

    @Transactional
    public MarketplaceListingResponse createListing(MarketplaceListingRequest request) {
        User resident = access.currentActor();
        Building building = access.requireReadAccess(resident, request.getBuildingId());
        requireResidentOf(resident, building);

        MarketplaceListing listing = new MarketplaceListing();
        listing.setBuilding(building);
        listing.setOwner(resident);
        listing.setCategory(request.getCategory());
        listing.setStatus(ListingStatus.ACTIVE);

        if (request.getCategory() == ListingCategory.TUTORING) {
            String classLevel = request.getClassLevel() == null ? "" : request.getClassLevel().trim();
            if (!CLASS_LEVELS.contains(classLevel)) {
                throw new IllegalArgumentException("Please select a valid class");
            }
            List<TutorUniversity> universities = request.getPreferredUniversities() == null
                    ? List.of() : request.getPreferredUniversities().stream().filter(Objects::nonNull).distinct().toList();
            if (universities.isEmpty()) {
                throw new IllegalArgumentException("Select at least one university for the tutor");
            }
            if (request.getPrice().compareTo(BigDecimal.ZERO) <= 0) {
                throw new IllegalArgumentException("Please enter the monthly salary");
            }
            listing.setClassLevel(classLevel);
            listing.setPreferredUniversities(universities.stream().map(Enum::name).collect(Collectors.joining(",")));
            listing.setTitle(isBlank(request.getTitle()) ? "Tutor needed for " + classLevel : request.getTitle().trim());
            listing.setDescription(blankToNull(request.getDescription()));
        } else {
            if (isBlank(request.getTitle())) {
                throw new IllegalArgumentException("Please enter the furniture item name");
            }
            if (isBlank(request.getDescription())) {
                throw new IllegalArgumentException("Please describe the furniture");
            }
            listing.setTitle(request.getTitle().trim());
            listing.setDescription(request.getDescription().trim());
        }
        listing.setPrice(request.getPrice());

        return toResponse(listingRepository.save(listing), resident, false, new HashMap<>());
    }

    // ---------------------------------------------------------------------
    // Tutoring: apply
    // ---------------------------------------------------------------------

    @Transactional
    public MarketplaceListingResponse applyAsTutor(Long id, ListingResponseRequest request) {
        User resident = access.currentActor();
        MarketplaceListing listing = findListing(id);
        requireResidentOf(resident, listing.getBuilding());

        if (listing.getCategory() != ListingCategory.TUTORING) {
            throw new IllegalArgumentException("Applications are only for tutoring requests");
        }
        if (Objects.equals(listing.getOwner().getId(), resident.getId())) {
            throw new IllegalArgumentException("You cannot apply to your own request");
        }
        if (listing.getStatus() != ListingStatus.ACTIVE) {
            throw new IllegalArgumentException("This request is no longer open");
        }
        if (!universitiesOf(listing).contains(request.getUniversity())) {
            throw new IllegalArgumentException("This request needs a tutor from " + String.join(", ",
                    universitiesOf(listing).stream().map(Enum::name).toList()));
        }
        if (responseRepository.existsByListingIdAndResponderId(listing.getId(), resident.getId())) {
            throw new IllegalArgumentException("You have already applied to this request");
        }

        ListingResponse application = new ListingResponse();
        application.setListing(listing);
        application.setResponder(resident);
        application.setTutorUniversity(request.getUniversity());
        application.setMessage(request.getMessage().trim());
        responseRepository.save(application);

        return toResponse(listing, resident, false, new HashMap<>());
    }

    /** Applications are visible to the resident who posted the request and to managers. */
    @Transactional(readOnly = true)
    public List<ListingReplyResponse> listApplications(Long id) {
        User actor = access.currentActor();
        MarketplaceListing listing = findListing(id);
        boolean owner = Objects.equals(listing.getOwner().getId(), actor.getId());
        if (!owner && !access.canManageBuilding(actor, listing.getBuilding())) {
            throw new AccessDeniedException("Only the person who posted this request can see its applications");
        }

        Map<Long, String> unitCache = new HashMap<>();
        Long buildingId = listing.getBuilding().getId();
        return responseRepository.findByListingIdOrderByCreatedAtAsc(id).stream()
                .map(r -> new ListingReplyResponse(
                        r.getId(),
                        r.getResponder().getId(),
                        r.getResponder().getName(),
                        unitOf(r.getResponder().getId(), buildingId, unitCache),
                        r.getTutorUniversity(),
                        r.getMessage(),
                        r.getStatus(),
                        r.getCreatedAt()))
                .toList();
    }

    /** The resident who posted the request picks one applicant; the request closes. */
    @Transactional
    public MarketplaceListingResponse selectTutor(Long listingId, Long applicationId) {
        User resident = access.currentActor();
        MarketplaceListing listing = findListing(listingId);
        if (!Objects.equals(listing.getOwner().getId(), resident.getId())) {
            throw new AccessDeniedException("Only the person who posted this request can select a tutor");
        }
        if (listing.getCategory() != ListingCategory.TUTORING) {
            throw new IllegalArgumentException("Tutors can only be selected for tutoring requests");
        }
        if (listing.getStatus() != ListingStatus.ACTIVE) {
            throw new IllegalArgumentException("This request is already closed");
        }

        ListingResponse chosen = responseRepository.findById(applicationId)
                .filter(r -> Objects.equals(r.getListing().getId(), listingId))
                .orElseThrow(() -> new ResourceNotFoundException("Application not found for this request"));

        Instant now = Instant.now();
        for (ListingResponse application : responseRepository.findByListingIdOrderByCreatedAtAsc(listingId)) {
            application.setStatus(Objects.equals(application.getId(), chosen.getId())
                    ? ApplicationStatus.SELECTED : ApplicationStatus.NOT_SELECTED);
            application.setDecidedAt(now);
            responseRepository.save(application);
        }

        listing.setStatus(ListingStatus.CLOSED);
        return toResponse(listingRepository.save(listing), resident, false, new HashMap<>());
    }

    /** Events on the current resident's marketplace activity, newest first (for the notification count). */
    @Transactional(readOnly = true)
    public List<MarketplaceActivityResponse> myActivity() {
        User resident = access.currentActor();
        if (!"RESIDENT".equals(resident.getRole())) {
            return List.of();
        }
        Long me = resident.getId();
        List<MarketplaceActivityResponse> events = new ArrayList<>();

        for (ListingResponse r : responseRepository.findByListingOwnerId(me)) {
            events.add(new MarketplaceActivityResponse("APPLICATION_RECEIVED", r.getListing().getId(),
                    r.getListing().getTitle(), r.getCreatedAt()));
        }
        for (MarketplaceListing l : listingRepository.findByOwnerIdAndBookedAtIsNotNull(me)) {
            if (l.getStatus() == ListingStatus.BOOKED) {
                events.add(new MarketplaceActivityResponse("ITEM_BOOKED", l.getId(), l.getTitle(), l.getBookedAt()));
            }
        }
        for (ListingResponse r : responseRepository.findByResponderId(me)) {
            if (r.getDecidedAt() != null && r.getStatus() != ApplicationStatus.PENDING) {
                events.add(new MarketplaceActivityResponse(
                        r.getStatus() == ApplicationStatus.SELECTED ? "APPLICATION_SELECTED" : "APPLICATION_NOT_SELECTED",
                        r.getListing().getId(), r.getListing().getTitle(), r.getDecidedAt()));
            }
        }
        // New tutor requests / furniture posted by other residents of my building(s)
        Set<Long> myBuildings = apartmentRepository.findByCurrentResidentId(me).stream()
                .filter(access::eligible)
                .map(a -> a.getBuilding().getId())
                .collect(Collectors.toSet());
        if (!myBuildings.isEmpty()) {
            for (MarketplaceListing l : listingRepository.findByBuildingIdIn(myBuildings)) {
                if (!Objects.equals(l.getOwner().getId(), me) && l.getStatus() == ListingStatus.ACTIVE) {
                    events.add(new MarketplaceActivityResponse(
                            l.getCategory() == ListingCategory.TUTORING ? "NEW_TUTOR_REQUEST" : "NEW_FURNITURE",
                            l.getId(), l.getTitle(), l.getCreatedAt()));
                }
            }
        }

        // The furniture I booked has been marked sold by the seller
        for (MarketplaceListing l : listingRepository.findByBookedById(me)) {
            if (l.getStatus() == ListingStatus.CLOSED) {
                events.add(new MarketplaceActivityResponse("ITEM_SOLD", l.getId(), l.getTitle(), l.getUpdatedAt()));
            }
        }
        events.removeIf(e -> e.getAt() == null);
        events.sort(Comparator.comparing(MarketplaceActivityResponse::getAt).reversed());
        return events;
    }

    // ---------------------------------------------------------------------
    // Furniture: book / cancel booking
    // ---------------------------------------------------------------------

    @Transactional
    public MarketplaceListingResponse book(Long id) {
        User resident = access.currentActor();
        MarketplaceListing listing = findListing(id);
        requireResidentOf(resident, listing.getBuilding());

        if (listing.getCategory() != ListingCategory.USED_FURNITURE) {
            throw new IllegalArgumentException("Only furniture listings can be booked");
        }
        if (Objects.equals(listing.getOwner().getId(), resident.getId())) {
            throw new IllegalArgumentException("You cannot book your own item");
        }
        if (listing.getStatus() == ListingStatus.BOOKED) {
            throw new IllegalArgumentException("Sorry, this item has already been booked by another resident");
        }
        if (listing.getStatus() != ListingStatus.ACTIVE) {
            throw new IllegalArgumentException("This item is no longer available");
        }

        listing.setStatus(ListingStatus.BOOKED);
        listing.setBookedBy(resident);
        listing.setBookedAt(Instant.now());
        return toResponse(listingRepository.save(listing), resident, false, new HashMap<>());
    }

    /** The booker can cancel their booking; the seller can release it. The item becomes available again. */
    @Transactional
    public MarketplaceListingResponse cancelBooking(Long id) {
        User actor = access.currentActor();
        MarketplaceListing listing = findListing(id);
        boolean seller = Objects.equals(listing.getOwner().getId(), actor.getId());
        if (!seller && !isBooker(listing, actor.getId())) {
            throw new AccessDeniedException("Only the seller or the person who booked can cancel this booking");
        }
        if (listing.getStatus() != ListingStatus.BOOKED) {
            throw new IllegalArgumentException("This item is not booked");
        }
        listing.setStatus(ListingStatus.ACTIVE);
        listing.setBookedBy(null);
        listing.setBookedAt(null);
        return toResponse(listingRepository.save(listing), actor, false, new HashMap<>());
    }

    // ---------------------------------------------------------------------
    // Owner: close (tutor found / item sold)
    // ---------------------------------------------------------------------

    @Transactional
    public MarketplaceListingResponse closeListing(Long id) {
        User resident = access.currentActor();
        MarketplaceListing listing = findListing(id);
        if (!Objects.equals(listing.getOwner().getId(), resident.getId())) {
            throw new AccessDeniedException("You can only close your own listings");
        }
        if (listing.getStatus() != ListingStatus.ACTIVE && listing.getStatus() != ListingStatus.BOOKED) {
            throw new IllegalArgumentException("This listing is already closed");
        }
        if (listing.getCategory() == ListingCategory.TUTORING) {
            // Closing without picking anyone: every pending applicant is told they were not selected
            Instant now = Instant.now();
            for (ListingResponse application : responseRepository.findByListingIdOrderByCreatedAtAsc(listing.getId())) {
                if (application.getStatus() == ApplicationStatus.PENDING) {
                    application.setStatus(ApplicationStatus.NOT_SELECTED);
                    application.setDecidedAt(now);
                    responseRepository.save(application);
                }
            }
        }
        listing.setStatus(ListingStatus.CLOSED);
        return toResponse(listingRepository.save(listing), resident, false, new HashMap<>());
    }

    // ---------------------------------------------------------------------
    // Manager: moderation
    // ---------------------------------------------------------------------

    @Transactional
    public MarketplaceListingResponse hideListing(Long id, ListingModerationRequest request) {
        User manager = access.currentActor();
        MarketplaceListing listing = findListing(id);
        access.requireManagementAccess(manager, listing.getBuilding().getId());
        if (listing.getStatus() == ListingStatus.HIDDEN) {
            throw new IllegalArgumentException("Listing is already hidden");
        }
        listing.setStatus(ListingStatus.HIDDEN);
        String note = request == null ? null : request.getNote();
        listing.setModerationNote(isBlank(note) ? null : note.trim());
        return toResponse(listingRepository.save(listing), manager, true, new HashMap<>());
    }

    @Transactional
    public MarketplaceListingResponse restoreListing(Long id) {
        User manager = access.currentActor();
        MarketplaceListing listing = findListing(id);
        access.requireManagementAccess(manager, listing.getBuilding().getId());
        if (listing.getStatus() != ListingStatus.HIDDEN) {
            throw new IllegalArgumentException("Only hidden listings can be restored");
        }
        listing.setStatus(listing.getBookedBy() != null ? ListingStatus.BOOKED : ListingStatus.ACTIVE);
        listing.setModerationNote(null);
        return toResponse(listingRepository.save(listing), manager, true, new HashMap<>());
    }

    // ---------------------------------------------------------------------
    // Helpers
    // ---------------------------------------------------------------------

    private MarketplaceListingResponse toResponse(MarketplaceListing listing, User viewer, boolean manager,
                                                  Map<Long, String> unitCache) {
        MarketplaceListingResponse response = marketplaceMapper.toResponse(listing);
        Long buildingId = listing.getBuilding().getId();
        Long ownerId = listing.getOwner().getId();
        boolean owner = Objects.equals(ownerId, viewer.getId());
        boolean booker = isBooker(listing, viewer.getId());

        response.setPreferredUniversities(universitiesOf(listing));
        response.setOwnerUnit(unitOf(ownerId, buildingId, unitCache));
        response.setOwnedByMe(owner);

        if (listing.getCategory() == ListingCategory.TUTORING) {
            Optional<ListingResponse> mine = responseRepository.findByListingIdAndResponderId(listing.getId(), viewer.getId());
            response.setRespondedByMe(mine.isPresent());
            mine.ifPresent(a -> response.setMyApplicationStatus(a.getStatus()));
            response.setResponseCount(responseRepository.countByListingId(listing.getId()));

            // The chosen tutor is visible to the poster, managers and the chosen tutor
            responseRepository.findFirstByListingIdAndStatus(listing.getId(), ApplicationStatus.SELECTED)
                    .filter(selected -> owner || manager || Objects.equals(selected.getResponder().getId(), viewer.getId()))
                    .ifPresent(selected -> {
                        response.setSelectedTutorName(selected.getResponder().getName());
                        response.setSelectedTutorUnit(unitOf(selected.getResponder().getId(), buildingId, unitCache));
                        response.setSelectedTutorUniversity(selected.getTutorUniversity());
                    });
        }

        response.setBookedByMe(booker);
        // Who booked is private to the seller, the booker and managers
        if (listing.getBookedBy() != null && (owner || booker || manager)) {
            response.setBookedByName(listing.getBookedBy().getName());
            response.setBookedByUnit(unitOf(listing.getBookedBy().getId(), buildingId, unitCache));
            response.setBookedAt(listing.getBookedAt());
        }
        return response;
    }

    private List<TutorUniversity> universitiesOf(MarketplaceListing listing) {
        if (isBlank(listing.getPreferredUniversities())) {
            return List.of();
        }
        return Arrays.stream(listing.getPreferredUniversities().split(","))
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .map(TutorUniversity::valueOf)
                .toList();
    }

    private boolean isBooker(MarketplaceListing listing, Long userId) {
        return listing.getBookedBy() != null && Objects.equals(listing.getBookedBy().getId(), userId);
    }

    /** The flat(s) a user currently lives in within this building, e.g. "4A" or "4A, 5B". */
    private String unitOf(Long userId, Long buildingId, Map<Long, String> cache) {
        return cache.computeIfAbsent(userId, id -> {
            String units = apartmentRepository.findByCurrentResidentId(id).stream()
                    .filter(a -> a.getBuilding() != null && Objects.equals(a.getBuilding().getId(), buildingId))
                    .map(Apartment::getUnitNumber)
                    .collect(Collectors.joining(", "));
            return units.isEmpty() ? null : units;
        });
    }

    /** Returns true for a manager of the building; residents living there pass; everyone else is refused. */
    private boolean requireParticipant(User actor, Building building) {
        if (access.canManageBuilding(actor, building)) {
            return true;
        }
        requireResidentOf(actor, building);
        return false;
    }

    private void requireResidentOf(User actor, Building building) {
        if (!"RESIDENT".equals(actor.getRole()) || !access.canReadBuilding(actor, building)) {
            throw new AccessDeniedException("The marketplace is for residents of this building");
        }
    }

    private MarketplaceListing findListing(Long id) {
        return listingRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Listing not found with ID: " + id));
    }

    private boolean isBlank(String value) {
        return value == null || value.isBlank();
    }

    private String blankToNull(String value) {
        return isBlank(value) ? null : value.trim();
    }
}
