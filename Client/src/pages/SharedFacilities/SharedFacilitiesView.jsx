import React, { useCallback, useContext, useEffect, useMemo, useState } from 'react';
import {
  Calendar,
  Plus,
  X,
  Clock,
  Users,
  MapPin,
  Edit3,
  Power,
  CheckCircle2,
} from 'lucide-react';
import { AuthContext } from '../../context/AuthContext';
import {
  getBuildings,
  getFacilities,
  createFacility,
  updateFacility,
  setFacilityActive,
  getFacilityAvailability,
  getFacilityBookings,
  createFacilityBooking,
  decideFacilityBooking,
  cancelFacilityBooking,
} from '../../services/api';
import { modalStyles } from '../../components/modals/CreateBuildingModal';

/* =============================================================================
   Shared Facility Booking (Feature 13): residents browse building facilities,
   read the slot availability calendar and book a slot (instant or manager
   approval). Managers maintain facilities, approve/reject requests and cancel
   bookings. Double bookings are blocked on the server and in the database.
   ============================================================================= */

const FACILITY_TYPES = {
  ROOFTOP_GARDEN: 'Rooftop Garden',
  COMMUNITY_HALL: 'Community Hall',
  BBQ_PATIO: 'BBQ Patio',
  GUEST_PARKING: 'Guest Parking Slot',
  OTHER: 'Other',
};

const BOOKING_STATUS = {
  PENDING_APPROVAL: { label: 'Pending Approval', tone: 'amber' },
  APPROVED: { label: 'Approved', tone: 'green' },
  REJECTED: { label: 'Rejected', tone: 'red' },
  CANCELLED: { label: 'Cancelled', tone: 'neutral' },
};

const pad = (n) => String(n).padStart(2, '0');
const formatLocalDate = (d) => `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())}`;
const parseDate = (value) => {
  const [y, m, d] = value.split('-').map(Number);
  return new Date(y, m - 1, d);
};
const formatShortDate = (value) => {
  if (!value) return '—';
  return parseDate(value).toLocaleDateString('en-GB', { day: '2-digit', month: 'short', year: 'numeric' });
};
const formatMoney = (value) => `BDT ${Number(value || 0).toFixed(2)}`;
const formatDateTime = (value) => {
  if (!value) return '—';
  return new Date(value).toLocaleString('en-GB', { day: '2-digit', month: 'short', year: 'numeric', hour: '2-digit', minute: '2-digit' });
};

const Pill = ({ tone = 'neutral', children }) => {
  const tones = {
    green: { color: 'var(--status-occupied-text)', bg: 'var(--status-occupied-bg)', border: 'var(--status-occupied-border)' },
    blue: { color: 'var(--status-rented-text)', bg: 'var(--status-rented-bg)', border: 'var(--status-rented-border)' },
    amber: { color: 'var(--status-pending-text)', bg: 'var(--status-pending-bg)', border: 'var(--status-pending-border)' },
    red: { color: 'var(--status-vacant-text)', bg: 'var(--status-vacant-bg)', border: 'var(--status-vacant-border)' },
    neutral: { color: 'var(--text-secondary)', bg: 'var(--bg-subtle)', border: 'var(--border-hairline)' },
  };
  const t = tones[tone] || tones.neutral;
  return <span style={{ ...styles.pill, color: t.color, backgroundColor: t.bg, borderColor: t.border }}>{children}</span>;
};

/* ----------------------------- Facility modal (manager) ----------------------------- */

const FacilityModal = ({ buildings, defaultBuildingId, facility, onClose, onSaved }) => {
  const editing = Boolean(facility);
  const [form, setForm] = useState({
    buildingId: facility?.buildingId ?? defaultBuildingId ?? '',
    name: facility?.name ?? '',
    facilityType: facility?.facilityType ?? 'COMMUNITY_HALL',
    description: facility?.description ?? '',
    capacity: facility?.capacity ?? 20,
    cleaningFee: facility?.cleaningFee ?? 0,
    requiresApproval: facility?.requiresApproval ?? true,
    maxWeekendBookingsPerMonth: facility?.maxWeekendBookingsPerMonth ?? 1,
    active: facility?.active ?? true,
  });
  const [saving, setSaving] = useState(false);
  const [error, setError] = useState('');
  const set = (k) => (e) => setForm({ ...form, [k]: e.target.value });

  const submit = async (e) => {
    e.preventDefault();
    setError('');
    if (!editing && !form.buildingId) {
      setError('Choose a building.');
      return;
    }
    if (!form.name.trim()) {
      setError('Facility name is required.');
      return;
    }
    setSaving(true);
    try {
      const payload = {
        buildingId: editing ? facility.buildingId : Number(form.buildingId),
        name: form.name.trim(),
        facilityType: form.facilityType,
        description: form.description,
        capacity: Number(form.capacity),
        cleaningFee: Number(form.cleaningFee),
        requiresApproval: Boolean(form.requiresApproval),
        maxWeekendBookingsPerMonth: Number(form.maxWeekendBookingsPerMonth),
        active: Boolean(form.active),
      };
      if (editing) {
        await updateFacility(facility.id, payload);
      } else {
        await createFacility(payload);
      }
      onSaved();
      onClose();
    } catch (err) {
      setError(err.message || 'Could not save the facility.');
    } finally {
      setSaving(false);
    }
  };

  return (
    <div style={modalStyles.overlay}>
      <div style={{ ...modalStyles.card, maxHeight: '90vh', overflowY: 'auto' }}>
        <div style={modalStyles.header}>
          <div style={{ display: 'flex', alignItems: 'center', gap: '8px' }}>
            <Calendar size={20} color="var(--brand-primary)" />
            <h3 style={{ fontSize: '17px', fontWeight: 600 }}>{editing ? 'Edit Facility' : 'Add Shared Facility'}</h3>
          </div>
          <button onClick={onClose} style={modalStyles.closeBtn}><X size={18} /></button>
        </div>

        {error && <div style={modalStyles.error}>{error}</div>}

        <form onSubmit={submit} style={modalStyles.form}>
          <div style={modalStyles.formGroup}>
            <label style={modalStyles.label}>Building</label>
            <select required disabled={editing} value={form.buildingId} onChange={set('buildingId')} style={modalStyles.input}>
              <option value="">Select building</option>
              {buildings.map((b) => (
                <option key={b.id} value={b.id}>{b.name}</option>
              ))}
            </select>
          </div>

          <div style={modalStyles.formGroup}>
            <label style={modalStyles.label}>Facility name</label>
            <input required maxLength={120} value={form.name} onChange={set('name')}
              placeholder="e.g. Community Hall" style={modalStyles.input} />
          </div>

          <div style={modalStyles.formGroup}>
            <label style={modalStyles.label}>Facility type</label>
            <select value={form.facilityType} onChange={set('facilityType')} style={modalStyles.input}>
              {Object.entries(FACILITY_TYPES).map(([key, label]) => (
                <option key={key} value={key}>{label}</option>
              ))}
            </select>
          </div>

          <div style={modalStyles.formGroup}>
            <label style={modalStyles.label}>Description (optional)</label>
            <textarea rows={2} maxLength={500} value={form.description} onChange={set('description')}
              placeholder="Rules or details residents should know."
              style={{ ...modalStyles.input, resize: 'vertical', fontFamily: 'inherit' }} />
          </div>

          <div style={{ display: 'grid', gridTemplateColumns: '1fr 1fr', gap: '12px' }}>
            <div style={modalStyles.formGroup}>
              <label style={modalStyles.label}>Capacity (max guests)</label>
              <input type="number" min="1" max="1000" required value={form.capacity}
                onChange={(e) => setForm({ ...form, capacity: e.target.value })} style={modalStyles.input} />
            </div>
            <div style={modalStyles.formGroup}>
              <label style={modalStyles.label}>Cleaning fee (BDT)</label>
              <input type="number" min="0" step="0.01" required value={form.cleaningFee}
                onChange={(e) => setForm({ ...form, cleaningFee: e.target.value })} style={modalStyles.input} />
            </div>
          </div>

          <div style={modalStyles.formGroup}>
            <label style={modalStyles.label}>Max weekend bookings per resident per month</label>
            <input type="number" min="0" max="31" required value={form.maxWeekendBookingsPerMonth}
              onChange={(e) => setForm({ ...form, maxWeekendBookingsPerMonth: e.target.value })} style={modalStyles.input} />
            <span style={styles.hint}>Use 0 to block weekend bookings for this facility.</span>
          </div>

          <label style={styles.checkRow}>
            <input type="checkbox" checked={Boolean(form.requiresApproval)}
              onChange={(e) => setForm({ ...form, requiresApproval: e.target.checked })} />
            <span>Require manager approval before a booking is confirmed</span>
          </label>

          {editing && (
            <label style={styles.checkRow}>
              <input type="checkbox" checked={Boolean(form.active)}
                onChange={(e) => setForm({ ...form, active: e.target.checked })} />
              <span>Facility is active and open for booking</span>
            </label>
          )}

          <div style={modalStyles.footer}>
            <button type="button" onClick={onClose} style={modalStyles.cancelBtn}>Cancel</button>
            <button type="submit" disabled={saving} style={modalStyles.submitBtn}>
              {saving ? 'Saving...' : editing ? 'Save Changes' : 'Add Facility'}
            </button>
          </div>
        </form>
      </div>
    </div>
  );
};

/* ----------------------------- Main page ----------------------------- */

export const SharedFacilitiesView = () => {
  const { user } = useContext(AuthContext);
  const role = user?.role;
  const isResident = role === 'RESIDENT';
  const isManager = role === 'MANAGER' || role === 'ADMIN';
  const canUse = isResident || isManager;

  const [buildings, setBuildings] = useState([]);
  const [selectedBuildingId, setSelectedBuildingId] = useState(null);
  const [facilities, setFacilities] = useState([]);
  const [selectedFacilityId, setSelectedFacilityId] = useState(null);
  const [monthDate, setMonthDate] = useState(() => {
    const now = new Date();
    return new Date(now.getFullYear(), now.getMonth(), 1);
  });
  const [availability, setAvailability] = useState(null);
  const [bookings, setBookings] = useState([]);
  const [selectedDate, setSelectedDate] = useState('');
  const [selectedSlot, setSelectedSlot] = useState('');
  const [bookingForm, setBookingForm] = useState({ guestCount: 1, purpose: '' });

  const [loading, setLoading] = useState(true);
  const [availabilityLoading, setAvailabilityLoading] = useState(false);
  const [bookingBusy, setBookingBusy] = useState(false);
  const [busyId, setBusyId] = useState(null);
  const [error, setError] = useState('');
  const [bookingMessage, setBookingMessage] = useState('');
  const [bookingError, setBookingError] = useState('');
  const [decisionNotes, setDecisionNotes] = useState({});
  const [refreshKey, setRefreshKey] = useState(0);
  const [facilityModal, setFacilityModal] = useState({ open: false, facility: null });

  const reload = useCallback(() => setRefreshKey((k) => k + 1), []);

  // Load accessible buildings once
  useEffect(() => {
    if (!canUse) return;
    let cancelled = false;
    getBuildings()
      .then((list) => {
        if (cancelled) return;
        const arr = list || [];
        setBuildings(arr);
        setSelectedBuildingId((prev) => (prev && arr.some((b) => b.id === prev) ? prev : arr[0]?.id ?? null));
      })
      .catch((err) => {
        if (!cancelled) setError(err.message || 'Failed to load buildings');
      });
    return () => { cancelled = true; };
  }, [canUse]);

  // Load facilities for the selected building
  useEffect(() => {
    if (!selectedBuildingId) {
      setFacilities([]);
      setSelectedFacilityId(null);
      setLoading(false);
      return;
    }
    let cancelled = false;
    setLoading(true);
    getFacilities(selectedBuildingId)
      .then((list) => {
        if (cancelled) return;
        const arr = list || [];
        setFacilities(arr);
        setSelectedFacilityId((prev) => {
          if (prev && arr.some((f) => f.id === prev)) return prev;
          return (arr.find((f) => f.active) || arr[0])?.id ?? null;
        });
      })
      .catch((err) => {
        if (!cancelled) setError(err.message || 'Failed to load facilities');
      })
      .finally(() => {
        if (!cancelled) setLoading(false);
      });
    return () => { cancelled = true; };
  }, [selectedBuildingId, refreshKey]);

  // Load bookings for the selected building
  useEffect(() => {
    if (!selectedBuildingId) {
      setBookings([]);
      return;
    }
    let cancelled = false;
    getFacilityBookings()
      .then((list) => { if (!cancelled) setBookings(list || []); })
      .catch((err) => { if (!cancelled) setError(err.message || 'Failed to load bookings'); });
    return () => { cancelled = true; };
  }, [selectedBuildingId, refreshKey]);

  // Load availability for the selected facility and month
  useEffect(() => {
    if (!selectedFacilityId) {
      setAvailability(null);
      return;
    }
    let cancelled = false;
    setAvailabilityLoading(true);
    const from = formatLocalDate(new Date(monthDate.getFullYear(), monthDate.getMonth(), 1));
    const to = formatLocalDate(new Date(monthDate.getFullYear(), monthDate.getMonth() + 1, 0));
    getFacilityAvailability(selectedFacilityId, from, to)
      .then((data) => { if (!cancelled) setAvailability(data); })
      .catch((err) => { if (!cancelled) setError(err.message || 'Failed to load availability'); })
      .finally(() => { if (!cancelled) setAvailabilityLoading(false); });
    return () => { cancelled = true; };
  }, [selectedFacilityId, monthDate, refreshKey]);

  const selectedFacility = useMemo(
    () => facilities.find((f) => f.id === selectedFacilityId) || null,
    [facilities, selectedFacilityId]
  );
  const facilityBookings = useMemo(
    () => bookings.filter((b) => b.facilityId === selectedFacilityId),
    [bookings, selectedFacilityId]
  );

  const todayStr = formatLocalDate(new Date());
  const dayMap = useMemo(() => {
    const map = {};
    (availability?.days || []).forEach((d) => { map[d.date] = d; });
    return map;
  }, [availability]);

  const selectedDay = selectedDate ? dayMap[selectedDate] : null;
  const selectedSlotInfo = selectedDay?.slots?.find((s) => s.slot === selectedSlot) || null;

  // Calendar cells for the visible month
  const calendarCells = useMemo(() => {
    const year = monthDate.getFullYear();
    const month = monthDate.getMonth();
    const firstWeekday = new Date(year, month, 1).getDay();
    const daysInMonth = new Date(year, month + 1, 0).getDate();
    const cells = [];
    for (let i = 0; i < firstWeekday; i += 1) cells.push(null);
    for (let d = 1; d <= daysInMonth; d += 1) {
      cells.push(formatLocalDate(new Date(year, month, d)));
    }
    return cells;
  }, [monthDate]);

  const monthLabel = monthDate.toLocaleDateString('en-GB', { month: 'long', year: 'numeric' });

  const changeBuilding = (e) => {
    setSelectedBuildingId(Number(e.target.value));
    setSelectedFacilityId(null);
    setSelectedDate('');
    setSelectedSlot('');
    setBookingMessage('');
    setBookingError('');
    setError('');
  };

  const selectFacility = (id) => {
    setSelectedFacilityId(id);
    setSelectedDate('');
    setSelectedSlot('');
    setBookingMessage('');
    setBookingError('');
  };

  const changeMonth = (delta) => {
    setMonthDate(new Date(monthDate.getFullYear(), monthDate.getMonth() + delta, 1));
    setSelectedDate('');
    setSelectedSlot('');
  };

  const chooseDay = (dateStr) => {
    if (dateStr < todayStr) return;
    setSelectedDate(dateStr);
    setSelectedSlot('');
    setBookingMessage('');
    setBookingError('');
  };

  const chooseSlot = (slot) => {
    setSelectedSlot(slot);
    setBookingMessage('');
    setBookingError('');
  };

  const submitBooking = async (e) => {
    e.preventDefault();
    setBookingError('');
    setBookingMessage('');
    if (!selectedDate || !selectedSlot || !selectedFacilityId) {
      setBookingError('Choose a date and a free slot first.');
      return;
    }
    if (!bookingForm.purpose.trim()) {
      setBookingError('Tell the manager what the booking is for.');
      return;
    }
    setBookingBusy(true);
    try {
      const created = await createFacilityBooking({
        facilityId: selectedFacilityId,
        bookingDate: selectedDate,
        slot: selectedSlot,
        guestCount: Number(bookingForm.guestCount || 1),
        purpose: bookingForm.purpose.trim(),
      });
      setBookingMessage(
        created.status === 'APPROVED'
          ? `Booking confirmed for ${formatShortDate(selectedDate)}. Cleaning fee: ${formatMoney(created.cleaningFee)}.`
          : `Booking request sent for ${formatShortDate(selectedDate)}. The manager will review it. Cleaning fee: ${formatMoney(created.cleaningFee)}.`
      );
      setBookingForm({ guestCount: 1, purpose: '' });
      setSelectedSlot('');
      reload();
    } catch (err) {
      setBookingError(err.message || 'Could not create the booking.');
      reload();
    } finally {
      setBookingBusy(false);
    }
  };

  const decide = async (booking, status) => {
    setBusyId(booking.id);
    setError('');
    try {
      await decideFacilityBooking(booking.id, { status, note: decisionNotes[booking.id] || '' });
      setDecisionNotes((prev) => ({ ...prev, [booking.id]: '' }));
      reload();
    } catch (err) {
      setError(err.message || 'Could not update the booking.');
    } finally {
      setBusyId(null);
    }
  };

  const cancelBooking = async (booking) => {
    if (!window.confirm('Cancel this booking? The slot will become free again.')) return;
    setBusyId(booking.id);
    setError('');
    try {
      await cancelFacilityBooking(booking.id);
      reload();
    } catch (err) {
      setError(err.message || 'Could not cancel the booking.');
    } finally {
      setBusyId(null);
    }
  };

  const toggleActive = async (facility) => {
    setBusyId(`facility-${facility.id}`);
    setError('');
    try {
      await setFacilityActive(facility.id, !facility.active);
      reload();
    } catch (err) {
      setError(err.message || 'Could not update the facility.');
    } finally {
      setBusyId(null);
    }
  };

  if (!canUse) {
    return (
      <div style={styles.empty}>
        <Calendar size={28} color="var(--text-muted)" />
        <p>Shared facility booking is available to residents, managers and admins.</p>
      </div>
    );
  }

  const subtitle = isManager
    ? 'Add shared spaces for your buildings, set capacity, cleaning fees and booking rules, and approve resident requests.'
    : 'Check which shared spaces are free, book a slot, and follow your requests until they are approved.';

  return (
    <div style={styles.container}>
      <div style={styles.pageHeader}>
        <div>
          <h1 style={styles.pageTitle}>Shared Facilities</h1>
          <p style={styles.pageSubtitle}>{subtitle}</p>
        </div>
        {isManager && (
          <button onClick={() => setFacilityModal({ open: true, facility: null })}
            disabled={!selectedBuildingId} style={styles.primaryBtn}>
            <Plus size={16} /> Add Facility
          </button>
        )}
      </div>

      {buildings.length === 0 ? (
        <div style={styles.empty}>
          <Calendar size={28} color="var(--text-muted)" />
          <p>No building is available for your account yet.</p>
        </div>
      ) : (
        <>
          <div style={styles.filterRow}>
            <label style={styles.filterLabel}>Building</label>
            <select value={selectedBuildingId ?? ''} onChange={changeBuilding} style={styles.select}>
              {buildings.map((b) => (
                <option key={b.id} value={b.id}>{b.name}</option>
              ))}
            </select>
          </div>

          {error && <div style={{ ...modalStyles.error, margin: 0 }}>{error}</div>}

          {loading ? (
            <div style={styles.loading}>Loading facilities...</div>
          ) : facilities.length === 0 ? (
            <div style={styles.empty}>
              <Calendar size={28} color="var(--text-muted)" />
              <p>{isManager ? 'No shared facilities in this building yet. Add the first one.' : 'No shared facilities are available in this building yet.'}</p>
            </div>
          ) : (
            <>
              {/* Facility picker */}
              <div style={styles.facilityGrid}>
                {facilities.map((f) => {
                  const active = f.id === selectedFacilityId;
                  return (
                    <button key={f.id} onClick={() => selectFacility(f.id)}
                      style={{ ...styles.facilityCard, ...(active ? styles.facilityCardActive : {}), ...(!f.active ? styles.facilityCardInactive : {}) }}>
                      <div style={styles.facilityCardTop}>
                        <span style={styles.facilityName}>{f.name}</span>
                        {!f.active && <Pill tone="neutral">Inactive</Pill>}
                      </div>
                      <div style={styles.facilityMeta}>
                        <MapPin size={13} /> {FACILITY_TYPES[f.facilityType] || f.facilityType}
                      </div>
                      <div style={styles.facilityMetaRow}>
                        <span><Users size={13} /> up to {f.capacity}</span>
                        <span><Clock size={13} /> {f.requiresApproval ? 'Manager approval' : 'Instant booking'}</span>
                      </div>
                      <div style={styles.facilityFee}>Cleaning fee: {formatMoney(f.cleaningFee)}</div>
                    </button>
                  );
                })}
              </div>

              {selectedFacility && (
                <div style={styles.facilityDetail}>
                  <div style={styles.detailHeader}>
                    <div>
                      <h2 style={styles.detailTitle}>{selectedFacility.name}</h2>
                      <div style={styles.facilityMeta}>
                        <MapPin size={13} /> {FACILITY_TYPES[selectedFacility.facilityType] || selectedFacility.facilityType}
                        {' · '}Capacity {selectedFacility.capacity}
                        {' · '}Cleaning fee {formatMoney(selectedFacility.cleaningFee)}
                        {' · '}Max {selectedFacility.maxWeekendBookingsPerMonth} weekend booking{selectedFacility.maxWeekendBookingsPerMonth === 1 ? '' : 's'}/month
                      </div>
                      {selectedFacility.description && (
                        <p style={styles.detailDescription}>{selectedFacility.description}</p>
                      )}
                    </div>
                    <div style={styles.detailPills}>
                      <Pill tone={selectedFacility.requiresApproval ? 'amber' : 'green'}>
                        {selectedFacility.requiresApproval ? 'Needs Approval' : 'Instant Booking'}
                      </Pill>
                      {!selectedFacility.active && <Pill tone="neutral">Inactive</Pill>}
                    </div>
                  </div>

                  {isManager && (
                    <div style={styles.actionRow}>
                      <button style={styles.secondaryBtn} disabled={busyId === `facility-${selectedFacility.id}`}
                        onClick={() => setFacilityModal({ open: true, facility: selectedFacility })}>
                        <Edit3 size={15} /> Edit Facility
                      </button>
                      <button style={styles.secondaryBtn} disabled={busyId === `facility-${selectedFacility.id}`}
                        onClick={() => toggleActive(selectedFacility)}>
                        <Power size={15} /> {selectedFacility.active ? 'Deactivate' : 'Activate'}
                      </button>
                    </div>
                  )}
                </div>
              )}

              {/* Availability calendar */}
              {selectedFacility && (
                <div style={styles.panel}>
                  <div style={styles.calendarHeader}>
                    <div>
                      <h3 style={styles.sectionTitle}>Availability Calendar</h3>
                      <p style={styles.sectionHint}>Fixed slots: Morning 08:00–12:00, Afternoon 12:00–16:00, Evening 16:00–20:00, Full Day 08:00–20:00. Full Day blocks every slot.</p>
                    </div>
                    <div style={styles.monthNav}>
                      <button style={styles.navBtn} onClick={() => changeMonth(-1)} aria-label="Previous month">‹</button>
                      <span style={styles.monthLabel}>{monthLabel}</span>
                      <button style={styles.navBtn} onClick={() => changeMonth(1)} aria-label="Next month">›</button>
                    </div>
                  </div>

                  {availabilityLoading ? (
                    <div style={styles.loading}>Loading calendar...</div>
                  ) : (
                    <>
                      <div style={styles.weekHeader}>
                        {['Sun', 'Mon', 'Tue', 'Wed', 'Thu', 'Fri', 'Sat'].map((d) => (
                          <div key={d} style={styles.weekHeaderCell}>{d}</div>
                        ))}
                      </div>
                      <div style={styles.calendarGrid}>
                        {calendarCells.map((dateStr, idx) => {
                          if (!dateStr) return <div key={`empty-${idx}`} style={styles.calendarEmpty} />;
                          const day = dayMap[dateStr];
                          const free = day ? day.slots.filter((s) => s.available).length : 0;
                          const isPast = dateStr < todayStr;
                          const isSelected = dateStr === selectedDate;
                          const isWeekend = day?.weekend;
                          return (
                            <button key={dateStr} type="button" disabled={isPast || free === 0}
                              onClick={() => chooseDay(dateStr)}
                              style={{
                                ...styles.dayCell,
                                ...(isWeekend ? styles.dayCellWeekend : {}),
                                ...(isPast ? styles.dayCellPast : {}),
                                ...(!isPast && free === 0 ? styles.dayCellFull : {}),
                                ...(isSelected ? styles.dayCellSelected : {}),
                              }}>
                              <span style={styles.dayNumber}>{parseDate(dateStr).getDate()}</span>
                              {!isPast && (
                                <span style={{ ...styles.dayFree, ...(free === 0 ? styles.dayFreeNone : {}) }}>
                                  {free === 0 ? 'Full' : `${free} free`}
                                </span>
                              )}
                            </button>
                          );
                        })}
                      </div>

                      {selectedDay && (
                        <div style={styles.dayPanel}>
                          <div style={styles.dayPanelHeader}>
                            <strong>{parseDate(selectedDate).toLocaleDateString('en-GB', { weekday: 'long', day: '2-digit', month: 'short', year: 'numeric' })}</strong>
                            {selectedDay.weekend && <Pill tone="amber">Weekend</Pill>}
                          </div>
                          <div style={styles.slotGrid}>
                            {selectedDay.slots.map((s) => {
                              const canPick = isResident && s.available && selectedFacility?.active;
                              const picked = s.slot === selectedSlot;
                              return (
                                <button key={s.slot} type="button" disabled={!canPick}
                                  onClick={() => canPick && chooseSlot(s.slot)}
                                  style={{
                                    ...styles.slotBtn,
                                    ...(picked ? styles.slotBtnPicked : {}),
                                    ...(!s.available ? styles.slotBtnBooked : {}),
                                    ...(!canPick && s.available ? styles.slotBtnDisabled : {}),
                                  }}>
                                  <span style={styles.slotTitle}>{s.label}</span>
                                  <span style={styles.slotTime}>{s.startTime}–{s.endTime}</span>
                                  <span style={styles.slotState}>
                                    {s.available
                                      ? 'Available'
                                      : s.mine
                                      ? `Booked by you · ${BOOKING_STATUS[s.bookingStatus]?.label || s.bookingStatus}`
                                      : `Booked · ${BOOKING_STATUS[s.bookingStatus]?.label || s.bookingStatus}`}
                                  </span>
                                </button>
                              );
                            })}
                          </div>

                          {isResident && !selectedFacility?.active && (
                            <div style={styles.hintBox}>This facility is inactive. You cannot book it right now.</div>
                          )}

                          {isResident && selectedFacility?.active && selectedSlotInfo?.available && (
                            <form onSubmit={submitBooking} style={styles.bookingForm}>
                              <h4 style={styles.formTitle}>
                                Book {selectedSlotInfo.label} ({selectedSlotInfo.startTime}–{selectedSlotInfo.endTime})
                              </h4>
                              <div style={styles.formGrid}>
                                <div style={modalStyles.formGroup}>
                                  <label style={modalStyles.label}>Number of guests</label>
                                  <input type="number" min="1" max={selectedFacility.capacity} required
                                    value={bookingForm.guestCount}
                                    onChange={(e) => setBookingForm({ ...bookingForm, guestCount: e.target.value })}
                                    style={modalStyles.input} />
                                  <span style={styles.hint}>Capacity: {selectedFacility.capacity}</span>
                                </div>
                                <div style={modalStyles.formGroup}>
                                  <label style={modalStyles.label}>Purpose</label>
                                  <input required maxLength={500} value={bookingForm.purpose}
                                    onChange={(e) => setBookingForm({ ...bookingForm, purpose: e.target.value })}
                                    placeholder="e.g. Birthday party" style={modalStyles.input} />
                                </div>
                              </div>
                              <div style={styles.formFooter}>
                                <span style={styles.feeNote}>
                                  Cleaning fee: <strong>{formatMoney(selectedFacility.cleaningFee)}</strong>
                                  {selectedDay.weekend && selectedFacility.maxWeekendBookingsPerMonth > 0 && (
                                    <> · Weekend limit: {selectedFacility.maxWeekendBookingsPerMonth}/month</>
                                  )}
                                </span>
                                <button type="submit" disabled={bookingBusy} style={styles.primaryBtn}>
                                  {bookingBusy ? 'Submitting...' : selectedFacility.requiresApproval ? 'Request Booking' : 'Book Now'}
                                </button>
                              </div>
                            </form>
                          )}

                          {bookingError && <div style={{ ...modalStyles.error, margin: '8px 0 0' }}>{bookingError}</div>}
                          {bookingMessage && <div style={styles.successBox}>{bookingMessage}</div>}
                        </div>
                      )}
                    </>
                  )}
                </div>
              )}

              {/* Bookings for the selected facility */}
              {selectedFacility && (
                <div style={styles.panel}>
                  <div style={styles.calendarHeader}>
                    <div>
                      <h3 style={styles.sectionTitle}>{isManager ? 'Bookings' : 'My Bookings'}</h3>
                      <p style={styles.sectionHint}>
                        {isManager
                          ? 'Approve or reject pending requests, or cancel an active booking.'
                          : 'Your requests for this facility. You can cancel a pending or approved booking.'}
                      </p>
                    </div>
                  </div>

                  {facilityBookings.length === 0 ? (
                    <div style={styles.smallEmpty}>
                      {isManager ? 'No bookings for this facility yet.' : 'You have no bookings for this facility yet.'}
                    </div>
                  ) : (
                    <div style={styles.bookingList}>
                      {facilityBookings.map((b) => {
                        const status = BOOKING_STATUS[b.status] || { label: b.status, tone: 'neutral' };
                        const busy = busyId === b.id;
                        const isOwner = b.bookedById === user?.id;
                        const active = b.status === 'PENDING_APPROVAL' || b.status === 'APPROVED';
                        return (
                          <div key={b.id} style={styles.bookingCard}>
                            <div style={styles.bookingTop}>
                              <div style={styles.pillRow}>
                                <Pill tone={status.tone}>{status.label}</Pill>
                                <Pill>{b.slot === 'FULL_DAY' ? 'Full Day' : b.slot.charAt(0) + b.slot.slice(1).toLowerCase()}</Pill>
                                {b.weekend && <Pill tone="amber">Weekend</Pill>}
                              </div>
                              <span style={styles.bookingId}>#{b.id}</span>
                            </div>

                            <div style={styles.bookingTitle}>
                              <Calendar size={15} /> {formatShortDate(b.bookingDate)} · {b.startTime}–{b.endTime}
                            </div>
                            <div style={styles.bookingPurpose}>{b.purpose}</div>
                            <div style={styles.metaRow}>
                              <span><Users size={13} /> {b.guestCount} guest{b.guestCount === 1 ? '' : 's'}</span>
                              <span><Clock size={13} /> Requested {formatDateTime(b.createdAt)}</span>
                              <span>Cleaning fee: {formatMoney(b.cleaningFee)}</span>
                            </div>
                            <div style={styles.subText}>
                              Booked by {b.bookedByName}{b.bookedByName && isOwner ? ' (you)' : ''}
                            </div>
                            {b.decisionNote && (
                              <div style={styles.note}>
                                {b.decidedByName ? `${b.decidedByName}: ` : ''}{b.decisionNote}
                              </div>
                            )}
                            {b.decidedAt && (
                              <div style={styles.subText}>Decided {formatDateTime(b.decidedAt)}</div>
                            )}
                            {b.cancelledAt && (
                              <div style={styles.subText}>Cancelled {formatDateTime(b.cancelledAt)}</div>
                            )}

                            {active && (
                              <div style={styles.actionRow}>
                                {isManager && b.status === 'PENDING_APPROVAL' && (
                                  <>
                                    <input value={decisionNotes[b.id] || ''} maxLength={255}
                                      onChange={(e) => setDecisionNotes((prev) => ({ ...prev, [b.id]: e.target.value }))}
                                      placeholder="Decision note (optional)" style={styles.smallInput} />
                                    <button disabled={busy} style={styles.primaryBtn}
                                      onClick={() => decide(b, 'APPROVED')}>
                                      <CheckCircle2 size={15} /> Approve
                                    </button>
                                    <button disabled={busy} style={styles.secondaryBtn}
                                      onClick={() => decide(b, 'REJECTED')}>
                                      <X size={15} /> Reject
                                    </button>
                                  </>
                                )}
                                {(isManager || (isResident && isOwner)) && (
                                  <button disabled={busy} style={styles.secondaryBtn}
                                    onClick={() => cancelBooking(b)}>
                                    <X size={15} /> Cancel Booking
                                  </button>
                                )}
                              </div>
                            )}
                          </div>
                        );
                      })}
                    </div>
                  )}
                </div>
              )}
            </>
          )}
        </>
      )}

      {facilityModal.open && (
        <FacilityModal
          buildings={buildings}
          defaultBuildingId={selectedBuildingId}
          facility={facilityModal.facility}
          onClose={() => setFacilityModal({ open: false, facility: null })}
          onSaved={reload}
        />
      )}
    </div>
  );
};

const styles = {
  container: { display: 'flex', flexDirection: 'column', gap: '20px' },
  pageHeader: { display: 'flex', alignItems: 'center', justifyContent: 'space-between', flexWrap: 'wrap', gap: '12px' },
  pageTitle: { fontSize: '22px', fontWeight: 700, letterSpacing: '-0.02em' },
  pageSubtitle: { fontSize: '13px', color: 'var(--text-secondary)', marginTop: '4px', maxWidth: '680px' },
  filterRow: { display: 'flex', alignItems: 'center', gap: '10px', flexWrap: 'wrap' },
  filterLabel: { fontSize: '13px', fontWeight: 600, color: 'var(--text-secondary)' },
  select: {
    padding: '8px 12px', borderRadius: '8px', border: '1px solid var(--border-hairline)', fontSize: '13.5px',
    backgroundColor: 'var(--bg-surface)', color: 'var(--text-primary)', minWidth: '220px',
  },
  primaryBtn: {
    display: 'inline-flex', alignItems: 'center', gap: '6px', padding: '8px 14px', backgroundColor: 'var(--brand-primary)',
    color: '#FFFFFF', borderRadius: '8px', fontWeight: 600, fontSize: '13px', whiteSpace: 'nowrap',
  },
  secondaryBtn: {
    display: 'inline-flex', alignItems: 'center', gap: '6px', padding: '8px 14px', backgroundColor: 'var(--bg-surface)',
    color: 'var(--text-primary)', border: '1px solid var(--border-strong)', borderRadius: '8px', fontWeight: 600, fontSize: '13px',
    whiteSpace: 'nowrap',
  },
  smallInput: {
    padding: '8px 10px', borderRadius: '8px', border: '1px solid var(--border-hairline)', fontSize: '13px',
    backgroundColor: 'var(--bg-surface)', color: 'var(--text-primary)', maxWidth: '250px',
  },
  facilityGrid: { display: 'grid', gridTemplateColumns: 'repeat(auto-fill, minmax(230px, 1fr))', gap: '12px' },
  facilityCard: {
    display: 'flex', flexDirection: 'column', gap: '6px', textAlign: 'left', padding: '14px 16px',
    backgroundColor: 'var(--bg-surface)', border: '1px solid var(--border-hairline)', borderRadius: '10px',
    color: 'var(--text-primary)', cursor: 'pointer',
  },
  facilityCardActive: { borderColor: 'var(--brand-primary)', boxShadow: '0 0 0 2px var(--brand-tint)' },
  facilityCardInactive: { opacity: 0.65 },
  facilityCardTop: { display: 'flex', alignItems: 'center', justifyContent: 'space-between', gap: '8px' },
  facilityName: { fontSize: '14.5px', fontWeight: 600 },
  facilityMeta: { display: 'flex', alignItems: 'center', gap: '5px', fontSize: '12.5px', color: 'var(--text-secondary)' },
  facilityMetaRow: { display: 'flex', gap: '12px', flexWrap: 'wrap', fontSize: '12.5px', color: 'var(--text-secondary)' },
  facilityFee: { fontSize: '12px', color: 'var(--text-muted)', fontWeight: 500 },
  facilityDetail: {
    backgroundColor: 'var(--bg-surface)', border: '1px solid var(--border-hairline)', borderRadius: '10px',
    padding: '18px 20px', display: 'flex', flexDirection: 'column', gap: '12px',
  },
  detailHeader: { display: 'flex', justifyContent: 'space-between', alignItems: 'flex-start', gap: '12px', flexWrap: 'wrap' },
  detailTitle: { fontSize: '17px', fontWeight: 700, marginBottom: '4px' },
  detailDescription: { fontSize: '13px', color: 'var(--text-secondary)', marginTop: '6px', maxWidth: '700px', whiteSpace: 'pre-wrap' },
  detailPills: { display: 'flex', gap: '8px', flexWrap: 'wrap' },
  panel: {
    backgroundColor: 'var(--bg-surface)', border: '1px solid var(--border-hairline)', borderRadius: '10px',
    padding: '18px 20px', display: 'flex', flexDirection: 'column', gap: '14px',
  },
  calendarHeader: { display: 'flex', justifyContent: 'space-between', alignItems: 'flex-start', gap: '12px', flexWrap: 'wrap' },
  sectionTitle: { fontSize: '16px', fontWeight: 600 },
  sectionHint: { fontSize: '12.5px', color: 'var(--text-secondary)', marginTop: '4px', maxWidth: '620px' },
  monthNav: { display: 'flex', alignItems: 'center', gap: '6px' },
  navBtn: {
    width: '30px', height: '30px', borderRadius: '8px', border: '1px solid var(--border-strong)',
    backgroundColor: 'var(--bg-surface)', color: 'var(--text-primary)', fontSize: '18px', lineHeight: 1,
  },
  monthLabel: { fontSize: '13.5px', fontWeight: 600, minWidth: '130px', textAlign: 'center' },
  weekHeader: { display: 'grid', gridTemplateColumns: 'repeat(7, 1fr)', gap: '6px' },
  weekHeaderCell: { textAlign: 'center', fontSize: '11px', fontWeight: 600, color: 'var(--text-muted)', textTransform: 'uppercase' },
  calendarGrid: { display: 'grid', gridTemplateColumns: 'repeat(7, 1fr)', gap: '6px' },
  calendarEmpty: { minHeight: '58px' },
  dayCell: {
    minHeight: '58px', display: 'flex', flexDirection: 'column', alignItems: 'center', justifyContent: 'center', gap: '3px',
    borderRadius: '8px', border: '1px solid var(--border-hairline)', backgroundColor: 'var(--status-occupied-bg)',
    color: 'var(--status-occupied-text)', cursor: 'pointer', padding: '4px',
  },
  dayCellWeekend: { borderStyle: 'dashed' },
  dayCellPast: { backgroundColor: 'var(--bg-subtle)', color: 'var(--text-muted)', cursor: 'not-allowed', opacity: 0.6 },
  dayCellFull: { backgroundColor: 'var(--status-vacant-bg)', color: 'var(--status-vacant-text)', cursor: 'not-allowed' },
  dayCellSelected: { borderColor: 'var(--brand-primary)', boxShadow: '0 0 0 2px var(--brand-tint)' },
  dayNumber: { fontSize: '13.5px', fontWeight: 700 },
  dayFree: { fontSize: '10.5px', fontWeight: 600 },
  dayFreeNone: { opacity: 0.8 },
  dayPanel: { display: 'flex', flexDirection: 'column', gap: '10px', borderTop: '1px solid var(--border-hairline)', paddingTop: '14px' },
  dayPanelHeader: { display: 'flex', alignItems: 'center', gap: '8px', fontSize: '13.5px' },
  slotGrid: { display: 'grid', gridTemplateColumns: 'repeat(auto-fit, minmax(150px, 1fr))', gap: '8px' },
  slotBtn: {
    display: 'flex', flexDirection: 'column', alignItems: 'flex-start', gap: '2px', padding: '10px 12px', borderRadius: '8px',
    border: '1px solid var(--border-hairline)', backgroundColor: 'var(--status-occupied-bg)', color: 'var(--text-primary)',
    cursor: 'pointer', textAlign: 'left',
  },
  slotBtnPicked: { borderColor: 'var(--brand-primary)', boxShadow: '0 0 0 2px var(--brand-tint)' },
  slotBtnBooked: { backgroundColor: 'var(--status-vacant-bg)', color: 'var(--status-vacant-text)', cursor: 'not-allowed' },
  slotBtnDisabled: { cursor: 'default', opacity: 0.75 },
  slotTitle: { fontSize: '13px', fontWeight: 700 },
  slotTime: { fontSize: '11.5px', color: 'var(--text-secondary)' },
  slotState: { fontSize: '11px', fontWeight: 600 },
  bookingForm: {
    display: 'flex', flexDirection: 'column', gap: '10px', backgroundColor: 'var(--bg-subtle)',
    borderRadius: '8px', padding: '12px 14px',
  },
  formTitle: { fontSize: '13.5px', fontWeight: 600 },
  formGrid: { display: 'grid', gridTemplateColumns: '1fr 1fr', gap: '12px' },
  formFooter: { display: 'flex', justifyContent: 'space-between', alignItems: 'center', gap: '10px', flexWrap: 'wrap' },
  feeNote: { fontSize: '12.5px', color: 'var(--text-secondary)' },
  hint: { fontSize: '11.5px', color: 'var(--text-muted)' },
  hintBox: {
    fontSize: '12.5px', color: 'var(--text-secondary)', backgroundColor: 'var(--bg-subtle)',
    borderRadius: '8px', padding: '8px 10px',
  },
  successBox: {
    fontSize: '12.5px', color: 'var(--status-occupied-text)', backgroundColor: 'var(--status-occupied-bg)',
    border: '1px solid var(--status-occupied-border)', borderRadius: '8px', padding: '8px 10px', marginTop: '8px',
  },
  checkRow: { display: 'flex', alignItems: 'center', gap: '8px', fontSize: '13px', color: 'var(--text-primary)' },
  bookingList: { display: 'flex', flexDirection: 'column', gap: '10px' },
  bookingCard: {
    display: 'flex', flexDirection: 'column', gap: '7px', backgroundColor: 'var(--bg-subtle)',
    borderRadius: '9px', padding: '14px 16px', border: '1px solid var(--border-hairline)',
  },
  bookingTop: { display: 'flex', justifyContent: 'space-between', alignItems: 'center', gap: '8px', flexWrap: 'wrap' },
  pillRow: { display: 'flex', gap: '6px', alignItems: 'center', flexWrap: 'wrap' },
  bookingId: { fontSize: '11.5px', fontWeight: 600, color: 'var(--text-muted)' },
  bookingTitle: { fontSize: '14px', fontWeight: 600, display: 'flex', alignItems: 'center', gap: '6px' },
  bookingPurpose: { fontSize: '13px', color: 'var(--text-secondary)', whiteSpace: 'pre-wrap' },
  metaRow: { display: 'flex', gap: '14px', flexWrap: 'wrap', fontSize: '12.5px', color: 'var(--text-secondary)', alignItems: 'center' },
  subText: { fontSize: '12px', color: 'var(--text-secondary)', display: 'flex', alignItems: 'center', gap: '5px' },
  note: {
    fontSize: '12.5px', color: 'var(--text-primary)', backgroundColor: 'var(--bg-surface)', padding: '8px 10px',
    borderRadius: '8px', border: '1px solid var(--border-hairline)',
  },
  actionRow: { display: 'flex', gap: '8px', alignItems: 'center', flexWrap: 'wrap', marginTop: '4px' },
  pill: {
    display: 'inline-flex', alignItems: 'center', padding: '2px 8px', borderRadius: '999px', border: '1px solid',
    fontSize: '11px', fontWeight: 600, letterSpacing: '0.04em', textTransform: 'uppercase', whiteSpace: 'nowrap',
  },
  empty: {
    display: 'flex', flexDirection: 'column', alignItems: 'center', gap: '12px', padding: '48px 20px', fontSize: '14px',
    color: 'var(--text-secondary)', backgroundColor: 'var(--bg-surface)', border: '1px dashed var(--border-strong)', borderRadius: '10px',
  },
  smallEmpty: { padding: '26px 16px', textAlign: 'center', color: 'var(--text-muted)', fontSize: '13px' },
  loading: { padding: '40px', textAlign: 'center', color: 'var(--text-muted)', fontSize: '14px' },
};

export default SharedFacilitiesView;
