package com.barilog.entities;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
@Entity
@Table(name = "bill_payment_slips")
public class BillPaymentSlip {

    @Id
    @Column(name = "payment_id")
    private Long paymentId;

    @Column(name = "data", nullable = false, columnDefinition = "BLOB")
    private byte[] data;
}
