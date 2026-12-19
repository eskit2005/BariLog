package com.barilog.repositories;

import com.barilog.entities.VendorAttachmentBlob;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface VendorAttachmentBlobRepository extends JpaRepository<VendorAttachmentBlob, Long> {
}
