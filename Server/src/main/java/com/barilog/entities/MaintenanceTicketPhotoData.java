package com.barilog.entities;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

/** The photo's bytes, stored separately so ticket lists stay light. */
@Getter
@Setter
@Entity
@Table(name = "maintenance_ticket_photo_data")
public class MaintenanceTicketPhotoData {

    @Id
    @Column(name = "photo_id")
    private Long photoId;

    @Column(name = "data", nullable = false, columnDefinition = "BLOB")
    private byte[] data;
}
