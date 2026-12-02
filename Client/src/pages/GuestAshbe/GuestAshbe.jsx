import React, { useCallback, useContext, useEffect, useMemo, useState } from 'react';
import {
  DoorOpen,
  Plus,
  X,
  Check,
  Ban,
  KeyRound,
  ShieldCheck,
  CalendarDays,
  Clock,
  Users,
  BadgeCheck,
} from 'lucide-react';
import { AuthContext } from '../../context/AuthContext';
import {
  getGuestPasses,
  createGuestPass,
  decideGuestPass,
  cancelGuestPass,
  verifyGuestCode,
  getApartments,
} from '../../services/api';
import { modalStyles } from '../../components/modals/CreateBuildingModal';
import { GUEST_PASSES_CHANGED } from '../../hooks/useGuestAshbeBadge';

/* =============================================================================
   Guest Ashbe (View layer): visitor pre-approval and gate entry
   - Resident: request a pass, see own passes and the gate code once approved
   - Manager/Admin: approve or deny requests (never sees the code)
   - Security: never sees codes; enters the code the guest gives, gets a
     "Guest Verified!" popup with flat and floor only
   ============================================================================= */

const toISO = (d) => {
  const local = new Date(d.getTime() - d.getTimezoneOffset() * 60000);
  return local.toISOString().slice(0, 10);
};
const todayISO = () => toISO(new Date());
const plusDaysISO = (n) => {
  const d = new Date();
  d.setDate(d.getDate() + n);
  return toISO(d);
};

const formatDate = (value) => {
  if (!value) return '—';
  const d = value.length === 10 ? new Date(`${value}T00:00:00`) : new Date(value);
  return d.toLocaleDateString('en-GB', { weekday: 'short', day: '2-digit', month: 'short', year: 'numeric' });
};
const formatTime = (value) =>
  value ? new Date(value).toLocaleTimeString('en-GB', { hour: '2-digit', minute: '2-digit' }) : '';

const STATUS = {
  PENDING: { label: 'Pending', tone: 'amber' },
  APPROVED: { label: 'Approved', tone: 'green' },
  DENIED: { label: 'Denied', tone: 'red' },
  CANCELLED: { label: 'Cancelled', tone: 'neutral' },
  CHECKED_IN: { label: 'Checked In', tone: 'blue' },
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

const StatusPill = ({ pass }) =>
  pass.expired ? <Pill tone="neutral">Expired</Pill> : <Pill tone={STATUS[pass.status]?.tone}>{STATUS[pass.status]?.label || pass.status}</Pill>;

const CodeBox = ({ code, caption }) => (
  <div style={styles.codeBox}>
    <KeyRound size={18} />
    <div>
      <div style={styles.codeCaption}>{caption}</div>
      <div style={styles.code} className="tabular-nums">{code}</div>
    </div>
  </div>
);

/* ----------------------------- Request modal (resident) ----------------------------- */

const RequestModal = ({ flats, onClose, onSaved }) => {
  const [form, setForm] = useState({
    apartmentId: flats.length === 1 ? String(flats[0].id) : '',
    guestName: '',
    numberOfGuests: 1,
    visitDate: todayISO(),
    expectedTime: '',
  });
  const [saving, setSaving] = useState(false);
  const [error, setError] = useState('');
  const set = (k) => (e) => setForm({ ...form, [k]: e.target.value });

  const submit = async (e) => {
    e.preventDefault();
    setSaving(true);
    setError('');
    try {
      await createGuestPass({
        ...form,
        apartmentId: form.apartmentId ? Number(form.apartmentId) : null,
        numberOfGuests: Number(form.numberOfGuests),
      });
      onSaved();
      onClose();
    } catch (err) {
      setError(err.message || 'Could not submit the request');
    } finally {
      setSaving(false);
    }
  };

  return (
    <div style={modalStyles.overlay}>
      <div style={{ ...modalStyles.card, maxHeight: '90vh', overflowY: 'auto' }}>
        <div style={modalStyles.header}>
          <div style={{ display: 'flex', alignItems: 'center', gap: '8px' }}>
            <DoorOpen size={20} color="var(--brand-primary)" />
            <h3 style={{ fontSize: '17px', fontWeight: 600 }}>Request a Guest Pass</h3>
          </div>
          <button onClick={onClose} style={modalStyles.closeBtn}><X size={18} /></button>
        </div>

        {error && <div style={modalStyles.error}>{error}</div>}

        <form onSubmit={submit} style={modalStyles.form}>
          {flats.length > 1 && (
            <div style={modalStyles.formGroup}>
              <label style={modalStyles.label}>Visiting Flat</label>
              <select required value={form.apartmentId} onChange={set('apartmentId')} style={modalStyles.input}>
                <option value="">Select your flat</option>
                {flats.map((f) => (
                  <option key={f.id} value={f.id}>{f.unitNumber}{f.buildingName ? ` · ${f.buildingName}` : ''}</option>
                ))}
              </select>
            </div>
          )}
          <div style={modalStyles.formGroup}>
            <label style={modalStyles.label}>Guest Name</label>
            <input required maxLength={150} value={form.guestName} onChange={set('guestName')} placeholder="e.g. Rahim Uddin" style={modalStyles.input} />
          </div>
          <div style={modalStyles.formGroup}>
            <label style={modalStyles.label}>How Many Persons</label>
            <input type="number" required min={1} max={20} value={form.numberOfGuests} onChange={set('numberOfGuests')} style={modalStyles.input} />
          </div>
          <div style={styles.twoCol}>
            <div style={modalStyles.formGroup}>
              <label style={modalStyles.label}>Visit Date</label>
              <input type="date" required min={todayISO()} max={plusDaysISO(30)} value={form.visitDate} onChange={set('visitDate')} style={modalStyles.input} />
            </div>
            <div style={modalStyles.formGroup}>
              <label style={modalStyles.label}>Expected Time (optional)</label>
              <input type="time" value={form.expectedTime} onChange={set('expectedTime')} style={modalStyles.input} />
            </div>
          </div>
          <div style={modalStyles.footer}>
            <button type="button" onClick={onClose} style={modalStyles.cancelBtn}>Cancel</button>
            <button type="submit" disabled={saving} style={modalStyles.submitBtn}>{saving ? 'Submitting...' : 'Submit Request'}</button>
          </div>
        </form>
      </div>
    </div>
  );
};

/* ----------------------------- Decision modal (manager) ----------------------------- */

const DecisionModal = ({ pass, approve, onClose, onSaved }) => {
  const [note, setNote] = useState('');
  const [saving, setSaving] = useState(false);
  const [error, setError] = useState('');

  const submit = async (e) => {
    e.preventDefault();
    setSaving(true);
    setError('');
    try {
      await decideGuestPass(pass.id, { approve, note });
      onSaved();
      onClose();
    } catch (err) {
      setError(err.message || 'Could not save the decision');
    } finally {
      setSaving(false);
    }
  };

  return (
    <div style={modalStyles.overlay}>
      <div style={modalStyles.card}>
        <div style={modalStyles.header}>
          <div style={{ display: 'flex', alignItems: 'center', gap: '8px' }}>
            {approve ? <Check size={20} color="var(--status-occupied-text)" /> : <Ban size={20} color="var(--status-vacant-text)" />}
            <h3 style={{ fontSize: '17px', fontWeight: 600 }}>{approve ? 'Approve' : 'Deny'} guest: {pass.guestName}</h3>
          </div>
          <button onClick={onClose} style={modalStyles.closeBtn}><X size={18} /></button>
        </div>
        {error && <div style={modalStyles.error}>{error}</div>}
        <form onSubmit={submit} style={modalStyles.form}>
          <p style={{ fontSize: '13.5px', color: 'var(--text-secondary)' }}>
            Flat {pass.unitNumber} · {pass.residentName} · {formatDate(pass.visitDate)}
            {approve && <><br />A 3-digit gate code will be shown to the resident only. The guest tells it to security at the gate.</>}
          </p>
          <div style={modalStyles.formGroup}>
            <label style={modalStyles.label}>{approve ? 'Note (optional)' : 'Reason (optional)'}</label>
            <input maxLength={255} value={note} onChange={(e) => setNote(e.target.value)} style={modalStyles.input}
              placeholder={approve ? 'e.g. Use the main gate' : 'e.g. Building closed for maintenance that day'} />
          </div>
          <div style={modalStyles.footer}>
            <button type="button" onClick={onClose} style={modalStyles.cancelBtn}>Cancel</button>
            <button type="submit" disabled={saving}
              style={{ ...modalStyles.submitBtn, ...(approve ? {} : { backgroundColor: 'var(--status-vacant-text)' }) }}>
              {saving ? 'Saving...' : approve ? 'Approve & Issue Code' : 'Deny Request'}
            </button>
          </div>
        </form>
      </div>
    </div>
  );
};

/* ----------------------------- Gate check panel (security) ----------------------------- */

const VerifiedPopup = ({ result, onClose }) => (
  <div style={modalStyles.overlay} onClick={onClose}>
    <div style={styles.verifiedCard} onClick={(e) => e.stopPropagation()}>
      <BadgeCheck size={56} color="var(--status-occupied-text)" />
      <div style={styles.verifiedTitle}>{result.message || 'Guest Verified!'}</div>
      <div style={styles.verifiedGrid}>
        <div>
          <div style={styles.verifiedLabel}>Flat</div>
          <div style={styles.verifiedValue}>{result.unitNumber}</div>
        </div>
        <div>
          <div style={styles.verifiedLabel}>Floor</div>
          <div style={styles.verifiedValue}>{result.floorNumber ?? '—'}</div>
        </div>
      </div>
      <button onClick={onClose} style={{ ...styles.primaryBtn, justifyContent: 'center', width: '100%' }}>OK</button>
    </div>
  </div>
);

const GateCheck = ({ onCheckedIn }) => {
  const [code, setCode] = useState('');
  const [result, setResult] = useState(null);
  const [error, setError] = useState('');
  const [busy, setBusy] = useState(false);

  const verify = async (e) => {
    e.preventDefault();
    setError('');
    if (!/^\d{3}$/.test(code)) {
      setError('Enter the 3-digit code the guest gives you.');
      return;
    }
    setBusy(true);
    try {
      setResult(await verifyGuestCode(code));
      setCode('');
      onCheckedIn();
    } catch (err) {
      setError(err.message || 'Code not valid');
    } finally {
      setBusy(false);
    }
  };

  return (
    <div style={styles.gatePanel}>
      <div style={styles.gateTitle}><ShieldCheck size={18} /> Gate Check</div>
      <p style={{ fontSize: '13px', color: 'var(--text-secondary)' }}>Ask the guest for their 3-digit code and enter it below.</p>
      <form onSubmit={verify} style={styles.gateForm}>
        <input
          inputMode="numeric"
          maxLength={3}
          value={code}
          onChange={(e) => setCode(e.target.value.replace(/\D/g, '').slice(0, 3))}
          placeholder="000"
          style={styles.codeInput}
          className="tabular-nums"
          aria-label="Guest code"
        />
        <button type="submit" disabled={busy} style={styles.primaryBtn}>{busy ? 'Checking...' : 'Verify Code'}</button>
      </form>

      {error && <div style={{ ...modalStyles.error, margin: 0 }}>{error}</div>}
      {result && <VerifiedPopup result={result} onClose={() => setResult(null)} />}
    </div>
  );
};

/* ----------------------------- Main page ----------------------------- */

export const GuestAshbe = () => {
  const { user } = useContext(AuthContext);
  const role = user?.role;
  const isResident = role === 'RESIDENT';
  const isManager = role === 'MANAGER' || role === 'ADMIN';
  const isSecurity = role === 'SECURITY';

  const [passes, setPasses] = useState([]);
  const [flats, setFlats] = useState([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [filter, setFilter] = useState(isManager ? 'PENDING' : isSecurity ? 'TODAY' : 'ALL');
  const [showRequest, setShowRequest] = useState(false);
  const [decision, setDecision] = useState(null); // { pass, approve }

  const load = useCallback(async () => {
    setLoading(true);
    setError('');
    try {
      setPasses((await getGuestPasses()) || []);
      window.dispatchEvent(new Event(GUEST_PASSES_CHANGED)); // keep the sidebar count in sync
    } catch (err) {
      setError(err.message || 'Failed to load guest passes');
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    load();
  }, [load]);

  // Residents: find their flats so they can pick one if they live in more than one
  useEffect(() => {
    if (!isResident || !user?.id) return;
    getApartments({ residentId: user.id })
      .then((list) => setFlats(list || []))
      .catch(() => setFlats([]));
  }, [isResident, user?.id]);

  const today = todayISO();
  const isLive = (p) => p.status === 'APPROVED' && !p.expired;

  const filters = useMemo(() => {
    if (isManager) {
      return [
        { key: 'PENDING', label: 'Pending', test: (p) => p.status === 'PENDING' },
        { key: 'APPROVED', label: 'Approved', test: isLive },
        { key: 'ALL', label: 'All', test: () => true },
      ];
    }
    if (isSecurity) {
      return [
        { key: 'TODAY', label: "Today's Guests", test: (p) => p.visitDate === today && (isLive(p) || p.status === 'CHECKED_IN') },
        { key: 'UPCOMING', label: 'Upcoming', test: (p) => p.visitDate > today && isLive(p) },
        { key: 'PENDING', label: 'Awaiting Approval', test: (p) => p.status === 'PENDING' },
        { key: 'ALL', label: 'All', test: () => true },
      ];
    }
    return [
      { key: 'ALL', label: 'All My Requests', test: () => true },
      { key: 'ACTIVE', label: 'Active', test: (p) => p.status === 'PENDING' || isLive(p) },
    ];
  }, [isManager, isSecurity, today]);

  const activeFilter = filters.find((f) => f.key === filter) || filters[0];
  const visible = passes.filter(activeFilter.test);
  const countFor = (f) => passes.filter(f.test).length;

  const handleCancel = async (pass) => {
    if (!window.confirm(`Cancel the guest pass for ${pass.guestName}?`)) return;
    try {
      await cancelGuestPass(pass.id);
      await load();
    } catch (err) {
      alert(err.message || 'Could not cancel the pass');
    }
  };

  const subtitle = isManager
    ? 'Review guest requests from residents. Approving sends a gate code to the resident only.'
    : isSecurity
    ? 'Enter the 3-digit code each guest tells you. A match checks the guest in.'
    : 'Request entry for your guests. Share the gate code with them once the request is approved.';

  if (!isResident && !isManager && !isSecurity) {
    return (
      <div style={styles.empty}>
        <DoorOpen size={28} color="var(--text-muted)" />
        <p>Guest Ashbe is available to residents, managers and security personnel.</p>
      </div>
    );
  }

  return (
    <div style={styles.container}>
      <div style={styles.pageHeader}>
        <div>
          <h1 style={styles.pageTitle}>Guest Ashbe</h1>
          <p style={styles.pageSubtitle}>{subtitle}</p>
        </div>
        {isResident && (
          <button onClick={() => setShowRequest(true)} style={styles.primaryBtn}>
            <Plus size={16} /> Request Guest Pass
          </button>
        )}
      </div>

      {isSecurity && <GateCheck onCheckedIn={load} />}

      <div style={styles.tabBar}>
        {filters.map((f) => {
          const n = countFor(f);
          const active = f.key === activeFilter.key;
          return (
            <button key={f.key} onClick={() => setFilter(f.key)} style={{ ...styles.tab, ...(active ? styles.tabActive : {}) }}>
              {f.label}
              {n > 0 && f.key !== 'ALL' && <span style={styles.tabBadge}>{n > 99 ? '99+' : n}</span>}
            </button>
          );
        })}
      </div>

      {error && <div style={{ ...modalStyles.error, margin: 0 }}>{error}</div>}

      {loading ? (
        <div style={styles.loading}>Loading guest passes...</div>
      ) : visible.length === 0 ? (
        <div style={styles.empty}>
          <DoorOpen size={28} color="var(--text-muted)" />
          <p>
            {isResident && filter === 'ALL' ? 'You have not requested any guest passes yet.' : 'Nothing here right now.'}
          </p>
          {isResident && (
            <button onClick={() => setShowRequest(true)} style={styles.primaryBtn}><Plus size={16} /> Request Guest Pass</button>
          )}
        </div>
      ) : (
        <div style={styles.list}>
          {visible.map((p) => (
            <div key={p.id} style={styles.card}>
              <div style={styles.cardTop}>
                <div style={styles.pillRow}>
                  <StatusPill pass={p} />
                  <Pill>Flat {p.unitNumber}{p.floorNumber != null ? ` · Floor ${p.floorNumber}` : ''}</Pill>
                  {p.visitDate === today && <Pill tone="blue">Today</Pill>}
                </div>
                <div style={styles.pillRow}>
                  {isManager && p.status === 'PENDING' && (
                    <>
                      <button onClick={() => setDecision({ pass: p, approve: true })} style={styles.approveBtn}><Check size={14} /> Approve</button>
                      <button onClick={() => setDecision({ pass: p, approve: false })} style={styles.denyBtn}><Ban size={14} /> Deny</button>
                    </>
                  )}
                  {isResident && (p.status === 'PENDING' || isLive(p)) && (
                    <button onClick={() => handleCancel(p)} style={styles.ghostBtn}>Cancel</button>
                  )}
                </div>
              </div>

              <div style={styles.cardTitle}>{p.guestName}</div>
              <div style={styles.metaRow}>
                <span><CalendarDays size={13} /> {formatDate(p.visitDate)}</span>
                {p.expectedTime && <span><Clock size={13} /> {p.expectedTime}</span>}
                <span><Users size={13} /> {p.numberOfGuests} person{p.numberOfGuests > 1 ? 's' : ''}</span>
              </div>
              {!isResident && <div style={styles.subText}>Requested by {p.residentName}{p.residentPhone ? ` · ${p.residentPhone}` : ''}</div>}

              {isResident && p.accessCode && isLive(p) && (
                <CodeBox code={p.accessCode} caption="Gate code: share this with your guest" />
              )}
              {!isResident && isLive(p) && (
                <div style={styles.subText}><KeyRound size={12} /> Code issued to the resident. The guest will tell it at the gate.</div>
              )}

              {p.status === 'DENIED' && p.decisionNote && <div style={styles.deniedNote}>Reason: {p.decisionNote}</div>}
              {p.status === 'APPROVED' && p.decisionNote && <div style={styles.subText}>Note from management: {p.decisionNote}</div>}
              {p.status === 'CHECKED_IN' && (
                <div style={styles.subText}>Entered {formatTime(p.checkedInAt)}{p.checkedInByName ? `, checked in by ${p.checkedInByName}` : ''}</div>
              )}
              {p.decidedByName && p.status !== 'PENDING' && p.status !== 'CANCELLED' && (
                <div style={styles.meta}>{p.status === 'DENIED' ? 'Denied' : 'Approved'} by {p.decidedByName}</div>
              )}
            </div>
          ))}
        </div>
      )}

      {showRequest && <RequestModal flats={flats} onClose={() => setShowRequest(false)} onSaved={load} />}
      {decision && <DecisionModal pass={decision.pass} approve={decision.approve} onClose={() => setDecision(null)} onSaved={load} />}
    </div>
  );
};

const styles = {
  container: { display: 'flex', flexDirection: 'column', gap: '24px' },
  pageHeader: { display: 'flex', alignItems: 'center', justifyContent: 'space-between', flexWrap: 'wrap', gap: '12px' },
  pageTitle: { fontSize: '22px', fontWeight: 700, letterSpacing: '-0.02em' },
  pageSubtitle: { fontSize: '13px', color: 'var(--text-secondary)', marginTop: '4px', maxWidth: '640px' },
  primaryBtn: {
    display: 'inline-flex', alignItems: 'center', gap: '6px', padding: '9px 16px', backgroundColor: 'var(--brand-primary)',
    color: '#FFFFFF', borderRadius: '8px', fontWeight: 600, fontSize: '13px',
  },
  approveBtn: {
    display: 'inline-flex', alignItems: 'center', gap: '5px', padding: '6px 12px', borderRadius: '6px', fontSize: '12.5px',
    fontWeight: 600, color: '#FFFFFF', backgroundColor: 'var(--status-occupied-text)',
  },
  denyBtn: {
    display: 'inline-flex', alignItems: 'center', gap: '5px', padding: '6px 12px', borderRadius: '6px', fontSize: '12.5px',
    fontWeight: 600, color: 'var(--status-vacant-text)', border: '1px solid var(--status-vacant-border)',
    backgroundColor: 'var(--status-vacant-bg)',
  },
  ghostBtn: {
    padding: '6px 12px', borderRadius: '6px', fontSize: '12.5px', fontWeight: 500, color: 'var(--text-secondary)',
    border: '1px solid var(--border-hairline)',
  },
  gatePanel: {
    display: 'flex', flexDirection: 'column', gap: '12px', padding: '20px', borderRadius: '10px',
    border: '1px solid var(--border-hairline)', backgroundColor: 'var(--bg-surface)',
  },
  gateTitle: { display: 'flex', alignItems: 'center', gap: '8px', fontWeight: 600, fontSize: '15px' },
  gateForm: { display: 'flex', gap: '10px', alignItems: 'center', flexWrap: 'wrap' },
  codeInput: {
    width: '120px', padding: '10px 12px', fontSize: '24px', letterSpacing: '0.3em', textAlign: 'center', borderRadius: '8px',
    border: '1px solid var(--border-strong)', outline: 'none',
  },
  tabBar: { display: 'flex', gap: '4px', borderBottom: '1px solid var(--border-hairline)', overflowX: 'auto' },
  tab: {
    display: 'inline-flex', alignItems: 'center', gap: '6px', padding: '10px 14px', fontSize: '13.5px', fontWeight: 500,
    color: 'var(--text-secondary)', borderBottom: '2px solid transparent', marginBottom: '-1px', whiteSpace: 'nowrap',
  },
  tabActive: { color: 'var(--brand-primary)', borderBottom: '2px solid var(--brand-primary)', fontWeight: 600 },
  tabBadge: {
    minWidth: '18px', height: '18px', padding: '0 5px', borderRadius: '999px', display: 'inline-flex', alignItems: 'center',
    justifyContent: 'center', fontSize: '11px', fontWeight: 700, color: '#FFFFFF', backgroundColor: 'var(--status-vacant-text)',
  },
  list: { display: 'flex', flexDirection: 'column', gap: '12px' },
  card: {
    backgroundColor: 'var(--bg-surface)', border: '1px solid var(--border-hairline)', borderRadius: '10px', padding: '20px',
    display: 'flex', flexDirection: 'column', gap: '8px',
  },
  cardTop: { display: 'flex', alignItems: 'center', justifyContent: 'space-between', gap: '8px', flexWrap: 'wrap' },
  pillRow: { display: 'flex', gap: '8px', alignItems: 'center', flexWrap: 'wrap' },
  cardTitle: { fontSize: '16px', fontWeight: 600 },
  metaRow: {
    display: 'flex', gap: '16px', flexWrap: 'wrap', fontSize: '13px', color: 'var(--text-secondary)', alignItems: 'center',
  },
  subText: { fontSize: '12.5px', color: 'var(--text-secondary)', display: 'flex', alignItems: 'center', gap: '5px' },
  meta: { fontSize: '12px', color: 'var(--text-muted)' },
  deniedNote: {
    fontSize: '13px', color: 'var(--status-vacant-text)', backgroundColor: 'var(--status-vacant-bg)',
    border: '1px solid var(--status-vacant-border)', borderRadius: '8px', padding: '8px 12px',
  },
  codeBox: {
    display: 'flex', alignItems: 'center', gap: '12px', alignSelf: 'flex-start', padding: '10px 16px', borderRadius: '10px',
    color: 'var(--brand-primary)', backgroundColor: 'var(--brand-tint)', border: '1px solid var(--brand-primary)',
  },
  codeCaption: { fontSize: '11.5px', fontWeight: 600, letterSpacing: '0.04em', textTransform: 'uppercase' },
  code: { fontSize: '28px', fontWeight: 700, letterSpacing: '0.25em', color: 'var(--text-primary)' },
  verifiedCard: {
    display: 'flex', flexDirection: 'column', alignItems: 'center', gap: '16px', width: '100%', maxWidth: '360px',
    padding: '32px 28px', borderRadius: '16px', backgroundColor: 'var(--bg-surface)', border: '1px solid var(--status-occupied-border)',
    boxShadow: '0 20px 25px -5px rgba(15, 23, 42, 0.15)', textAlign: 'center',
  },
  verifiedTitle: { fontSize: '22px', fontWeight: 700, color: 'var(--status-occupied-text)' },
  verifiedGrid: { display: 'grid', gridTemplateColumns: '1fr 1fr', gap: '24px', width: '100%' },
  verifiedLabel: { fontSize: '12px', fontWeight: 600, letterSpacing: '0.05em', textTransform: 'uppercase', color: 'var(--text-muted)' },
  verifiedValue: { fontSize: '30px', fontWeight: 700, color: 'var(--text-primary)' },
  twoCol: { display: 'grid', gridTemplateColumns: '1fr 1fr', gap: '12px' },
  pill: {
    display: 'inline-flex', alignItems: 'center', padding: '2px 8px', borderRadius: '999px', border: '1px solid',
    fontSize: '11px', fontWeight: 600, letterSpacing: '0.04em', textTransform: 'uppercase', whiteSpace: 'nowrap',
  },
  empty: {
    display: 'flex', flexDirection: 'column', alignItems: 'center', gap: '12px', padding: '48px 20px', fontSize: '14px',
    color: 'var(--text-secondary)', backgroundColor: 'var(--bg-surface)', border: '1px dashed var(--border-strong)', borderRadius: '10px',
  },
  loading: { padding: '40px', textAlign: 'center', color: 'var(--text-muted)', fontSize: '14px' },
};

export default GuestAshbe;
