import React, { useCallback, useContext, useEffect, useMemo, useState } from 'react';
import {
  Wrench,
  Plus,
  X,
  Clock,
  MapPin,
  Camera,
  UserCheck,
  Play,
  CheckCircle2,
  RotateCcw,
  Lock,
  Trash2,
  AlertTriangle,
  ShieldAlert,
  CalendarClock,
} from 'lucide-react';
import { AuthContext } from '../../context/AuthContext';
import {
  getMaintenanceTickets,
  createMaintenanceTicket,
  updateMaintenanceTicketStatus,
  updateMaintenanceTicketSla,
  escalateMaintenanceTicket,
  escalateOverdueTickets,
  deleteMaintenanceTicket,
  uploadMaintenancePhoto,
  fetchMaintenancePhoto,
  getMaintenanceStaff,
  getBuildings,
} from '../../services/api';
import { modalStyles } from '../../components/modals/CreateBuildingModal';

/* =============================================================================
   Maintenance & SLA (Feature 09): residents raise maintenance tickets with
   category, flat / common-area location, priority, description and photos.
   Managers assign staff and move tickets through the status lifecycle.
   Staff update tickets assigned to them.
   Lifecycle: OPEN -> ASSIGNED -> IN_PROGRESS -> RESOLVED -> CLOSED -> REOPENED
   ============================================================================= */

const formatDateTime = (value) => {
  if (!value) return '—';
  const d = new Date(value);
  return d.toLocaleString('en-GB', { day: '2-digit', month: 'short', year: 'numeric', hour: '2-digit', minute: '2-digit' });
};

const toDateTimeLocalValue = (value) => {
  if (!value) return '';
  const d = new Date(value);
  if (Number.isNaN(d.getTime())) return '';
  const pad = (n) => String(n).padStart(2, '0');
  return `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())}T${pad(d.getHours())}:${pad(d.getMinutes())}`;
};

const formatSlaLabel = (t) => {
  if (!t.slaDeadline || t.status === 'RESOLVED' || t.status === 'CLOSED') return null;
  if (t.overdue) {
    const hrs = Math.abs(t.slaHoursRemaining ?? 0);
    return { text: `Overdue ${hrs > 0 ? `by ${hrs}h` : 'now'}`, tone: 'red' };
  }
  const hrs = t.slaHoursRemaining ?? 0;
  return { text: `SLA ${hrs}h left`, tone: hrs <= 6 ? 'amber' : 'blue' };
};

const CATEGORY = {
  PLUMBING: 'Plumbing',
  ELECTRICAL: 'Electrical',
  ELEVATOR: 'Elevator',
  MASONRY: 'Masonry',
  PESTS: 'Pests',
  OTHER: 'Other',
};

const PRIORITY = {
  LOW: { label: 'Low', tone: 'neutral' },
  MEDIUM: { label: 'Medium', tone: 'blue' },
  HIGH: { label: 'High', tone: 'amber' },
  EMERGENCY: { label: 'Emergency', tone: 'red' },
};

const STATUS = {
  OPEN: { label: 'Open', tone: 'amber' },
  ASSIGNED: { label: 'Assigned', tone: 'blue' },
  IN_PROGRESS: { label: 'In Progress', tone: 'blue' },
  RESOLVED: { label: 'Resolved', tone: 'green' },
  CLOSED: { label: 'Closed', tone: 'neutral' },
  REOPENED: { label: 'Reopened', tone: 'red' },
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
  return <span style={{ ...styles.pill, color: t.color, backgroundColor: t.bg, border: `1px solid ${t.border}` }}>{children}</span>;
};

const TicketPhotos = ({ ticket }) => {
  const [urls, setUrls] = useState([]);

  useEffect(() => {
    let cancelled = false;
    const created = [];
    const photos = ticket.photos || [];
    if (photos.length === 0) return undefined;
    Promise.all(
      photos.map((p) =>
        fetchMaintenancePhoto(ticket.id, p.id)
          .then(({ blob }) => {
            const url = URL.createObjectURL(blob);
            created.push(url);
            return { id: p.id, fileName: p.fileName, url };
          })
          .catch(() => null)
      )
    ).then((list) => {
      if (!cancelled) setUrls(list.filter(Boolean));
    });
    return () => {
      cancelled = true;
      created.forEach((url) => URL.revokeObjectURL(url));
    };
  }, [ticket.id, ticket.photos]);

  if (urls.length === 0) return null;
  return (
    <div style={styles.photoRow}>
      {urls.map((p) => (
        <a key={p.id} href={p.url} target="_blank" rel="noreferrer" style={styles.photoLink} title={p.fileName}>
          <img src={p.url} alt={p.fileName} style={styles.photoThumb} />
        </a>
      ))}
    </div>
  );
};

/* ----------------------------- Create ticket modal (resident) ----------------------------- */

const CreateTicketModal = ({ buildings, onClose, onSaved }) => {
  const [form, setForm] = useState({
    category: 'PLUMBING',
    locationType: 'FLAT',
    buildingId: buildings[0]?.id ? String(buildings[0].id) : '',
    locationDetails: '',
    priority: 'MEDIUM',
    description: '',
  });
  const [files, setFiles] = useState([]);
  const [saving, setSaving] = useState(false);
  const [error, setError] = useState('');
  const set = (k) => (e) => setForm({ ...form, [k]: e.target.value });

  const submit = async (e) => {
    e.preventDefault();
    setError('');
    if (form.locationType === 'COMMON_AREA' && !form.locationDetails.trim()) {
      setError('Tell the manager where the problem is, for example: 3rd-floor corridor.');
      return;
    }
    if (files.length > 6) {
      setError('You can attach up to 6 photos.');
      return;
    }
    setSaving(true);
    let created = null;
    try {
      created = await createMaintenanceTicket({
        category: form.category,
        locationType: form.locationType,
        buildingId: form.locationType === 'COMMON_AREA' && form.buildingId ? Number(form.buildingId) : undefined,
        locationDetails: form.locationDetails,
        priority: form.priority,
        description: form.description,
      });
      for (const file of files) {
        const fd = new FormData();
        fd.append('file', file);
        await uploadMaintenancePhoto(created.id, fd);
      }
      onSaved();
      onClose();
    } catch (err) {
      if (created) {
        onSaved();
        onClose();
      } else {
        setError(err.message || 'Could not raise the complaint');
      }
    } finally {
      setSaving(false);
    }
  };

  return (
    <div style={modalStyles.overlay}>
      <div style={{ ...modalStyles.card, maxHeight: '90vh', overflowY: 'auto' }}>
        <div style={modalStyles.header}>
          <div style={{ display: 'flex', alignItems: 'center', gap: '8px' }}>
            <Wrench size={20} color="var(--brand-primary)" />
            <h3 style={{ fontSize: '17px', fontWeight: 600 }}>Raise a Maintenance Complaint</h3>
          </div>
          <button onClick={onClose} style={modalStyles.closeBtn}><X size={18} /></button>
        </div>

        {error && <div style={modalStyles.error}>{error}</div>}

        <form onSubmit={submit} style={modalStyles.form}>
          <div style={modalStyles.formGroup}>
            <label style={modalStyles.label}>Category</label>
            <select value={form.category} onChange={set('category')} style={modalStyles.input}>
              {Object.entries(CATEGORY).map(([key, label]) => (
                <option key={key} value={key}>{label}</option>
              ))}
            </select>
          </div>

          <div style={modalStyles.formGroup}>
            <label style={modalStyles.label}>Where is the problem?</label>
            <select value={form.locationType} onChange={set('locationType')} style={modalStyles.input}>
              <option value="FLAT">My flat</option>
              <option value="COMMON_AREA">Common area</option>
            </select>
          </div>

          {form.locationType === 'COMMON_AREA' && (
            <>
              <div style={modalStyles.formGroup}>
                <label style={modalStyles.label}>Building</label>
                <select required value={form.buildingId} onChange={set('buildingId')} style={modalStyles.input}>
                  {buildings.length === 0 && <option value="">No building available</option>}
                  {buildings.map((b) => (
                    <option key={b.id} value={b.id}>{b.name}</option>
                  ))}
                </select>
              </div>
              <div style={modalStyles.formGroup}>
                <label style={modalStyles.label}>Exact location</label>
                <input required maxLength={200} value={form.locationDetails} onChange={set('locationDetails')}
                  placeholder="e.g. 3rd-floor corridor, rooftop, ground-floor lobby" style={modalStyles.input} />
              </div>
            </>
          )}

          {form.locationType === 'FLAT' && (
            <div style={modalStyles.formGroup}>
              <label style={modalStyles.label}>More location detail (optional)</label>
              <input maxLength={200} value={form.locationDetails} onChange={set('locationDetails')}
                placeholder="e.g. kitchen sink, bathroom" style={modalStyles.input} />
            </div>
          )}

          <div style={modalStyles.formGroup}>
            <label style={modalStyles.label}>Priority</label>
            <select value={form.priority} onChange={set('priority')} style={modalStyles.input}>
              {Object.entries(PRIORITY).map(([key, p]) => (
                <option key={key} value={key}>{p.label}</option>
              ))}
            </select>
          </div>

          <div style={modalStyles.formGroup}>
            <label style={modalStyles.label}>Describe the problem</label>
            <textarea required maxLength={1000} rows={4} value={form.description} onChange={set('description')}
              placeholder="Tell the maintenance team what is wrong and when it started."
              style={{ ...modalStyles.input, resize: 'vertical', fontFamily: 'inherit' }} />
          </div>

          <div style={modalStyles.formGroup}>
            <label style={modalStyles.label}>Photos (optional, up to 6, each 5 MB or less)</label>
            <input type="file" accept="image/png,image/jpeg,image/webp" multiple
              onChange={(e) => setFiles(Array.from(e.target.files || []).slice(0, 6))}
              style={modalStyles.input} />
            {files.length > 0 && (
              <div style={{ fontSize: '12.5px', color: 'var(--text-secondary)' }}>
                {files.length} photo{files.length > 1 ? 's' : ''} selected: {files.map((f) => f.name).join(', ')}
              </div>
            )}
          </div>

          <div style={modalStyles.footer}>
            <button type="button" onClick={onClose} style={modalStyles.cancelBtn}>Cancel</button>
            <button type="submit" disabled={saving} style={modalStyles.submitBtn}>
              {saving ? 'Submitting...' : 'Raise Complaint'}
            </button>
          </div>
        </form>
      </div>
    </div>
  );
};

/* ----------------------------- Main page ----------------------------- */

export const Maintenance = () => {
  const { user } = useContext(AuthContext);
  const role = user?.role;
  const isResident = role === 'RESIDENT';
  const isManager = role === 'MANAGER' || role === 'ADMIN';
  const isStaff = role === 'STAFF';
  const canUse = isResident || isManager || isStaff;

  const [tickets, setTickets] = useState([]);
  const [staff, setStaff] = useState([]);
  const [buildings, setBuildings] = useState([]);
  const [loading, setLoading] = useState(true);
  const [busyId, setBusyId] = useState(null);
  const [error, setError] = useState('');
  const [filter, setFilter] = useState('ALL');
  const [showCreate, setShowCreate] = useState(false);
  const [assignees, setAssignees] = useState({});
  const [slaInputs, setSlaInputs] = useState({});
  const [slaBanner, setSlaBanner] = useState('');

  const load = useCallback(async () => {
    setLoading(true);
    setError('');
    try {
      setTickets((await getMaintenanceTickets()) || []);
    } catch (err) {
      setError(err.message || 'Failed to load maintenance tickets');
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    if (canUse) load();
  }, [canUse, load]);

  useEffect(() => {
    if (isManager) {
      getMaintenanceStaff().then((list) => setStaff(list || [])).catch(() => setStaff([]));
    }
    if (isResident) {
      getBuildings().then((list) => setBuildings(list || [])).catch(() => setBuildings([]));
    }
  }, [isManager, isResident]);

  const changeStatus = async (ticket, status, assignedToUserId) => {
    setBusyId(ticket.id);
    setError('');
    setSlaBanner('');
    try {
      const payload = { status };
      if (assignedToUserId != null) payload.assignedToUserId = Number(assignedToUserId);
      if (status === 'ASSIGNED' && slaInputs[ticket.id]) {
        payload.slaDeadline = new Date(slaInputs[ticket.id]).toISOString();
      }
      await updateMaintenanceTicketStatus(ticket.id, payload);
      await load();
    } catch (err) {
      setError(err.message || 'Could not update the ticket');
    } finally {
      setBusyId(null);
    }
  };

  const handleSaveSla = async (ticket) => {
    const raw = slaInputs[ticket.id];
    if (!raw) return;
    setBusyId(ticket.id);
    setError('');
    try {
      await updateMaintenanceTicketSla(ticket.id, new Date(raw).toISOString());
      setSlaBanner(`Updated SLA deadline for ticket #${ticket.id}.`);
      await load();
    } catch (err) {
      setError(err.message || 'Could not update SLA deadline');
    } finally {
      setBusyId(null);
    }
  };

  const handleEscalate = async (ticket) => {
    const note = window.prompt('Optional escalation note:', ticket.escalationNote || 'SLA attention required');
    if (note === null) return;
    setBusyId(ticket.id);
    setError('');
    try {
      await escalateMaintenanceTicket(ticket.id, note);
      setSlaBanner(`Ticket #${ticket.id} escalated.`);
      await load();
    } catch (err) {
      setError(err.message || 'Could not escalate ticket');
    } finally {
      setBusyId(null);
    }
  };

  const handleAutoEscalate = async () => {
    setError('');
    setSlaBanner('');
    try {
      const res = await escalateOverdueTickets();
      const count = res?.escalated ?? 0;
      setSlaBanner(
        count > 0
          ? `Escalated ${count} overdue emergency ticket${count > 1 ? 's' : ''}.`
          : 'No unescalated overdue emergency tickets found.'
      );
      await load();
    } catch (err) {
      setError(err.message || 'Escalation check failed');
    }
  };

  const handleDelete = async (ticket) => {
    if (!window.confirm('Delete this closed ticket and its history? This cannot be undone.')) return;
    setBusyId(ticket.id);
    setError('');
    try {
      await deleteMaintenanceTicket(ticket.id);
      await load();
    } catch (err) {
      setError(err.message || 'Could not delete the ticket');
    } finally {
      setBusyId(null);
    }
  };

  const filters = useMemo(() => [
    { key: 'ALL', label: 'All', test: () => true },
    { key: 'OPEN', label: 'Open', test: (t) => t.status === 'OPEN' || t.status === 'REOPENED' },
    { key: 'ASSIGNED', label: 'Assigned', test: (t) => t.status === 'ASSIGNED' },
    { key: 'IN_PROGRESS', label: 'In Progress', test: (t) => t.status === 'IN_PROGRESS' },
    { key: 'OVERDUE', label: 'Overdue SLA', test: (t) => Boolean(t.overdue) },
    { key: 'ESCALATED', label: 'Escalated', test: (t) => Boolean(t.escalated) },
    { key: 'RESOLVED', label: 'Resolved', test: (t) => t.status === 'RESOLVED' },
    { key: 'CLOSED', label: 'Closed', test: (t) => t.status === 'CLOSED' },
  ], []);

  const slaSummary = useMemo(() => {
    const active = tickets.filter((t) => t.status !== 'RESOLVED' && t.status !== 'CLOSED');
    const overdue = active.filter((t) => t.overdue).length;
    const escalated = active.filter((t) => t.escalated).length;
    const onTime = active.length - overdue;
    return { active: active.length, overdue, escalated, onTime };
  }, [tickets]);

  const activeFilter = filters.find((f) => f.key === filter) || filters[0];
  const visible = tickets.filter(activeFilter.test);
  const countFor = (f) => tickets.filter(f.test).length;

  const subtitle = isManager
    ? 'Review complaints from your buildings, assign maintenance staff and move tickets through the status lifecycle.'
    : isStaff
    ? 'Maintenance jobs assigned to you. Start work when you arrive and mark the ticket resolved when done.'
    : 'Raise a complaint for your flat or a common area, attach photos, and follow it until it is closed.';

  if (!canUse) {
    return (
      <div style={styles.empty}>
        <Wrench size={28} color="var(--text-muted)" />
        <p>Maintenance tickets are available to residents, managers and maintenance staff.</p>
      </div>
    );
  }

  const renderActions = (t) => {
    const busy = busyId === t.id;
    const assignValue = assignees[t.id] ?? (t.assignedToId ? String(t.assignedToId) : '');
    const assignSelect = (
      <select
        value={assignValue}
        onChange={(e) => setAssignees({ ...assignees, [t.id]: e.target.value })}
        style={styles.smallInput}
        aria-label="Assign staff"
      >
        <option value="">Select staff</option>
        {staff.map((s) => (
          <option key={s.id} value={s.id}>
            {s.name}{s.specialization ? ` (${s.specialization})` : ''}
          </option>
        ))}
      </select>
    );

    const buttons = [];
    if (isManager) {
      const isActiveTicket = t.status !== 'RESOLVED' && t.status !== 'CLOSED';
      const slaVal = slaInputs[t.id] ?? toDateTimeLocalValue(t.slaDeadline);
      if (t.status === 'OPEN' || t.status === 'REOPENED') {
        buttons.push(
          <button key="assign" disabled={busy || !assignValue} style={styles.primaryBtn}
            onClick={() => changeStatus(t, 'ASSIGNED', assignValue)}>
            <UserCheck size={15} /> Assign
          </button>
        );
        if (t.status === 'REOPENED' && t.assignedToId) {
          buttons.push(
            <button key="start" disabled={busy} style={styles.secondaryBtn}
              onClick={() => changeStatus(t, 'IN_PROGRESS')}>
              <Play size={15} /> Start Work
            </button>
          );
        }
      } else if (t.status === 'ASSIGNED') {
        buttons.push(
          <button key="start" disabled={busy} style={styles.primaryBtn}
            onClick={() => changeStatus(t, 'IN_PROGRESS')}>
            <Play size={15} /> Start Work
          </button>
        );
      } else if (t.status === 'IN_PROGRESS') {
        buttons.push(
          <button key="resolve" disabled={busy} style={styles.primaryBtn}
            onClick={() => changeStatus(t, 'RESOLVED')}>
            <CheckCircle2 size={15} /> Mark Resolved
          </button>
        );
      } else if (t.status === 'RESOLVED') {
        buttons.push(
          <button key="close" disabled={busy} style={styles.primaryBtn}
            onClick={() => changeStatus(t, 'CLOSED')}>
            <Lock size={15} /> Close Ticket
          </button>
        );
        buttons.push(
          <button key="reopen" disabled={busy} style={styles.secondaryBtn}
            onClick={() => changeStatus(t, 'REOPENED')}>
            <RotateCcw size={15} /> Reopen
          </button>
        );
      } else if (t.status === 'CLOSED') {
        buttons.push(
          <button key="reopen" disabled={busy} style={styles.secondaryBtn}
            onClick={() => changeStatus(t, 'REOPENED')}>
            <RotateCcw size={15} /> Reopen
          </button>
        );
        buttons.push(
          <button key="delete" disabled={busy} style={styles.secondaryBtn}
            onClick={() => handleDelete(t)}>
            <Trash2 size={15} /> Delete
          </button>
        );
      }
      if (isActiveTicket) {
        buttons.push(
          <input
            key="slaInput"
            type="datetime-local"
            value={slaVal}
            onChange={(e) => setSlaInputs({ ...slaInputs, [t.id]: e.target.value })}
            style={styles.smallInput}
            aria-label="SLA deadline"
            title="Set SLA deadline"
          />
        );
        if (slaInputs[t.id]) {
          buttons.push(
            <button key="saveSla" disabled={busy} style={styles.secondaryBtn}
              onClick={() => handleSaveSla(t)}>
              <CalendarClock size={15} /> Save SLA
            </button>
          );
        }
        buttons.push(
          <button key="escalate" disabled={busy} style={styles.dangerOutlineBtn}
            onClick={() => handleEscalate(t)}>
            <ShieldAlert size={15} /> {t.escalated ? 'Re-escalate' : 'Escalate'}
          </button>
        );
      }
    } else if (isStaff) {
      if (t.status === 'ASSIGNED' || (t.status === 'REOPENED' && t.assignedToId)) {
        buttons.push(
          <button key="start" disabled={busy} style={styles.primaryBtn}
            onClick={() => changeStatus(t, 'IN_PROGRESS')}>
            <Play size={15} /> Start Work
          </button>
        );
      } else if (t.status === 'IN_PROGRESS') {
        buttons.push(
          <button key="resolve" disabled={busy} style={styles.primaryBtn}
            onClick={() => changeStatus(t, 'RESOLVED')}>
            <CheckCircle2 size={15} /> Mark Resolved
          </button>
        );
      }
    } else if (isResident) {
      if (t.status === 'RESOLVED') {
        buttons.push(
          <button key="close" disabled={busy} style={styles.primaryBtn}
            onClick={() => changeStatus(t, 'CLOSED')}>
            <Lock size={15} /> Close Ticket
          </button>
        );
        buttons.push(
          <button key="reopen" disabled={busy} style={styles.secondaryBtn}
            onClick={() => changeStatus(t, 'REOPENED')}>
            <RotateCcw size={15} /> Reopen
          </button>
        );
      } else if (t.status === 'CLOSED') {
        buttons.push(
          <button key="reopen" disabled={busy} style={styles.secondaryBtn}
            onClick={() => changeStatus(t, 'REOPENED')}>
            <RotateCcw size={15} /> Reopen
          </button>
        );
      }
    }

    if (buttons.length === 0 && !(isManager && (t.status === 'OPEN' || t.status === 'REOPENED'))) {
      return null;
    }
    return (
      <div style={styles.actionRow}>
        {isManager && (t.status === 'OPEN' || t.status === 'REOPENED') && assignSelect}
        {buttons}
      </div>
    );
  };

  return (
    <div style={styles.container}>
      <div style={styles.pageHeader}>
        <div>
          <h1 style={styles.pageTitle}>Maintenance &amp; SLA</h1>
          <p style={styles.pageSubtitle}>{subtitle}</p>
        </div>
        <div style={{ display: 'flex', gap: '8px', flexWrap: 'wrap' }}>
          {isManager && (
            <button onClick={handleAutoEscalate} style={styles.secondaryBtn}>
              <ShieldAlert size={16} /> Check &amp; Escalate Overdue
            </button>
          )}
          {isResident && (
            <button onClick={() => setShowCreate(true)} style={styles.primaryBtn}>
              <Plus size={16} /> Raise Complaint
            </button>
          )}
        </div>
      </div>

      <div style={styles.kpiGrid}>
        <div style={styles.kpiCard}>
          <span style={styles.kpiLabel}>Active Tickets</span>
          <span style={styles.kpiValue}>{slaSummary.active}</span>
        </div>
        <div style={styles.kpiCard}>
          <span style={styles.kpiLabel}>Within SLA</span>
          <span style={{ ...styles.kpiValue, color: 'var(--status-occupied-text)' }}>{slaSummary.onTime}</span>
        </div>
        <div style={styles.kpiCard}>
          <span style={styles.kpiLabel}>Overdue SLA</span>
          <span style={{ ...styles.kpiValue, color: slaSummary.overdue > 0 ? 'var(--status-vacant-text)' : 'var(--text-primary)' }}>
            {slaSummary.overdue}
          </span>
        </div>
        <div style={styles.kpiCard}>
          <span style={styles.kpiLabel}>Escalated</span>
          <span style={{ ...styles.kpiValue, color: slaSummary.escalated > 0 ? 'var(--status-pending-text)' : 'var(--text-primary)' }}>
            {slaSummary.escalated}
          </span>
        </div>
      </div>

      {slaBanner && <div style={styles.infoBanner}>{slaBanner}</div>}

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
        <div style={styles.loading}>Loading tickets...</div>
      ) : visible.length === 0 ? (
        <div style={styles.empty}>
          <Wrench size={28} color="var(--text-muted)" />
          <p>
            {isResident ? 'You have no maintenance tickets in this view.' : 'No maintenance tickets in this view.'}
          </p>
        </div>
      ) : (
        <div style={styles.list}>
          {visible.map((t) => (
            <div key={t.id} style={styles.card}>
              <div style={styles.cardTop}>
                <div style={styles.pillRow}>
                  <Pill tone={STATUS[t.status]?.tone}>{STATUS[t.status]?.label || t.status}</Pill>
                  <Pill tone={PRIORITY[t.priority]?.tone}>{PRIORITY[t.priority]?.label || t.priority} priority</Pill>
                  <Pill>{CATEGORY[t.category] || t.category}</Pill>
                  {(() => {
                    const sla = formatSlaLabel(t);
                    return sla ? <Pill tone={sla.tone}>{sla.text}</Pill> : null;
                  })()}
                  {t.escalated && (
                    <Pill tone="red">Escalated{t.escalationLevel > 1 ? ` L${t.escalationLevel}` : ''}</Pill>
                  )}
                  {t.reopenedCount > 0 && <Pill tone="red">Reopened {t.reopenedCount}×</Pill>}
                </div>
                <span style={styles.ticketId}>#{t.id}</span>
              </div>

              <div style={styles.cardTitle}>
                <Wrench size={16} /> {CATEGORY[t.category] || t.category}
              </div>
              <div style={styles.description}>{t.description}</div>

              <div style={styles.metaRow}>
                <span>
                  <MapPin size={13} />{' '}
                  {t.locationType === 'FLAT'
                    ? `Flat ${t.unitNumber || '—'}${t.floorNumber != null ? ` · Floor ${t.floorNumber}` : ''}`
                    : `Common area${t.locationDetails ? ` · ${t.locationDetails}` : ''}`}
                </span>
                {t.locationType === 'FLAT' && t.locationDetails && <span>{t.locationDetails}</span>}
                <span><Clock size={13} /> Raised {formatDateTime(t.createdAt)}</span>
              </div>

              <div style={styles.subText}>
                Raised by {t.raisedByName}
                {t.buildingName ? ` · ${t.buildingName}` : ''}
                {!isResident ? ` · Flat ${t.unitNumber || '—'}` : ''}
              </div>

              {t.assignedToName && (
                <div style={styles.subText}>
                  Assigned to {t.assignedToName}
                  {t.assignedAt ? ` · ${formatDateTime(t.assignedAt)}` : ''}
                </div>
              )}
              {t.slaDeadline && (
                <div style={styles.subText}>
                  <CalendarClock size={13} /> SLA Deadline: {formatDateTime(t.slaDeadline)}
                </div>
              )}
              {t.escalated && (
                <div style={styles.escalationBox}>
                  <AlertTriangle size={14} />
                  <span>
                    Escalated{t.escalatedAt ? ` (${formatDateTime(t.escalatedAt)})` : ''}
                    {t.escalationNote ? `: ${t.escalationNote}` : ''}
                  </span>
                </div>
              )}
              {t.statusNote && (
                <div style={styles.note}>Note: {t.statusNote}</div>
              )}
              {t.resolvedAt && t.status !== 'REOPENED' && (
                <div style={styles.subText}>Resolved {formatDateTime(t.resolvedAt)}</div>
              )}
              {t.closedAt && t.status === 'CLOSED' && (
                <div style={styles.subText}>
                  Closed {formatDateTime(t.closedAt)}{t.closedByName ? ` by ${t.closedByName}` : ''}
                </div>
              )}
              {t.reopenedAt && <div style={styles.subText}>Last reopened {formatDateTime(t.reopenedAt)}</div>}

              {t.photos && t.photos.length > 0 && (
                <div style={styles.photoSection}>
                  <div style={styles.photoCaption}><Camera size={13} /> {t.photos.length} photo{t.photos.length > 1 ? 's' : ''}</div>
                  <TicketPhotos ticket={t} />
                </div>
              )}

              {renderActions(t)}
            </div>
          ))}
        </div>
      )}

      {showCreate && (
        <CreateTicketModal buildings={buildings} onClose={() => setShowCreate(false)} onSaved={load} />
      )}
    </div>
  );
};

const styles = {
  container: { display: 'flex', flexDirection: 'column', gap: '24px' },
  pageHeader: { display: 'flex', alignItems: 'center', justifyContent: 'space-between', flexWrap: 'wrap', gap: '12px' },
  pageTitle: { fontSize: '22px', fontWeight: 700, letterSpacing: '-0.02em' },
  pageSubtitle: { fontSize: '13px', color: 'var(--text-secondary)', marginTop: '4px', maxWidth: '640px' },
  primaryBtn: {
    display: 'inline-flex', alignItems: 'center', gap: '6px', padding: '8px 14px', backgroundColor: 'var(--brand-primary)',
    color: '#FFFFFF', borderRadius: '8px', fontWeight: 600, fontSize: '13px',
  },
  secondaryBtn: {
    display: 'inline-flex', alignItems: 'center', gap: '6px', padding: '8px 14px', backgroundColor: 'var(--bg-surface)',
    color: 'var(--text-primary)', border: '1px solid var(--border-strong)', borderRadius: '8px', fontWeight: 600, fontSize: '13px',
  },
  dangerOutlineBtn: {
    display: 'inline-flex', alignItems: 'center', gap: '6px', padding: '8px 14px', backgroundColor: 'var(--status-vacant-bg)',
    color: 'var(--status-vacant-text)', border: '1px solid var(--status-vacant-border)', borderRadius: '8px', fontWeight: 600, fontSize: '13px',
  },
  kpiGrid: {
    display: 'grid', gridTemplateColumns: 'repeat(auto-fit, minmax(150px, 1fr))', gap: '12px',
  },
  kpiCard: {
    backgroundColor: 'var(--bg-surface)', border: '1px solid var(--border-hairline)', borderRadius: '10px',
    padding: '14px 16px', display: 'flex', flexDirection: 'column', gap: '4px',
  },
  kpiLabel: { fontSize: '12px', fontWeight: 500, color: 'var(--text-secondary)' },
  kpiValue: { fontSize: '22px', fontWeight: 700, fontVariantNumeric: 'tabular-nums', color: 'var(--text-primary)' },
  infoBanner: {
    padding: '10px 14px', borderRadius: '8px', backgroundColor: 'var(--status-rented-bg)',
    border: '1px solid var(--status-rented-border)', color: 'var(--status-rented-text)', fontSize: '13px', fontWeight: 500,
  },
  escalationBox: {
    display: 'flex', alignItems: 'center', gap: '6px', fontSize: '12.5px', fontWeight: 500,
    color: 'var(--status-vacant-text)', backgroundColor: 'var(--status-vacant-bg)',
    border: '1px solid var(--status-vacant-border)', padding: '8px 10px', borderRadius: '8px',
  },
  smallInput: {
    padding: '8px 10px', borderRadius: '8px', border: '1px solid var(--border-hairline)', fontSize: '13px',
    backgroundColor: 'var(--bg-surface)', color: 'var(--text-primary)', maxWidth: '240px',
  },
  tabBar: { display: 'flex', gap: '4px', borderBottom: '1px solid var(--border-hairline)', overflowX: 'auto' },
  tab: {
    display: 'inline-flex', alignItems: 'center', gap: '6px', padding: '10px 14px', fontSize: '13.5px', fontWeight: 500,
    color: 'var(--text-secondary)', borderBottom: '2px solid transparent', marginBottom: '-1px', whiteSpace: 'nowrap',
  },
  tabActive: { color: 'var(--brand-primary)', borderBottom: '2px solid var(--brand-primary)', fontWeight: 600 },
  tabBadge: {
    minWidth: '18px', height: '18px', padding: '0 5px', borderRadius: '999px', display: 'inline-flex', alignItems: 'center',
    justifyContent: 'center', fontSize: '11px', fontWeight: 700, fontVariantNumeric: 'tabular-nums', color: '#FFFFFF', backgroundColor: 'var(--status-vacant-text)',
  },
  list: { display: 'flex', flexDirection: 'column', gap: '12px' },
  card: {
    backgroundColor: 'var(--bg-surface)', border: '1px solid var(--border-hairline)', borderRadius: '10px', padding: '20px',
    display: 'flex', flexDirection: 'column', gap: '8px',
  },
  cardTop: { display: 'flex', alignItems: 'center', justifyContent: 'space-between', gap: '8px', flexWrap: 'wrap' },
  pillRow: { display: 'flex', gap: '8px', alignItems: 'center', flexWrap: 'wrap' },
  ticketId: { fontSize: '12px', fontWeight: 600, fontVariantNumeric: 'tabular-nums', color: 'var(--text-muted)' },
  cardTitle: { fontSize: '16px', fontWeight: 600, display: 'flex', alignItems: 'center', gap: '8px' },
  description: { fontSize: '13.5px', color: 'var(--text-secondary)', whiteSpace: 'pre-wrap' },
  metaRow: {
    display: 'flex', gap: '16px', flexWrap: 'wrap', fontSize: '13px', color: 'var(--text-secondary)', alignItems: 'center',
  },
  subText: { fontSize: '12.5px', color: 'var(--text-secondary)', display: 'flex', alignItems: 'center', gap: '5px' },
  note: {
    fontSize: '12.5px', color: 'var(--text-primary)', backgroundColor: 'var(--bg-subtle)', padding: '8px 10px', borderRadius: '8px',
  },
  photoSection: { display: 'flex', flexDirection: 'column', gap: '6px' },
  photoCaption: { display: 'flex', alignItems: 'center', gap: '5px', fontSize: '12px', color: 'var(--text-muted)', fontWeight: 600 },
  photoRow: { display: 'flex', gap: '8px', flexWrap: 'wrap' },
  photoLink: { display: 'block', borderRadius: '8px', overflow: 'hidden', border: '1px solid var(--border-hairline)' },
  photoThumb: { width: '110px', height: '82px', objectFit: 'cover', display: 'block' },
  actionRow: { display: 'flex', gap: '8px', alignItems: 'center', flexWrap: 'wrap', marginTop: '4px' },
  pill: {
    display: 'inline-flex', alignItems: 'center', padding: '2px 8px', borderRadius: '999px',
    fontSize: '11px', fontWeight: 600, letterSpacing: '0.04em', textTransform: 'uppercase', whiteSpace: 'nowrap',
  },
  empty: {
    display: 'flex', flexDirection: 'column', alignItems: 'center', gap: '12px', padding: '48px 20px', fontSize: '14px',
    color: 'var(--text-secondary)', backgroundColor: 'var(--bg-surface)', border: '1px dashed var(--border-strong)', borderRadius: '10px',
  },
  loading: { padding: '40px', textAlign: 'center', color: 'var(--text-muted)', fontSize: '14px' },
};

export default Maintenance;
