package com.barilog.services;

import com.barilog.dtos.request.ChargeRuleRequest;
import com.barilog.dtos.request.GenerateChargesRequest;
import com.barilog.dtos.response.ChargeRuleResponse;
import com.barilog.dtos.response.GenerationSummaryResponse;
import com.barilog.dtos.response.ServiceChargeResponse;
import com.barilog.entities.*;
import com.barilog.exceptions.ResourceNotFoundException;
import com.barilog.mappers.ServiceChargeMapper;
import com.barilog.repositories.*;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

@Service
@RequiredArgsConstructor
public class ServiceChargeService {

    private static final int MONEY_SCALE = 2;

    private final ChargeRuleRepository chargeRuleRepository;
    private final ServiceChargeRepository serviceChargeRepository;
    private final ApartmentRepository apartmentRepository;
    private final ServiceChargeMapper serviceChargeMapper;
    private final AuthService authService;
    private final DirectoryAccessService directoryAccess;

    // ------------------------------------------------------------------
    // Charge rules (configurable per building)
    // ------------------------------------------------------------------

    @Transactional
    public ChargeRuleResponse createRule(ChargeRuleRequest request) {
        if (request.buildingId() == null) {
            throw new IllegalArgumentException("buildingId is required");
        }
        if (request.name() == null || request.name().isBlank()) {
            throw new IllegalArgumentException("Rule name is required");
        }
        if (request.ruleType() == null) {
            throw new IllegalArgumentException("Rule type is required (FIXED, PER_SQFT or SHARED_UTILITY)");
        }
        if (request.amount() == null || request.amount().signum() < 0) {
            throw new IllegalArgumentException("Amount must be zero or more");
        }

        Building building = requireManagedBuilding(request.buildingId());

        ChargeRule rule = new ChargeRule();
        rule.setBuilding(building);
        rule.setName(request.name().trim());
        rule.setRuleType(request.ruleType());
        rule.setAmount(request.amount().setScale(MONEY_SCALE, RoundingMode.HALF_UP));
        rule.setApplyToVacant(request.applyToVacant() != null ? request.applyToVacant() : Boolean.TRUE);
        rule.setApplyToTenant(request.applyToTenant() != null ? request.applyToTenant() : Boolean.TRUE);
        rule.setApplyToOwner(request.applyToOwner() != null ? request.applyToOwner() : Boolean.FALSE);
        if (!Boolean.TRUE.equals(rule.getApplyToTenant()) && !Boolean.TRUE.equals(rule.getApplyToOwner())) {
            throw new IllegalArgumentException("A charge rule must bill the tenant, the flat owner, or both");
        }
        rule.setActive(true);

        return serviceChargeMapper.toRuleResponse(chargeRuleRepository.save(rule));
    }

    @Transactional(readOnly = true)
    public List<ChargeRuleResponse> getRules(Long buildingId) {
        requireManagedBuilding(buildingId);
        return chargeRuleRepository.findByBuildingIdOrderByIdAsc(buildingId).stream()
                .map(serviceChargeMapper::toRuleResponse)
                .toList();
    }

    @Transactional
    public ChargeRuleResponse setRuleActive(Long ruleId, boolean active) {
        ChargeRule rule = chargeRuleRepository.findById(ruleId)
                .orElseThrow(() -> new ResourceNotFoundException("Charge rule not found with ID: " + ruleId));
        requireManagedBuilding(rule.getBuilding().getId());
        rule.setActive(active);
        return serviceChargeMapper.toRuleResponse(chargeRuleRepository.save(rule));
    }

    @Transactional
    public void deleteRule(Long ruleId) {
        ChargeRule rule = chargeRuleRepository.findById(ruleId)
                .orElseThrow(() -> new ResourceNotFoundException("Charge rule not found with ID: " + ruleId));
        requireManagedBuilding(rule.getBuilding().getId());
        // Past bills keep their own copy of the rule name/amount, so deleting is safe.
        chargeRuleRepository.delete(rule);
    }

    // ------------------------------------------------------------------
    // Monthly generation
    // ------------------------------------------------------------------

    @Transactional
    public GenerationSummaryResponse generateCharges(GenerateChargesRequest request) {
        if (request.buildingId() == null) {
            throw new IllegalArgumentException("buildingId is required");
        }
        LocalDate billingMonth = parseMonth(request.month());
        Building building = requireManagedBuilding(request.buildingId());

        List<ChargeRule> rules = chargeRuleRepository.findByBuildingIdAndActiveTrueOrderByIdAsc(building.getId());
        if (rules.isEmpty()) {
            throw new IllegalArgumentException("No active charge rules are defined for building '" + building.getName() + "'. Add a rule first.");
        }

        List<Apartment> apartments = apartmentRepository.findByBuildingId(building.getId()).stream()
                .filter(a -> Boolean.TRUE.equals(a.getIsActive()))
                .toList();
        if (apartments.isEmpty()) {
            throw new IllegalArgumentException("Building '" + building.getName() + "' has no apartments to bill.");
        }

        // "Charge flat tenant" rules bill the occupant, "Charge flat owner" rules bill the
        // owner, and a rule flagged for both makes two separate bills.
        List<ChargeRule> occupantRules = rules.stream()
                .filter(rule -> !Boolean.FALSE.equals(rule.getApplyToTenant()))
                .toList();
        List<ChargeRule> ownerRules = rules.stream()
                .filter(rule -> Boolean.TRUE.equals(rule.getApplyToOwner()))
                .toList();

        // For shared-utility rules: total area of the flats that take part in the split.
        // Owner bills split over flats with a registered owner, occupant bills over every flat.
        Map<Long, BigDecimal> occupantShareBase = new HashMap<>();
        Map<Long, BigDecimal> ownerShareBase = new HashMap<>();
        for (ChargeRule rule : rules) {
            if (rule.getRuleType() != ChargeRuleType.SHARED_UTILITY) {
                continue;
            }
            occupantShareBase.put(rule.getId(), shareBase(rule, apartments, false));
            ownerShareBase.put(rule.getId(), shareBase(rule, apartments, true));
        }

        List<ServiceCharge> created = new ArrayList<>();
        int skipped = 0;
        BigDecimal totalBilled = BigDecimal.ZERO;

        for (Apartment apartment : apartments) {
            // Occupant bill: the tenant's bill. It is skipped when nobody but the owner lives
            // in the flat (owner-occupied or a tenancy that is not recorded yet), because a
            // tenant-flagged rule (e.g. rent) must never be charged to a flat owner.
            if (!ownerPaysOccupantBill(apartment)) {
                ServiceCharge occupantCharge = buildCharge(
                        apartment, billingMonth, ChargePayer.RESIDENT, occupantRules, occupantShareBase);
                if (occupantCharge == null) {
                    if (!occupantRules.isEmpty()) {
                        skipped++;
                    }
                } else if (serviceChargeRepository.existsByApartmentIdAndBillingMonthAndPayerType(
                        apartment.getId(), billingMonth, ChargePayer.RESIDENT)) {
                    // Re-running the same month never creates duplicates.
                    skipped++;
                } else {
                    created.add(serviceChargeRepository.save(occupantCharge));
                    totalBilled = totalBilled.add(occupantCharge.getTotalAmount());
                }
            }

            // Owner bill: the owner pays only for the flat they live in, never for a flat
            // they rent out to someone else. It is always a separate bill from the tenant's.
            if (!ownerLivesHere(apartment) || ownerRules.isEmpty()) {
                continue;
            }
            ServiceCharge ownerCharge = buildCharge(
                    apartment, billingMonth, ChargePayer.OWNER, ownerRules, ownerShareBase);
            if (ownerCharge == null) {
                continue;
            }
            if (serviceChargeRepository.existsByApartmentIdAndBillingMonthAndPayerType(
                    apartment.getId(), billingMonth, ChargePayer.OWNER)) {
                skipped++;
                continue;
            }
            created.add(serviceChargeRepository.save(ownerCharge));
            totalBilled = totalBilled.add(ownerCharge.getTotalAmount());
        }

        List<ServiceChargeResponse> responses = created.stream()
                .map(serviceChargeMapper::toChargeResponse)
                .toList();

        return new GenerationSummaryResponse(billingMonth, created.size(), skipped, totalBilled, responses);
    }

    // ------------------------------------------------------------------
    // Reading bills
    // ------------------------------------------------------------------

    @Transactional(readOnly = true)
    public List<ServiceChargeResponse> getCharges(Long buildingId, String month) {
        requireManagedBuilding(buildingId);
        List<ServiceCharge> list;
        if (month != null && !month.isBlank()) {
            list = serviceChargeRepository
                    .findByApartmentBuildingIdAndBillingMonthOrderByApartmentUnitNumberAsc(buildingId, parseMonth(month));
        } else {
            list = serviceChargeRepository
                    .findByApartmentBuildingIdOrderByBillingMonthDescApartmentUnitNumberAsc(buildingId);
        }
        return list.stream().map(serviceChargeMapper::toChargeResponse).toList();
    }

    @Transactional(readOnly = true)
    public List<ServiceChargeResponse> getMyCharges() {
        User user = authService.getLoggedUser();

        // A tenant sees the occupant bill of the flat they rent; an owner sees their
        // owner bills (and the occupant bill when they live in the flat themselves).
        Map<Long, ServiceCharge> visible = new LinkedHashMap<>();
        serviceChargeRepository.findByApartmentCurrentResidentIdOrderByBillingMonthDesc(user.getId())
                .forEach(charge -> visible.putIfAbsent(charge.getId(), charge));
        serviceChargeRepository.findByApartmentOwnerIdOrderByBillingMonthDesc(user.getId())
                .forEach(charge -> visible.putIfAbsent(charge.getId(), charge));

        return visible.values().stream()
                .filter(charge -> {
                    User billedUser = charge.getBilledUser();
                    return billedUser != null && Objects.equals(billedUser.getId(), user.getId());
                })
                .sorted(Comparator.comparing(ServiceCharge::getBillingMonth).reversed()
                        .thenComparing(charge -> charge.getApartment().getUnitNumber()))
                .map(serviceChargeMapper::toChargeResponse)
                .toList();
    }

    // ------------------------------------------------------------------
    // Helpers
    // ------------------------------------------------------------------

    private ServiceCharge buildCharge(
            Apartment apartment,
            LocalDate billingMonth,
            ChargePayer payerType,
            List<ChargeRule> rules,
            Map<Long, BigDecimal> shareBase) {
        ServiceCharge charge = new ServiceCharge();
        charge.setApartment(apartment);
        charge.setBillingMonth(billingMonth);
        charge.setPayerType(payerType);
        charge.setStatus(ServiceChargeStatus.PENDING);
        charge.setGeneratedAt(Instant.now());

        BigDecimal total = BigDecimal.ZERO;
        for (ChargeRule rule : rules) {
            if (!appliesTo(rule, apartment)) {
                continue;
            }
            BigDecimal amount = calculate(rule, apartment, shareBase.get(rule.getId()));

            ServiceChargeItem item = new ServiceChargeItem();
            item.setServiceCharge(charge);
            item.setRuleName(rule.getName());
            item.setRuleType(rule.getRuleType());
            item.setAmount(amount);
            charge.getItems().add(item);

            total = total.add(amount);
        }

        if (charge.getItems().isEmpty()) {
            return null;
        }
        charge.setTotalAmount(total);
        return charge;
    }

    /**
     * True when the flat is occupied by its owner, so an occupant bill would be payable by the
     * owner. Such bills are skipped: only "Charge flat owner" rules reach an owner. Vacant flats
     * keep their occupant bill because charging them is opted into with "charge vacant flats".
     */
    private boolean ownerPaysOccupantBill(Apartment apartment) {
        if (apartment.getOwner() == null || hasDistinctTenant(apartment)) {
            return false;
        }
        return apartment.getOccupancyStatus() != OccupancyStatus.VACANT;
    }

    /** True when the flat's registered owner is also the person living in it. */
    private boolean ownerLivesHere(Apartment apartment) {
        User owner = apartment.getOwner();
        User resident = apartment.getCurrentResident();
        return owner != null && resident != null && Objects.equals(owner.getId(), resident.getId());
    }

    /** True when a tenant (someone other than the flat owner) lives in the flat. */
    private boolean hasDistinctTenant(Apartment apartment) {
        User owner = apartment.getOwner();
        User resident = apartment.getCurrentResident();
        if (resident == null) {
            return false;
        }
        return owner == null || !Objects.equals(resident.getId(), owner.getId());
    }

    /** Total area of the flats that take part in a shared-utility split. */
    private BigDecimal shareBase(ChargeRule rule, List<Apartment> apartments, boolean ownerOnly) {
        return apartments.stream()
                .filter(a -> appliesTo(rule, a))
                .filter(a -> !ownerOnly || a.getOwner() != null)
                .map(Apartment::getSizeSqft)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private boolean appliesTo(ChargeRule rule, Apartment apartment) {
        return Boolean.TRUE.equals(rule.getApplyToVacant())
                || apartment.getOccupancyStatus() != OccupancyStatus.VACANT;
    }

    private BigDecimal calculate(ChargeRule rule, Apartment apartment, BigDecimal shareBase) {
        BigDecimal result = switch (rule.getRuleType()) {
            case FIXED -> rule.getAmount();
            case PER_SQFT -> rule.getAmount().multiply(apartment.getSizeSqft());
            case SHARED_UTILITY -> (shareBase == null || shareBase.signum() == 0)
                    ? BigDecimal.ZERO
                    : rule.getAmount().multiply(apartment.getSizeSqft())
                            .divide(shareBase, 10, RoundingMode.HALF_UP);
        };
        return result.setScale(MONEY_SCALE, RoundingMode.HALF_UP);
    }

    private LocalDate parseMonth(String month) {
        if (month == null || month.isBlank()) {
            throw new IllegalArgumentException("month is required in YYYY-MM format, e.g. 2026-12");
        }
        try {
            return YearMonth.parse(month.trim()).atDay(1);
        } catch (DateTimeParseException e) {
            throw new IllegalArgumentException("month must be in YYYY-MM format, e.g. 2026-12");
        }
    }

    private Building requireManagedBuilding(Long buildingId) {
        return directoryAccess.requireManagementAccess(directoryAccess.currentActor(), buildingId);
    }
}
