import React, { useCallback, useContext, useEffect, useMemo, useState } from 'react';
import { Siren, Plus, X, Clock, CheckCircle2, MapPin, User as UserIcon } from 'lucide-react';
import { AuthContext } from '../../context/AuthContext';
import { getIncidents, reportIncident, resolveIncident, getBuildings, getApartments } from '../../services/api';
import { modalStyles } from '../../components/modals/CreateBuildingModal';

/* =============================================================================
   Incident Reporting (Feature 17): building users report incidents and the
   building's manager marks them resolved. No alerts are sent here; Feature 18
   (Smart Notifications) will listen to the events published by the server.
   ============================================================================= */

const formatDateTime = (value) => {
  if (!value) return '—';
  const d = new Date(value);
  return d.toLocaleString('en-GB', { day: '2-digit', month: 'short', year: 'numeric', hour: '2-digit', minute: '2-digit' });
};

const TYPE_LABELS = {
  WATER_LEAKAGE: 'Water Leakage',
  POWER_FAILURE: 'Power Failure',
  SECURITY_CONCERN: 'Security Concern',
  OTHER: 'Other',
};

const STATUS = {
  OPEN: { label: 'Open', tone: 'amber' },
  RESOLVED: { label: 'Resolved', tone: 'green' },
};

const TYPE_TONE = {
  WATER_LEAKAGE: 'blue',
  POWER_FAILURE: 'amber',
  SECURITY_CONCERN: 'red',
  OTHER: 'neutral',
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

/* ----------------------------- Report incident modal ----------------------------- */

const ReportIncidentModal = ({ isResident, onClose, onSaved }) => {
  const [buildings, setBuildings] = useState([]);
  const [flats, setFlats] = useState([]);
  const [form, setForm] = useState({ buildingId: '', apartmentId: '', type: 'WATER_LEAKAGE', note: '' });
  const [saving, setSaving] = useState(false);
  const [error, setError] = useState('');
  const set = (k) => (e) => setForm({ ...form, [k]: e.target.value });

  useEffect(() => {
    if (isResident) return;
    getBuildings().then((list) => {
      const rows = list || [];
      setBuildings(rows);
      if (rows.length === 1) setForm((f) => ({ ...f, buildingId: String(rows[0].id) }));
    }).catch(() => setBuildings([]));
  }, [isResident]);

  useEffect(() => {
    if (isResident || !form.buildingId) { setFlats([]); return; }
    getApartments({ buildingId: form.buildingId })
      .then((list) => setFlats((list || []).filter((a) => String(a.buildingId) === String(form.buildingId))))
      .catch(() => setFlats([]));
  }, [isResident, form.buildingId]);

  const submit = async (e) => {
    e.preventDefault();
    setError('');
    if (!form.note.trim()) {
      setError('Please describe the incident.');
      return;
    }
    setSaving(true);
    try {
      const payload = { type: form.type, note: form.note };
      if (!isResident) {
        payload.buildingId = Number(form.buildingId);
        if (form.apartmentId) payload.apartmentId = Number(form.apartmentId);
      }
      await reportIncident(payload);
      onSaved();
      onClose();
    } catch (err) {
      setError(err.message || 'Could not report the incident');
    } finally {
      setSaving(false);
    }
  };

  return (
    <div style={modalStyles.overlay}>
      <div style={{ ...modalStyles.card, maxHeight: '90vh', overflowY: 'auto' }}>
        <div style={modalStyles.header}>
          <div style={{ display: 'flex', alignItems: 'center', gap: '8px' }}>
            <Siren size={20} color="var(--brand-primary)" />
            <h3 style={{ fontSize: '17px', fontWeight: 600 }}>Report an Incident</h3>
          </div>
          <button onClick={onClose} style={modalStyles.closeBtn}><X size={18} /></button>
        </div>

        {error && <div style={modalStyles.error}>{error}</div>}

        <form onSubmit={submit} style={modalStyles.form}>
          {!isResident && (
            <div style={modalStyles.formGroup}>
              <label style={modalStyles.label}>Building</label>
              <select required value={form.buildingId} onChange={(e) => setForm({ ...form, buildingId: e.target.value, apartmentId: '' })} style={modalStyles.input}>
                <option value="">Select the building</option>
                {buildings.map((b) => (
                  <option key={b.id} value={b.id}>{b.name}</option>
                ))}
              </select>
            </div>
          )}
          {!isResident && (
            <div style={modalStyles.formGroup}>
              <label style={modalStyles.label}>Flat (optional)</label>
              <select value={form.apartmentId} onChange={set('apartmentId')} style={modalStyles.input}>
                <option value="">Whole building / common area</option>
                {flats.map((a) => (
                  <option key={a.id} value={a.id}>{a.unitNumber}</option>
                ))}
              </select>
            </div>
          )}
          <div style={modalStyles.formGroup}>
            <label style={modalStyles.label}>Type</label>
            <select required value={form.type} onChange={set('type')} style={modalStyles.input}>
              {Object.entries(TYPE_LABELS).map(([value, label]) => (
                <option key={value} value={value}>{label}</option>
              ))}
            </select>
          </div>
          <div style={modalStyles.formGroup}>
            <label style={modalStyles.label}>What happened?</label>
            <textarea
              required
              maxLength={500}
              rows={4}
              value={form.note}
              onChange={set('note')}
              placeholder="e.g. Water leaking from the pipe on the 2nd floor corridor"
              style={{ ...modalStyles.input, resize: 'vertical', fontFamily: 'inherit' }}
            />
          </div>
          {isResident && (
            <p style={{ fontSize: '12.5px', color: 'var(--text-secondary)' }}>
              The incident is recorded for your flat and your building.
            </p>
          )}
          <div style={modalStyles.footer}>
            <button type="button" onClick={onClose} style={modalStyles.cancelBtn}>Cancel</button>
            <button type="submit" disabled={saving} style={modalStyles.submitBtn}>{saving ? 'Sending...' : 'Report Incident'}</button>
          </div>
        </form>
      </div>
    </div>
  );
};

/* ----------------------------- Resolve modal (manager) ----------------------------- */

const ResolveModal = ({ incident, onClose, onSaved }) => {
  const [note, setNote] = useState('');
  const [saving, setSaving] = useState(false);
  const [error, setError] = useState('');

  const submit = async (e) => {
    e.preventDefault();
    setSaving(true);
    setError('');
    try {
      await resolveIncident(incident.id, note);
      onSaved();
      onClose();
    } catch (err) {
      setError(err.message || 'Could not resolve the incident');
    } finally {
      setSaving(false);
    }
  };

  return (
    <div style={modalStyles.overlay}>
      <div style={{ ...modalStyles.card, maxHeight: '90vh', overflowY: 'auto' }}>
        <div style={modalStyles.header}>
          <div style={{ display: 'flex', alignItems: 'center', gap: '8px' }}>
            <CheckCircle2 size={20} color="var(--status-occupied-text)" />
            <h3 style={{ fontSize: '17px', fontWeight: 600 }}>Mark as Resolved</h3>
          </div>
          <button onClick={onClose} style={modalStyles.closeBtn}><X size={18} /></button>
        </div>

        {error && <div style={modalStyles.error}>{error}</div>}

        <form onSubmit={submit} style={modalStyles.form}>
          <div style={styles.quote}>
            <strong>{TYPE_LABELS[incident.type] || incident.type}</strong> · {incident.note}
          </div>
          <div style={modalStyles.formGroup}>
            <label style={modalStyles.label}>Resolution note (optional)</label>
            <textarea
              maxLength={500}
              rows={3}
              value={note}
              onChange={(e) => setNote(e.target.value)}
              placeholder="e.g. Plumber fixed the pipe"
              style={{ ...modalStyles.input, resize: 'vertical', fontFamily: 'inherit' }}
            />
          </div>
          <div style={modalStyles.footer}>
            <button type="button" onClick={onClose} style={modalStyles.cancelBtn}>Cancel</button>
            <button type="submit" disabled={saving} style={modalStyles.submitBtn}>{saving ? 'Saving...' : 'Mark Resolved'}</button>
          </div>
        </form>
      </div>
    </div>
  );
};

/* ----------------------------- Main page ----------------------------- */

export const IncidentReporting = () => {
  const { user } = useContext(AuthContext);
  const role = user?.role;
  const isResident = role === 'RESIDENT';
  const isManager = role === 'MANAGER' || role === 'ADMIN';
  const isSecurity = role === 'SECURITY';
  const canUse = isResident || isManager || isSecurity;

  const [incidents, setIncidents] = useState([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [filter, setFilter] = useState('OPEN');
  const [showReport, setShowReport] = useState(false);
  const [resolving, setResolving] = useState(null);

  const load = useCallback(async () => {
    setLoading(true);
    setError('');
    try {
      setIncidents((await getIncidents()) || []);
    } catch (err) {
      setError(err.message || 'Failed to load incidents');
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    if (canUse) load();
  }, [canUse, load]);

  const filters = useMemo(() => [
    { key: 'OPEN', label: 'Open', test: (i) => i.status === 'OPEN' },
    { key: 'RESOLVED', label: 'Resolved', test: (i) => i.status === 'RESOLVED' },
    { key: 'ALL', label: 'All', test: () => true },
  ], []);

  const activeFilter = filters.find((f) => f.key === filter) || filters[0];
  const visible = incidents.filter(activeFilter.test);
  const countFor = (f) => incidents.filter(f.test).length;

  const subtitle = isManager
    ? 'Incidents reported in your buildings. Mark each one resolved when it is handled.'
    : isSecurity
    ? 'Report incidents you see in your assigned buildings. The building manager and the flat\u2019s owner or tenant can see each report.'
    : 'Report problems in your flat and see incidents for the flats you live in or own.';

  if (!canUse) {
    return (
      <div style={styles.empty}>
        <Siren size={28} color="var(--text-muted)" />
        <p>Incident Reporting is available to residents, managers and security personnel.</p>
      </div>
    );
  }

  return (
    <div style={styles.container}>
      <div style={styles.pageHeader}>
        <div>
          <h1 style={styles.pageTitle}>Incident Reporting</h1>
          <p style={styles.pageSubtitle}>{subtitle}</p>
        </div>
        <button onClick={() => setShowReport(true)} style={styles.primaryBtn}>
          <Plus size={16} /> Report Incident
        </button>
      </div>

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
        <div style={styles.loading}>Loading incidents...</div>
      ) : visible.length === 0 ? (
        <div style={styles.empty}>
          <Siren size={28} color="var(--text-muted)" />
          <p>
            {isSecurity
              ? 'Only the building manager and the flat\u2019s owner or tenant can see incident reports.'
              : activeFilter.key === 'OPEN' ? 'No open incidents right now.' : 'No incidents here yet.'}
          </p>
        </div>
      ) : (
        <div style={styles.list}>
          {visible.map((inc) => (
            <div key={inc.id} style={styles.card}>
              <div style={styles.pillRow}>
                <Pill tone={STATUS[inc.status]?.tone}>{STATUS[inc.status]?.label || inc.status}</Pill>
                <Pill tone={TYPE_TONE[inc.type]}>{TYPE_LABELS[inc.type] || inc.type}</Pill>
                {!isResident && inc.buildingName && <Pill>{inc.buildingName}</Pill>}
                {inc.unitNumber && <Pill>Flat {inc.unitNumber}</Pill>}
              </div>

              <div style={styles.note}>{inc.note}</div>

              <div style={styles.metaRow}>
                <span><UserIcon size={13} /> Reported by {inc.reporterName}{inc.reporterRole ? ` (${inc.reporterRole.toLowerCase()})` : ''}</span>
                <span><Clock size={13} /> {formatDateTime(inc.createdAt)}</span>
                {inc.unitNumber && <span><MapPin size={13} /> Flat {inc.unitNumber}</span>}
              </div>

              {inc.status === 'RESOLVED' && (
                <div style={styles.resolvedBox}>
                  Resolved {formatDateTime(inc.resolvedAt)}{inc.resolvedByName ? ` by ${inc.resolvedByName}` : ''}
                  {inc.resolutionNote ? ` — ${inc.resolutionNote}` : ''}
                </div>
              )}

              {isManager && inc.status === 'OPEN' && (
                <div>
                  <button onClick={() => setResolving(inc)} style={styles.resolveBtn}>
                    <CheckCircle2 size={15} /> Mark Resolved
                  </button>
                </div>
              )}
            </div>
          ))}
        </div>
      )}

      {showReport && <ReportIncidentModal isResident={isResident} onClose={() => setShowReport(false)} onSaved={load} />}
      {resolving && <ResolveModal incident={resolving} onClose={() => setResolving(null)} onSaved={load} />}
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
  resolveBtn: {
    display: 'inline-flex', alignItems: 'center', gap: '6px', padding: '7px 12px', borderRadius: '8px', fontWeight: 600,
    fontSize: '12.5px', color: 'var(--status-occupied-text)', backgroundColor: 'var(--status-occupied-bg)',
    border: '1px solid var(--status-occupied-border)',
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
    display: 'flex', flexDirection: 'column', gap: '10px',
  },
  pillRow: { display: 'flex', gap: '8px', alignItems: 'center', flexWrap: 'wrap' },
  note: { fontSize: '14.5px', color: 'var(--text-primary)', whiteSpace: 'pre-wrap', lineHeight: 1.5 },
  metaRow: {
    display: 'flex', gap: '16px', flexWrap: 'wrap', fontSize: '13px', color: 'var(--text-secondary)', alignItems: 'center',
  },
  resolvedBox: {
    fontSize: '13px', color: 'var(--status-occupied-text)', backgroundColor: 'var(--status-occupied-bg)',
    border: '1px solid var(--status-occupied-border)', borderRadius: '8px', padding: '8px 12px',
  },
  quote: {
    fontSize: '13px', color: 'var(--text-secondary)', backgroundColor: 'var(--bg-subtle)', borderRadius: '8px', padding: '10px 12px',
  },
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

export default IncidentReporting;
