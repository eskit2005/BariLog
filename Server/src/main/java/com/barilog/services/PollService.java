package com.barilog.services;

import com.barilog.dtos.request.PollRequest;
import com.barilog.dtos.request.PollVoteRequest;
import com.barilog.dtos.response.PollOptionResponse;
import com.barilog.dtos.response.PollResponse;
import com.barilog.entities.*;
import com.barilog.exceptions.DuplicateResourceException;
import com.barilog.exceptions.ResourceNotFoundException;
import com.barilog.repositories.BuildingRepository;
import com.barilog.repositories.PollRepository;
import com.barilog.repositories.PollVoteRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.*;

/**
 * Notices, Polls, and Community Decisions (Feature 16) - Chunk 2: Polls.
 *
 *  - RESIDENT:        see polls of their building, vote once, see results after close.
 *  - MANAGER / ADMIN: create polls for managed buildings and always see results.
 */
@Service
@RequiredArgsConstructor
public class PollService {

    private final PollRepository pollRepository;
    private final PollVoteRepository voteRepository;
    private final BuildingRepository buildingRepository;
    private final DirectoryAccessService access;

    // ---------------------------------------------------------------------
    // Reads
    // ---------------------------------------------------------------------

    @Transactional(readOnly = true)
    public List<PollResponse> listPolls(Long buildingId) {
        User actor = access.currentActor();
        requirePollRole(actor);
        boolean management = isManagement(actor);

        List<Poll> pollList;
        if (buildingId != null) {
            access.requireReadAccess(actor, buildingId);
            pollList = pollRepository.findByBuildingIdOrderByCreatedAtDescIdDesc(buildingId);
        } else {
            List<Long> ids = access.accessibleBuildings(actor).stream()
                    .map(Building::getId)
                    .toList();
            pollList = ids.isEmpty() ? List.of()
                    : pollRepository.findByBuildingIdInOrderByCreatedAtDescIdDesc(ids);
        }
        return toResponses(pollList, actor, management);
    }

    @Transactional(readOnly = true)
    public PollResponse getPoll(Long id) {
        User actor = access.currentActor();
        requirePollRole(actor);
        Poll poll = findPoll(id);
        if (!hasReadAccess(actor, poll.getBuilding())) {
            throw new AccessDeniedException("You do not have access to this poll");
        }
        return toResponse(poll, actor, isManagement(actor), voteRepository.findByPollId(poll.getId()));
    }

    // ---------------------------------------------------------------------
    // Writes
    // ---------------------------------------------------------------------

    @Transactional
    public PollResponse createPoll(PollRequest request) {
        User actor = access.currentActor();
        requireManagement(actor);
        if (request.getBuildingId() == null) {
            throw new IllegalArgumentException("Building is required");
        }
        Building building = buildingRepository.findById(request.getBuildingId())
                .orElseThrow(() -> new ResourceNotFoundException("Building not found with ID: " + request.getBuildingId()));
        if (!access.canManageBuilding(actor, building)) {
            throw new AccessDeniedException("You cannot manage polls for this building");
        }

        String question = request.getQuestion() == null ? "" : request.getQuestion().trim();
        if (question.isEmpty()) {
            throw new IllegalArgumentException("Poll question is required");
        }
        if (question.length() > 300) {
            throw new IllegalArgumentException("Poll question must be at most 300 characters");
        }
        if (request.getClosesAt() == null) {
            throw new IllegalArgumentException("Set an end date for the poll");
        }
        if (!request.getClosesAt().isAfter(Instant.now())) {
            throw new IllegalArgumentException("Poll end date must be in the future");
        }
        List<String> labels = validateOptions(request.getOptions());

        Poll poll = new Poll();
        poll.setBuilding(building);
        poll.setCreatedBy(actor);
        poll.setQuestion(question);
        poll.setClosesAt(request.getClosesAt());
        for (int i = 0; i < labels.size(); i++) {
            PollOption option = new PollOption();
            option.setPoll(poll);
            option.setLabel(labels.get(i));
            option.setDisplayOrder(i);
            poll.getOptions().add(option);
        }
        Poll saved = pollRepository.save(poll);
        return toResponse(saved, actor, true, List.of());
    }

    @Transactional
    public PollResponse vote(Long id, PollVoteRequest request) {
        User actor = access.currentActor();
        if (!isRole(actor, "RESIDENT")) {
            throw new AccessDeniedException("Only residents can vote on polls");
        }
        Poll poll = findPoll(id);
        if (!hasReadAccess(actor, poll.getBuilding())) {
            throw new AccessDeniedException("You do not have access to this poll");
        }
        if (isClosed(poll, Instant.now())) {
            throw new IllegalArgumentException("This poll is closed");
        }
        if (request.getOptionId() == null) {
            throw new IllegalArgumentException("Choose a poll option");
        }
        PollOption choice = poll.getOptions().stream()
                .filter(o -> Objects.equals(o.getId(), request.getOptionId()))
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Choose a valid poll option"));
        if (voteRepository.findByPollIdAndUserId(poll.getId(), actor.getId()).isPresent()) {
            throw new DuplicateResourceException("You have already voted on this poll");
        }

        PollVote vote = new PollVote();
        vote.setPoll(poll);
        vote.setOption(choice);
        vote.setUser(actor);
        voteRepository.saveAndFlush(vote);
        return toResponse(poll, actor, false, voteRepository.findByPollId(poll.getId()));
    }

    // ---------------------------------------------------------------------
    // Helpers
    // ---------------------------------------------------------------------

    private List<String> validateOptions(List<String> rawOptions) {
        if (rawOptions == null || rawOptions.size() < 2) {
            throw new IllegalArgumentException("A poll needs at least 2 options");
        }
        if (rawOptions.size() > 10) {
            throw new IllegalArgumentException("A poll can have at most 10 options");
        }
        List<String> labels = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        for (String raw : rawOptions) {
            String label = raw == null ? "" : raw.trim();
            if (label.isEmpty()) {
                throw new IllegalArgumentException("Poll options cannot be blank");
            }
            if (label.length() > 200) {
                throw new IllegalArgumentException("Poll options must be at most 200 characters");
            }
            if (!seen.add(label.toLowerCase(Locale.ROOT))) {
                throw new IllegalArgumentException("Poll options must be unique");
            }
            labels.add(label);
        }
        return labels;
    }

    private Poll findPoll(Long id) {
        return pollRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Poll not found with ID: " + id));
    }

    private boolean hasReadAccess(User actor, Building building) {
        try {
            return access.requireReadAccess(actor, building.getId()) != null;
        } catch (AccessDeniedException | ResourceNotFoundException ex) {
            return false;
        }
    }

    private boolean isClosed(Poll poll, Instant now) {
        return !poll.getClosesAt().isAfter(now);
    }

    private boolean isManagement(User user) {
        return isRole(user, "MANAGER") || isRole(user, "ADMIN");
    }

    private void requirePollRole(User actor) {
        if (!isManagement(actor) && !isRole(actor, "RESIDENT")) {
            throw new AccessDeniedException("Polls are not available for your role");
        }
    }

    private void requireManagement(User actor) {
        if (!isManagement(actor)) {
            throw new AccessDeniedException("Only managers and admins can manage polls");
        }
    }

    private boolean isRole(User user, String role) {
        return role.equals(user.getRole());
    }

    private PollResponse toResponse(Poll poll, User actor, boolean management, List<PollVote> votes) {
        Instant now = Instant.now();
        boolean closed = isClosed(poll, now);
        boolean resultsVisible = management || closed;

        Map<Long, Long> counts = new HashMap<>();
        Long myVoteOptionId = null;
        for (PollVote vote : votes) {
            Long optionId = vote.getOption().getId();
            counts.merge(optionId, 1L, Long::sum);
            if (Objects.equals(vote.getUser().getId(), actor.getId())) {
                myVoteOptionId = optionId;
            }
        }

        PollResponse response = new PollResponse();
        response.setId(poll.getId());
        response.setBuildingId(poll.getBuilding().getId());
        response.setBuildingName(poll.getBuilding().getName());
        response.setQuestion(poll.getQuestion());
        response.setClosesAt(poll.getClosesAt());
        response.setClosed(closed);
        response.setResultsVisible(resultsVisible);
        response.setMyVoteOptionId(myVoteOptionId);
        response.setTotalVotes(resultsVisible ? (long) votes.size() : null);
        response.setCreatedByName(poll.getCreatedBy() != null ? poll.getCreatedBy().getName() : null);
        response.setCreatedAt(poll.getCreatedAt());
        response.setUpdatedAt(poll.getUpdatedAt());

        List<PollOptionResponse> options = new ArrayList<>();
        for (PollOption option : poll.getOptions()) {
            PollOptionResponse optionResponse = new PollOptionResponse();
            optionResponse.setId(option.getId());
            optionResponse.setLabel(option.getLabel());
            optionResponse.setVoteCount(resultsVisible ? counts.getOrDefault(option.getId(), 0L) : null);
            options.add(optionResponse);
        }
        response.setOptions(options);
        return response;
    }

    private List<PollResponse> toResponses(List<Poll> polls, User actor, boolean management) {
        if (polls.isEmpty()) {
            return List.of();
        }
        List<Long> pollIds = polls.stream().map(Poll::getId).toList();
        Map<Long, List<PollVote>> votesByPoll = new HashMap<>();
        for (PollVote vote : voteRepository.findByPollIdIn(pollIds)) {
            votesByPoll.computeIfAbsent(vote.getPoll().getId(), k -> new ArrayList<>()).add(vote);
        }
        List<PollResponse> responses = new ArrayList<>();
        for (Poll poll : polls) {
            responses.add(toResponse(poll, actor, management,
                    votesByPoll.getOrDefault(poll.getId(), List.of())));
        }
        return responses;
    }
}
