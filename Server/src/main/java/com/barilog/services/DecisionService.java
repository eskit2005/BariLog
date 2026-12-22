package com.barilog.services;

import com.barilog.dtos.request.DecisionRequest;
import com.barilog.dtos.response.DecisionResponse;
import com.barilog.entities.*;
import com.barilog.exceptions.ResourceNotFoundException;
import com.barilog.repositories.BuildingRepository;
import com.barilog.repositories.CommunityDecisionRepository;
import com.barilog.repositories.DecisionReceiptRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;

/**
 * Notices, Polls, and Community Decisions (Feature 16) - Chunk 3: AGM Minutes and Resolutions.
 *
 *  - RESIDENT:        view building minutes/resolutions and confirm they read them.
 *  - MANAGER / ADMIN: record and edit minutes/resolutions, see confirmation counts.
 */
@Service
@RequiredArgsConstructor
public class DecisionService {

    private final CommunityDecisionRepository decisionRepository;
    private final DecisionReceiptRepository receiptRepository;
    private final BuildingRepository buildingRepository;
    private final DirectoryAccessService access;

    // ---------------------------------------------------------------------
    // Reads
    // ---------------------------------------------------------------------

    @Transactional(readOnly = true)
    public List<DecisionResponse> listDecisions(Long buildingId) {
        User actor = access.currentActor();
        requireDecisionRole(actor);

        List<CommunityDecision> decisions;
        if (buildingId != null) {
            access.requireReadAccess(actor, buildingId);
            decisions = decisionRepository.findByBuildingIdOrderByMeetingDateDescIdDesc(buildingId);
        } else {
            List<Long> ids = access.accessibleBuildings(actor).stream()
                    .map(Building::getId)
                    .toList();
            decisions = ids.isEmpty() ? List.of()
                    : decisionRepository.findByBuildingIdInOrderByMeetingDateDescIdDesc(ids);
        }
        return toResponses(decisions, actor);
    }

    @Transactional(readOnly = true)
    public DecisionResponse getDecision(Long id) {
        User actor = access.currentActor();
        requireDecisionRole(actor);
        CommunityDecision decision = findDecision(id);
        if (!hasReadAccess(actor, decision.getBuilding())) {
            throw new AccessDeniedException("You do not have access to this decision");
        }
        return toResponse(decision, actor);
    }

    // ---------------------------------------------------------------------
    // Writes
    // ---------------------------------------------------------------------

    @Transactional
    public DecisionResponse createDecision(DecisionRequest request) {
        User actor = access.currentActor();
        requireManagement(actor);
        if (request.getBuildingId() == null) {
            throw new IllegalArgumentException("Building is required");
        }
        Building building = buildingRepository.findById(request.getBuildingId())
                .orElseThrow(() -> new ResourceNotFoundException("Building not found with ID: " + request.getBuildingId()));
        if (!access.canManageBuilding(actor, building)) {
            throw new AccessDeniedException("You cannot manage decisions for this building");
        }

        CommunityDecision decision = new CommunityDecision();
        decision.setBuilding(building);
        decision.setCreatedBy(actor);
        applyRequest(decision, request);
        return toResponse(decisionRepository.save(decision), actor);
    }

    @Transactional
    public DecisionResponse updateDecision(Long id, DecisionRequest request) {
        User actor = access.currentActor();
        requireManagement(actor);
        CommunityDecision decision = findDecision(id);
        if (!access.canManageBuilding(actor, decision.getBuilding())) {
            throw new AccessDeniedException("You cannot manage decisions for this building");
        }
        applyRequest(decision, request);
        return toResponse(decisionRepository.save(decision), actor);
    }

    @Transactional
    public DecisionResponse markRead(Long id) {
        User actor = access.currentActor();
        requireDecisionRole(actor);
        CommunityDecision decision = findDecision(id);
        if (!hasReadAccess(actor, decision.getBuilding())) {
            throw new AccessDeniedException("You do not have access to this decision");
        }
        if (receiptRepository.findByDecisionIdAndUserId(decision.getId(), actor.getId()).isEmpty()) {
            DecisionReceipt receipt = new DecisionReceipt();
            receipt.setDecision(decision);
            receipt.setUser(actor);
            receiptRepository.save(receipt);
        }
        return toResponse(decision, actor);
    }

    // ---------------------------------------------------------------------
    // Helpers
    // ---------------------------------------------------------------------

    private void applyRequest(CommunityDecision decision, DecisionRequest request) {
        String title = request.getTitle() == null ? "" : request.getTitle().trim();
        if (title.isEmpty()) {
            throw new IllegalArgumentException("Decision title is required");
        }
        if (title.length() > 150) {
            throw new IllegalArgumentException("Decision title must be at most 150 characters");
        }
        if (request.getMeetingDate() == null) {
            throw new IllegalArgumentException("Meeting date is required");
        }
        String minutes = request.getMinutes() == null ? "" : request.getMinutes().trim();
        if (minutes.isEmpty()) {
            throw new IllegalArgumentException("AGM minutes are required");
        }
        if (minutes.length() > 20000) {
            throw new IllegalArgumentException("AGM minutes must be at most 20000 characters");
        }
        String resolution = request.getResolution() == null ? "" : request.getResolution().trim();
        if (resolution.isEmpty()) {
            throw new IllegalArgumentException("Resolution is required");
        }
        if (resolution.length() > 10000) {
            throw new IllegalArgumentException("Resolution must be at most 10000 characters");
        }
        decision.setTitle(title);
        decision.setMeetingDate(request.getMeetingDate());
        decision.setMinutes(minutes);
        decision.setResolution(resolution);
    }

    private CommunityDecision findDecision(Long id) {
        return decisionRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Decision not found with ID: " + id));
    }

    private boolean hasReadAccess(User actor, Building building) {
        try {
            return access.requireReadAccess(actor, building.getId()) != null;
        } catch (AccessDeniedException | ResourceNotFoundException ex) {
            return false;
        }
    }

    private boolean isManagement(User user) {
        return isRole(user, "MANAGER") || isRole(user, "ADMIN");
    }

    private void requireDecisionRole(User actor) {
        if (!isManagement(actor) && !isRole(actor, "RESIDENT")) {
            throw new AccessDeniedException("Community decisions are not available for your role");
        }
    }

    private void requireManagement(User actor) {
        if (!isManagement(actor)) {
            throw new AccessDeniedException("Only managers and admins can manage decisions");
        }
    }

    private boolean isRole(User user, String role) {
        return role.equals(user.getRole());
    }

    private DecisionResponse toResponse(CommunityDecision decision, User actor) {
        DecisionResponse response = new DecisionResponse();
        response.setId(decision.getId());
        response.setBuildingId(decision.getBuilding().getId());
        response.setBuildingName(decision.getBuilding().getName());
        response.setTitle(decision.getTitle());
        response.setMeetingDate(decision.getMeetingDate());
        response.setMinutes(decision.getMinutes());
        response.setResolution(decision.getResolution());
        response.setRead(receiptRepository.findByDecisionIdAndUserId(decision.getId(), actor.getId()).isPresent());
        response.setReadCount(receiptRepository.countByDecisionId(decision.getId()));
        response.setCreatedByName(decision.getCreatedBy() != null ? decision.getCreatedBy().getName() : null);
        response.setCreatedAt(decision.getCreatedAt());
        response.setUpdatedAt(decision.getUpdatedAt());
        return response;
    }

    private List<DecisionResponse> toResponses(List<CommunityDecision> decisions, User actor) {
        if (decisions.isEmpty()) {
            return List.of();
        }
        List<Long> decisionIds = decisions.stream().map(CommunityDecision::getId).toList();
        Map<Long, Long> readCounts = new HashMap<>();
        Set<Long> myReads = new HashSet<>();
        for (DecisionReceipt receipt : receiptRepository.findByDecisionIdIn(decisionIds)) {
            Long decisionId = receipt.getDecision().getId();
            readCounts.merge(decisionId, 1L, Long::sum);
            if (Objects.equals(receipt.getUser().getId(), actor.getId())) {
                myReads.add(decisionId);
            }
        }
        List<DecisionResponse> responses = new ArrayList<>();
        for (CommunityDecision decision : decisions) {
            DecisionResponse response = new DecisionResponse();
            response.setId(decision.getId());
            response.setBuildingId(decision.getBuilding().getId());
            response.setBuildingName(decision.getBuilding().getName());
            response.setTitle(decision.getTitle());
            response.setMeetingDate(decision.getMeetingDate());
            response.setMinutes(decision.getMinutes());
            response.setResolution(decision.getResolution());
            response.setRead(myReads.contains(decision.getId()));
            response.setReadCount(readCounts.getOrDefault(decision.getId(), 0L));
            response.setCreatedByName(decision.getCreatedBy() != null ? decision.getCreatedBy().getName() : null);
            response.setCreatedAt(decision.getCreatedAt());
            response.setUpdatedAt(decision.getUpdatedAt());
            responses.add(response);
        }
        return responses;
    }
}
