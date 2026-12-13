import React, { useState } from 'react';
import { X } from 'lucide-react';
import { bookCommuteSeat } from '../../services/api';
import { modalStyles } from './CreateBuildingModal';
import { PHONE_PATTERN, PHONE_HINT, formatTime, formatRideDay, formatFare } from '../../pages/CommuteMate/commuteShared';

/* =============================================================================
   CommuteMate: BookSeatModal (View layer)
   A resident books one seat on a ride with their phone number.
   ============================================================================= */

export const BookSeatModal = ({ ride, onClose, onSaved }) => {
  const [phone, setPhone] = useState('');
  const [saving, setSaving] = useState(false);
  const [error, setError] = useState('');

  const submit = async (e) => {
    e.preventDefault();
    setError('');
    setSaving(true);
    try {
      await bookCommuteSeat(ride.id, phone.trim());
      onSaved();
      onClose();
    } catch (err) {
      setError(err.message || 'Could not book the seat');
    } finally {
      setSaving(false);
    }
  };

  return (
    <div style={modalStyles.overlay}>
      <div style={modalStyles.card}>
        <div style={modalStyles.header}>
          <h3 style={{ fontSize: '17px', fontWeight: 600 }}>Book a Seat</h3>
          <button onClick={onClose} style={modalStyles.closeBtn}><X size={18} /></button>
        </div>

        <div style={styles.summary}>
          <div style={styles.route}>{ride.pickup} → {ride.destination}</div>
          <div>{formatRideDay(ride.rideDate)} at {formatTime(ride.departureTime)} · {formatFare(ride.fare)}</div>
          <div>{ride.seatsLeft} of {ride.totalSeats} seats left</div>
        </div>

        {error && <div style={modalStyles.error}>{error}</div>}

        <form onSubmit={submit} style={modalStyles.form}>
          <div style={modalStyles.formGroup}>
            <label style={modalStyles.label}>Your Phone Number</label>
            <input type="tel" required autoFocus pattern={PHONE_PATTERN} title={PHONE_HINT} value={phone}
              onChange={(e) => setPhone(e.target.value)} placeholder="01XXXXXXXXX" style={modalStyles.input} />
            <span style={styles.hint}>Only the driver can see your number.</span>
          </div>
          <div style={modalStyles.footer}>
            <button type="button" onClick={onClose} style={modalStyles.cancelBtn}>Cancel</button>
            <button type="submit" disabled={saving} style={modalStyles.submitBtn}>{saving ? 'Booking...' : 'Book 1 Seat'}</button>
          </div>
        </form>
      </div>
    </div>
  );
};

const styles = {
  summary: {
    display: 'flex', flexDirection: 'column', gap: '3px', margin: '0 0 12px', padding: '12px', borderRadius: '8px',
    fontSize: '13px', color: 'var(--text-secondary)', backgroundColor: 'var(--bg-subtle)',
  },
  route: { fontSize: '15px', fontWeight: 600, color: 'var(--text-primary)' },
  hint: { fontSize: '12px', color: 'var(--text-muted)' },
};

export default BookSeatModal;
