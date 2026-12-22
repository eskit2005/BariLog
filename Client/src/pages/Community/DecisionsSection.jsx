import React, { useCallback, useContext, useEffect, useState } from 'react';
import { Plus, X, Check, Pencil, FileText, Gavel, Calendar, Users, Eye } from 'lucide-react';
import { AuthContext } from '../../context/AuthContext';
import { getDecisions, createDecision, updateDecision, markDecisionRead, getBuildings } from '../../services/api';
import { modalStyles } from '../../components/modals/CreateBuildingModal';

/* =============================================================================
   Feature 16 — Chunk 3: AGM Minutes and Resolutions.
   Managers/admins record AGM minutes and binding resolutions per building.
   Residents read them and confirm they have read the resolution.
   ============================================================================= */

const formatDate = (value) => {
  if (!value) return '—';
  const d = new Date(`${value}T00:00:00`);
  if (Number.isNaN(d.getTime())) return value;
  return d.toLocaleDateString('en-GB', { day: '2-digit', month: 'short', year: 'numeric' });
};

const DecisionModal = ({ decision, onClose, onSaved }) => {
  const [buildings, setBuildings] = useState([]);
  const [form, setForm] = useState({
    buildingId: decision?.buildingId ? String(decision.buildingId) : '',
    title: decision?.title || '',
    meetingDate: decision?.meetingDate || '',
    minutes: decision?.minutes || '',
    resolution: decision?.resolution || '',
  });
  const [saving, setSaving] = useState(false);
  const [error, setError] = useState('');

  useEffect(() => {
    if (decision) return;
    getBuildings().then((list) => {
      const rows = list || [];
      setBuildings(rows);
      if (rows.length === 1) setForm((f) => ({ ...f, buildingId: String(rows[0].id) }));
    }).catch(() => setBuildings([]));
  }, [decision]);

  const submit = async (e) => {
    e.preventDefault();
    setError('');
    if (!decision && !form.buildingId) {
      setError('Choose a building.');
      return;
    }
    if (!form.title.trim() || !form.meetingDate || !form.minutes.trim() || !form.resolution.trim()) {
      setError('Title, meeting date, minutes, and resolution are required.');
      return;
    }
    setSaving(true);
    try {
      const payload = {
        buildingId: decision ? undefined : Number(form.buildingId),
        title: form.title,
        meetingDate: form.meetingDate,
        minutes: form.minutes,
        resolution: form.resolution,
      };
      if (decision) await updateDecision(decision.id, payload);
      else await createDecision(payload);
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
      <div style={{ ...modalStyles.card, maxHeight: '90vh', overflowY: 'auto' }}>
        <div style={modalStyles.header}>
          <div style={{ display: 'flex', alignItems: 'center', gap: '8px' }}>
            <Gavel size={20} color="var(--brand-primary)" />
            <h3 style={{ fontSize: '17px', fontWeight: 600 }}>{decision ? 'Edit Decision' : 'Record Decision'}</h3>
          </div>
          <button onClick={onClose} style={modalStyles.closeBtn}><X size={18} /></button>
        </div>

        {error && <div style={modalStyles.error}>{error}</div>}

        <form onSubmit={submit} style={modalStyles.form}>
          {!decision && (
            <div style={modalStyles.formGroup}>
              <label style={modalStyles.label}>Building</label>
              <select required value={form.buildingId} onChange={(e) => setForm({ ...form, buildingId: e.target.value })} style={modalStyles.input}>
                <option value="">Select the building</option>
                {buildings.map((b) => <option key={b.id} value={b.id}>{b.name}</option>)}
              </select>
            </div>
          )}
          <div style={modalStyles.formGroup}>
            <label style={modalStyles.label}>Title</label>
            <input required maxLength={150} value={form.title} onChange={(e) => setForm({ ...form, title: e.target.value })} style={modalStyles.input} placeholder="e.g. AGM 2026" />
          </div>
          <div style={modalStyles.formGroup}>
            <label style={modalStyles.label}>Meeting date</label>
            <input required type="date" value={form.meetingDate} onChange={(e) => setForm({ ...form, meetingDate: e.target.value })} style={modalStyles.input} />
          </div>
          <div style={modalStyles.formGroup}>
            <label style={modalStyles.label}>AGM minutes</label>
            <textarea required rows={5} maxLength={20000} value={form.minutes} onChange={(e) => setForm({ ...form, minutes: e.target.value })} style={{ ...modalStyles.input, resize: 'vertical' }} placeholder="Write the meeting minutes" />
          </div>
          <div style={modalStyles.formGroup}>
            <label style={modalStyles.label}>Binding resolution</label>
            <textarea required rows={4} maxLength={10000} value={form.resolution} onChange={(e) => setForm({ ...form, resolution: e.target.value })} style={{ ...modalStyles.input, resize: 'vertical' }} placeholder="State the binding resolution passed at the meeting" />
          </div>
          <div style={modalStyles.actions}>
            <button type="button" onClick={onClose} style={modalStyles.cancelBtn}>Cancel</button>
            <button type="submit" disabled={saving} style={modalStyles.submitBtn}>{saving ? 'Saving…' : decision ? 'Save changes' : 'Record decision'}</button>
          </div>
        </form>
      </div>
    </div>
  );
};

export const DecisionsSection = () => {
  const { user } = useContext(AuthContext);
  const isManager = user?.role === 'MANAGER' || user?.role === 'ADMIN';
  const [decisions, setDecisions] = useState([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [banner, setBanner] = useState('');
  const [showModal, setShowModal] = useState(false);
  const [editing, setEditing] = useState(null);

  const load = useCallback(async () => {
    setLoading(true);
    setError('');
    try {
      const list = await getDecisions();
      setDecisions(list || []);
    } catch (err) {
      setError(err.message || 'Could not load decisions');
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => { load(); }, [load]);

  const handleConfirm = async (id) => {
    try {
      await markDecisionRead(id);
      setBanner('Read confirmation saved.');
      await load();
    } catch (err) {
      setError(err.message || 'Could not save your confirmation');
    }
  };

  return (
    <div style={styles.section}>
      <div style={styles.header}>
        <div>
          <h2 style={styles.title}>AGM Minutes &amp; Resolutions</h2>
          <p style={styles.subtitle}>
            {isManager
              ? 'Archive AGM minutes and binding resolutions and see how many residents confirmed them.'
              : 'Read your building\'s AGM minutes and binding resolutions, and confirm you have read each resolution.'}
          </p>
        </div>
        {isManager && (
          <button onClick={() => setShowModal(true)} style={styles.primaryBtn}>
            <Plus size={16} /> Record Decision
          </button>
        )}
      </div>

      {banner && <div style={styles.banner}>{banner}</div>}
      {error && <div style={styles.error}>{error}</div>}

      {loading ? (
        <div style={styles.empty}>Loading decisions…</div>
      ) : decisions.length === 0 ? (
        <div style={styles.empty}>
          {isManager ? 'No AGM minutes recorded yet.' : 'No AGM minutes or resolutions for your building yet.'}
        </div>
      ) : (
        <div style={styles.list}>
          {decisions.map((d) => (
            <article key={d.id} style={styles.card}>
              <div style={styles.cardHead}>
                <div style={{ display: 'flex', alignItems: 'center', gap: '8px', flexWrap: 'wrap' }}>
                  <FileText size={16} color="var(--brand-primary)" />
                  <h3 style={styles.cardTitle}>{d.title}</h3>
                  <span style={styles.pill}><Calendar size={11} /> {formatDate(d.meetingDate)}</span>
                </div>
                {isManager && (
                  <div style={styles.cardActions}>
                    <button onClick={() => setEditing(d)} style={styles.iconBtn} title="Edit"><Pencil size={15} /></button>
                  </div>
                )}
              </div>

              <div style={styles.block}>
                <span style={styles.blockLabel}>Minutes</span>
                <p style={styles.cardBody}>{d.minutes}</p>
              </div>
              <div style={styles.resolution}>
                <span style={styles.resolutionLabel}><Gavel size={13} /> Binding resolution</span>
                <p style={styles.cardBody}>{d.resolution}</p>
              </div>

              <div style={styles.cardFoot}>
                <span style={styles.metaItem}><Users size={13} /> {d.buildingName}</span>
                {d.createdByName && <span style={styles.metaItem}>Recorded by {d.createdByName}</span>}
                {isManager ? (
                  <span style={styles.metaItem}><Eye size={13} /> {d.readCount} confirmed read</span>
                ) : d.read ? (
                  <span style={{ ...styles.metaItem, color: 'var(--status-occupied-text)' }}><Check size={14} /> Confirmed read</span>
                ) : (
                  <button onClick={() => handleConfirm(d.id)} style={styles.readBtn}>
                    <Check size={14} /> Confirm I have read
                  </button>
                )}
              </div>
            </article>
          ))}
        </div>
      )}

      {showModal && (
        <DecisionModal onClose={() => setShowModal(false)} onSaved={() => { setBanner('Decision recorded.'); load(); }} />
      )}
      {editing && (
        <DecisionModal decision={editing} onClose={() => setEditing(null)} onSaved={() => { setBanner('Decision updated.'); load(); }} />
      )}
    </div>
  );
};

const styles = {
  section: { display: 'flex', flexDirection: 'column', gap: '18px' },
  header: { display: 'flex', justifyContent: 'space-between', alignItems: 'flex-start', gap: '16px', flexWrap: 'wrap' },
  title: { fontSize: '24px', fontWeight: 700, color: 'var(--text-primary)', letterSpacing: '-0.02em' },
  subtitle: { fontSize: '13.5px', color: 'var(--text-secondary)', marginTop: '4px', maxWidth: '620px', lineHeight: 1.5 },
  primaryBtn: {
    display: 'inline-flex', alignItems: 'center', gap: '6px', padding: '9px 14px', borderRadius: '8px',
    border: 'none', backgroundColor: 'var(--brand-primary)', color: '#FFFFFF', fontSize: '13px', fontWeight: 600, cursor: 'pointer',
  },
  banner: {
    padding: '10px 14px', borderRadius: '8px', backgroundColor: 'var(--status-occupied-bg)',
    color: 'var(--status-occupied-text)', border: '1px solid var(--status-occupied-border)', fontSize: '13px',
  },
  error: {
    padding: '10px 14px', borderRadius: '8px', backgroundColor: 'var(--status-vacant-bg)',
    color: 'var(--status-vacant-text)', border: '1px solid var(--status-vacant-border)', fontSize: '13px',
  },
  empty: {
    padding: '40px 20px', textAlign: 'center', borderRadius: '10px', border: '1px dashed var(--border-hairline)',
    color: 'var(--text-muted)', fontSize: '13.5px', backgroundColor: 'var(--bg-surface)',
  },
  list: { display: 'flex', flexDirection: 'column', gap: '12px' },
  card: {
    backgroundColor: 'var(--bg-surface)', border: '1px solid var(--border-hairline)',
    borderRadius: '10px', padding: '16px 18px', display: 'flex', flexDirection: 'column', gap: '12px',
  },
  cardHead: { display: 'flex', justifyContent: 'space-between', alignItems: 'flex-start', gap: '10px' },
  cardTitle: { fontSize: '15.5px', fontWeight: 600, color: 'var(--text-primary)' },
  cardActions: { display: 'flex', gap: '4px' },
  iconBtn: {
    display: 'inline-flex', alignItems: 'center', justifyContent: 'center', padding: '6px', borderRadius: '6px',
    border: '1px solid var(--border-hairline)', backgroundColor: 'var(--bg-canvas)', color: 'var(--text-secondary)', cursor: 'pointer',
  },
  block: { display: 'flex', flexDirection: 'column', gap: '4px' },
  blockLabel: { fontSize: '11px', fontWeight: 700, letterSpacing: '0.05em', textTransform: 'uppercase', color: 'var(--text-muted)' },
  cardBody: { fontSize: '13.5px', color: 'var(--text-secondary)', lineHeight: 1.6, whiteSpace: 'pre-wrap' },
  resolution: {
    display: 'flex', flexDirection: 'column', gap: '4px', padding: '12px 14px', borderRadius: '8px',
    border: '1px solid var(--brand-primary)', backgroundColor: 'var(--brand-tint)',
  },
  resolutionLabel: {
    display: 'inline-flex', alignItems: 'center', gap: '5px', fontSize: '11px', fontWeight: 700,
    letterSpacing: '0.05em', textTransform: 'uppercase', color: 'var(--brand-primary)',
  },
  cardFoot: { display: 'flex', alignItems: 'center', gap: '14px', flexWrap: 'wrap', fontSize: '12px', color: 'var(--text-muted)' },
  metaItem: { display: 'inline-flex', alignItems: 'center', gap: '4px' },
  readBtn: {
    display: 'inline-flex', alignItems: 'center', gap: '5px', padding: '5px 10px', borderRadius: '6px',
    border: '1px solid var(--brand-primary)', backgroundColor: 'var(--brand-tint)', color: 'var(--brand-primary)',
    fontSize: '12px', fontWeight: 600, cursor: 'pointer', marginLeft: 'auto',
  },
  pill: {
    display: 'inline-flex', alignItems: 'center', gap: '4px', padding: '2px 8px', borderRadius: '999px',
    fontSize: '11px', fontWeight: 600, color: 'var(--text-secondary)', backgroundColor: 'var(--bg-subtle)',
    border: '1px solid var(--border-hairline)',
  },
};

export default DecisionsSection;
