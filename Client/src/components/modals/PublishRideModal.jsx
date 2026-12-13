import React, { useState } from 'react';
import { X, Car } from 'lucide-react';
import { postCommuteRide } from '../../services/api';
import { modalStyles } from './CreateBuildingModal';
import { PHONE_PATTERN, PHONE_HINT, todayIso } from '../../pages/CommuteMate/commuteShared';

/* =============================================================================
   CommuteMate: PublishRideModal (View layer)
   A resident offers seats in their car on a date and time they choose.
   ============================================================================= */

export const PublishRideModal = ({ buildingId, onClose, onSaved }) => {
  const [form, setForm] = useState({
    pickup: '', destination: '', rideDate: '', departureTime: '08:00', totalSeats: '3', fare: '', carNumber: '', driverPhone: '',
  });
  const [saving, setSaving] = useState(false);
  const [error, setError] = useState('');
  const set = (key) => (e) => setForm({ ...form, [key]: e.target.value });

  const submit = async (e) => {
    e.preventDefault();
    setError('');
    if (new Date(`${form.rideDate}T${form.departureTime}`) <= new Date()) {
      setError('Choose a date and time in the future.');
      return;
    }
    setSaving(true);
    try {
      await postCommuteRide({
        buildingId: Number(buildingId),
        pickup: form.pickup,
        destination: form.destination,
        rideDate: form.rideDate,
        departureTime: form.departureTime,
        totalSeats: Number(form.totalSeats),
        fare: Number(form.fare),
        carNumber: form.carNumber,
        driverPhone: form.driverPhone.trim(),
      });
      onSaved();
      onClose();
    } catch (err) {
      setError(err.message || 'Could not post the ride');
    } finally {
      setSaving(false);
    }
  };

  return (
    <div style={modalStyles.overlay}>
      <div style={{ ...modalStyles.card, maxHeight: '90vh', overflowY: 'auto' }}>
        <div style={modalStyles.header}>
          <h3 style={{ fontSize: '17px', fontWeight: 600, display: 'flex', alignItems: 'center', gap: '8px' }}>
            <Car size={18} /> Offer a Ride
          </h3>
          <button onClick={onClose} style={modalStyles.closeBtn}><X size={18} /></button>
        </div>

        {error && <div style={modalStyles.error}>{error}</div>}

        <form onSubmit={submit} style={modalStyles.form}>
          <div style={styles.row}>
            <div style={modalStyles.formGroup}>
              <label style={modalStyles.label}>Pickup Location</label>
              <input required maxLength={150} value={form.pickup} onChange={set('pickup')} placeholder="e.g. Building gate" style={modalStyles.input} />
            </div>
            <div style={modalStyles.formGroup}>
              <label style={modalStyles.label}>Destination</label>
              <input required maxLength={150} value={form.destination} onChange={set('destination')} placeholder="e.g. BRAC University" style={modalStyles.input} />
            </div>
          </div>
          <div style={styles.row}>
            <div style={modalStyles.formGroup}>
              <label style={modalStyles.label}>Date</label>
              <input type="date" required min={todayIso()} value={form.rideDate} onChange={set('rideDate')}
                onClick={(e) => e.currentTarget.showPicker?.()} style={modalStyles.input} />
            </div>
            <div style={modalStyles.formGroup}>
              <label style={modalStyles.label}>Departure Time</label>
              <input type="time" required value={form.departureTime} onChange={set('departureTime')} style={modalStyles.input} />
            </div>
          </div>
          <div style={modalStyles.formGroup}>
              <label style={modalStyles.label}>Seats Available</label>
              <select required value={form.totalSeats} onChange={set('totalSeats')} style={modalStyles.input}>
                {[1, 2, 3, 4, 5, 6].map((n) => <option key={n} value={n}>{n} {n === 1 ? 'seat' : 'seats'}</option>)}
              </select>
          </div>
          <div style={modalStyles.formGroup}>
            <label style={modalStyles.label}>Fare per Person (BDT, 0 if free)</label>
            <input type="number" required min="0" step="1" value={form.fare} onChange={set('fare')} placeholder="e.g. 100" style={modalStyles.input} />
          </div>
          <div style={styles.row}>
            <div style={modalStyles.formGroup}>
              <label style={modalStyles.label}>Car Number</label>
              <input required maxLength={30} value={form.carNumber} onChange={set('carNumber')} placeholder="e.g. Dhaka Metro GA 12-3456" style={modalStyles.input} />
            </div>
            <div style={modalStyles.formGroup}>
              <label style={modalStyles.label}>Your Phone Number</label>
              <input type="tel" required pattern={PHONE_PATTERN} title={PHONE_HINT} value={form.driverPhone} onChange={set('driverPhone')} placeholder="01XXXXXXXXX" style={modalStyles.input} />
            </div>
          </div>

          <div style={modalStyles.footer}>
            <button type="button" onClick={onClose} style={modalStyles.cancelBtn}>Cancel</button>
            <button type="submit" disabled={saving} style={modalStyles.submitBtn}>{saving ? 'Posting...' : 'Post Ride'}</button>
          </div>
        </form>
      </div>
    </div>
  );
};

const styles = {
  row: { display: 'grid', gridTemplateColumns: '1fr 1fr', gap: '12px' },
};

export default PublishRideModal;
