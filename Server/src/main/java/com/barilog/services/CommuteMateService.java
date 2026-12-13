package com.barilog.services;

import com.barilog.dtos.request.BookSeatRequest;
import com.barilog.dtos.request.CarpoolRideRequest;
import com.barilog.dtos.request.RideModerationRequest;
import com.barilog.dtos.response.CarpoolRideResponse;
import com.barilog.dtos.response.CommuteActivityResponse;
import com.barilog.dtos.response.RideBookingInfo;
import com.barilog.entities.*;
import com.barilog.exceptions.ResourceNotFoundException;
import com.barilog.mappers.CarpoolRideMapper;
import com.barilog.repositories.ApartmentRepository;
import com.barilog.repositories.CarpoolRideRepository;
import com.barilog.repositories.RideBookingRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.*;
import java.util.stream.Collectors;

/**
 * CommuteMate: resident carpooling within a building.
 *
 *  - Any RESIDENT can post a one-way ride for any future date and time:
 *    pickup, destination, date, departure time, seats (1-6), fare per person, car number and their phone number.
 *  - Other residents of the building book one seat each with their phone number. Booking is instant
 *    while seats remain and the car has not left; the ride becomes FULL when every seat is taken.
 *  - A rider can cancel their booking before departure; the driver can cancel the ride.
 *    Anything cancelled is removed from the lists (riders of a cancelled ride get one notification).
 *  - The driver marks the ride as started (booking and cancelling stop),
 *    then as ended on reaching the destination.
 *  - A building manager then confirms the trip was successful (Done). The confirmed ride and every
 *    notification about it are removed from CommuteMate for everyone.
 *  - The driver (and managers) see passengers' names, flats and phone numbers. Other residents never do.
 *  - MANAGER / ADMIN can see all rides of their buildings and hide or restore them.
 */
@Service
@RequiredArgsConstructor
public class CommuteMateService {

    private final CarpoolRideRepository rideRepository;
    private final RideBookingRepository bookingRepository;
    private final ApartmentRepository apartmentRepository;
    private final CarpoolRideMapper rideMapper;
    private final DirectoryAccessService access;

    // ---------------------------------------------------------------------
    // List upcoming rides (from today onward)
    // ---------------------------------------------------------------------

    @Transactional(readOnly = true)
    public List<CarpoolRideResponse> listRides(Long buildingId) {
        User actor = access.currentActor();
        Building building = access.requireReadAccess(actor, buildingId);
        boolean manager = requireParticipant(actor, building);
        Long me = actor.getId();
        Map<Long, String> unitCache = new HashMap<>();

        List<CarpoolRide> rides = new ArrayList<>(rideRepository
                .findByBuildingIdAndRideDateGreaterThanEqualOrderByRideDateAscDepartureTimeAsc(buildingId, LocalDate.now()));
        // Trips from earlier days that are still in progress or waiting for the manager's Done
        Set<Long> ids = rides.stream().map(CarpoolRide::getId).collect(Collectors.toSet());
        rideRepository.findByBuildingIdAndStartedAtIsNotNullAndCompletedAtIsNull(buildingId).stream()
                .filter(r -> !ids.contains(r.getId()))
                .forEach(r -> rides.add(0, r));

        return rides.stream()
                // Trips confirmed by a manager are gone for everyone
                .filter(r -> r.getCompletedAt() == null)
                .filter(r -> {
                    // Cancelled rides are removed for everyone
                    if (r.getStatus() == RideStatus.CLOSED) return false;
                    // Managers, the driver and passengers keep seeing the ride (incl. while in progress)
                    if (manager) return true;
                    boolean mine = Objects.equals(r.getDriver().getId(), me) || isBooked(r.getId(), me);
                    if (mine) return true;
                    // Other residents only see rides they could still book
                    return (r.getStatus() == RideStatus.OPEN || r.getStatus() == RideStatus.FULL)
                            && r.getStartedAt() == null && !hasDeparted(r);
                })
                .map(r -> toResponse(r, actor, manager, unitCache))
                .toList();
    }

    // ---------------------------------------------------------------------
    // Driver: post a ride for a chosen date and time
    // ---------------------------------------------------------------------

    @Transactional
    public CarpoolRideResponse postRide(CarpoolRideRequest request) {
        User driver = access.currentActor();
        Building building = access.requireReadAccess(driver, request.getBuildingId());
        requireResidentOf(driver, building);

        CarpoolRide ride = new CarpoolRide();
        ride.setBuilding(building);
        ride.setDriver(driver);
        ride.setPickup(request.getPickup().trim());
        ride.setDestination(request.getDestination().trim());
        LocalDateTime departure = LocalDateTime.of(request.getRideDate(), LocalTime.parse(request.getDepartureTime()));
        if (!departure.isAfter(LocalDateTime.now())) {
            throw new IllegalArgumentException("Choose a date and time in the future");
        }
        ride.setRideDate(request.getRideDate());
        ride.setDepartureTime(request.getDepartureTime());
        ride.setTotalSeats(request.getTotalSeats());
        ride.setFare(request.getFare());
        ride.setCarNumber(request.getCarNumber().trim().toUpperCase(Locale.ROOT));
        ride.setDriverPhone(request.getDriverPhone().trim());
        ride.setStatus(RideStatus.OPEN);

        return toResponse(rideRepository.save(ride), driver, false, new HashMap<>());
    }

    /** The driver cancels the ride (riders who booked are notified). */
    @Transactional
    public CarpoolRideResponse cancelRide(Long rideId) {
        User driver = access.currentActor();
        CarpoolRide ride = findRide(rideId);
        if (!Objects.equals(ride.getDriver().getId(), driver.getId())) {
            throw new AccessDeniedException("Only the driver can cancel this ride");
        }
        if (ride.getStatus() == RideStatus.CLOSED) {
            throw new IllegalArgumentException("This ride is already cancelled");
        }
        if (ride.getStartedAt() != null) {
            throw new IllegalArgumentException("This ride has already started. Mark it as ended when you reach the destination.");
        }
        ride.setStatus(RideStatus.CLOSED);
        return toResponse(rideRepository.save(ride), driver, false, new HashMap<>());
    }

    /** The driver starts the ride. Booking and cancelling stop. */
    @Transactional
    public CarpoolRideResponse startRide(Long rideId) {
        User driver = access.currentActor();
        CarpoolRide ride = findRide(rideId);
        requireDriver(ride, driver);
        if (ride.getEndedAt() != null) {
            throw new IllegalArgumentException("This ride has already ended");
        }
        if (ride.getStartedAt() != null) {
            throw new IllegalArgumentException("This ride has already started");
        }
        if (ride.getStatus() != RideStatus.OPEN && ride.getStatus() != RideStatus.FULL) {
            throw new IllegalArgumentException("Only an active ride can be started");
        }
        ride.setStartedAt(Instant.now());
        return toResponse(rideRepository.save(ride), driver, false, new HashMap<>());
    }

    /** The driver reached the destination. The ride waits for a manager to confirm it (Done). */
    @Transactional
    public CarpoolRideResponse endRide(Long rideId) {
        User driver = access.currentActor();
        CarpoolRide ride = findRide(rideId);
        requireDriver(ride, driver);
        if (ride.getStartedAt() == null) {
            throw new IllegalArgumentException("Start the ride before ending it");
        }
        if (ride.getEndedAt() != null) {
            throw new IllegalArgumentException("This ride has already ended");
        }
        ride.setEndedAt(Instant.now());
        return toResponse(rideRepository.save(ride), driver, false, new HashMap<>());
    }

    /** A manager confirms the trip was successful. The ride and its notifications are removed. */
    @Transactional
    public void completeRide(Long rideId) {
        User manager = access.currentActor();
        CarpoolRide ride = findRide(rideId);
        access.requireManagementAccess(manager, ride.getBuilding().getId());
        if (ride.getEndedAt() == null) {
            throw new IllegalArgumentException("The driver has not ended this ride yet");
        }
        if (ride.getCompletedAt() != null) {
            throw new IllegalArgumentException("This ride is already confirmed");
        }
        ride.setCompletedAt(Instant.now());
        rideRepository.save(ride);
    }

    // ---------------------------------------------------------------------
    // Rider: book / cancel a seat
    // ---------------------------------------------------------------------

    @Transactional
    public CarpoolRideResponse bookSeat(Long rideId, BookSeatRequest request) {
        User rider = access.currentActor();
        CarpoolRide ride = findRide(rideId);
        requireResidentOf(rider, ride.getBuilding());

        if (Objects.equals(ride.getDriver().getId(), rider.getId())) {
            throw new IllegalArgumentException("You cannot book a seat on your own ride");
        }
        if (ride.getStartedAt() != null || hasDeparted(ride)) {
            throw new IllegalArgumentException("This ride has already left");
        }
        if (ride.getStatus() == RideStatus.FULL) {
            throw new IllegalArgumentException("Sorry, all seats on this ride are taken");
        }
        if (ride.getStatus() != RideStatus.OPEN) {
            throw new IllegalArgumentException("This ride is no longer available");
        }
        if (isBooked(ride.getId(), rider.getId())) {
            throw new IllegalArgumentException("You have already booked a seat on this ride");
        }
        if (seatsLeft(ride) <= 0) {
            throw new IllegalArgumentException("Sorry, all seats on this ride are taken");
        }

        RideBooking booking = new RideBooking();
        booking.setRide(ride);
        booking.setRider(rider);
        booking.setPhone(request.getPhone().trim());
        booking.setStatus(RideBookingStatus.BOOKED);
        bookingRepository.save(booking);

        refreshFullStatus(ride);
        return toResponse(ride, rider, false, new HashMap<>());
    }

    @Transactional
    public CarpoolRideResponse cancelBooking(Long rideId) {
        User rider = access.currentActor();
        CarpoolRide ride = findRide(rideId);
        RideBooking booking = bookingRepository
                .findByRideIdAndRiderIdAndStatus(rideId, rider.getId(), RideBookingStatus.BOOKED)
                .orElseThrow(() -> new IllegalArgumentException("You have no booking on this ride"));
        if (ride.getStartedAt() != null || hasDeparted(ride)) {
            throw new IllegalArgumentException("This ride has already left");
        }

        booking.setStatus(RideBookingStatus.CANCELLED);
        booking.setCancelledAt(Instant.now());
        bookingRepository.save(booking);

        refreshFullStatus(ride);
        return toResponse(ride, rider, false, new HashMap<>());
    }

    // ---------------------------------------------------------------------
    // Manager: moderation
    // ---------------------------------------------------------------------

    @Transactional
    public CarpoolRideResponse hideRide(Long rideId, RideModerationRequest request) {
        User manager = access.currentActor();
        CarpoolRide ride = findRide(rideId);
        access.requireManagementAccess(manager, ride.getBuilding().getId());
        if (ride.getStatus() == RideStatus.HIDDEN) {
            throw new IllegalArgumentException("Ride is already hidden");
        }
        ride.setStatus(RideStatus.HIDDEN);
        String note = request == null ? null : request.getNote();
        ride.setModerationNote(note == null || note.isBlank() ? null : note.trim());
        return toResponse(rideRepository.save(ride), manager, true, new HashMap<>());
    }

    @Transactional
    public CarpoolRideResponse restoreRide(Long rideId) {
        User manager = access.currentActor();
        CarpoolRide ride = findRide(rideId);
        access.requireManagementAccess(manager, ride.getBuilding().getId());
        if (ride.getStatus() != RideStatus.HIDDEN) {
            throw new IllegalArgumentException("Only hidden rides can be restored");
        }
        ride.setModerationNote(null);
        ride.setStatus(seatsLeft(ride) > 0 ? RideStatus.OPEN : RideStatus.FULL);
        return toResponse(rideRepository.save(ride), manager, true, new HashMap<>());
    }

    // ---------------------------------------------------------------------
    // Notifications (residents)
    // ---------------------------------------------------------------------

    @Transactional(readOnly = true)
    public List<CommuteActivityResponse> myActivity() {
        User resident = access.currentActor();
        if ("MANAGER".equals(resident.getRole()) || "ADMIN".equals(resident.getRole())) {
            return managerActivity(resident);
        }
        if (!"RESIDENT".equals(resident.getRole())) {
            return List.of();
        }
        Long me = resident.getId();
        LocalDate today = LocalDate.now();
        List<CommuteActivityResponse> events = new ArrayList<>();

        // New rides posted by other residents of my building(s)
        Set<Long> myBuildings = apartmentRepository.findByCurrentResidentId(me).stream()
                .filter(access::eligible)
                .map(a -> a.getBuilding().getId())
                .collect(Collectors.toSet());
        if (!myBuildings.isEmpty()) {
            for (CarpoolRide r : rideRepository.findByBuildingIdInAndRideDateGreaterThanEqual(myBuildings, today)) {
                if (!Objects.equals(r.getDriver().getId(), me) && r.getStatus() == RideStatus.OPEN
                        && r.getStartedAt() == null && r.getCompletedAt() == null && !hasDeparted(r)) {
                    events.add(new CommuteActivityResponse("NEW_RIDE", r.getId(), label(r), r.getCreatedAt()));
                }
            }
        }

        // Seats booked / cancelled on my rides
        for (CarpoolRide r : rideRepository.findByDriverIdAndRideDateGreaterThanEqual(me, today)) {
            if (r.getCompletedAt() != null) continue; // confirmed trips leave no notifications
            for (RideBooking b : bookingRepository.findByRideIdOrderByCreatedAtAsc(r.getId())) {
                events.add(new CommuteActivityResponse("SEAT_BOOKED", r.getId(), label(r), b.getCreatedAt()));
                if (b.getStatus() == RideBookingStatus.CANCELLED && b.getCancelledAt() != null) {
                    events.add(new CommuteActivityResponse("BOOKING_CANCELLED", r.getId(), label(r), b.getCancelledAt()));
                }
            }
        }

        // Rides I booked that the driver cancelled
        for (RideBooking b : bookingRepository.findByRiderId(me)) {
            CarpoolRide r = b.getRide();
            if (b.getStatus() == RideBookingStatus.BOOKED && r.getStatus() == RideStatus.CLOSED
                    && r.getCompletedAt() == null && !r.getRideDate().isBefore(today)) {
                events.add(new CommuteActivityResponse("RIDE_CANCELLED", r.getId(), label(r), r.getUpdatedAt()));
            }
        }

        events.removeIf(e -> e.getAt() == null);
        events.sort(Comparator.comparing(CommuteActivityResponse::getAt).reversed());
        return events;
    }

    /** Managers: finished trips in their buildings waiting for Done. */
    private List<CommuteActivityResponse> managerActivity(User manager) {
        Set<Long> managed = access.accessibleBuildings(manager).stream()
                .filter(b -> access.canManageBuilding(manager, b))
                .map(Building::getId)
                .collect(Collectors.toSet());
        if (managed.isEmpty()) {
            return List.of();
        }
        List<CommuteActivityResponse> events = new ArrayList<>();
        for (CarpoolRide r : rideRepository.findByBuildingIdInAndEndedAtIsNotNullAndCompletedAtIsNull(managed)) {
            if (r.getStatus() != RideStatus.HIDDEN) {
                events.add(new CommuteActivityResponse("RIDE_AWAITING_CONFIRMATION", r.getId(),
                        r.getDriver().getName() + "'s ride " + label(r), r.getEndedAt()));
            }
        }
        events.sort(Comparator.comparing(CommuteActivityResponse::getAt).reversed());
        return events;
    }

    // ---------------------------------------------------------------------
    // Helpers
    // ---------------------------------------------------------------------

    private CarpoolRideResponse toResponse(CarpoolRide ride, User viewer, boolean manager, Map<Long, String> unitCache) {
        CarpoolRideResponse response = rideMapper.toResponse(ride);
        Long buildingId = ride.getBuilding().getId();
        boolean driver = Objects.equals(ride.getDriver().getId(), viewer.getId());
        int left = seatsLeft(ride);

        response.setSeatsLeft(left);
        response.setDriverUnit(unitOf(ride.getDriver().getId(), buildingId, unitCache));
        response.setOwnedByMe(driver);
        response.setBookedByMe(isBooked(ride.getId(), viewer.getId()));
        response.setBookable(ride.getStatus() == RideStatus.OPEN && left > 0
                && ride.getStartedAt() == null && !hasDeparted(ride));
        response.setStartable(driver && ride.getStartedAt() == null
                && (ride.getStatus() == RideStatus.OPEN || ride.getStatus() == RideStatus.FULL));

        // Passenger names and phone numbers are private to the driver and managers
        if (driver || manager) {
            response.setPassengers(bookingRepository.findByRideIdOrderByCreatedAtAsc(ride.getId()).stream()
                    .filter(b -> b.getStatus() == RideBookingStatus.BOOKED)
                    .map(b -> new RideBookingInfo(b.getId(), b.getRider().getName(),
                            unitOf(b.getRider().getId(), buildingId, unitCache), b.getPhone(), b.getCreatedAt()))
                    .toList());
        }
        return response;
    }

    private void requireDriver(CarpoolRide ride, User actor) {
        if (!Objects.equals(ride.getDriver().getId(), actor.getId())) {
            throw new AccessDeniedException("Only the driver can do this");
        }
    }

    private void refreshFullStatus(CarpoolRide ride) {
        if (ride.getStatus() != RideStatus.OPEN && ride.getStatus() != RideStatus.FULL) {
            return;
        }
        RideStatus next = seatsLeft(ride) > 0 ? RideStatus.OPEN : RideStatus.FULL;
        if (ride.getStatus() != next) {
            ride.setStatus(next);
            rideRepository.save(ride);
        }
    }

    private int seatsLeft(CarpoolRide ride) {
        long booked = bookingRepository.countByRideIdAndStatus(ride.getId(), RideBookingStatus.BOOKED);
        return Math.max(0, ride.getTotalSeats() - (int) booked);
    }

    private boolean isBooked(Long rideId, Long userId) {
        return bookingRepository.findByRideIdAndRiderIdAndStatus(rideId, userId, RideBookingStatus.BOOKED).isPresent();
    }

    private boolean hasDeparted(CarpoolRide ride) {
        LocalDateTime departure = LocalDateTime.of(ride.getRideDate(), LocalTime.parse(ride.getDepartureTime()));
        return !LocalDateTime.now().isBefore(departure);
    }

    private String label(CarpoolRide ride) {
        return ride.getPickup() + " to " + ride.getDestination() + " at " + ride.getDepartureTime();
    }

    /** The flat(s) a user currently lives in within this building, e.g. "4A". */
    private String unitOf(Long userId, Long buildingId, Map<Long, String> cache) {
        return cache.computeIfAbsent(userId, id -> {
            String units = apartmentRepository.findByCurrentResidentId(id).stream()
                    .filter(a -> a.getBuilding() != null && Objects.equals(a.getBuilding().getId(), buildingId))
                    .map(Apartment::getUnitNumber)
                    .collect(Collectors.joining(", "));
            return units.isEmpty() ? null : units;
        });
    }

    private boolean requireParticipant(User actor, Building building) {
        if (access.canManageBuilding(actor, building)) {
            return true;
        }
        requireResidentOf(actor, building);
        return false;
    }

    private void requireResidentOf(User actor, Building building) {
        if (!"RESIDENT".equals(actor.getRole()) || !access.canReadBuilding(actor, building)) {
            throw new AccessDeniedException("CommuteMate is for residents of this building");
        }
    }

    private CarpoolRide findRide(Long id) {
        return rideRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Ride not found with ID: " + id));
    }
}
