package com.barilog.repositories;

import com.barilog.entities.VendorInvoice;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface VendorInvoiceRepository extends JpaRepository<VendorInvoice, Long> {

    List<VendorInvoice> findByBuildingIdOrderByInvoiceDateDescIdDesc(Long buildingId);

    List<VendorInvoice> findByVendorIdOrderByInvoiceDateDescIdDesc(Long vendorId);

    boolean existsByBuildingIdAndInvoiceNumberIgnoreCase(Long buildingId, String invoiceNumber);

    boolean existsByBuildingIdAndInvoiceNumberIgnoreCaseAndIdNot(Long buildingId, String invoiceNumber, Long id);
}
