package com.barilog.entities;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

/**
 * Binary payload for {@link VendorAttachment}, kept in a separate table so listing queries stay light.
 */
@Getter
@Setter
@Entity
@Table(name = "vendor_attachment_blobs")
public class VendorAttachmentBlob {

    @Id
    @Column(name = "attachment_id")
    private Long attachmentId;

    @Column(name = "data", nullable = false, columnDefinition = "BLOB")
    private byte[] data;
}
