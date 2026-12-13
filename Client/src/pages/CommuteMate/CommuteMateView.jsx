import React, { useCallback, useContext, useEffect, useState } from 'react';
import { useOutletContext } from 'react-router-dom';
import { Car, Plus, Building2, Bell, MapPin, Clock, Users, Phone, EyeOff, RotateCcw, X, Play, Flag, CheckCircle2 } from 'lucide-react';
import { AuthContext } from '../../context/AuthContext';
import {
  getCommuteRides, getCommuteActivity, cancelCommuteRide, startCommuteRide, endCommuteRide, completeCommuteRide, cancelCommuteBooking, hideCommuteRide, restoreCommuteRide,
} from '../../services/api';
import PublishRideModal from '../../components/modals/PublishRideModal';
import BookSeatModal from '../../components/modals/BookSeatModal';
import { modalStyles } from '../../components/modals/CreateBuildingModal';
import { markCommuteSeen, readCommuteSeen, COMMUTEMATE_CHANGED } from '../../hooks/useCommuteMateBadge';
import { formatTime, formatRideDay, formatFare, formatDateTime } from './commuteShared';

/* =============================================================================
   CommuteMate: CommuteMateView (View layer)
   Residents offer a ride on any date or book a seat on a neighbour's ride.
   Managers see every ride of the building and can hide or restore one.
   ============================================================================= */

const STATUS_STYLE = {
  OPEN: { label: 'Seats available', tone: 'occupied' },
  FULL: { label: 'Full', tone: 'pending' },
  CLOSED: { label: 'Cancelled', tone: 'vacant' },
  HIDDEN: { label: 'Hidden', tone: 'vacant' },
};

export const CommuteMateView = () => {
  const { user } = useContext(AuthContext);
  const { selectedBuildingId } = useOutletContext();
  const isManager = user?.role === 'MANAGER' || user?.role === 'ADMIN';

  const [rides, setRides] = useState([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [showPublish, setShowPublish] = useState(false);
  const [booking, setBooking] = useState(null);
  const [busyId, setBusyId] = useState(null);
  const [activity, setActivity] = useState([]);
  const [since, setSince] = useState(null);
  // In-app confirmation: { title, message, confirmLabel, danger, withNote, action(note) }
  const [dialog, setDialog] = useState(null);
  const [dialogNote, setDialogNote] = useState('');

  const load = useCallback(async () => {
    if (!selectedBuildingId) {
      setRides([]);
      setLoading(false);
      return;
    }
    setLoading(true);
    setError('');
    try {
      setRides((await getCommuteRides(selectedBuildingId)) || []);
    } catch (err) {
      setError(err.message || 'Failed to load rides');
    } finally {
      setLoading(false);
    }
  }, [selectedBuildingId]);

  useEffect(() => {
    load();
  }, [load]);

  // Opening the page shows what is new since the last visit and clears the sidebar count
  useEffect(() => {
    if (!user?.id) return;
    setSince(readCommuteSeen(user.id));
    getCommuteActivity()
      .then((events) => setActivity((events || []).filter((e) => e.type !== 'NEW_RIDE').slice(0, 6)))
      .catch(() => setActivity([]))
      .finally(() => markCommuteSeen(user.id));
  }, [user?.id]);

  const afterChange = async () => {
    await load();
    getCommuteActivity()
      .then((events) => setActivity((events || []).filter((e) => e.type !== 'NEW_RIDE').slice(0, 6)))
      .catch(() => {});
    window.dispatchEvent(new Event(COMMUTEMATE_CHANGED));
  };

  const ask = (config) => {
    setDialogNote('');
    setDialog(config);
  };

  const run = async (id, action) => {
    setBusyId(id);
    setError('');
    try {
      await action();
      await afterChange();
    } catch (err) {
      setError(err.message || 'Action failed');
    } finally {
      setBusyId(null);
    }
  };

  const activityText = (e) => {
    switch (e.type) {
      case 'SEAT_BOOKED': return `A neighbour booked a seat on your ride ${e.label}`;
      case 'BOOKING_CANCELLED': return `A passenger cancelled their seat on your ride ${e.label}`;
      case 'RIDE_CANCELLED': return `The driver cancelled the ride you booked: ${e.label}`;
      case 'RIDE_AWAITING_CONFIRMATION': return `${e.label} reached the destination. Confirm it with Done.`;
      default: return e.label;
    }
  };

  if (!selectedBuildingId) {
    return (
      <div style={styles.empty}>
        <Building2 size={28} color="var(--text-muted)" />
        <p>{isManager ? 'Select a building to view its rides.' : 'You need to be assigned to a flat to use CommuteMate.'}</p>
      </div>
    );
  }

  const myRides = rides.filter((r) => r.ownedByMe);
  const myBookings = rides.filter((r) => r.bookedByMe && !r.ownedByMe);
  const available = rides.filter((r) => !r.ownedByMe && !r.bookedByMe);

  const isNew = (r) => !isManager && since !== null && !r.ownedByMe && new Date(r.createdAt).getTime() > since;

  const renderRide = (r) => {
    const started = !!r.startedAt;
    const ended = !!r.endedAt;
    const st = r.status === 'HIDDEN' ? STATUS_STYLE.HIDDEN
      : ended ? { label: 'Reached destination', tone: 'occupied' }
      : started ? { label: 'In progress', tone: 'rented' }
      : STATUS_STYLE[r.status] || STATUS_STYLE.OPEN;
    const busy = busyId === r.id;
    const inactive = r.status === 'CLOSED' || r.status === 'HIDDEN';
    return (
      <div key={r.id} style={{ ...styles.card, opacity: inactive ? 0.7 : 1 }}>
        <div style={styles.cardTop}>
          <span style={styles.dayLabel}>
            {isNew(r) && <span style={styles.newTag}>NEW</span>}
            <Clock size={14} /> {formatRideDay(r.rideDate)}, {formatTime(r.departureTime)}
          </span>
          <span style={{ ...styles.pill, ...tone(st.tone) }}>{st.label}</span>
        </div>

        <div style={styles.route}>
          <div style={styles.routeLine}><MapPin size={14} color="var(--status-occupied-text)" /> {r.pickup}</div>
          <div style={styles.routeLine}><MapPin size={14} color="var(--status-vacant-text)" /> {r.destination}</div>
        </div>

        <div style={styles.facts}>
          <span style={styles.fare}>{formatFare(r.fare)}</span>
          <span style={styles.seats}><Users size={14} /> {r.seatsLeft} of {r.totalSeats} seats left</span>
        </div>

        <div style={styles.carBox}>
          <span><Car size={14} /> {r.carNumber}</span>
          <span><Phone size={14} /> {r.driverPhone}</span>
        </div>

        <div style={styles.meta}>
          Driver: {r.ownedByMe ? 'You' : r.driverName}{r.driverUnit ? ` · Flat ${r.driverUnit}` : ''}
        </div>

        {started && !ended && (
          <div style={styles.progress}>
            <Play size={13} /> Ride started at {formatDateTime(r.startedAt)}
          </div>
        )}
        {ended && (
          <div style={styles.reached}>
            <Flag size={13} /> Reached destination at {formatDateTime(r.endedAt)}
            {isManager ? '. Confirm the trip with Done.' : ', waiting for manager to confirm'}
          </div>
        )}

        {r.status === 'HIDDEN' && r.moderationNote && <div style={styles.note}>Hidden by management: {r.moderationNote}</div>}

        {r.passengers && (
          <div style={styles.passengers}>
            <div style={styles.passengerTitle}>Passengers ({r.passengers.length})</div>
            {r.passengers.length === 0 ? (
              <div style={styles.muted}>No seats booked yet.</div>
            ) : (
              r.passengers.map((p) => (
                <div key={p.id} style={styles.passenger}>
                  <span style={{ fontWeight: 600 }}>{p.riderName}</span>
                  {p.riderUnit && <span style={styles.muted}>Flat {p.riderUnit}</span>}
                  <a href={`tel:${p.phone}`} style={styles.phoneLink}><Phone size={13} /> {p.phone}</a>
                </div>
              ))
            )}
          </div>
        )}

        <div style={styles.actions}>
          {!isManager && !r.ownedByMe && !r.bookedByMe && r.bookable && (
            <button style={styles.primaryBtn} onClick={() => setBooking(r)}>Book a Seat</button>
          )}
          {!isManager && r.bookedByMe && (
            <>
              <span style={styles.bookedTag}>{ended ? 'Trip finished' : started ? 'You are on this ride' : 'You booked a seat'}</span>
              {!started && r.status !== 'CLOSED' && r.status !== 'HIDDEN' && (
                <button style={styles.secondaryBtn} disabled={busy}
                  onClick={() => ask({
                    title: 'Cancel your seat?',
                    message: `Your seat on the ride to ${r.destination} will be released for other residents.`,
                    confirmLabel: 'Cancel My Seat',
                    danger: true,
                    action: () => run(r.id, () => cancelCommuteBooking(r.id)),
                  })}>
                  Cancel My Seat
                </button>
              )}
            </>
          )}
          {!isManager && r.ownedByMe && r.startable && (
            <button style={styles.primaryBtn} disabled={busy}
              onClick={() => ask({
                title: 'Start this ride?',
                message: 'Booking and cancelling will stop. Mark the ride as ended when you reach the destination.',
                confirmLabel: 'Start Ride',
                action: () => run(r.id, () => startCommuteRide(r.id)),
              })}>
              <Play size={14} /> Start Ride
            </button>
          )}
          {!isManager && r.ownedByMe && started && !ended && r.status !== 'HIDDEN' && (
            <button style={styles.primaryBtn} disabled={busy}
              onClick={() => ask({
                title: 'Reached the destination?',
                message: `The ride to ${r.destination} will be marked as ended. The building manager will then confirm the trip.`,
                confirmLabel: 'End Ride',
                action: () => run(r.id, () => endCommuteRide(r.id)),
              })}>
              <Flag size={14} /> End Ride
            </button>
          )}
          {!isManager && r.ownedByMe && !started && (r.status === 'OPEN' || r.status === 'FULL') && (
            <button style={styles.dangerBtn} disabled={busy}
              onClick={() => ask({
                title: 'Cancel this ride?',
                message: 'Passengers who booked a seat will be notified that the ride is cancelled.',
                confirmLabel: 'Cancel Ride',
                danger: true,
                action: () => run(r.id, () => cancelCommuteRide(r.id)),
              })}>
              Cancel Ride
            </button>
          )}
          {isManager && ended && r.status !== 'HIDDEN' && (
            <button style={styles.primaryBtn} disabled={busy}
              onClick={() => ask({
                title: 'Confirm this trip?',
                message: `${r.driverName}'s ride ${r.pickup} to ${r.destination} reached the destination. Once confirmed, the ride and all its notifications are removed from CommuteMate for everyone.`,
                confirmLabel: 'Done',
                action: () => run(r.id, () => completeCommuteRide(r.id)),
              })}>
              <CheckCircle2 size={14} /> Done
            </button>
          )}
          {isManager && !ended && r.status !== 'HIDDEN' && (
            <button style={styles.secondaryBtn} disabled={busy}
              onClick={() => ask({
                title: 'Hide this ride?',
                message: `${r.pickup} to ${r.destination}, ${formatRideDay(r.rideDate)} at ${formatTime(r.departureTime)}. Residents will no longer see it. The driver will see your reason.`,
                confirmLabel: 'Hide Ride',
                danger: true,
                withNote: true,
                action: (note) => run(r.id, () => hideCommuteRide(r.id, note)),
              })}>
              <EyeOff size={14} /> Hide
            </button>
          )}
          {isManager && r.status === 'HIDDEN' && (
            <button style={styles.secondaryBtn} disabled={busy} onClick={() => run(r.id, () => restoreCommuteRide(r.id))}>
              <RotateCcw size={14} /> Restore
            </button>
          )}
        </div>
      </div>
    );
  };

  const section = (title, list, emptyText) => (
    <div style={styles.section}>
      <h2 style={styles.sectionTitle}>{title} <span style={styles.count}>{list.length}</span></h2>
      {list.length === 0 ? (
        <div style={styles.sectionEmpty}>{emptyText}</div>
      ) : (
        <div style={styles.grid}>{list.map(renderRide)}</div>
      )}
    </div>
  );

  return (
    <div style={styles.container}>
      <div style={styles.pageHeader}>
        <div>
          <h1 style={styles.pageTitle}>CommuteMate</h1>
          <p style={styles.pageSubtitle}>
            {isManager
              ? 'Residents share rides to the same destinations. You can see every ride and hide inappropriate ones.'
              : 'Going the same way as a neighbour? Offer seats in your car on any date, or book a seat with your phone number.'}
          </p>
        </div>
        {!isManager && (
          <button onClick={() => setShowPublish(true)} style={styles.primaryBtn}>
            <Plus size={16} /> Offer a Ride
          </button>
        )}
      </div>

      {activity.length > 0 && (
        <div style={styles.activityBox}>
          <div style={styles.activityTitle}><Bell size={15} /> {isManager ? 'Trips to confirm' : 'Recent activity'}</div>
          {activity.map((e, i) => (
            <div key={`${e.type}-${e.rideId}-${i}`} style={styles.activityItem}>
              {since !== null && new Date(e.at).getTime() > since && <span style={styles.newTag}>NEW</span>}
              <span style={{ flex: 1 }}>{activityText(e)}</span>
              <span style={styles.activityDate}>{formatDateTime(e.at)}</span>
            </div>
          ))}
        </div>
      )}

      {error && <div style={styles.error}>{error}</div>}

      {loading ? (
        <div style={styles.loading}>Loading rides...</div>
      ) : isManager ? (
        section('Upcoming rides', rides, 'No upcoming rides have been posted.')
      ) : (
        <>
          {section('Available rides', available, 'No rides from your neighbours right now. You will see a notification when someone posts one.')}
          {myBookings.length > 0 && section('Rides you booked', myBookings, '')}
          {myRides.length > 0 && section('Your rides', myRides, '')}
        </>
      )}

      {showPublish && <PublishRideModal buildingId={selectedBuildingId} onClose={() => setShowPublish(false)} onSaved={afterChange} />}
      {dialog && (
        <div style={modalStyles.overlay}>
          <div style={modalStyles.card}>
            <div style={modalStyles.header}>
              <h3 style={{ fontSize: '17px', fontWeight: 600 }}>{dialog.title}</h3>
              <button onClick={() => setDialog(null)} style={modalStyles.closeBtn}><X size={18} /></button>
            </div>
            <p style={styles.dialogText}>{dialog.message}</p>
            {dialog.withNote && (
              <div style={{ ...modalStyles.formGroup, marginTop: '12px' }}>
                <label style={modalStyles.label}>Reason (optional)</label>
                <textarea rows={3} maxLength={255} autoFocus value={dialogNote} onChange={(e) => setDialogNote(e.target.value)}
                  placeholder="e.g. Duplicate post, wrong information" style={{ ...modalStyles.input, resize: 'vertical' }} />
              </div>
            )}
            <div style={modalStyles.footer}>
              <button type="button" onClick={() => setDialog(null)} style={modalStyles.cancelBtn}>Go Back</button>
              <button type="button"
                onClick={() => { const d = dialog; setDialog(null); d.action(dialogNote.trim()); }}
                style={dialog.danger ? { ...modalStyles.submitBtn, backgroundColor: 'var(--status-vacant-text)' } : modalStyles.submitBtn}>
                {dialog.confirmLabel}
              </button>
            </div>
          </div>
        </div>
      )}
      {booking && <BookSeatModal ride={booking} onClose={() => setBooking(null)} onSaved={afterChange} />}
    </div>
  );
};

const tone = (t) => ({
  color: `var(--status-${t}-text)`,
  backgroundColor: `var(--status-${t}-bg)`,
  border: `1px solid var(--status-${t}-border)`,
});

const btn = {
  display: 'inline-flex', alignItems: 'center', gap: '6px', padding: '8px 14px', borderRadius: '8px', fontWeight: 600, fontSize: '13px',
};

const styles = {
  container: { display: 'flex', flexDirection: 'column', gap: '18px' },
  pageHeader: { display: 'flex', alignItems: 'center', justifyContent: 'space-between', flexWrap: 'wrap', gap: '12px' },
  pageTitle: { fontSize: '22px', fontWeight: 700, letterSpacing: '-0.02em' },
  pageSubtitle: { fontSize: '13px', color: 'var(--text-secondary)', marginTop: '4px', maxWidth: '680px' },
  primaryBtn: { ...btn, backgroundColor: 'var(--brand-primary)', color: '#FFFFFF' },
  secondaryBtn: { ...btn, color: 'var(--text-secondary)', border: '1px solid var(--border-strong)', backgroundColor: 'var(--bg-surface)' },
  dangerBtn: {
    ...btn, color: 'var(--status-vacant-text)', border: '1px solid var(--status-vacant-border)', backgroundColor: 'var(--status-vacant-bg)',
  },
  section: { display: 'flex', flexDirection: 'column', gap: '10px' },
  sectionTitle: { display: 'flex', alignItems: 'center', gap: '8px', fontSize: '15px', fontWeight: 600 },
  count: {
    padding: '1px 8px', borderRadius: '999px', fontSize: '12px', fontWeight: 600, color: 'var(--text-secondary)',
    backgroundColor: 'var(--bg-subtle)',
  },
  sectionEmpty: {
    padding: '28px 20px', textAlign: 'center', fontSize: '13.5px', color: 'var(--text-secondary)',
    border: '1px dashed var(--border-strong)', borderRadius: '10px', backgroundColor: 'var(--bg-surface)',
  },
  grid: { display: 'grid', gridTemplateColumns: 'repeat(auto-fill, minmax(290px, 1fr))', gap: '14px' },
  card: {
    display: 'flex', flexDirection: 'column', gap: '10px', padding: '18px', borderRadius: '10px',
    border: '1px solid var(--border-hairline)', backgroundColor: 'var(--bg-surface)',
  },
  cardTop: { display: 'flex', alignItems: 'center', justifyContent: 'space-between', gap: '8px' },
  dayLabel: { display: 'inline-flex', alignItems: 'center', gap: '6px', fontSize: '13px', fontWeight: 600, color: 'var(--brand-primary)' },
  pill: { padding: '2px 9px', borderRadius: '999px', fontSize: '11.5px', fontWeight: 600, whiteSpace: 'nowrap' },
  route: { display: 'flex', flexDirection: 'column', gap: '4px' },
  routeLine: { display: 'flex', alignItems: 'center', gap: '6px', fontSize: '15px', fontWeight: 600, color: 'var(--text-primary)' },
  facts: { display: 'flex', alignItems: 'center', justifyContent: 'space-between', gap: '8px', flexWrap: 'wrap' },
  fare: { fontSize: '16px', fontWeight: 700 },
  seats: { display: 'inline-flex', alignItems: 'center', gap: '5px', fontSize: '13px', color: 'var(--text-secondary)' },
  carBox: {
    display: 'flex', justifyContent: 'space-between', gap: '8px', flexWrap: 'wrap', padding: '8px 10px', borderRadius: '8px',
    fontSize: '13px', color: 'var(--text-secondary)', backgroundColor: 'var(--bg-subtle)',
  },
  meta: { fontSize: '12px', color: 'var(--text-muted)' },
  note: { fontSize: '12.5px', color: 'var(--status-vacant-text)' },
  passengers: { display: 'flex', flexDirection: 'column', gap: '4px', paddingTop: '8px', borderTop: '1px solid var(--border-hairline)' },
  passengerTitle: { fontSize: '12.5px', fontWeight: 600, color: 'var(--text-secondary)' },
  passenger: { display: 'flex', alignItems: 'center', gap: '8px', fontSize: '13px', flexWrap: 'wrap' },
  phoneLink: { display: 'inline-flex', alignItems: 'center', gap: '4px', marginLeft: 'auto', color: 'var(--brand-primary)', fontWeight: 600 },
  muted: { fontSize: '12.5px', color: 'var(--text-muted)' },
  actions: { display: 'flex', alignItems: 'center', gap: '8px', flexWrap: 'wrap', marginTop: 'auto' },
  progress: {
    display: 'flex', alignItems: 'center', gap: '6px', padding: '7px 10px', borderRadius: '8px', fontSize: '12.5px', fontWeight: 600,
    color: 'var(--status-rented-text)', backgroundColor: 'var(--status-rented-bg)', border: '1px solid var(--status-rented-border)',
  },
  reached: {
    display: 'flex', alignItems: 'center', gap: '6px', padding: '7px 10px', borderRadius: '8px', fontSize: '12.5px', fontWeight: 600,
    color: 'var(--status-occupied-text)', backgroundColor: 'var(--status-occupied-bg)', border: '1px solid var(--status-occupied-border)',
  },
  bookedTag: { fontSize: '13px', fontWeight: 600, color: 'var(--status-occupied-text)' },
  activityBox: {
    display: 'flex', flexDirection: 'column', gap: '2px', padding: '12px 14px', borderRadius: '10px',
    border: '1px solid var(--border-hairline)', backgroundColor: 'var(--bg-surface)',
  },
  activityTitle: { display: 'flex', alignItems: 'center', gap: '6px', fontWeight: 600, fontSize: '14px', marginBottom: '4px' },
  activityItem: {
    display: 'flex', alignItems: 'center', gap: '8px', padding: '7px 4px', fontSize: '13px',
    color: 'var(--text-secondary)', borderTop: '1px solid var(--border-hairline)',
  },
  activityDate: { fontSize: '12px', color: 'var(--text-muted)', whiteSpace: 'nowrap' },
  newTag: {
    padding: '1px 7px', borderRadius: '999px', fontSize: '10.5px', fontWeight: 700, letterSpacing: '0.05em',
    color: '#FFFFFF', backgroundColor: 'var(--status-vacant-text)',
  },
  error: {
    padding: '10px 14px', borderRadius: '8px', fontSize: '13px', color: 'var(--status-vacant-text)',
    backgroundColor: 'var(--status-vacant-bg)', border: '1px solid var(--status-vacant-border)',
  },
  empty: {
    display: 'flex', flexDirection: 'column', alignItems: 'center', gap: '12px', padding: '48px 20px', fontSize: '14px',
    color: 'var(--text-secondary)', backgroundColor: 'var(--bg-surface)', border: '1px dashed var(--border-strong)', borderRadius: '10px',
  },
  dialogText: { fontSize: '13.5px', color: 'var(--text-secondary)', lineHeight: 1.5 },
  loading: { padding: '40px', textAlign: 'center', color: 'var(--text-muted)', fontSize: '14px' },
};

export default CommuteMateView;
