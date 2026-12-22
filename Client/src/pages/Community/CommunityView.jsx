import React, { useCallback, useContext, useEffect, useState } from 'react';
import {
  Megaphone, Plus, X, Check, Archive, RotateCcw, Pencil, Eye, AlertTriangle, Users, Calendar,
} from 'lucide-react';
import { AuthContext } from '../../context/AuthContext';
import {
  getNotices, createNotice, updateNotice, archiveNotice, restoreNotice, markNoticeRead, getBuildings,
} from '../../services/api';
import { modalStyles } from '../../components/modals/CreateBuildingModal';
import PollsSection from './PollsSection';
import DecisionsSection from './DecisionsSection';

/* =============================================================================
   Notices, Polls, and Community Decisions (Feature 16) — Chunk 1: Notices.
   Managers/admins publish, edit, archive and restore building notices.
   Residents read their building's notices and mark them as read.
   ============================================================================= */

const CATEGORIES = [
  { value: '', label: 'All' },
  { value: 'URGENT', label: 'Urgent', tone: 'red' },
  { value: 'GENERAL', label: 'General', tone: 'blue' },
  { value: 'AGM', label: 'AGM', tone: 'amber' },
  { value: 'SOCIAL', label: 'Social', tone: 'green' },
];

const categoryMeta = (value) => CATEGORIES.find((c) => c.value === value) || { label: value, tone: 'neutral' };

const formatDateTime = (value) => {
  if (!value) return '—';
  const d = new Date(value);
  return d.toLocaleString('en-GB', { day: '2-digit', month: 'short', year: 'numeric', hour: '2-digit', minute: '2-digit' });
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

const NoticeModal = ({ notice, onClose, onSaved }) => {
  const [buildings, setBuildings] = useState([]);
  const [form, setForm] = useState({
    buildingId: notice?.buildingId ? String(notice.buildingId) : '',
    title: notice?.title || '',
    body: notice?.body || '',
    category: notice?.category || 'GENERAL',
    expiresAt: notice?.expiresAt ? notice.expiresAt.slice(0, 16) : '',
  });
  const [saving, setSaving] = useState(false);
  const [error, setError] = useState('');

  useEffect(() => {
    if (notice) return;
    getBuildings().then((list) => {
      const rows = list || [];
      setBuildings(rows);
      if (rows.length === 1) setForm((f) => ({ ...f, buildingId: String(rows[0].id) }));
    }).catch(() => setBuildings([]));
  }, [notice]);

  const submit = async (e) => {
    e.preventDefault();
    setError('');
    if (!form.title.trim() || !form.body.trim()) {
      setError('Title and body are required.');
      return;
    }
    if (!notice && !form.buildingId) {
      setError('Choose a building.');
      return;
    }
    setSaving(true);
    try {
      const payload = {
        buildingId: notice ? undefined : Number(form.buildingId),
        title: form.title,
        body: form.body,
        category: form.category,
        expiresAt: form.expiresAt ? new Date(form.expiresAt).toISOString() : null,
      };
      if (notice) await updateNotice(notice.id, payload);
      else await createNotice(payload);
      onSaved();
      onClose();
    } catch (err) {
      setError(err.message || 'Could not save the notice');
    } finally {
      setSaving(false);
    }
  };

  return (
    <div style={modalStyles.overlay}>
      <div style={{ ...modalStyles.card, maxHeight: '90vh', overflowY: 'auto' }}>
        <div style={modalStyles.header}>
          <div style={{ display: 'flex', alignItems: 'center', gap: '8px' }}>
            <Megaphone size={20} color="var(--brand-primary)" />
            <h3 style={{ fontSize: '17px', fontWeight: 600 }}>{notice ? 'Edit Notice' : 'Publish Notice'}</h3>
          </div>
          <button onClick={onClose} style={modalStyles.closeBtn}><X size={18} /></button>
        </div>

        {error && <div style={modalStyles.error}>{error}</div>}

        <form onSubmit={submit} style={modalStyles.form}>
          {!notice && (
            <div style={modalStyles.formGroup}>
              <label style={modalStyles.label}>Building</label>
              <select required value={form.buildingId} onChange={(e) => setForm({ ...form, buildingId: e.target.value })} style={modalStyles.input}>
                <option value="">Select the building</option>
                {buildings.map((b) => <option key={b.id} value={b.id}>{b.name}</option>)}
              </select>
            </div>
          )}
          <div style={modalStyles.formGroup}>
            <label style={modalStyles.label}>Category</label>
            <select value={form.category} onChange={(e) => setForm({ ...form, category: e.target.value })} style={modalStyles.input}>
              {CATEGORIES.filter((c) => c.value).map((c) => (
                <option key={c.value} value={c.value}>{c.label}</option>
              ))}
            </select>
          </div>
          <div style={modalStyles.formGroup}>
            <label style={modalStyles.label}>Title</label>
            <input required maxLength={150} value={form.title} onChange={(e) => setForm({ ...form, title: e.target.value })} style={modalStyles.input} placeholder="e.g. Water shutoff on Friday" />
          </div>
          <div style={modalStyles.formGroup}>
            <label style={modalStyles.label}>Notice</label>
            <textarea required rows={5} maxLength={5000} value={form.body} onChange={(e) => setForm({ ...form, body: e.target.value })} style={{ ...modalStyles.input, resize: 'vertical' }} placeholder="Write the full notice for residents" />
          </div>
          <div style={modalStyles.formGroup}>
            <label style={modalStyles.label}>Expires at (optional)</label>
            <input type="datetime-local" value={form.expiresAt} onChange={(e) => setForm({ ...form, expiresAt: e.target.value })} style={modalStyles.input} />
            <span style={{ fontSize: '12px', color: 'var(--text-muted)' }}>After this time residents no longer see the notice.</span>
          </div>
          <div style={modalStyles.actions}>
            <button type="button" onClick={onClose} style={modalStyles.cancelBtn}>Cancel</button>
            <button type="submit" disabled={saving} style={modalStyles.submitBtn}>{saving ? 'Saving…' : notice ? 'Save changes' : 'Publish notice'}</button>
          </div>
        </form>
      </div>
    </div>
  );
};

export const CommunityView = () => {
  const { user } = useContext(AuthContext);
  const isManager = user?.role === 'MANAGER' || user?.role === 'ADMIN';
  const [category, setCategory] = useState('');
  const [notices, setNotices] = useState([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [banner, setBanner] = useState('');
  const [showModal, setShowModal] = useState(false);
  const [editing, setEditing] = useState(null);
  const [section, setSection] = useState('notices');

  const load = useCallback(async () => {
    setLoading(true);
    setError('');
    try {
      const list = await getNotices({ category: category || undefined });
      setNotices(list || []);
    } catch (err) {
      setError(err.message || 'Could not load notices');
    } finally {
      setLoading(false);
    }
  }, [category]);

  useEffect(() => { load(); }, [load]);

  const handleRead = async (id) => {
    try {
      await markNoticeRead(id);
      await load();
    } catch (err) {
      setError(err.message || 'Could not mark the notice as read');
    }
  };

  const handleArchive = async (id) => {
    try {
      await archiveNotice(id);
      setBanner('Notice archived.');
      await load();
    } catch (err) {
      setError(err.message || 'Could not archive the notice');
    }
  };

  const handleRestore = async (id) => {
    try {
      await restoreNotice(id);
      setBanner('Notice restored.');
      await load();
    } catch (err) {
      setError(err.message || 'Could not restore the notice');
    }
  };

  return (
    <div style={styles.container}>
      <div style={styles.sectionTabs}>
        {[{ id: 'notices', label: 'Noticeboard' }, { id: 'polls', label: 'Polls' }, { id: 'decisions', label: 'AGM & Resolutions' }].map((s) => (
          <button
            key={s.id}
            onClick={() => setSection(s.id)}
            style={{ ...styles.sectionTab, ...(section === s.id ? styles.sectionTabActive : {}) }}
          >
            {s.label}
          </button>
        ))}
      </div>
      {section === 'notices' && (<>
      <div style={styles.header}>
        <div>
          <h1 style={styles.title}>Notices &amp; Polls</h1>
          <p style={styles.subtitle}>
            {isManager
              ? 'Publish building notices and see how many residents confirmed them.'
              : 'Read the latest notices from your building management and confirm you have seen them.'}
          </p>
        </div>
        {isManager && (
          <button onClick={() => setShowModal(true)} style={styles.primaryBtn}>
            <Plus size={16} /> Publish Notice
          </button>
        )}
      </div>

      <div style={styles.tabs}>
        {CATEGORIES.map((c) => (
          <button
            key={c.value || 'all'}
            onClick={() => setCategory(c.value)}
            style={{ ...styles.tab, ...(category === c.value ? styles.tabActive : {}) }}
          >
            {c.label}
          </button>
        ))}
      </div>

      {banner && <div style={styles.banner}>{banner}</div>}
      {error && <div style={styles.error}>{error}</div>}

      {loading ? (
        <div style={styles.empty}>Loading notices…</div>
      ) : notices.length === 0 ? (
        <div style={styles.empty}>
          {isManager ? 'No notices yet. Publish the first notice for your building.' : 'No notices for your building yet.'}
        </div>
      ) : (
        <div style={styles.list}>
          {notices.map((n) => {
            const meta = categoryMeta(n.category);
            const isUrgent = n.category === 'URGENT';
            return (
              <article key={n.id} style={{ ...styles.card, ...(isUrgent ? styles.cardUrgent : {}) }}>
                <div style={styles.cardHead}>
                  <div style={{ display: 'flex', alignItems: 'center', gap: '8px', flexWrap: 'wrap' }}>
                    {isUrgent && <AlertTriangle size={16} color="var(--status-vacant-text)" />}
                    <h2 style={styles.cardTitle}>{n.title}</h2>
                    <Pill tone={meta.tone}>{meta.label}</Pill>
                    {n.archived && <Pill>Archived</Pill>}
                    {n.expired && <Pill tone="amber">Expired</Pill>}
                  </div>
                  {isManager && (
                    <div style={styles.cardActions}>
                      <button onClick={() => setEditing(n)} style={styles.iconBtn} title="Edit"><Pencil size={15} /></button>
                      {n.archived
                        ? <button onClick={() => handleRestore(n.id)} style={styles.iconBtn} title="Restore"><RotateCcw size={15} /></button>
                        : <button onClick={() => handleArchive(n.id)} style={styles.iconBtn} title="Archive"><Archive size={15} /></button>}
                    </div>
                  )}
                </div>
                <p style={styles.cardBody}>{n.body}</p>
                <div style={styles.cardFoot}>
                  <span style={styles.metaItem}><Users size={13} /> {n.buildingName}</span>
                  <span style={styles.metaItem}><Calendar size={13} /> {formatDateTime(n.createdAt)}</span>
                  {isManager ? (
                    <span style={styles.metaItem}><Eye size={13} /> {n.readCount} read</span>
                  ) : (
                    n.read ? (
                      <span style={{ ...styles.metaItem, color: 'var(--status-occupied-text)' }}><Check size={14} /> Read</span>
                    ) : (
                      <button onClick={() => handleRead(n.id)} style={styles.readBtn}>
                        <Check size={14} /> Mark as read
                      </button>
                    )
                  )}
                </div>
              </article>
            );
          })}
        </div>
      )}

      {showModal && (
        <NoticeModal onClose={() => setShowModal(false)} onSaved={() => { setBanner('Notice published.'); load(); }} />
      )}
      {editing && (
        <NoticeModal notice={editing} onClose={() => setEditing(null)} onSaved={() => { setBanner('Notice updated.'); load(); }} />
      )}
      </>)}
      {section === 'polls' && <PollsSection />}
      {section === 'decisions' && <DecisionsSection />}
    </div>
  );
};

const styles = {
  container: { display: 'flex', flexDirection: 'column', gap: '18px' },
  sectionTabs: {
    display: 'inline-flex', alignSelf: 'flex-start', gap: '4px', padding: '4px', borderRadius: '10px',
    backgroundColor: 'var(--bg-subtle)', border: '1px solid var(--border-hairline)', flexWrap: 'wrap',
  },
  sectionTab: {
    padding: '7px 14px', borderRadius: '7px', border: 'none', background: 'transparent',
    color: 'var(--text-secondary)', fontSize: '13px', fontWeight: 600, cursor: 'pointer',
  },
  sectionTabActive: { backgroundColor: 'var(--bg-surface)', color: 'var(--brand-primary)', boxShadow: '0 1px 2px rgba(0,0,0,0.08)' },
  header: { display: 'flex', justifyContent: 'space-between', alignItems: 'flex-start', gap: '16px', flexWrap: 'wrap' },
  title: { fontSize: '24px', fontWeight: 700, color: 'var(--text-primary)', letterSpacing: '-0.02em' },
  subtitle: { fontSize: '13.5px', color: 'var(--text-secondary)', marginTop: '4px', maxWidth: '620px', lineHeight: 1.5 },
  primaryBtn: {
    display: 'inline-flex', alignItems: 'center', gap: '6px', padding: '9px 14px', borderRadius: '8px',
    border: 'none', backgroundColor: 'var(--brand-primary)', color: '#FFFFFF', fontSize: '13px', fontWeight: 600, cursor: 'pointer',
  },
  tabs: { display: 'flex', gap: '8px', flexWrap: 'wrap' },
  tab: {
    padding: '6px 12px', borderRadius: '999px', border: '1px solid var(--border-hairline)',
    backgroundColor: 'var(--bg-surface)', color: 'var(--text-secondary)', fontSize: '12.5px', fontWeight: 500, cursor: 'pointer',
  },
  tabActive: { backgroundColor: 'var(--brand-tint)', color: 'var(--brand-primary)', borderColor: 'var(--brand-primary)' },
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
    borderRadius: '10px', padding: '16px 18px', display: 'flex', flexDirection: 'column', gap: '10px',
  },
  cardUrgent: { borderLeft: '3px solid var(--status-vacant-text)' },
  cardHead: { display: 'flex', justifyContent: 'space-between', alignItems: 'flex-start', gap: '10px' },
  cardTitle: { fontSize: '15.5px', fontWeight: 600, color: 'var(--text-primary)' },
  cardBody: { fontSize: '13.5px', color: 'var(--text-secondary)', lineHeight: 1.6, whiteSpace: 'pre-wrap' },
  cardActions: { display: 'flex', gap: '4px' },
  iconBtn: {
    display: 'inline-flex', alignItems: 'center', justifyContent: 'center', padding: '6px', borderRadius: '6px',
    border: '1px solid var(--border-hairline)', backgroundColor: 'var(--bg-canvas)', color: 'var(--text-secondary)', cursor: 'pointer',
  },
  cardFoot: { display: 'flex', alignItems: 'center', gap: '14px', flexWrap: 'wrap', fontSize: '12px', color: 'var(--text-muted)' },
  metaItem: { display: 'inline-flex', alignItems: 'center', gap: '4px' },
  readBtn: {
    display: 'inline-flex', alignItems: 'center', gap: '5px', padding: '5px 10px', borderRadius: '6px',
    border: '1px solid var(--brand-primary)', backgroundColor: 'var(--brand-tint)', color: 'var(--brand-primary)',
    fontSize: '12px', fontWeight: 600, cursor: 'pointer', marginLeft: 'auto',
  },
  pill: {
    display: 'inline-flex', alignItems: 'center', padding: '2px 8px', borderRadius: '999px',
    fontSize: '11px', fontWeight: 600, border: '1px solid transparent',
  },
};

export default CommunityView;
