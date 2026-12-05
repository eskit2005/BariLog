package com.barilog.mappers;

import com.barilog.dtos.response.BillPaymentResponse;
import com.barilog.dtos.response.ChargeRuleResponse;
import com.barilog.dtos.response.ServiceChargeItemResponse;
import com.barilog.dtos.response.ServiceChargeResponse;
import com.barilog.entities.BillPayment;
import com.barilog.entities.ChargeRule;
import com.barilog.entities.ServiceCharge;
import com.barilog.entities.ServiceChargeItem;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

@Mapper(componentModel = "spring")
public interface ServiceChargeMapper {

    @Mapping(source = "building.id", target = "buildingId")
    ChargeRuleResponse toRuleResponse(ChargeRule rule);

    @Mapping(target = "invoiceNumber", expression = "java(formatInvoiceNumber(charge))")
    @Mapping(source = "apartment.id", target = "apartmentId")
    @Mapping(source = "apartment.unitNumber", target = "unitNumber")
    @Mapping(source = "apartment.building.id", target = "buildingId")
    ServiceChargeResponse toChargeResponse(ServiceCharge charge);

    ServiceChargeItemResponse toItemResponse(ServiceChargeItem item);

    @Mapping(source = "serviceCharge.id", target = "serviceChargeId")
    @Mapping(target = "invoiceNumber", expression = "java(formatInvoiceNumber(payment.getServiceCharge()))")
    @Mapping(source = "serviceCharge.apartment.unitNumber", target = "unitNumber")
    @Mapping(source = "serviceCharge.apartment.building.id", target = "buildingId")
    @Mapping(source = "serviceCharge.billingMonth", target = "billingMonth")
    @Mapping(target = "hasSlip", expression = "java(payment.getSlipFileName() != null && !payment.getSlipFileName().isBlank())")
    @Mapping(source = "paidBy.name", target = "paidByName")
    @Mapping(source = "verifiedBy.name", target = "verifiedByName")
    BillPaymentResponse toPaymentResponse(BillPayment payment);

    default String formatInvoiceNumber(ServiceCharge charge) {
        if (charge == null || charge.getId() == null || charge.getBillingMonth() == null) {
            return null;
        }
        return String.format("INV-%04d%02d-%06d",
                charge.getBillingMonth().getYear(),
                charge.getBillingMonth().getMonthValue(),
                charge.getId());
    }
}
