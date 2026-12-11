package com.barilog.entities;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

/** The uploaded file's bytes, stored separately so document lists stay light. */
@Getter
@Setter
@Entity
@Table(name = "document_files")
public class DocumentFile {

    @Id
    @Column(name = "document_id")
    private Long documentId;

    @Column(name = "data", nullable = false, columnDefinition = "BLOB")
    private byte[] data;
}
