import React, { useCallback, useContext, useEffect, useState } from 'react';
import { Plus, X, Check, BarChart3, Calendar, Users, Vote } from 'lucide-react';
import { AuthContext } from '../../context/AuthContext';
import { getPolls, createPoll, votePoll, getBuildings } from '../../services/api';
import { modalStyles } from '../../components/modals/CreateBuildingModal';

/* =============================================================================
   Feature 16 — Chunk 2: Polls.
   Managers/admins create building polls. Residents vote once; results show to
   residents after the poll closes. Managers always see results.
   ============================================================================= */

const formatDateTime = (value) => {
  if (!value) return '—';
  const d = new Date(value);
  return d.toLocaleString('en-GB', { day: '2-digit', month: 'short', year: 'numeric', hour: '2-digit', minute: '2-digit' });
};

const PollModal = ({ onClose, onSaved }) => {
  const [buildings, setBuildings] = useState([]);
  const [form, setForm] = useState({ buildingId: '', question: '', options: ['', ''], closesAt: '' });
  const [saving, setSaving] = useState(false);
  const [error, setError] = useState('');

  useEffect(() => {
    getBuildings().then((list) => {
      const rows = list || [];
      setBuildings(rows);
      if (rows.length === 1) setForm((f) => ({ ...f, buildingId: String(rows[0].id) }));
    }).catch(() => setBuildings([]));
  }, []);

  const setOption = (index, value) => {
    setForm((f) => {
      const options = [...f.options];
      options[index] = value;
      return { ...f, options };
    });
  };

  const submit = async (e) => {
    e.preventDefault();
    setError('');
    if (!form.buildingId) {
      setError('Choose a building.');
      return;
    }
    const options = form.options.map((o) => o.trim()).filter(Boolean);
    if (!form.question.trim()) {
      setError('Question is required.');
      return;
    }
    if (options.length < 2) {
      setError('Add at least 2 options.');
      return;
    }
    if (!form.closesAt) {
      setError('Set an end date.');
      return;
    }
    setSaving(true);
    try {
      await createPoll({
        buildingId: Number(form.buildingId),
        question: form.question,
        options,
        closesAt: new Date(form.closesAt).toISOString(),
      });
      onSaved();
      onClose();
    } catch (err) {
      setError(err.message || 'Could not create the poll');
    } finally {
      setSaving(false);
    }
  };

  return (
    <div style={modalStyles.overlay}>
      <div style={{ ...modalStyles.card, maxHeight: '90vh', overflowY: 'auto' }}>
        <div style={modalStyles.header}>
          <div style={{ display: 'flex', alignItems: 'center', gap: '8px' }}>
            <Vote size={20} color="var(--brand-primary)" />
            <h3 style={{ fontSize: '17px', fontWeight: 600 }}>Create Poll</h3>
          </div>
          <button onClick={onClose} style={modalStyles.closeBtn}><X size={18} /></button>
        </div>

        {error && <div style={modalStyles.error}>{error}</div>}

        <form onSubmit={submit} style={modalStyles.form}>
          <div style={modalStyles.formGroup}>
            <label style={modalStyles.label}>Building</label>
            <select required value={form.buildingId} onChange={(e) => setForm({ ...form, buildingId: e.target.value })} style={modalStyles.input}>
              <option value="">Select the building</option>
              {buildings.map((b) => <option key={b.id} value={b.id}>{b.name}</option>)}
            </select>
          </div>
          <div style={modalStyles.formGroup}>
            <label style={modalStyles.label}>Question</label>
            <input required maxLength={300} value={form.question} onChange={(e) => setForm({ ...form, question: e.target.value })} style={modalStyles.input} placeholder="e.g. Which colour should we paint the lobby?" />
          </div>
          <div style={modalStyles.formGroup}>
            <label style={modalStyles.label}>Options</label>
            {form.options.map((opt, i) => (
              <div key={i} style={{ display: 'flex', gap: '6px', marginBottom: '6px' }}>
                <input
                  required={i < 2}
                  maxLength={200}
                  value={opt}
                  onChange={(e) => setOption(i, e.target.value)}
                  style={modalStyles.input}
                  placeholder={`Option ${i + 1}`}
                />
                {form.options.length > 2 && (
                  <button
                    type="button"
                    onClick={() => setForm((f) => ({ ...f, options: f.options.filter((_, idx) => idx !== i) }))}
                    style={styles.iconBtn}
                    title="Remove option"
                  >
                    <X size={15} />
                  </button>
                )}
              </div>
            ))}
            {form.options.length < 10 && (
              <button
                type="button"
                onClick={() => setForm((f) => ({ ...f, options: [...f.options, ''] }))}
                style={styles.linkBtn}
              >
                + Add option
              </button>
            )}
          </div>
          <div style={modalStyles.formGroup}>
            <label style={modalStyles.label}>Ends at</label>
            <input required type="datetime-local" value={form.closesAt} onChange={(e) => setForm({ ...form, closesAt: e.target.value })} style={modalStyles.input} />
            <span style={{ fontSize: '12px', color: 'var(--text-muted)' }}>Residents see the results after this time.</span>
          </div>
          <div style={modalStyles.actions}>
            <button type="button" onClick={onClose} style={modalStyles.cancelBtn}>Cancel</button>
            <button type="submit" disabled={saving} style={modalStyles.submitBtn}>{saving ? 'Saving…' : 'Create poll'}</button>
          </div>
        </form>
      </div>
    </div>
  );
};

export const PollsSection = () => {
  const { user } = useContext(AuthContext);
  const isManager = user?.role === 'MANAGER' || user?.role === 'ADMIN';
  const isResident = user?.role === 'RESIDENT';
  const [polls, setPolls] = useState([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [banner, setBanner] = useState('');
  const [showModal, setShowModal] = useState(false);
  const [votingId, setVotingId] = useState(null);

  const load = useCallback(async () => {
    setLoading(true);
    setError('');
    try {
      const list = await getPolls();
      setPolls(list || []);
    } catch (err) {
      setError(err.message || 'Could not load polls');
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => { load(); }, [load]);

  const handleVote = async (pollId, optionId) => {
    setVotingId(pollId);
    try {
      await votePoll(pollId, optionId);
      setBanner('Your vote is recorded.');
      await load();
    } catch (err) {
      setError(err.message || 'Could not record your vote');
    } finally {
      setVotingId(null);
    }
  };

  return (
    <div style={styles.section}>
      <div style={styles.header}>
        <div>
          <h2 style={styles.title}>Polls</h2>
          <p style={styles.subtitle}>
            {isManager
              ? 'Ask residents to vote on building decisions and see the live results.'
              : 'Vote once on your building polls. Results show after each poll closes.'}
          </p>
        </div>
        {isManager && (
          <button onClick={() => setShowModal(true)} style={styles.primaryBtn}>
            <Plus size={16} /> Create Poll
          </button>
        )}
      </div>

      {banner && <div style={styles.banner}>{banner}</div>}
      {error && <div style={styles.error}>{error}</div>}

      {loading ? (
        <div style={styles.empty}>Loading polls…</div>
      ) : polls.length === 0 ? (
        <div style={styles.empty}>
          {isManager ? 'No polls yet. Create the first poll for your building.' : 'No polls for your building yet.'}
        </div>
      ) : (
        <div style={styles.list}>
          {polls.map((p) => {
            const canVote = isResident && !p.closed && !p.myVoteOptionId;
            return (
              <article key={p.id} style={styles.card}>
                <div style={styles.cardHead}>
                  <div style={{ display: 'flex', alignItems: 'center', gap: '8px', flexWrap: 'wrap' }}>
                    <h3 style={styles.cardTitle}>{p.question}</h3>
                    <span style={{ ...styles.pill, ...(p.closed ? styles.pillClosed : styles.pillOpen) }}>
                      {p.closed ? 'Closed' : 'Open'}
                    </span>
                    {p.myVoteOptionId && <span style={{ ...styles.pill, ...styles.pillVoted }}>You voted</span>}
                  </div>
                </div>

                <div style={styles.options}>
                  {p.options.map((opt) => {
                    const mine = p.myVoteOptionId === opt.id;
                    const rowStyle = {
                      ...styles.optionRow,
                      ...(mine ? styles.optionMine : {}),
                      ...(canVote ? styles.optionClickable : {}),
                    };
                    const content = (
                      <>
                        <span style={styles.optionLabel}>
                          {mine && <Check size={14} color="var(--brand-primary)" />}
                          {opt.label}
                        </span>
                        {p.resultsVisible && (
                          <span style={styles.optionCount}>
                            <BarChart3 size={13} /> {opt.voteCount} {opt.voteCount === 1 ? 'vote' : 'votes'}
                          </span>
                        )}
                      </>
                    );
                    return canVote ? (
                      <button
                        key={opt.id}
                        type="button"
                        disabled={votingId === p.id}
                        onClick={() => handleVote(p.id, opt.id)}
                        style={rowStyle}
                      >
                        {content}
                      </button>
                    ) : (
                      <div key={opt.id} style={rowStyle}>{content}</div>
                    );
                  })}
                </div>

                <div style={styles.cardFoot}>
                  <span style={styles.metaItem}><Users size={13} /> {p.buildingName}</span>
                  <span style={styles.metaItem}><Calendar size={13} /> Closes {formatDateTime(p.closesAt)}</span>
                  {p.resultsVisible ? (
                    <span style={styles.metaItem}><BarChart3 size={13} /> {p.totalVotes} total {p.totalVotes === 1 ? 'vote' : 'votes'}</span>
                  ) : (
                    <span style={styles.metaItem}>Results hidden until the poll closes</span>
                  )}
                  {!p.resultsVisible && p.myVoteOptionId && (
                    <span style={styles.metaItem}><Check size={13} /> Vote saved</span>
                  )}
                </div>
              </article>
            );
          })}
        </div>
      )}

      {showModal && (
        <PollModal onClose={() => setShowModal(false)} onSaved={() => { setBanner('Poll created.'); load(); }} />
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
  options: { display: 'flex', flexDirection: 'column', gap: '8px' },
  optionRow: {
    display: 'flex', alignItems: 'center', justifyContent: 'space-between', gap: '12px',
    padding: '10px 12px', borderRadius: '8px', border: '1px solid var(--border-hairline)',
    backgroundColor: 'var(--bg-canvas)', color: 'var(--text-primary)', fontSize: '13.5px', textAlign: 'left',
  },
  optionClickable: { cursor: 'pointer' },
  optionMine: { borderColor: 'var(--brand-primary)', backgroundColor: 'var(--brand-tint)' },
  optionLabel: { display: 'inline-flex', alignItems: 'center', gap: '6px', fontWeight: 500 },
  optionCount: { display: 'inline-flex', alignItems: 'center', gap: '4px', fontSize: '12.5px', color: 'var(--text-secondary)', fontWeight: 600 },
  cardFoot: { display: 'flex', alignItems: 'center', gap: '14px', flexWrap: 'wrap', fontSize: '12px', color: 'var(--text-muted)' },
  metaItem: { display: 'inline-flex', alignItems: 'center', gap: '4px' },
  pill: {
    display: 'inline-flex', alignItems: 'center', padding: '2px 8px', borderRadius: '999px',
    fontSize: '11px', fontWeight: 600, border: '1px solid transparent',
  },
  pillOpen: { color: 'var(--status-occupied-text)', backgroundColor: 'var(--status-occupied-bg)', borderColor: 'var(--status-occupied-border)' },
  pillClosed: { color: 'var(--text-secondary)', backgroundColor: 'var(--bg-subtle)', borderColor: 'var(--border-hairline)' },
  pillVoted: { color: 'var(--brand-primary)', backgroundColor: 'var(--brand-tint)', borderColor: 'var(--brand-primary)' },
  iconBtn: {
    display: 'inline-flex', alignItems: 'center', justifyContent: 'center', padding: '6px', borderRadius: '6px',
    border: '1px solid var(--border-hairline)', backgroundColor: 'var(--bg-canvas)', color: 'var(--text-secondary)', cursor: 'pointer',
  },
  linkBtn: {
    alignSelf: 'flex-start', padding: '4px 0', border: 'none', background: 'transparent',
    color: 'var(--brand-primary)', fontSize: '12.5px', fontWeight: 600, cursor: 'pointer',
  },
};

export default PollsSection;
