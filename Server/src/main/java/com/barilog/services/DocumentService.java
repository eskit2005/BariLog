package com.barilog.services;

import com.barilog.dtos.request.DocumentUpdateRequest;
import com.barilog.dtos.response.DocumentCategoryResponse;
import com.barilog.dtos.response.DocumentResponse;
import com.barilog.entities.*;
import com.barilog.exceptions.ResourceNotFoundException;
import com.barilog.mappers.DocumentMapper;
import com.barilog.repositories.DocumentCategoryRepository;
import com.barilog.repositories.DocumentFileRepository;
import com.barilog.repositories.DocumentMetadataRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.time.LocalDate;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Feature 03: Digital Document Repository.
 *
 *  - MANAGER / ADMIN (of the building): upload, edit, archive and restore documents; see every document,
 *    including Manager Only and archived ones; get expiry reminders.
 *  - RESIDENT (living in the building): see, preview and download Public documents only.
 *
 * Access is checked here on every request, so hiding a button in the UI is never the only protection.
 */
@Service
@RequiredArgsConstructor
public class DocumentService {

    private static final long MAX_FILE_BYTES = 5L * 1024 * 1024; // matches spring.servlet.multipart.max-file-size
    private static final Set<String> ALLOWED_TYPES = Set.of(
            "application/pdf", "image/png", "image/jpeg", "image/webp");
    private static final int DEFAULT_REMINDER_DAYS = 30;
    private static final int MAX_REMINDER_DAYS = 365;

    private final DocumentMetadataRepository documentRepository;
    private final DocumentFileRepository fileRepository;
    private final DocumentCategoryRepository categoryRepository;
    private final DocumentMapper documentMapper;
    private final DirectoryAccessService access;

    /** The file returned for preview or download. */
    public record DocumentFileData(String fileName, String contentType, byte[] data) {
    }

    // ---------------------------------------------------------------------
    // Categories
    // ---------------------------------------------------------------------

    @Transactional(readOnly = true)
    public List<DocumentCategoryResponse> listCategories() {
        return categoryRepository.findAllByOrderByNameAsc().stream()
                .map(c -> new DocumentCategoryResponse(c.getId(), c.getName(), c.getDescription()))
                .toList();
    }

    // ---------------------------------------------------------------------
    // List documents for a building (filtered by role)
    // ---------------------------------------------------------------------

    @Transactional(readOnly = true)
    public List<DocumentResponse> listDocuments(Long buildingId, Long categoryId, String search, boolean includeArchived) {
        User actor = access.currentActor();
        Building building = access.requireReadAccess(actor, buildingId);
        boolean manager = access.canManageBuilding(actor, building);
        requireManagerOrResident(actor, manager);

        List<DocumentMetadata> documents = (manager && includeArchived)
                ? documentRepository.findByBuildingIdOrderByCreatedAtDesc(buildingId)
                : documentRepository.findByBuildingIdAndArchivedFalseOrderByCreatedAtDesc(buildingId);

        String query = search == null ? "" : search.trim().toLowerCase(Locale.ROOT);

        return documents.stream()
                .filter(d -> manager || d.getAccessLevel() == DocumentPermission.PUBLIC)
                .filter(d -> categoryId == null || d.getCategory().getId().equals(categoryId))
                .filter(d -> query.isEmpty()
                        || d.getTitle().toLowerCase(Locale.ROOT).contains(query)
                        || (d.getDescription() != null && d.getDescription().toLowerCase(Locale.ROOT).contains(query))
                        || d.getFileName().toLowerCase(Locale.ROOT).contains(query))
                .map(documentMapper::toResponse)
                .toList();
    }

    // ---------------------------------------------------------------------
    // Upload (manager)
    // ---------------------------------------------------------------------

    @Transactional
    public DocumentResponse upload(Long buildingId, String title, String description, Long categoryId,
                                   DocumentPermission accessLevel, LocalDate expiryDate, MultipartFile file) {
        User manager = access.currentActor();
        Building building = access.requireManagementAccess(manager, buildingId);

        if (title == null || title.isBlank()) {
            throw new IllegalArgumentException("Title is required");
        }
        if (title.trim().length() > 200) {
            throw new IllegalArgumentException("Title must be at most 200 characters");
        }
        if (description != null && description.trim().length() > 500) {
            throw new IllegalArgumentException("Description must be at most 500 characters");
        }
        if (accessLevel == null) {
            throw new IllegalArgumentException("Choose who can see this document");
        }
        DocumentCategory category = findCategory(categoryId);

        if (file == null || file.isEmpty()) {
            throw new IllegalArgumentException("Please choose a file to upload");
        }
        if (file.getSize() > MAX_FILE_BYTES) {
            throw new IllegalArgumentException("File must be 5 MB or smaller");
        }
        String contentType = file.getContentType() == null ? "" : file.getContentType().toLowerCase(Locale.ROOT);
        if (!ALLOWED_TYPES.contains(contentType)) {
            throw new IllegalArgumentException("Unsupported file type. Upload a PDF, PNG, JPG or WEBP file");
        }

        byte[] bytes;
        try {
            bytes = file.getBytes();
        } catch (IOException e) {
            throw new IllegalArgumentException("Could not read the uploaded file");
        }

        DocumentMetadata document = new DocumentMetadata();
        document.setBuilding(building);
        document.setCategory(category);
        document.setTitle(title.trim());
        document.setDescription(blankToNull(description));
        document.setAccessLevel(accessLevel);
        document.setFileName(sanitizeFileName(file.getOriginalFilename(), contentType));
        document.setContentType(contentType);
        document.setFileSize(file.getSize());
        document.setExpiryDate(expiryDate);
        document.setArchived(false);
        document.setUploadedBy(manager);
        document = documentRepository.save(document);

        DocumentFile stored = new DocumentFile();
        stored.setDocumentId(document.getId());
        stored.setData(bytes);
        fileRepository.save(stored);

        return documentMapper.toResponse(document);
    }

    // ---------------------------------------------------------------------
    // Edit details, archive, restore (manager)
    // ---------------------------------------------------------------------

    @Transactional
    public DocumentResponse update(Long id, DocumentUpdateRequest request) {
        DocumentMetadata document = findManagedDocument(id);
        document.setTitle(request.getTitle().trim());
        document.setDescription(blankToNull(request.getDescription()));
        document.setCategory(findCategory(request.getCategoryId()));
        document.setAccessLevel(request.getAccessLevel());
        document.setExpiryDate(request.getExpiryDate());
        return documentMapper.toResponse(documentRepository.save(document));
    }

    @Transactional
    public DocumentResponse setArchived(Long id, boolean archived) {
        DocumentMetadata document = findManagedDocument(id);
        document.setArchived(archived);
        return documentMapper.toResponse(documentRepository.save(document));
    }

    // ---------------------------------------------------------------------
    // Preview / download (role checked again here)
    // ---------------------------------------------------------------------

    @Transactional(readOnly = true)
    public DocumentFileData getFile(Long id) {
        User actor = access.currentActor();
        DocumentMetadata document = findDocument(id);
        Building building = access.requireReadAccess(actor, document.getBuilding().getId());
        boolean manager = access.canManageBuilding(actor, building);
        requireManagerOrResident(actor, manager);

        if (!manager) {
            // Residents never learn that confidential or archived documents exist
            if (document.getAccessLevel() != DocumentPermission.PUBLIC || Boolean.TRUE.equals(document.getArchived())) {
                throw new ResourceNotFoundException("Document not found with ID: " + id);
            }
        }

        DocumentFile file = fileRepository.findById(document.getId())
                .orElseThrow(() -> new ResourceNotFoundException("File not found for document ID: " + id));
        return new DocumentFileData(document.getFileName(), document.getContentType(), file.getData());
    }

    // ---------------------------------------------------------------------
    // Expiry reminders (manager)
    // ---------------------------------------------------------------------

    @Transactional(readOnly = true)
    public List<DocumentResponse> expiringDocuments(Long buildingId, Integer days) {
        User manager = access.currentActor();
        access.requireManagementAccess(manager, buildingId);
        int window = (days == null || days < 1) ? DEFAULT_REMINDER_DAYS : Math.min(days, MAX_REMINDER_DAYS);

        return documentRepository
                .findByBuildingIdAndArchivedFalseAndExpiryDateLessThanEqualOrderByExpiryDateAsc(
                        buildingId, LocalDate.now().plusDays(window))
                .stream()
                .map(documentMapper::toResponse)
                .toList();
    }

    // ---------------------------------------------------------------------
    // Helpers
    // ---------------------------------------------------------------------

    private DocumentMetadata findManagedDocument(Long id) {
        User manager = access.currentActor();
        DocumentMetadata document = findDocument(id);
        access.requireManagementAccess(manager, document.getBuilding().getId());
        return document;
    }

    private DocumentMetadata findDocument(Long id) {
        return documentRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Document not found with ID: " + id));
    }

    private DocumentCategory findCategory(Long categoryId) {
        if (categoryId == null) {
            throw new IllegalArgumentException("Category is required");
        }
        return categoryRepository.findById(categoryId)
                .orElseThrow(() -> new ResourceNotFoundException("Category not found with ID: " + categoryId));
    }

    private void requireManagerOrResident(User actor, boolean manager) {
        if (!manager && !"RESIDENT".equals(actor.getRole())) {
            throw new AccessDeniedException("The document repository is for building managers and residents");
        }
    }

    private String sanitizeFileName(String original, String contentType) {
        String name = original == null ? "" : original.replaceAll("[\\\\/:*?\"<>|\\r\\n]", "_").trim();
        if (name.isEmpty()) {
            name = "document" + switch (contentType) {
                case "application/pdf" -> ".pdf";
                case "image/png" -> ".png";
                case "image/webp" -> ".webp";
                default -> ".jpg";
            };
        }
        return name.length() > 255 ? name.substring(name.length() - 255) : name;
    }

    private String blankToNull(String value) {
        return (value == null || value.isBlank()) ? null : value.trim();
    }
}
