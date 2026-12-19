import React, { useCallback, useContext, useEffect, useMemo, useState } from 'react';
import {
  Package,
  PackageCheck,
  Plus,
  X,
  KeyRound,
  ShieldCheck,
  Truck,
  Clock,
} from 'lucide-react';
import { AuthContext } from '../../context/AuthContext';
import { getParcels, getParcelUnits, logParcel, collectParcel } from '../../services/api';
import { modalStyles } from '../../components/modals/CreateBuildingModal';

/* =============================================================================
   Parcel Register (Feature 15): parcels logged at the gate and handed over
   - Security: logs a parcel for a flat in their assigned buildings, lists the
     register, and enters the resident's 4-digit pickup code to hand it over
   - Resident: sees own parcels and the pickup code while a parcel is waiting
   - Manager/Admin: read-only view of parcels in their buildings (no codes)
   ============================================================================= */

const formatDateTime = (value) => {
  if (!value) return '—';
  const d = new Date(value);
  return d.toLocaleString('en-GB', { day: '2-digit', month: 'short', year: 'numeric', hour: '2-digit', minute: '2-digit' });
};

const STATUS = {
  RECEIVED: { label: 'Waiting at desk', tone: 'amber' },
  COLLECTED: { label: 'Collected', tone: 'green' },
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

const StatusPill = ({ parcel }) => (
  <Pill tone={STATUS[parcel.status]?.tone}>{STATUS[parcel.status]?.label || parcel.status}</Pill>
);

const CodeBox = ({ code }) => (
  <div style={styles.codeBox}>
    <KeyRound size={18} />
    <div>
      <div style={styles.codeCaption}>Pickup code: show this at the security desk</div>
      <div style={styles.code} className="tabular-nums">{code}</div>
    </div>
  </div>
);

/* ----------------------------- Log parcel modal (security) ----------------------------- */

const LogParcelModal = ({ units, onClose, onSaved }) => {
  const [form, setForm] = useState({ apartmentId: '', courierName: '', description: '' });
  const [saving, setSaving] = useState(false);
  const [error, setError] = useState('');
  const set = (k) => (e) => setForm({ ...form, [k]: e.target.value });

  const submit = async (e) => {
    e.preventDefault();
    setSaving(true);
    setError('');
    try {
      await logParcel({
        apartmentId: Number(form.apartmentId),
        courierName: form.courierName,
        description: form.description,
      });
      onSaved();
      onClose();
    } catch (err) {
      setError(err.message || 'Could not log the parcel');
    } finally {
      setSaving(false);
    }
  };

  return (
    <div style={modalStyles.overlay}>
      <div style={{ ...modalStyles.card, maxHeight: '90vh', overflowY: 'auto' }}>
        <div style={modalStyles.header}>
          <div style={{ display: 'flex', alignItems: 'center', gap: '8px' }}>
            <Package size={20} color="var(--brand-primary)" />
            <h3 style={{ fontSize: '17px', fontWeight: 600 }}>Log a Parcel</h3>
          </div>
          <button onClick={onClose} style={modalStyles.closeBtn}><X size={18} /></button>
        </div>

        {error && <div style={modalStyles.error}>{error}</div>}

        <form onSubmit={submit} style={modalStyles.form}>
          <div style={modalStyles.formGroup}>
            <label style={modalStyles.label}>Flat the parcel is for</label>
            <select required value={form.apartmentId} onChange={set('apartmentId')} style={modalStyles.input}>
              <option value="">Select the flat</option>
              {units.map((u) => (
                <option key={u.apartmentId} value={u.apartmentId}>
                  {u.unitNumber}{u.floorNumber != null ? ` · Floor ${u.floorNumber}` : ''} · {u.residentName}{u.buildingName ? ` · ${u.buildingName}` : ''}
                </option>
              ))}
            </select>
          </div>
          <div style={modalStyles.formGroup}>
            <label style={modalStyles.label}>Courier or Sender</label>
            <input required maxLength={120} value={form.courierName} onChange={set('courierName')}
              placeholder="e.g. Pathao, Amazon, Foodpanda" style={modalStyles.input} />
          </div>
          <div style={modalStyles.formGroup}>
            <label style={modalStyles.label}>Description (optional)</label>
            <input maxLength={255} value={form.description} onChange={set('description')}
              placeholder="e.g. Small box, 1 envelope" style={modalStyles.input} />
          </div>
          <p style={{ fontSize: '12.5px', color: 'var(--text-secondary)' }}>
            A 4-digit pickup code will be shown to the flat&rsquo;s resident only. The resident tells it to security at collection.
          </p>
          <div style={modalStyles.footer}>
            <button type="button" onClick={onClose} style={modalStyles.cancelBtn}>Cancel</button>
            <button type="submit" disabled={saving} style={modalStyles.submitBtn}>{saving ? 'Saving...' : 'Log Parcel'}</button>
          </div>
        </form>
      </div>
    </div>
  );
};

/* ----------------------------- Handover panel (security) ----------------------------- */

const CollectedPopup = ({ result, onClose }) => (
  <div style={modalStyles.overlay} onClick={onClose}>
    <div style={styles.verifiedCard} onClick={(e) => e.stopPropagation()}>
      <PackageCheck size={56} color="var(--status-occupied-text)" />
      <div style={styles.verifiedTitle}>Parcel Handed Over</div>
      <div style={styles.verifiedGrid}>
        <div>
          <div style={styles.verifiedLabel}>Flat</div>
          <div style={styles.verifiedValue}>{result.unitNumber}</div>
        </div>
        <div>
          <div style={styles.verifiedLabel}>Resident</div>
          <div style={styles.verifiedName}>{result.residentName}</div>
        </div>
      </div>
      <div style={{ fontSize: '13px', color: 'var(--text-secondary)' }}>
        {result.courierName}{result.description ? ` · ${result.description}` : ''}
      </div>
      <button onClick={onClose} style={{ ...styles.primaryBtn, justifyContent: 'center', width: '100%' }}>OK</button>
    </div>
  </div>
);

const HandoverPanel = ({ onCollected }) => {
  const [code, setCode] = useState('');
  const [result, setResult] = useState(null);
  const [error, setError] = useState('');
  const [busy, setBusy] = useState(false);

  const submit = async (e) => {
    e.preventDefault();
    setError('');
    if (!/^\d{4}$/.test(code)) {
      setError('Enter the 4-digit pickup code the resident gives you.');
      return;
    }
    setBusy(true);
    try {
      setResult(await collectParcel(code));
      setCode('');
      onCollected();
    } catch (err) {
      setError(err.message || 'Code not valid');
    } finally {
      setBusy(false);
    }
  };

  return (
    <div style={styles.handoverPanel}>
      <div style={styles.panelTitle}><ShieldCheck size={18} /> Hand Over Parcel</div>
      <p style={{ fontSize: '13px', color: 'var(--text-secondary)' }}>
        Ask the resident for their 4-digit pickup code and enter it below to mark the parcel as collected.
      </p>
      <form onSubmit={submit} style={styles.handoverForm}>
        <input
          inputMode="numeric"
          maxLength={4}
          value={code}
          onChange={(e) => setCode(e.target.value.replace(/\D/g, '').slice(0, 4))}
          placeholder="0000"
          style={styles.codeInput}
          className="tabular-nums"
          aria-label="Pickup code"
        />
        <button type="submit" disabled={busy} style={styles.primaryBtn}>{busy ? 'Checking...' : 'Hand Over'}</button>
      </form>

      {error && <div style={{ ...modalStyles.error, margin: 0 }}>{error}</div>}
      {result && <CollectedPopup result={result} onClose={() => setResult(null)} />}
    </div>
  );
};

/* ----------------------------- Main page ----------------------------- */

export const ParcelRegister = () => {
  const { user } = useContext(AuthContext);
  const role = user?.role;
  const isResident = role === 'RESIDENT';
  const isManager = role === 'MANAGER' || role === 'ADMIN';
  const isSecurity = role === 'SECURITY';

  const [parcels, setParcels] = useState([]);
  const [units, setUnits] = useState([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [filter, setFilter] = useState(isSecurity ? 'RECEIVED' : 'ALL');
  const [showLog, setShowLog] = useState(false);

  const load = useCallback(async () => {
    setLoading(true);
    setError('');
    try {
      setParcels((await getParcels()) || []);
    } catch (err) {
      setError(err.message || 'Failed to load parcels');
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    load();
  }, [load]);

  // Security: flats with a resident in their assigned buildings, for the log form
  useEffect(() => {
    if (!isSecurity) return;
    getParcelUnits()
      .then((list) => setUnits(list || []))
      .catch(() => setUnits([]));
  }, [isSecurity]);

  const filters = useMemo(() => {
    if (isResident) {
      return [
        { key: 'ALL', label: 'All My Parcels', test: () => true },
        { key: 'RECEIVED', label: 'Waiting at Desk', test: (p) => p.status === 'RECEIVED' },
      ];
    }
    return [
      { key: 'RECEIVED', label: 'Waiting at Desk', test: (p) => p.status === 'RECEIVED' },
      { key: 'COLLECTED', label: 'Collected', test: (p) => p.status === 'COLLECTED' },
      { key: 'ALL', label: 'All', test: () => true },
    ];
  }, [isResident]);

  const activeFilter = filters.find((f) => f.key === filter) || filters[0];
  const visible = parcels.filter(activeFilter.test);
  const countFor = (f) => parcels.filter(f.test).length;

  const subtitle = isSecurity
    ? 'Log every parcel that arrives at the gate, then enter the resident\u2019s 4-digit pickup code to hand it over.'
    : isManager
    ? 'Read-only view of parcels logged at the gate for your buildings. Pickup codes are shown to residents only.'
    : 'Parcels waiting for you at the security desk. Show the pickup code to collect yours.';

  if (!isResident && !isManager && !isSecurity) {
    return (
      <div style={styles.empty}>
        <Package size={28} color="var(--text-muted)" />
        <p>Parcel Register is available to residents, managers and security personnel.</p>
      </div>
    );
  }

  return (
    <div style={styles.container}>
      <div style={styles.pageHeader}>
        <div>
          <h1 style={styles.pageTitle}>Parcel Register</h1>
          <p style={styles.pageSubtitle}>{subtitle}</p>
        </div>
        {isSecurity && (
          <button onClick={() => setShowLog(true)} style={styles.primaryBtn}>
            <Plus size={16} /> Log Parcel
          </button>
        )}
      </div>

      {isSecurity && <HandoverPanel onCollected={load} />}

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
        <div style={styles.loading}>Loading parcels...</div>
      ) : visible.length === 0 ? (
        <div style={styles.empty}>
          <Package size={28} color="var(--text-muted)" />
          <p>{isResident ? 'You have no parcels waiting or collected yet.' : 'No parcels here right now.'}</p>
        </div>
      ) : (
        <div style={styles.list}>
          {visible.map((p) => (
            <div key={p.id} style={styles.card}>
              <div style={styles.cardTop}>
                <div style={styles.pillRow}>
                  <StatusPill parcel={p} />
                  <Pill>Flat {p.unitNumber}{p.floorNumber != null ? ` · Floor ${p.floorNumber}` : ''}</Pill>
                  {!isResident && p.buildingName && <Pill>{p.buildingName}</Pill>}
                </div>
              </div>

              <div style={styles.cardTitle}><Truck size={16} /> {p.courierName}</div>
              {p.description && <div style={styles.description}>{p.description}</div>}

              <div style={styles.metaRow}>
                <span><Clock size={13} /> Arrived {formatDateTime(p.receivedAt)}</span>
                {p.loggedByName && <span>Logged by {p.loggedByName}</span>}
              </div>

              {!isResident && (
                <div style={styles.subText}>For {p.residentName} · Flat {p.unitNumber}</div>
              )}

              {isResident && p.pickupCode && p.status === 'RECEIVED' && <CodeBox code={p.pickupCode} />}
              {isResident && p.status === 'RECEIVED' && (
                <div style={styles.subText}>Collect it from the security desk with the code above.</div>
              )}

              {p.status === 'COLLECTED' && (
                <div style={styles.subText}>
                  Collected {formatDateTime(p.collectedAt)}{p.collectedByName ? ` · handed over by ${p.collectedByName}` : ''}
                </div>
              )}
            </div>
          ))}
        </div>
      )}

      {showLog && <LogParcelModal units={units} onClose={() => setShowLog(false)} onSaved={load} />}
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
  handoverPanel: {
    display: 'flex', flexDirection: 'column', gap: '12px', padding: '20px', borderRadius: '10px',
    border: '1px solid var(--border-hairline)', backgroundColor: 'var(--bg-surface)',
  },
  panelTitle: { display: 'flex', alignItems: 'center', gap: '8px', fontWeight: 600, fontSize: '15px' },
  handoverForm: { display: 'flex', gap: '10px', alignItems: 'center', flexWrap: 'wrap' },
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
  cardTitle: { fontSize: '16px', fontWeight: 600, display: 'flex', alignItems: 'center', gap: '8px' },
  description: { fontSize: '13.5px', color: 'var(--text-secondary)' },
  metaRow: {
    display: 'flex', gap: '16px', flexWrap: 'wrap', fontSize: '13px', color: 'var(--text-secondary)', alignItems: 'center',
  },
  subText: { fontSize: '12.5px', color: 'var(--text-secondary)', display: 'flex', alignItems: 'center', gap: '5px' },
  codeBox: {
    display: 'flex', alignItems: 'center', gap: '12px', alignSelf: 'flex-start', padding: '10px 16px', borderRadius: '10px',
    color: 'var(--brand-primary)', backgroundColor: 'var(--brand-tint)', border: '1px solid var(--brand-primary)',
  },
  codeCaption: { fontSize: '11.5px', fontWeight: 600, letterSpacing: '0.04em', textTransform: 'uppercase' },
  code: { fontSize: '28px', fontWeight: 700, letterSpacing: '0.25em', color: 'var(--text-primary)' },
  verifiedCard: {
    display: 'flex', flexDirection: 'column', alignItems: 'center', gap: '16px', width: '100%', maxWidth: '380px',
    padding: '32px 28px', borderRadius: '16px', backgroundColor: 'var(--bg-surface)', border: '1px solid var(--status-occupied-border)',
    boxShadow: '0 20px 25px -5px rgba(15, 23, 42, 0.15)', textAlign: 'center',
  },
  verifiedTitle: { fontSize: '22px', fontWeight: 700, color: 'var(--status-occupied-text)' },
  verifiedGrid: { display: 'grid', gridTemplateColumns: '1fr 1fr', gap: '24px', width: '100%' },
  verifiedLabel: { fontSize: '12px', fontWeight: 600, letterSpacing: '0.05em', textTransform: 'uppercase', color: 'var(--text-muted)' },
  verifiedValue: { fontSize: '30px', fontWeight: 700, color: 'var(--text-primary)' },
  verifiedName: { fontSize: '18px', fontWeight: 700, color: 'var(--text-primary)', marginTop: '8px' },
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

export default ParcelRegister;
