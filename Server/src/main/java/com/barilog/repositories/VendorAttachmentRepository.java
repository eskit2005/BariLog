package com.barilog.repositories;

import com.barilog.entities.VendorAttachment;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface VendorAttachmentRepository extends JpaRepository<VendorAttachment, Long> {
}
