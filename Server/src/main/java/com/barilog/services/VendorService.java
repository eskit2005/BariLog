package com.barilog.services;

import com.barilog.dtos.request.*;
import com.barilog.dtos.response.*;
import com.barilog.entities.*;
import com.barilog.exceptions.DuplicateResourceException;
import com.barilog.exceptions.ResourceNotFoundException;
import com.barilog.repositories.*;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.*;

@Service
@RequiredArgsConstructor
public class VendorService {

    private static final int MONEY_SCALE = 2;
    private static final long MAX_FILE_BYTES = 5L * 1024 * 1024;
    private static final Set<String> ALLOWED_CONTENT_TYPES = Set.of(
            "application/pdf",
            "image/png",
            "image/jpeg",
            "image/jpg",
            "image/webp"
    );

    private final VendorProfileRepository vendorRepository;
    private final RepairJobRepository repairJobRepository;
    private final QuotationRepository quotationRepository;
    private final VendorInvoiceRepository invoiceRepository;
    private final WarrantyRecordRepository warrantyRepository;
    private final VendorAttachmentRepository attachmentRepository;
    private final VendorAttachmentBlobRepository attachmentBlobRepository;
    private final PreventiveWorkOrderRepository workOrderRepository;
    private final PreventiveScheduleRepository scheduleRepository;
    private final IncidentRepository incidentRepository;
    private final DirectoryAccessService directoryAccess;

    public record AttachmentFileData(String fileName, String contentType, byte[] data) {}

    // ------------------------------------------------------------------
    // Vendor Directory
    // ------------------------------------------------------------------

    @Transactional(readOnly = true)
    public List<VendorProfileResponse> getVendors(Long buildingId, Boolean approvedOnly, String specialty, String search) {
        User actor = directoryAccess.currentActor();
        directoryAccess.requireManagementAccess(actor, buildingId);

        String specFilter = trimToNull(specialty);
        String query = search == null ? "" : search.trim().toLowerCase(Locale.ROOT);

        return vendorRepository.findByBuildingIdOrderByIsApprovedDescNameAsc(buildingId).stream()
                .filter(v -> !Boolean.TRUE.equals(approvedOnly) || Boolean.TRUE.equals(v.getIsApproved()))
                .filter(v -> specFilter == null || v.getTradeSpecialty().equalsIgnoreCase(specFilter))
                .filter(v -> query.isEmpty()
                        || v.getName().toLowerCase(Locale.ROOT).contains(query)
                        || (v.getCompanyName() != null && v.getCompanyName().toLowerCase(Locale.ROOT).contains(query))
                        || v.getTradeSpecialty().toLowerCase(Locale.ROOT).contains(query)
                        || (v.getContactPerson() != null && v.getContactPerson().toLowerCase(Locale.ROOT).contains(query)))
                .map(this::toVendorResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public VendorProfileResponse getVendor(Long vendorId) {
        User actor = directoryAccess.currentActor();
        VendorProfile vendor = findVendor(vendorId);
        directoryAccess.requireManagementAccess(actor, vendor.getBuilding().getId());
        return toVendorResponse(vendor);
    }

    @Transactional
    public VendorProfileResponse createVendor(VendorProfileRequest request) {
        User actor = directoryAccess.currentActor();
        Building building = directoryAccess.requireManagementAccess(actor, request.buildingId());

        String normalizedName = request.name().trim();
        if (vendorRepository.existsByBuildingIdAndNameIgnoreCase(building.getId(), normalizedName)) {
            throw new DuplicateResourceException("A vendor named '" + normalizedName + "' already exists in this building");
        }

        VendorProfile vendor = new VendorProfile();
        vendor.setBuilding(building);
        applyVendorFields(vendor, request);
        vendor.setCreatedBy(actor);
        vendor.setUpdatedBy(actor);

        return toVendorResponse(vendorRepository.save(vendor));
    }

    @Transactional
    public VendorProfileResponse updateVendor(Long vendorId, VendorProfileRequest request) {
        User actor = directoryAccess.currentActor();
        VendorProfile vendor = findVendor(vendorId);
        Long buildingId = vendor.getBuilding().getId();
        directoryAccess.requireManagementAccess(actor, buildingId);

        if (!Objects.equals(request.buildingId(), buildingId)) {
            throw new IllegalArgumentException("Cannot move a vendor profile to another building");
        }

        String normalizedName = request.name().trim();
        if (vendorRepository.existsByBuildingIdAndNameIgnoreCaseAndIdNot(buildingId, normalizedName, vendorId)) {
            throw new DuplicateResourceException("A vendor named '" + normalizedName + "' already exists in this building");
        }

        applyVendorFields(vendor, request);
        vendor.setUpdatedBy(actor);

        return toVendorResponse(vendorRepository.save(vendor));
    }

    // ------------------------------------------------------------------
    // Repair Jobs (Quotation Grouping)
    // ------------------------------------------------------------------

    @Transactional(readOnly = true)
    public List<RepairJobResponse> getRepairJobs(Long buildingId) {
        User actor = directoryAccess.currentActor();
        directoryAccess.requireManagementAccess(actor, buildingId);
        return repairJobRepository.findByBuildingIdOrderByCreatedAtDescIdDesc(buildingId).stream()
                .map(this::toRepairJobResponse)
                .toList();
    }

    @Transactional
    public RepairJobResponse createRepairJob(RepairJobRequest request) {
        User actor = directoryAccess.currentActor();
        Building building = directoryAccess.requireManagementAccess(actor, request.buildingId());

        PreventiveWorkOrder workOrder = null;
        if (request.workOrderId() != null) {
            workOrder = workOrderRepository.findById(request.workOrderId())
                    .orElseThrow(() -> new ResourceNotFoundException("Work order not found with ID: " + request.workOrderId()));
            if (!Objects.equals(workOrder.getBuilding().getId(), building.getId())) {
                throw new IllegalArgumentException("Work order does not belong to the selected building");
            }
        }

        Incident incident = null;
        if (request.incidentId() != null) {
            incident = incidentRepository.findById(request.incidentId())
                    .orElseThrow(() -> new ResourceNotFoundException("Incident not found with ID: " + request.incidentId()));
            if (!Objects.equals(incident.getBuilding().getId(), building.getId())) {
                throw new IllegalArgumentException("Incident does not belong to the selected building");
            }
        }

        RepairJob job = new RepairJob();
        job.setBuilding(building);
        job.setTitle(request.title().trim());
        job.setEquipmentName(trimToNull(request.equipmentName()) != null
                ? trimToNull(request.equipmentName())
                : (workOrder != null ? workOrder.getEquipmentSnapshot() : null));
        job.setDescription(trimToNull(request.description()));
        job.setWorkOrder(workOrder);
        job.setIncident(incident);
        job.setStatus(RepairJobStatus.OPEN);
        job.setCreatedBy(actor);

        return toRepairJobResponse(repairJobRepository.save(job));
    }

    // ------------------------------------------------------------------
    // Quotations, Side-by-Side Comparison & Awarding
    // ------------------------------------------------------------------

    @Transactional(readOnly = true)
    public List<QuotationResponse> getQuotations(Long buildingId, Long repairJobId, Long vendorId) {
        User actor = directoryAccess.currentActor();
        directoryAccess.requireManagementAccess(actor, buildingId);

        List<Quotation> list;
        if (repairJobId != null) {
            RepairJob job = findRepairJob(repairJobId);
            if (!Objects.equals(job.getBuilding().getId(), buildingId)) {
                throw new IllegalArgumentException("Repair job does not belong to the selected building");
            }
            list = quotationRepository.findByRepairJobIdOrderByQuotedAmountAscIdAsc(repairJobId);
        } else {
            list = quotationRepository.findByBuildingIdOrderByQuotationDateDescIdDesc(buildingId);
        }

        return list.stream()
                .filter(q -> vendorId == null || Objects.equals(q.getVendor().getId(), vendorId))
                .map(this::toQuotationResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public QuotationComparisonResponse compareQuotations(Long repairJobId) {
        User actor = directoryAccess.currentActor();
        RepairJob job = findRepairJob(repairJobId);
        directoryAccess.requireManagementAccess(actor, job.getBuilding().getId());

        List<Quotation> list = quotationRepository.findByRepairJobIdOrderByQuotedAmountAscIdAsc(repairJobId);
        List<QuotationResponse> responses = list.stream().map(this::toQuotationResponse).toList();

        BigDecimal lowest = list.stream()
                .map(Quotation::getQuotedAmount)
                .min(Comparator.naturalOrder())
                .map(a -> a.setScale(MONEY_SCALE, RoundingMode.HALF_UP))
                .orElse(null);
        BigDecimal highest = list.stream()
                .map(Quotation::getQuotedAmount)
                .max(Comparator.naturalOrder())
                .map(a -> a.setScale(MONEY_SCALE, RoundingMode.HALF_UP))
                .orElse(null);
        Long awardedId = list.stream()
                .filter(q -> q.getStatus() == QuotationStatus.AWARDED)
                .map(Quotation::getId)
                .findFirst()
                .orElse(null);

        return new QuotationComparisonResponse(
                toRepairJobResponse(job),
                lowest,
                highest,
                awardedId,
                responses
        );
    }

    @Transactional
    public QuotationResponse createQuotation(QuotationRequest request) {
        User actor = directoryAccess.currentActor();
        Building building = directoryAccess.requireManagementAccess(actor, request.buildingId());

        RepairJob job = findRepairJob(request.repairJobId());
        if (!Objects.equals(job.getBuilding().getId(), building.getId())) {
            throw new IllegalArgumentException("Repair job does not belong to the selected building");
        }
        VendorProfile vendor = findVendor(request.vendorId());
        if (!Objects.equals(vendor.getBuilding().getId(), building.getId())) {
            throw new IllegalArgumentException("Vendor does not belong to the selected building");
        }
        if (request.validUntil() != null && request.validUntil().isBefore(request.quotationDate())) {
            throw new IllegalArgumentException("Quotation validUntil date cannot be earlier than quotationDate");
        }
        if (request.status() == QuotationStatus.AWARDED) {
            throw new IllegalArgumentException("Use the quotation award endpoint to award a quotation");
        }

        Quotation quotation = new Quotation();
        quotation.setBuilding(building);
        quotation.setRepairJob(job);
        quotation.setVendor(vendor);
        quotation.setQuotedAmount(request.quotedAmount().setScale(MONEY_SCALE, RoundingMode.HALF_UP));
        quotation.setQuotationDate(request.quotationDate());
        quotation.setValidUntil(request.validUntil());
        quotation.setStatus(request.status() != null ? request.status() : QuotationStatus.SUBMITTED);
        quotation.setEvaluationNotes(trimToNull(request.evaluationNotes()));
        quotation.setCreatedBy(actor);
        quotation.setUpdatedBy(actor);

        return toQuotationResponse(quotationRepository.save(quotation));
    }

    @Transactional
    public QuotationResponse uploadQuotationDocument(Long quotationId, MultipartFile file) {
        User actor = directoryAccess.currentActor();
        Quotation quotation = findQuotation(quotationId);
        Building building = directoryAccess.requireManagementAccess(actor, quotation.getBuilding().getId());

        VendorAttachment previous = quotation.getDocumentAttachment();
        VendorAttachment saved = storeAttachment(building, actor, file);
        quotation.setDocumentAttachment(saved);
        quotation.setUpdatedBy(actor);
        Quotation updated = quotationRepository.saveAndFlush(quotation);
        deleteAttachmentIfUnused(previous);

        return toQuotationResponse(updated);
    }

    @Transactional
    public QuotationResponse awardQuotation(Long quotationId, QuotationAwardRequest request) {
        User actor = directoryAccess.currentActor();
        Quotation target = findQuotation(quotationId);
        directoryAccess.requireManagementAccess(actor, target.getBuilding().getId());

        RepairJob job = target.getRepairJob();
        if (quotationRepository.existsByRepairJobIdAndStatus(job.getId(), QuotationStatus.AWARDED)) {
            throw new DuplicateResourceException("This repair job already has an awarded quotation");
        }
        if (target.getStatus() == QuotationStatus.REJECTED) {
            throw new IllegalArgumentException("Cannot award a quotation that is already rejected");
        }

        LocalDate awardedDate = (request != null && request.awardedDate() != null)
                ? request.awardedDate()
                : LocalDate.now();
        String awardNotes = request != null ? trimToNull(request.awardNotes()) : null;

        List<Quotation> siblings = quotationRepository.findByRepairJobIdOrderByQuotedAmountAscIdAsc(job.getId());
        for (Quotation q : siblings) {
            if (Objects.equals(q.getId(), target.getId())) {
                q.setStatus(QuotationStatus.AWARDED);
                q.setAwardedDate(awardedDate);
                q.setAwardNotes(awardNotes);
                q.setAwardedBy(actor);
                q.setUpdatedBy(actor);
            } else if (q.getStatus() == QuotationStatus.PENDING || q.getStatus() == QuotationStatus.SUBMITTED) {
                q.setStatus(QuotationStatus.REJECTED);
                q.setUpdatedBy(actor);
            }
        }
        quotationRepository.saveAll(siblings);

        job.setStatus(RepairJobStatus.AWARDED);
        repairJobRepository.save(job);

        return toQuotationResponse(findQuotation(target.getId()));
    }

    // ------------------------------------------------------------------
    // Vendor Invoices & Payment Receipts
    // ------------------------------------------------------------------

    @Transactional(readOnly = true)
    public List<VendorInvoiceResponse> getInvoices(Long buildingId, Long vendorId) {
        User actor = directoryAccess.currentActor();
        directoryAccess.requireManagementAccess(actor, buildingId);

        return invoiceRepository.findByBuildingIdOrderByInvoiceDateDescIdDesc(buildingId).stream()
                .filter(inv -> vendorId == null || Objects.equals(inv.getVendor().getId(), vendorId))
                .map(this::toInvoiceResponse)
                .toList();
    }

    @Transactional
    public VendorInvoiceResponse createInvoice(VendorInvoiceRequest request) {
        User actor = directoryAccess.currentActor();
        Building building = directoryAccess.requireManagementAccess(actor, request.buildingId());

        String normalizedNum = request.invoiceNumber().trim();
        if (invoiceRepository.existsByBuildingIdAndInvoiceNumberIgnoreCase(building.getId(), normalizedNum)) {
            throw new DuplicateResourceException("Invoice number '" + normalizedNum + "' already exists in this building");
        }

        VendorInvoice invoice = new VendorInvoice();
        invoice.setBuilding(building);
        applyInvoiceFields(invoice, building.getId(), request);
        invoice.setCreatedBy(actor);
        invoice.setUpdatedBy(actor);

        return toInvoiceResponse(invoiceRepository.save(invoice));
    }

    @Transactional
    public VendorInvoiceResponse updateInvoice(Long invoiceId, VendorInvoiceRequest request) {
        User actor = directoryAccess.currentActor();
        VendorInvoice invoice = findInvoice(invoiceId);
        Long buildingId = invoice.getBuilding().getId();
        directoryAccess.requireManagementAccess(actor, buildingId);

        if (!Objects.equals(request.buildingId(), buildingId)) {
            throw new IllegalArgumentException("Cannot move an invoice to another building");
        }
        String normalizedNum = request.invoiceNumber().trim();
        if (invoiceRepository.existsByBuildingIdAndInvoiceNumberIgnoreCaseAndIdNot(buildingId, normalizedNum, invoiceId)) {
            throw new DuplicateResourceException("Invoice number '" + normalizedNum + "' already exists in this building");
        }

        applyInvoiceFields(invoice, buildingId, request);
        invoice.setUpdatedBy(actor);

        return toInvoiceResponse(invoiceRepository.save(invoice));
    }

    @Transactional
    public VendorInvoiceResponse uploadInvoiceDocument(Long invoiceId, MultipartFile file) {
        User actor = directoryAccess.currentActor();
        VendorInvoice invoice = findInvoice(invoiceId);
        Building building = directoryAccess.requireManagementAccess(actor, invoice.getBuilding().getId());

        VendorAttachment previous = invoice.getInvoiceAttachment();
        VendorAttachment saved = storeAttachment(building, actor, file);
        invoice.setInvoiceAttachment(saved);
        invoice.setUpdatedBy(actor);
        VendorInvoice updated = invoiceRepository.saveAndFlush(invoice);
        deleteAttachmentIfUnused(previous);

        return toInvoiceResponse(updated);
    }

    @Transactional
    public VendorInvoiceResponse uploadReceiptDocument(Long invoiceId, MultipartFile file) {
        User actor = directoryAccess.currentActor();
        VendorInvoice invoice = findInvoice(invoiceId);
        Building building = directoryAccess.requireManagementAccess(actor, invoice.getBuilding().getId());

        VendorAttachment previous = invoice.getReceiptAttachment();
        VendorAttachment saved = storeAttachment(building, actor, file);
        invoice.setReceiptAttachment(saved);
        invoice.setUpdatedBy(actor);
        VendorInvoice updated = invoiceRepository.saveAndFlush(invoice);
        deleteAttachmentIfUnused(previous);

        return toInvoiceResponse(updated);
    }

    // ------------------------------------------------------------------
    // Equipment Warranty Records
    // ------------------------------------------------------------------

    @Transactional(readOnly = true)
    public List<WarrantyRecordResponse> getWarranties(Long buildingId, Long vendorId) {
        User actor = directoryAccess.currentActor();
        directoryAccess.requireManagementAccess(actor, buildingId);

        LocalDate today = LocalDate.now();
        return warrantyRepository.findByBuildingIdOrderByExpiryDateAscIdDesc(buildingId).stream()
                .filter(w -> vendorId == null || (w.getVendor() != null && Objects.equals(w.getVendor().getId(), vendorId)))
                .map(w -> toWarrantyResponse(w, today))
                .toList();
    }

    @Transactional
    public WarrantyRecordResponse createWarranty(WarrantyRecordRequest request) {
        User actor = directoryAccess.currentActor();
        Building building = directoryAccess.requireManagementAccess(actor, request.buildingId());

        WarrantyRecord record = new WarrantyRecord();
        record.setBuilding(building);
        applyWarrantyFields(record, building.getId(), request);
        record.setCreatedBy(actor);
        record.setUpdatedBy(actor);

        return toWarrantyResponse(warrantyRepository.save(record), LocalDate.now());
    }

    @Transactional
    public WarrantyRecordResponse updateWarranty(Long warrantyId, WarrantyRecordRequest request) {
        User actor = directoryAccess.currentActor();
        WarrantyRecord record = findWarranty(warrantyId);
        Long buildingId = record.getBuilding().getId();
        directoryAccess.requireManagementAccess(actor, buildingId);

        if (!Objects.equals(request.buildingId(), buildingId)) {
            throw new IllegalArgumentException("Cannot move a warranty record to another building");
        }

        applyWarrantyFields(record, buildingId, request);
        record.setUpdatedBy(actor);

        return toWarrantyResponse(warrantyRepository.save(record), LocalDate.now());
    }

    @Transactional
    public WarrantyRecordResponse uploadWarrantyDocument(Long warrantyId, MultipartFile file) {
        User actor = directoryAccess.currentActor();
        WarrantyRecord record = findWarranty(warrantyId);
        Building building = directoryAccess.requireManagementAccess(actor, record.getBuilding().getId());

        VendorAttachment previous = record.getDocumentAttachment();
        VendorAttachment saved = storeAttachment(building, actor, file);
        record.setDocumentAttachment(saved);
        record.setUpdatedBy(actor);
        WarrantyRecord updated = warrantyRepository.saveAndFlush(record);
        deleteAttachmentIfUnused(previous);

        return toWarrantyResponse(updated, LocalDate.now());
    }

    // ------------------------------------------------------------------
    // Attachment Retrieval (Preview / Download)
    // ------------------------------------------------------------------

    @Transactional(readOnly = true)
    public AttachmentFileData getAttachmentFile(Long attachmentId) {
        User actor = directoryAccess.currentActor();
        VendorAttachment meta = attachmentRepository.findById(attachmentId)
                .orElseThrow(() -> new ResourceNotFoundException("Attachment not found with ID: " + attachmentId));
        directoryAccess.requireManagementAccess(actor, meta.getBuilding().getId());

        VendorAttachmentBlob blob = attachmentBlobRepository.findById(attachmentId)
                .orElseThrow(() -> new ResourceNotFoundException("Attachment data not found for ID: " + attachmentId));
        return new AttachmentFileData(meta.getFileName(), meta.getContentType(), blob.getData());
    }

    // ------------------------------------------------------------------
    // Helpers
    // ------------------------------------------------------------------

    private VendorProfile findVendor(Long vendorId) {
        return vendorRepository.findById(vendorId)
                .orElseThrow(() -> new ResourceNotFoundException("Vendor profile not found with ID: " + vendorId));
    }

    private RepairJob findRepairJob(Long jobId) {
        return repairJobRepository.findById(jobId)
                .orElseThrow(() -> new ResourceNotFoundException("Repair job not found with ID: " + jobId));
    }

    private Quotation findQuotation(Long quotationId) {
        return quotationRepository.findById(quotationId)
                .orElseThrow(() -> new ResourceNotFoundException("Quotation not found with ID: " + quotationId));
    }

    private VendorInvoice findInvoice(Long invoiceId) {
        return invoiceRepository.findById(invoiceId)
                .orElseThrow(() -> new ResourceNotFoundException("Vendor invoice not found with ID: " + invoiceId));
    }

    private WarrantyRecord findWarranty(Long warrantyId) {
        return warrantyRepository.findById(warrantyId)
                .orElseThrow(() -> new ResourceNotFoundException("Warranty record not found with ID: " + warrantyId));
    }

    private void applyVendorFields(VendorProfile vendor, VendorProfileRequest request) {
        vendor.setName(request.name().trim());
        vendor.setCompanyName(trimToNull(request.companyName()));
        vendor.setTradeSpecialty(request.tradeSpecialty().trim());
        vendor.setContactPerson(trimToNull(request.contactPerson()));
        vendor.setPhoneNumber(request.phoneNumber().trim());
        vendor.setEmail(trimToNull(request.email()));
        vendor.setAddress(trimToNull(request.address()));
        vendor.setRating(request.rating() != null ? request.rating().setScale(1, RoundingMode.HALF_UP) : null);
        vendor.setIsApproved(request.isApproved() != null ? request.isApproved() : Boolean.TRUE);
        vendor.setNotes(trimToNull(request.notes()));
    }

    private void applyInvoiceFields(VendorInvoice invoice, Long buildingId, VendorInvoiceRequest request) {
        VendorProfile vendor = findVendor(request.vendorId());
        if (!Objects.equals(vendor.getBuilding().getId(), buildingId)) {
            throw new IllegalArgumentException("Vendor does not belong to the selected building");
        }

        RepairJob job = null;
        if (request.repairJobId() != null) {
            job = findRepairJob(request.repairJobId());
            if (!Objects.equals(job.getBuilding().getId(), buildingId)) {
                throw new IllegalArgumentException("Repair job does not belong to the selected building");
            }
        }

        Quotation quotation = null;
        if (request.quotationId() != null) {
            quotation = findQuotation(request.quotationId());
            if (!Objects.equals(quotation.getBuilding().getId(), buildingId)) {
                throw new IllegalArgumentException("Quotation does not belong to the selected building");
            }
            if (job != null && !Objects.equals(quotation.getRepairJob().getId(), job.getId())) {
                throw new IllegalArgumentException("Quotation does not belong to the selected repair job");
            }
            if (job == null) {
                job = quotation.getRepairJob();
            }
        }

        invoice.setVendor(vendor);
        invoice.setRepairJob(job);
        invoice.setQuotation(quotation);
        invoice.setInvoiceNumber(request.invoiceNumber().trim());
        invoice.setInvoiceDate(request.invoiceDate());
        invoice.setAmount(request.amount().setScale(MONEY_SCALE, RoundingMode.HALF_UP));
        invoice.setPaymentStatus(request.paymentStatus() != null ? request.paymentStatus() : InvoicePaymentStatus.UNPAID);
        invoice.setPaymentDate(request.paymentDate());
        invoice.setNotes(trimToNull(request.notes()));
    }

    private void applyWarrantyFields(WarrantyRecord record, Long buildingId, WarrantyRecordRequest request) {
        if (request.expiryDate().isBefore(request.startDate())) {
            throw new IllegalArgumentException("Warranty expiryDate cannot be earlier than startDate");
        }

        PreventiveSchedule schedule = null;
        if (request.preventiveScheduleId() != null) {
            schedule = scheduleRepository.findById(request.preventiveScheduleId())
                    .orElseThrow(() -> new ResourceNotFoundException("Preventive schedule not found with ID: " + request.preventiveScheduleId()));
            if (!Objects.equals(schedule.getBuilding().getId(), buildingId)) {
                throw new IllegalArgumentException("Preventive schedule does not belong to the selected building");
            }
        }

        VendorProfile vendor = null;
        if (request.vendorId() != null) {
            vendor = findVendor(request.vendorId());
            if (!Objects.equals(vendor.getBuilding().getId(), buildingId)) {
                throw new IllegalArgumentException("Vendor does not belong to the selected building");
            }
        }

        record.setEquipmentName(request.equipmentName().trim());
        record.setPreventiveSchedule(schedule);
        record.setVendor(vendor);
        record.setSupplierName(trimToNull(request.supplierName()));
        record.setWarrantyNumber(request.warrantyNumber().trim());
        record.setStartDate(request.startDate());
        record.setExpiryDate(request.expiryDate());
        record.setNotes(trimToNull(request.notes()));
    }

    private VendorAttachment storeAttachment(Building building, User uploader, MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new IllegalArgumentException("Please choose a file to upload");
        }
        if (file.getSize() > MAX_FILE_BYTES) {
            throw new IllegalArgumentException("Uploaded file must be 5 MB or smaller");
        }
        String rawType = file.getContentType() != null ? file.getContentType().toLowerCase(Locale.ROOT) : "";
        if (!ALLOWED_CONTENT_TYPES.contains(rawType)) {
            throw new IllegalArgumentException("Unsupported file format. Upload PDF, PNG, JPG, or WEBP");
        }
        String normalizedType = "image/jpg".equals(rawType) ? "image/jpeg" : rawType;

        byte[] bytes;
        try {
            bytes = file.getBytes();
        } catch (IOException e) {
            throw new IllegalArgumentException("Could not read uploaded file");
        }

        VendorAttachment meta = new VendorAttachment();
        meta.setBuilding(building);
        meta.setFileName(sanitizeFileName(file.getOriginalFilename(), normalizedType));
        meta.setContentType(normalizedType);
        meta.setFileSize(file.getSize());
        meta.setUploadedBy(uploader);
        meta = attachmentRepository.saveAndFlush(meta);

        VendorAttachmentBlob blob = new VendorAttachmentBlob();
        blob.setAttachmentId(meta.getId());
        blob.setData(bytes);
        attachmentBlobRepository.save(blob);

        return meta;
    }

    private void deleteAttachmentIfUnused(VendorAttachment previous) {
        if (previous != null && previous.getId() != null) {
            attachmentRepository.deleteById(previous.getId());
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

    private VendorProfileResponse toVendorResponse(VendorProfile v) {
        return new VendorProfileResponse(
                v.getId(),
                v.getBuilding().getId(),
                v.getBuilding().getName(),
                v.getName(),
                v.getCompanyName(),
                v.getTradeSpecialty(),
                v.getContactPerson(),
                v.getPhoneNumber(),
                v.getEmail(),
                v.getAddress(),
                v.getRating(),
                v.getIsApproved(),
                v.getNotes(),
                v.getCreatedBy() != null ? v.getCreatedBy().getName() : null,
                v.getUpdatedBy() != null ? v.getUpdatedBy().getName() : null,
                v.getCreatedAt(),
                v.getUpdatedAt()
        );
    }

    private RepairJobResponse toRepairJobResponse(RepairJob job) {
        List<Quotation> quotations = quotationRepository.findByRepairJobIdOrderByQuotedAmountAscIdAsc(job.getId());
        String awardedVendorName = quotations.stream()
                .filter(q -> q.getStatus() == QuotationStatus.AWARDED)
                .map(q -> q.getVendor().getName())
                .findFirst()
                .orElse(null);

        return new RepairJobResponse(
                job.getId(),
                job.getBuilding().getId(),
                job.getBuilding().getName(),
                job.getTitle(),
                job.getEquipmentName(),
                job.getDescription(),
                job.getWorkOrder() != null ? job.getWorkOrder().getId() : null,
                job.getIncident() != null ? job.getIncident().getId() : null,
                job.getStatus(),
                quotations.size(),
                awardedVendorName,
                job.getCreatedBy() != null ? job.getCreatedBy().getName() : null,
                job.getCreatedAt(),
                job.getUpdatedAt()
        );
    }

    private QuotationResponse toQuotationResponse(Quotation q) {
        VendorAttachment doc = q.getDocumentAttachment();
        return new QuotationResponse(
                q.getId(),
                q.getBuilding().getId(),
                q.getRepairJob().getId(),
                q.getRepairJob().getTitle(),
                q.getVendor().getId(),
                q.getVendor().getName(),
                q.getVendor().getTradeSpecialty(),
                q.getVendor().getRating(),
                q.getQuotedAmount().setScale(MONEY_SCALE, RoundingMode.HALF_UP),
                q.getQuotationDate(),
                q.getValidUntil(),
                q.getStatus(),
                q.getEvaluationNotes(),
                doc != null ? doc.getId() : null,
                doc != null ? doc.getFileName() : null,
                q.getAwardedDate(),
                q.getAwardNotes(),
                q.getAwardedBy() != null ? q.getAwardedBy().getName() : null,
                q.getCreatedAt(),
                q.getUpdatedAt()
        );
    }

    private VendorInvoiceResponse toInvoiceResponse(VendorInvoice inv) {
        VendorAttachment invDoc = inv.getInvoiceAttachment();
        VendorAttachment recDoc = inv.getReceiptAttachment();
        return new VendorInvoiceResponse(
                inv.getId(),
                inv.getBuilding().getId(),
                inv.getVendor().getId(),
                inv.getVendor().getName(),
                inv.getRepairJob() != null ? inv.getRepairJob().getId() : null,
                inv.getRepairJob() != null ? inv.getRepairJob().getTitle() : null,
                inv.getQuotation() != null ? inv.getQuotation().getId() : null,
                inv.getInvoiceNumber(),
                inv.getInvoiceDate(),
                inv.getAmount().setScale(MONEY_SCALE, RoundingMode.HALF_UP),
                inv.getPaymentStatus(),
                inv.getPaymentDate(),
                inv.getNotes(),
                invDoc != null ? invDoc.getId() : null,
                invDoc != null ? invDoc.getFileName() : null,
                recDoc != null ? recDoc.getId() : null,
                recDoc != null ? recDoc.getFileName() : null,
                inv.getCreatedBy() != null ? inv.getCreatedBy().getName() : null,
                inv.getCreatedAt(),
                inv.getUpdatedAt()
        );
    }

    private WarrantyRecordResponse toWarrantyResponse(WarrantyRecord w, LocalDate today) {
        VendorAttachment doc = w.getDocumentAttachment();
        long days = ChronoUnit.DAYS.between(today, w.getExpiryDate());
        return new WarrantyRecordResponse(
                w.getId(),
                w.getBuilding().getId(),
                w.getEquipmentName(),
                w.getPreventiveSchedule() != null ? w.getPreventiveSchedule().getId() : null,
                w.getPreventiveSchedule() != null ? w.getPreventiveSchedule().getTitle() : null,
                w.getVendor() != null ? w.getVendor().getId() : null,
                w.getVendor() != null ? w.getVendor().getName() : null,
                w.getSupplierName(),
                w.getWarrantyNumber(),
                w.getStartDate(),
                w.getExpiryDate(),
                days < 0,
                days,
                w.getNotes(),
                doc != null ? doc.getId() : null,
                doc != null ? doc.getFileName() : null,
                w.getCreatedBy() != null ? w.getCreatedBy().getName() : null,
                w.getCreatedAt(),
                w.getUpdatedAt()
        );
    }

    private String trimToNull(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return value.trim();
    }
}
