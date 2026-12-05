package com.barilog.services;

import com.barilog.dtos.request.OnlinePaymentRequest;
import com.barilog.dtos.request.RecordPaymentRequest;
import com.barilog.dtos.request.VerifyPaymentRequest;
import com.barilog.dtos.response.BillPaymentResponse;
import com.barilog.entities.*;
import com.barilog.exceptions.ResourceNotFoundException;
import com.barilog.mappers.ServiceChargeMapper;
import com.barilog.repositories.BillPaymentRepository;
import com.barilog.repositories.BillPaymentSlipRepository;
import com.barilog.repositories.ServiceChargeRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class BillPaymentService {

    private static final long MAX_SLIP_BYTES = 2L * 1024 * 1024;
    private static final Set<String> ALLOWED_SLIP_TYPES = Set.of(
            "image/png",
            "image/jpeg",
            "image/jpg",
            "image/webp",
            "application/pdf"
    );

    private final BillPaymentRepository billPaymentRepository;
    private final BillPaymentSlipRepository billPaymentSlipRepository;
    private final ServiceChargeRepository serviceChargeRepository;
    private final ServiceChargeMapper serviceChargeMapper;
    private final DirectoryAccessService directoryAccess;
    private final BillReceiptExporter billReceiptExporter;

    public record SlipFile(String fileName, String contentType, byte[] data) {
    }

    public record ReceiptFile(String receiptNumber, byte[] pdfBytes) {
    }

    @Transactional
    public BillPaymentResponse payOnline(Long serviceChargeId, OnlinePaymentRequest request) {
        User actor = directoryAccess.currentActor();
        ServiceCharge charge = findCharge(serviceChargeId);
        requireResidentOrOwner(actor, charge);
        validatePayable(charge);

        PaymentMethod method = request != null && request.paymentMethod() != null
                ? request.paymentMethod()
                : PaymentMethod.ONLINE_SIMULATION;
        if (method != PaymentMethod.ONLINE_SIMULATION
                && method != PaymentMethod.BKASH
                && method != PaymentMethod.NAGAD) {
            throw new IllegalArgumentException("Online payment simulation supports ONLINE_SIMULATION, BKASH, or NAGAD");
        }

        String channel = request != null && request.gatewayChannel() != null && !request.gatewayChannel().isBlank()
                ? request.gatewayChannel().trim()
                : method.name();
        String ref = String.format("SIM-%04d%02d-%s",
                charge.getBillingMonth().getYear(),
                charge.getBillingMonth().getMonthValue(),
                UUID.randomUUID().toString().substring(0, 8).toUpperCase(Locale.ROOT));

        Instant now = Instant.now();
        BillPayment payment = new BillPayment();
        payment.setServiceCharge(charge);
        payment.setPaidBy(actor);
        payment.setPaymentMethod(method);
        payment.setAmount(charge.getTotalAmount());
        payment.setStatus(PaymentStatus.VERIFIED);
        payment.setTransactionReference(ref);
        payment.setNotes(buildOnlineNote(channel, request != null ? request.notes() : null));
        payment.setVerificationNote("Confirmed via simulated online gateway (" + channel + ")");
        payment.setSubmittedAt(now);
        payment.setVerifiedAt(now);

        BillPayment saved = billPaymentRepository.saveAndFlush(payment);
        saved.setReceiptNumber(formatReceiptNumber(charge, saved.getId()));
        saved = billPaymentRepository.save(saved);

        charge.setStatus(ServiceChargeStatus.PAID);
        serviceChargeRepository.save(charge);

        return serviceChargeMapper.toPaymentResponse(saved);
    }

    @Transactional
    public BillPaymentResponse submitManualPayment(
            Long serviceChargeId,
            PaymentMethod paymentMethod,
            String transactionReference,
            String notes,
            MultipartFile file) {
        User actor = directoryAccess.currentActor();
        ServiceCharge charge = findCharge(serviceChargeId);
        requireResidentOrOwner(actor, charge);
        validatePayable(charge);

        if (paymentMethod == null || paymentMethod == PaymentMethod.ONLINE_SIMULATION) {
            throw new IllegalArgumentException("Select BANK_TRANSFER, BKASH, NAGAD, CASH, or CHEQUE for manual payment");
        }
        if (file == null || file.isEmpty()) {
            throw new IllegalArgumentException("Please attach a payment slip (PNG, JPG, WEBP, or PDF)");
        }
        if (file.getSize() > MAX_SLIP_BYTES) {
            throw new IllegalArgumentException("Payment slip must be 2 MB or smaller");
        }
        String contentType = file.getContentType() != null
                ? file.getContentType().toLowerCase(Locale.ROOT)
                : "";
        if (!ALLOWED_SLIP_TYPES.contains(contentType)) {
            throw new IllegalArgumentException("Unsupported slip format. Upload PNG, JPG, WEBP, or PDF");
        }

        String sanitizedFileName = sanitizeFileName(file.getOriginalFilename());
        byte[] slipBytes;
        try {
            slipBytes = file.getBytes();
        } catch (IOException e) {
            throw new IllegalArgumentException("Could not read uploaded payment slip");
        }

        BillPayment payment = new BillPayment();
        payment.setServiceCharge(charge);
        payment.setPaidBy(actor);
        payment.setPaymentMethod(paymentMethod);
        payment.setAmount(charge.getTotalAmount());
        payment.setStatus(PaymentStatus.PENDING_VERIFICATION);
        payment.setTransactionReference(trimOrNull(transactionReference));
        payment.setSlipFileName(sanitizedFileName);
        payment.setSlipContentType("image/jpg".equals(contentType) ? "image/jpeg" : contentType);
        payment.setNotes(trimOrNull(notes));
        payment.setSubmittedAt(Instant.now());

        BillPayment saved = billPaymentRepository.saveAndFlush(payment);

        BillPaymentSlip slip = new BillPaymentSlip();
        slip.setPaymentId(saved.getId());
        slip.setData(slipBytes);
        billPaymentSlipRepository.save(slip);

        return serviceChargeMapper.toPaymentResponse(saved);
    }

    @Transactional
    public BillPaymentResponse recordOfflinePayment(Long serviceChargeId, RecordPaymentRequest request) {
        User actor = directoryAccess.currentActor();
        ServiceCharge charge = findCharge(serviceChargeId);
        directoryAccess.requireManagementAccess(actor, charge.getApartment().getBuilding().getId());
        validatePayable(charge);

        PaymentMethod method = request != null && request.paymentMethod() != null
                ? request.paymentMethod()
                : PaymentMethod.CASH;

        Instant now = Instant.now();
        BillPayment payment = new BillPayment();
        payment.setServiceCharge(charge);
        payment.setPaidBy(charge.getApartment().getCurrentResident() != null
                ? charge.getApartment().getCurrentResident()
                : actor);
        payment.setPaymentMethod(method);
        payment.setAmount(charge.getTotalAmount());
        payment.setStatus(PaymentStatus.VERIFIED);
        payment.setTransactionReference(trimOrNull(request != null ? request.transactionReference() : null));
        payment.setNotes(trimOrNull(request != null ? request.notes() : null));
        payment.setVerificationNote("Recorded and verified by " + actor.getName());
        payment.setVerifiedBy(actor);
        payment.setSubmittedAt(now);
        payment.setVerifiedAt(now);

        BillPayment saved = billPaymentRepository.saveAndFlush(payment);
        saved.setReceiptNumber(formatReceiptNumber(charge, saved.getId()));
        saved = billPaymentRepository.save(saved);

        charge.setStatus(ServiceChargeStatus.PAID);
        serviceChargeRepository.save(charge);

        return serviceChargeMapper.toPaymentResponse(saved);
    }

    @Transactional(readOnly = true)
    public List<BillPaymentResponse> getPendingPayments(Long buildingId) {
        directoryAccess.requireManagementAccess(directoryAccess.currentActor(), buildingId);
        return billPaymentRepository
                .findByServiceChargeApartmentBuildingIdAndStatusOrderBySubmittedAtAscIdAsc(
                        buildingId, PaymentStatus.PENDING_VERIFICATION)
                .stream()
                .map(serviceChargeMapper::toPaymentResponse)
                .toList();
    }

    @Transactional
    public BillPaymentResponse verifyPayment(Long paymentId, VerifyPaymentRequest request) {
        User actor = directoryAccess.currentActor();
        BillPayment payment = findPayment(paymentId);
        ServiceCharge charge = payment.getServiceCharge();
        directoryAccess.requireManagementAccess(actor, charge.getApartment().getBuilding().getId());

        if (payment.getStatus() != PaymentStatus.PENDING_VERIFICATION) {
            throw new IllegalArgumentException("Only pending payments can be verified or rejected");
        }
        if (request == null || request.approved() == null) {
            throw new IllegalArgumentException("approved flag is required");
        }

        if (Boolean.TRUE.equals(request.approved())) {
            if (charge.getStatus() != ServiceChargeStatus.PENDING) {
                throw new IllegalArgumentException("Service charge is already " + charge.getStatus());
            }
            payment.setStatus(PaymentStatus.VERIFIED);
            payment.setReceiptNumber(formatReceiptNumber(charge, payment.getId()));
            payment.setVerificationNote(trimOrNull(request.verificationNote()));
            charge.setStatus(ServiceChargeStatus.PAID);
            serviceChargeRepository.save(charge);
        } else {
            if (request.verificationNote() == null || request.verificationNote().isBlank()) {
                throw new IllegalArgumentException("Please provide a reason when rejecting a payment slip");
            }
            payment.setStatus(PaymentStatus.REJECTED);
            payment.setVerificationNote(request.verificationNote().trim());
        }

        payment.setVerifiedBy(actor);
        payment.setVerifiedAt(Instant.now());
        return serviceChargeMapper.toPaymentResponse(billPaymentRepository.save(payment));
    }

    @Transactional(readOnly = true)
    public SlipFile getSlip(Long paymentId) {
        User actor = directoryAccess.currentActor();
        BillPayment payment = findPayment(paymentId);
        requireResidentOrOwnerOrManager(actor, payment.getServiceCharge());

        if (payment.getSlipFileName() == null || payment.getSlipFileName().isBlank()) {
            throw new ResourceNotFoundException("No payment slip attached to payment ID: " + paymentId);
        }
        BillPaymentSlip slip = billPaymentSlipRepository.findById(paymentId)
                .orElseThrow(() -> new ResourceNotFoundException("Payment slip data not found for payment ID: " + paymentId));

        String contentType = payment.getSlipContentType() != null
                ? payment.getSlipContentType()
                : "application/octet-stream";
        return new SlipFile(payment.getSlipFileName(), contentType, slip.getData());
    }

    @Transactional(readOnly = true)
    public ReceiptFile exportReceiptPdf(Long paymentId) {
        User actor = directoryAccess.currentActor();
        BillPayment payment = findPayment(paymentId);
        requireResidentOrOwnerOrManager(actor, payment.getServiceCharge());
        return buildReceiptFile(payment);
    }

    @Transactional(readOnly = true)
    public ReceiptFile exportReceiptPdfForCharge(Long serviceChargeId) {
        User actor = directoryAccess.currentActor();
        ServiceCharge charge = findCharge(serviceChargeId);
        requireResidentOrOwnerOrManager(actor, charge);

        BillPayment payment = billPaymentRepository
                .findFirstByServiceChargeIdAndStatusOrderByIdDesc(serviceChargeId, PaymentStatus.VERIFIED)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "No verified payment found for service charge ID: " + serviceChargeId));
        return buildReceiptFile(payment);
    }

    private ReceiptFile buildReceiptFile(BillPayment payment) {
        if (payment.getStatus() != PaymentStatus.VERIFIED || payment.getReceiptNumber() == null) {
            throw new IllegalArgumentException("Receipts are only available for verified payments");
        }
        String invoiceNumber = serviceChargeMapper.formatInvoiceNumber(payment.getServiceCharge());
        byte[] pdf = billReceiptExporter.exportReceiptPdf(payment, invoiceNumber);
        return new ReceiptFile(payment.getReceiptNumber(), pdf);
    }

    private ServiceCharge findCharge(Long id) {
        return serviceChargeRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Service charge not found with ID: " + id));
    }

    private BillPayment findPayment(Long id) {
        return billPaymentRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Payment not found with ID: " + id));
    }

    private void validatePayable(ServiceCharge charge) {
        if (charge.getStatus() != ServiceChargeStatus.PENDING) {
            throw new IllegalArgumentException("Only PENDING bills can be paid (current status: " + charge.getStatus() + ")");
        }
        if (billPaymentRepository.existsByServiceChargeIdAndStatus(charge.getId(), PaymentStatus.VERIFIED)) {
            throw new IllegalArgumentException("This bill already has a verified payment");
        }
        if (billPaymentRepository.existsByServiceChargeIdAndStatus(charge.getId(), PaymentStatus.PENDING_VERIFICATION)) {
            throw new IllegalArgumentException("A payment slip is already pending manager verification for this bill");
        }
    }

    private boolean isResidentOrOwner(User actor, ServiceCharge charge) {
        Apartment apt = charge.getApartment();
        Long actorId = actor.getId();
        boolean isResident = apt.getCurrentResident() != null && Objects.equals(apt.getCurrentResident().getId(), actorId);
        boolean isOwner = apt.getOwner() != null && Objects.equals(apt.getOwner().getId(), actorId);
        return isResident || isOwner;
    }

    private void requireResidentOrOwner(User actor, ServiceCharge charge) {
        if (!isResidentOrOwner(actor, charge)) {
            throw new AccessDeniedException("You can only pay bills for your own apartment");
        }
    }

    private void requireResidentOrOwnerOrManager(User actor, ServiceCharge charge) {
        if (isResidentOrOwner(actor, charge)) {
            return;
        }
        if (directoryAccess.canManageBuilding(actor, charge.getApartment().getBuilding())) {
            return;
        }
        throw new AccessDeniedException("You do not have permission to access this payment record");
    }

    private String formatReceiptNumber(ServiceCharge charge, Long paymentId) {
        return String.format("RCP-%04d%02d-%06d",
                charge.getBillingMonth().getYear(),
                charge.getBillingMonth().getMonthValue(),
                paymentId);
    }

    private String sanitizeFileName(String original) {
        if (original == null || original.isBlank()) {
            return "payment-slip";
        }
        String base = original.replace("\\", "/");
        int slash = base.lastIndexOf('/');
        if (slash >= 0) {
            base = base.substring(slash + 1);
        }
        String cleaned = base.replaceAll("[^A-Za-z0-9._-]", "_");
        return cleaned.isBlank() ? "payment-slip" : cleaned;
    }

    private String buildOnlineNote(String channel, String notes) {
        String trimmed = trimOrNull(notes);
        return trimmed != null ? "[" + channel + "] " + trimmed : "Paid online via " + channel;
    }

    private String trimOrNull(String value) {
        if (value == null) return null;
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
