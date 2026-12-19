package com.barilog.services;

import com.barilog.dtos.request.IncidentRequest;
import com.barilog.dtos.request.IncidentResolveRequest;
import com.barilog.dtos.response.IncidentResponse;
import com.barilog.entities.Apartment;
import com.barilog.entities.Building;
import com.barilog.entities.Incident;
import com.barilog.entities.IncidentStatus;
import com.barilog.entities.User;
import com.barilog.events.IncidentReportedEvent;
import com.barilog.events.IncidentResolvedEvent;
import com.barilog.exceptions.ResourceNotFoundException;
import com.barilog.mappers.IncidentMapper;
import com.barilog.repositories.ApartmentRepository;
import com.barilog.repositories.IncidentRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * Incident and Emergency Reporting (Feature 17).
 *
 * Who can do what:
 *  - RESIDENT:        reports an incident for their own flat, sees incidents of flats where they
 *                     are the tenant (current resident) or the owner
 *  - SECURITY:        reports for a building they are assigned to; does not see the incident list
 *  - MANAGER / ADMIN: reports and sees all incidents in managed buildings, marks them RESOLVED
 *
 * Incidents with no flat (whole building / common area) are visible only to managers/admins.
 *
 * This service sends no alerts. It publishes IncidentReportedEvent and
 * IncidentResolvedEvent so Feature 18 (Smart Notifications) can deliver them.
 */
@Service
@RequiredArgsConstructor
public class IncidentService {

    private final IncidentRepository incidentRepository;
    private final ApartmentRepository apartmentRepository;
    private final DirectoryAccessService access;
    private final IncidentMapper incidentMapper;
    private final ApplicationEventPublisher eventPublisher;

    // ---------------------------------------------------------------------
    // Report an incident
    // ---------------------------------------------------------------------

    @Transactional
    public IncidentResponse reportIncident(IncidentRequest request) {
        User actor = access.currentActor();
        Building building;
        Apartment apartment;

        if (isRole(actor, "RESIDENT")) {
            apartment = apartmentRepository.findByCurrentResidentId(actor.getId()).stream()
                    .filter(access::eligible)
                    .findFirst()
                    .orElseThrow(() -> new AccessDeniedException("You need a flat in a building to report an incident"));
            building = apartment.getBuilding();
            if (request.getBuildingId() != null && !Objects.equals(request.getBuildingId(), building.getId())) {
                throw new IllegalArgumentException("You can only report incidents in your own building");
            }
            if (request.getApartmentId() != null && !Objects.equals(request.getApartmentId(), apartment.getId())) {
                throw new IllegalArgumentException("You can only report an incident for your own flat");
            }
        } else if (isRole(actor, "SECURITY")) {
            if (request.getBuildingId() == null) {
                throw new IllegalArgumentException("Please choose the building");
            }
            building = access.requireReadAccess(actor, request.getBuildingId());
            apartment = resolveApartment(building, request.getApartmentId());
        } else if (isManagement(actor)) {
            if (request.getBuildingId() == null) {
                throw new IllegalArgumentException("Please choose the building");
            }
            building = access.requireManagementAccess(actor, request.getBuildingId());
            apartment = resolveApartment(building, request.getApartmentId());
        } else {
            throw new AccessDeniedException("Incident reporting is not available for your role");
        }

        Incident incident = new Incident();
        incident.setBuilding(building);
        incident.setApartment(apartment);
        incident.setUnitNumberSnapshot(apartment != null ? apartment.getUnitNumber() : null);
        incident.setReporter(actor);
        incident.setType(request.getType());
        incident.setNote(request.getNote().trim());
        incident.setStatus(IncidentStatus.OPEN);
        Incident saved = incidentRepository.save(incident);

        Instant now = Instant.now();
        eventPublisher.publishEvent(new IncidentReportedEvent(
                saved.getId(),
                building.getId(),
                building.getName(),
                apartment != null ? apartment.getId() : null,
                saved.getUnitNumberSnapshot(),
                actor.getId(),
                actor.getName(),
                actor.getRole(),
                saved.getType().name(),
                saved.getNote(),
                now));

        return incidentMapper.toResponse(saved);
    }

    // ---------------------------------------------------------------------
    // List: incidents of the actor's buildings
    // ---------------------------------------------------------------------

    @Transactional(readOnly = true)
    public List<IncidentResponse> listIncidents() {
        User actor = access.currentActor();

        if (isManagement(actor)) {
            List<Long> buildingIds = access.accessibleBuildings(actor).stream()
                    .filter(b -> access.canManageBuilding(actor, b))
                    .map(Building::getId)
                    .toList();
            if (buildingIds.isEmpty()) {
                return List.of();
            }
            return incidentRepository.findByBuildingIdInOrderByCreatedAtDescIdDesc(buildingIds).stream()
                    .map(incidentMapper::toResponse)
                    .toList();
        }

        if (isRole(actor, "RESIDENT")) {
            // Only flats the resident lives in (tenant) or owns.
            Set<Long> ownApartmentIds = new HashSet<>();
            apartmentRepository.findByCurrentResidentId(actor.getId()).stream()
                    .filter(a -> Boolean.TRUE.equals(a.getIsActive()))
                    .forEach(a -> ownApartmentIds.add(a.getId()));
            apartmentRepository.findByOwnerId(actor.getId()).stream()
                    .filter(a -> Boolean.TRUE.equals(a.getIsActive()))
                    .forEach(a -> ownApartmentIds.add(a.getId()));
            if (ownApartmentIds.isEmpty()) {
                return List.of();
            }
            return incidentRepository.findByApartmentIdInOrderByCreatedAtDescIdDesc(ownApartmentIds).stream()
                    .map(incidentMapper::toResponse)
                    .toList();
        }

        if (isRole(actor, "SECURITY")) {
            // Security personnel can report incidents, but only the manager and
            // the flat's owner or tenant can see them.
            return List.of();
        }

        throw new AccessDeniedException("Incident reporting is not available for your role");
    }

    // ---------------------------------------------------------------------
    // Resolve: managers of the building
    // ---------------------------------------------------------------------

    @Transactional
    public IncidentResponse resolveIncident(Long id, IncidentResolveRequest request) {
        User actor = access.currentActor();
        Incident incident = incidentRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Incident not found with ID: " + id));
        Building building = incident.getBuilding();
        if (!access.canManageBuilding(actor, building)) {
            throw new AccessDeniedException("Only the manager of this building can resolve the incident");
        }
        if (incident.getStatus() == IncidentStatus.RESOLVED) {
            throw new IllegalArgumentException("This incident is already resolved");
        }

        String note = request != null ? blankToNull(request.getResolutionNote()) : null;
        incident.setStatus(IncidentStatus.RESOLVED);
        incident.setResolvedBy(actor);
        incident.setResolvedAt(Instant.now());
        incident.setResolutionNote(note);
        Incident saved = incidentRepository.save(incident);

        eventPublisher.publishEvent(new IncidentResolvedEvent(
                saved.getId(),
                building.getId(),
                building.getName(),
                actor.getId(),
                actor.getName(),
                saved.getResolvedAt()));

        return incidentMapper.toResponse(saved);
    }

    // ---------------------------------------------------------------------
    // Helpers
    // ---------------------------------------------------------------------

    private Apartment resolveApartment(Building building, Long apartmentId) {
        if (apartmentId == null) {
            return null;
        }
        Apartment apartment = apartmentRepository.findById(apartmentId)
                .orElseThrow(() -> new ResourceNotFoundException("Flat not found with ID: " + apartmentId));
        if (!Objects.equals(apartment.getBuilding().getId(), building.getId())) {
            throw new IllegalArgumentException("This flat is not in the selected building");
        }
        return apartment;
    }

    private boolean isManagement(User user) {
        return isRole(user, "MANAGER") || isRole(user, "ADMIN");
    }

    private boolean isRole(User user, String role) {
        return role.equals(user.getRole());
    }

    private String blankToNull(String value) {
        return (value == null || value.isBlank()) ? null : value.trim();
    }
}
