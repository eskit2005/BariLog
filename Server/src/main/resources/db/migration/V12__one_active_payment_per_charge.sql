-- A bill has at most one active payment: either a slip waiting for the manager or a
-- verified payment. Two simultaneous payments for the same bill cannot both succeed,
-- so a bill can never be paid twice.
CREATE UNIQUE INDEX IF NOT EXISTS uq_active_payment_per_charge
    ON bill_payments(service_charge_id)
    WHERE status IN ('PENDING_VERIFICATION', 'VERIFIED');
