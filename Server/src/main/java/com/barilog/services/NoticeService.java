package com.barilog.services;

import com.barilog.dtos.request.NoticeRequest;
import com.barilog.dtos.response.NoticeResponse;
import com.barilog.entities.*;
import com.barilog.exceptions.ResourceNotFoundException;
import com.barilog.repositories.BuildingRepository;
import com.barilog.repositories.NoticeReceiptRepository;
import com.barilog.repositories.NoticeRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.*;

/**
 * Notices, Polls, and Community Decisions (Feature 16) - Chunk 1: Notices.
 *
 *  - RESIDENT:        read notices of their building, mark them read.
 *  - MANAGER / ADMIN: manage notices for managed buildings, see read counts.
 */
@Service
@RequiredArgsConstructor
public class NoticeService {

    private final NoticeRepository noticeRepository;
    private final NoticeReceiptRepository receiptRepository;
    private final BuildingRepository buildingRepository;
    private final DirectoryAccessService access;

    // ---------------------------------------------------------------------
    // Reads
    // ---------------------------------------------------------------------

    @Transactional(readOnly = true)
    public List<NoticeResponse> listNotices(Long buildingId, NoticeCategory category, Boolean includeArchived) {
        User actor = access.currentActor();
        requireNoticeRole(actor);
        boolean management = isManagement(actor);

        List<Notice> notices;
        if (buildingId != null) {
            Building building = access.requireReadAccess(actor, buildingId);
            boolean canManage = management && access.canManageBuilding(actor, building);
            notices = noticeRepository.findByBuildingIdOrderByCreatedAtDescIdDesc(buildingId);
            if (management && !canManage) {
                // Managers outside a building only see notices without management extras.
                notices = notices.stream().filter(n -> !Boolean.TRUE.equals(n.getArchived())).toList();
            }
        } else if (management) {
            List<Long> ids = access.accessibleBuildings(actor).stream()
                    .filter(b -> access.canManageBuilding(actor, b))
                    .map(Building::getId)
                    .toList();
            notices = ids.isEmpty() ? List.of()
                    : noticeRepository.findByBuildingIdInOrderByCreatedAtDescIdDesc(ids);
        } else {
            List<Long> ids = access.accessibleBuildings(actor).stream()
                    .map(Building::getId)
                    .toList();
            notices = ids.isEmpty() ? List.of()
                    : noticeRepository.findByBuildingIdInOrderByCreatedAtDescIdDesc(ids);
        }

        Instant now = Instant.now();
        List<Notice> visible = notices.stream()
                .filter(n -> category == null || n.getCategory() == category)
                .filter(n -> management || !Boolean.TRUE.equals(n.getArchived()))
                .filter(n -> management || !isExpired(n, now))
                .toList();

        return toResponses(visible, actor, management);
    }

    @Transactional(readOnly = true)
    public NoticeResponse getNotice(Long id) {
        User actor = access.currentActor();
        requireNoticeRole(actor);
        Notice notice = findNotice(id);
        boolean management = canManage(actor, notice);
        boolean readable = hasReadAccess(actor, notice.getBuilding());
        if (!management && !readable) {
            throw new AccessDeniedException("You do not have access to this notice");
        }
        if (!management && (Boolean.TRUE.equals(notice.getArchived()) || isExpired(notice, Instant.now()))) {
            throw new ResourceNotFoundException("Notice not found with ID: " + id);
        }
        return toResponse(notice, actor, management);
    }

    // ---------------------------------------------------------------------
    // Writes
    // ---------------------------------------------------------------------

    @Transactional
    public NoticeResponse createNotice(NoticeRequest request) {
        User actor = access.currentActor();
        requireManagement(actor);
        if (request.getBuildingId() == null) {
            throw new IllegalArgumentException("Building is required");
        }
        Building building = buildingRepository.findById(request.getBuildingId())
                .orElseThrow(() -> new ResourceNotFoundException("Building not found with ID: " + request.getBuildingId()));
        if (!access.canManageBuilding(actor, building)) {
            throw new AccessDeniedException("You cannot manage notices for this building");
        }

        Notice notice = new Notice();
        notice.setBuilding(building);
        notice.setCreatedBy(actor);
        notice.setArchived(false);
        applyRequest(notice, request);
        Notice saved = noticeRepository.save(notice);
        return toResponse(saved, actor, true);
    }

    @Transactional
    public NoticeResponse updateNotice(Long id, NoticeRequest request) {
        User actor = access.currentActor();
        requireManagement(actor);
        Notice notice = findNotice(id);
        if (!access.canManageBuilding(actor, notice.getBuilding())) {
            throw new AccessDeniedException("You cannot manage notices for this building");
        }
        applyRequest(notice, request);
        return toResponse(noticeRepository.save(notice), actor, true);
    }

    @Transactional
    public NoticeResponse setArchived(Long id, boolean archived) {
        User actor = access.currentActor();
        requireManagement(actor);
        Notice notice = findNotice(id);
        if (!access.canManageBuilding(actor, notice.getBuilding())) {
            throw new AccessDeniedException("You cannot manage notices for this building");
        }
        notice.setArchived(archived);
        return toResponse(noticeRepository.save(notice), actor, true);
    }

    @Transactional
    public NoticeResponse markRead(Long id) {
        User actor = access.currentActor();
        requireNoticeRole(actor);
        Notice notice = findNotice(id);
        if (!hasReadAccess(actor, notice.getBuilding())) {
            throw new AccessDeniedException("You do not have access to this notice");
        }
        if (!isManagement(actor)
                && (Boolean.TRUE.equals(notice.getArchived()) || isExpired(notice, Instant.now()))) {
            throw new ResourceNotFoundException("Notice not found with ID: " + id);
        }
        if (receiptRepository.findByNoticeIdAndUserId(notice.getId(), actor.getId()).isEmpty()) {
            NoticeReceipt receipt = new NoticeReceipt();
            receipt.setNotice(notice);
            receipt.setUser(actor);
            receiptRepository.save(receipt);
        }
        return toResponse(notice, actor, isManagement(actor));
    }

    // ---------------------------------------------------------------------
    // Helpers
    // ---------------------------------------------------------------------

    private void applyRequest(Notice notice, NoticeRequest request) {
        String title = request.getTitle() == null ? "" : request.getTitle().trim();
        if (title.isEmpty()) {
            throw new IllegalArgumentException("Notice title is required");
        }
        if (title.length() > 150) {
            throw new IllegalArgumentException("Notice title must be at most 150 characters");
        }
        String body = request.getBody() == null ? "" : request.getBody().trim();
        if (body.isEmpty()) {
            throw new IllegalArgumentException("Notice body is required");
        }
        if (body.length() > 5000) {
            throw new IllegalArgumentException("Notice body must be at most 5000 characters");
        }
        if (request.getCategory() == null) {
            throw new IllegalArgumentException("Choose a notice category");
        }
        notice.setTitle(title);
        notice.setBody(body);
        notice.setCategory(request.getCategory());
        notice.setExpiresAt(request.getExpiresAt());
    }

    private Notice findNotice(Long id) {
        return noticeRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Notice not found with ID: " + id));
    }

    private boolean hasReadAccess(User actor, Building building) {
        try {
            return access.requireReadAccess(actor, building.getId()) != null;
        } catch (AccessDeniedException | ResourceNotFoundException ex) {
            return false;
        }
    }

    private boolean canManage(User actor, Notice notice) {
        return isManagement(actor) && access.canManageBuilding(actor, notice.getBuilding());
    }

    private boolean isExpired(Notice notice, Instant now) {
        return notice.getExpiresAt() != null && notice.getExpiresAt().isBefore(now);
    }

    private boolean isManagement(User user) {
        return isRole(user, "MANAGER") || isRole(user, "ADMIN");
    }

    private void requireNoticeRole(User actor) {
        if (!isManagement(actor) && !isRole(actor, "RESIDENT")) {
            throw new AccessDeniedException("Notices are not available for your role");
        }
    }

    private void requireManagement(User actor) {
        if (!isManagement(actor)) {
            throw new AccessDeniedException("Only managers and admins can manage notices");
        }
    }

    private boolean isRole(User user, String role) {
        return role.equals(user.getRole());
    }

    private NoticeResponse toResponse(Notice notice, User actor, boolean management) {
        NoticeResponse response = new NoticeResponse();
        response.setId(notice.getId());
        response.setBuildingId(notice.getBuilding().getId());
        response.setBuildingName(notice.getBuilding().getName());
        response.setTitle(notice.getTitle());
        response.setBody(notice.getBody());
        response.setCategory(notice.getCategory());
        response.setExpiresAt(notice.getExpiresAt());
        response.setArchived(Boolean.TRUE.equals(notice.getArchived()));
        response.setExpired(isExpired(notice, Instant.now()));
        boolean read = receiptRepository.findByNoticeIdAndUserId(notice.getId(), actor.getId()).isPresent();
        response.setRead(read);
        response.setReadCount(receiptRepository.countByNoticeId(notice.getId()));
        response.setCreatedByName(notice.getCreatedBy() != null ? notice.getCreatedBy().getName() : null);
        response.setCreatedAt(notice.getCreatedAt());
        response.setUpdatedAt(notice.getUpdatedAt());
        return response;
    }

    private List<NoticeResponse> toResponses(List<Notice> notices, User actor, boolean management) {
        if (notices.isEmpty()) {
            return List.of();
        }
        List<Long> noticeIds = notices.stream().map(Notice::getId).toList();
        Map<Long, Long> readCounts = new HashMap<>();
        Set<Long> myReads = new HashSet<>();
        for (NoticeReceipt receipt : receiptRepository.findByNoticeIdIn(noticeIds)) {
            Long noticeId = receipt.getNotice().getId();
            readCounts.merge(noticeId, 1L, Long::sum);
            if (Objects.equals(receipt.getUser().getId(), actor.getId())) {
                myReads.add(noticeId);
            }
        }
        Instant now = Instant.now();
        List<NoticeResponse> responses = new ArrayList<>();
        for (Notice notice : notices) {
            NoticeResponse response = new NoticeResponse();
            response.setId(notice.getId());
            response.setBuildingId(notice.getBuilding().getId());
            response.setBuildingName(notice.getBuilding().getName());
            response.setTitle(notice.getTitle());
            response.setBody(notice.getBody());
            response.setCategory(notice.getCategory());
            response.setExpiresAt(notice.getExpiresAt());
            response.setArchived(Boolean.TRUE.equals(notice.getArchived()));
            response.setExpired(isExpired(notice, now));
            response.setRead(myReads.contains(notice.getId()));
            response.setReadCount(readCounts.getOrDefault(notice.getId(), 0L));
            response.setCreatedByName(notice.getCreatedBy() != null ? notice.getCreatedBy().getName() : null);
            response.setCreatedAt(notice.getCreatedAt());
            response.setUpdatedAt(notice.getUpdatedAt());
            responses.add(response);
        }
        return responses;
    }
}
