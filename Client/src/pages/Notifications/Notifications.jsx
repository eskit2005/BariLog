import React, { useCallback, useEffect, useState } from 'react';
import { useNavigate } from 'react-router-dom';
import {
  Bell,
  BellRing,
  CheckCheck,
  Check,
  Trash2,
  SlidersHorizontal,
  RefreshCw,
  ArrowUpRight,
  Receipt,
  Wrench,
  Calendar,
  DoorOpen,
  AlertTriangle,
} from 'lucide-react';
import {
  getNotifications,
  markNotificationRead,
  markAllNotificationsRead,
  deleteNotification,
  getNotificationPreferences,
  updateNotificationPreferences,
  checkSmartReminders,
} from '../../services/api';
import { emitNotificationsUpdated } from '../../hooks/useNotificationBadge';

const CATEGORY_META = {
  UNPAID_BILL: { label: 'Unpaid Bill', tone: 'amber', icon: Receipt },
  UPCOMING_MAINTENANCE: { label: 'Upcoming Maintenance', tone: 'blue', icon: Wrench },
  BOOKING_CONFIRMATION: { label: 'Booking', tone: 'green', icon: Calendar },
  VISITOR_ARRIVAL: { label: 'Visitor Arrival', tone: 'blue', icon: DoorOpen },
  UNRESOLVED_COMPLAINT: { label: 'Complaint / SLA', tone: 'red', icon: AlertTriangle },
  GENERAL: { label: 'General', tone: 'neutral', icon: Bell },
};

const PRIORITY_META = {
  URGENT: { label: 'Urgent', tone: 'red' },
  HIGH: { label: 'High', tone: 'amber' },
  NORMAL: { label: 'Normal', tone: 'blue' },
  LOW: { label: 'Low', tone: 'neutral' },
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

const formatDateTime = (value) => {
  if (!value) return '—';
  const d = new Date(value);
  return d.toLocaleString('en-GB', { day: '2-digit', month: 'short', year: 'numeric', hour: '2-digit', minute: '2-digit' });
};

export const Notifications = () => {
  const navigate = useNavigate();
  const [tab, setTab] = useState('INBOX');
  const [unreadOnly, setUnreadOnly] = useState(false);
  const [categoryFilter, setCategoryFilter] = useState('');
  const [feed, setFeed] = useState({ unreadCount: 0, notifications: [] });
  const [prefs, setPrefs] = useState(null);
  const [loading, setLoading] = useState(true);
  const [savingPrefs, setSavingPrefs] = useState(false);
  const [checking, setChecking] = useState(false);
  const [banner, setBanner] = useState('');
  const [error, setError] = useState('');

  const loadFeed = useCallback(async () => {
    setLoading(true);
    setError('');
    try {
      const data = await getNotifications({
        unreadOnly,
        category: categoryFilter || undefined,
      });
      setFeed(data || { unreadCount: 0, notifications: [] });
      emitNotificationsUpdated();
    } catch (err) {
      setError(err.message || 'Failed to load notifications');
    } finally {
      setLoading(false);
    }
  }, [unreadOnly, categoryFilter]);

  const loadPrefs = useCallback(async () => {
    try {
      const data = await getNotificationPreferences();
      setPrefs(data);
    } catch (err) {
      setError(err.message || 'Failed to load notification preferences');
    }
  }, []);

  useEffect(() => {
    loadFeed();
  }, [loadFeed]);

  useEffect(() => {
    loadPrefs();
  }, [loadPrefs]);

  const handleMarkRead = async (id) => {
    try {
      await markNotificationRead(id);
      await loadFeed();
    } catch (err) {
      setError(err.message || 'Could not mark notification as read');
    }
  };

  const handleOpenAction = async (n) => {
    if (!n.read) {
      try {
        await markNotificationRead(n.id);
        emitNotificationsUpdated();
      } catch {
        // navigate anyway
      }
    }
    if (n.actionUrl) navigate(n.actionUrl);
  };

  const handleMarkAllRead = async () => {
    setBanner('');
    try {
      const res = await markAllNotificationsRead();
      setBanner(`Marked ${res?.markedRead ?? 0} notification(s) as read.`);
      await loadFeed();
    } catch (err) {
      setError(err.message || 'Could not mark all as read');
    }
  };

  const handleDelete = async (id) => {
    try {
      await deleteNotification(id);
      await loadFeed();
    } catch (err) {
      setError(err.message || 'Could not delete notification');
    }
  };

  const handleCheckReminders = async () => {
    setChecking(true);
    setBanner('');
    setError('');
    try {
      const res = await checkSmartReminders();
      const generated = res?.generated ?? 0;
      setBanner(
        generated > 0
          ? `Generated ${generated} new smart reminder${generated > 1 ? 's' : ''} from live building activity.`
          : 'All smart reminders are up to date.'
      );
      await loadFeed();
    } catch (err) {
      setError(err.message || 'Could not check smart reminders');
    } finally {
      setChecking(false);
    }
  };

  const togglePref = (key) => {
    if (!prefs) return;
    setPrefs({ ...prefs, [key]: !prefs[key] });
  };

  const handleSavePrefs = async (e) => {
    e.preventDefault();
    if (!prefs) return;
    setSavingPrefs(true);
    setBanner('');
    setError('');
    try {
      const saved = await updateNotificationPreferences({
        unpaidBills: prefs.unpaidBills,
        upcomingMaintenance: prefs.upcomingMaintenance,
        bookingConfirmations: prefs.bookingConfirmations,
        visitorArrivals: prefs.visitorArrivals,
        unresolvedComplaints: prefs.unresolvedComplaints,
        emailDigest: prefs.emailDigest,
      });
      setPrefs(saved);
      setBanner('Notification preferences saved.');
    } catch (err) {
      setError(err.message || 'Could not save preferences');
    } finally {
      setSavingPrefs(false);
    }
  };

  const preferenceRows = [
    {
      key: 'unpaidBills',
      title: 'Unpaid Bills & Service Charges',
      desc: 'Remind me when monthly apartment service charges are pending or overdue.',
    },
    {
      key: 'upcomingMaintenance',
      title: 'Upcoming Preventive Maintenance',
      desc: 'Alert me about scheduled lift, generator, water-tank, or fire-safety inspections.',
    },
    {
      key: 'bookingConfirmations',
      title: 'Shared Facility Booking Updates',
      desc: 'Notify me when a facility reservation is approved, confirmed, or rejected.',
    },
    {
      key: 'visitorArrivals',
      title: 'Visitor Arrivals at Gate',
      desc: 'Notify me immediately when security checks in one of my pre-approved guests.',
    },
    {
      key: 'unresolvedComplaints',
      title: 'Unresolved Complaints & SLA Escalations',
      desc: 'Send alerts for assigned maintenance tickets, SLA breaches, and escalations.',
    },
    {
      key: 'emailDigest',
      title: 'Daily Summary Digest',
      desc: 'Bundle non-urgent building reminders into a daily summary preference.',
    },
  ];

  return (
    <div style={styles.container}>
      <div style={styles.pageHeader}>
        <div>
          <h1 style={styles.pageTitle}>Smart Notifications &amp; Reminders</h1>
          <p style={styles.pageSubtitle}>
            Alerts for unpaid bills, upcoming maintenance, booking confirmations, visitor arrivals, and unresolved complaints.
          </p>
        </div>
        <div style={{ display: 'flex', gap: '8px', flexWrap: 'wrap' }}>
          <button onClick={handleCheckReminders} disabled={checking} style={styles.secondaryBtn}>
            <RefreshCw size={15} /> {checking ? 'Checking...' : 'Check Smart Reminders'}
          </button>
          {feed.unreadCount > 0 && (
            <button onClick={handleMarkAllRead} style={styles.primaryBtn}>
              <CheckCheck size={15} /> Mark All Read ({feed.unreadCount})
            </button>
          )}
        </div>
      </div>

      <div style={styles.tabBar}>
        <button
          onClick={() => setTab('INBOX')}
          style={{ ...styles.tab, ...(tab === 'INBOX' ? styles.tabActive : {}) }}
        >
          <BellRing size={15} /> Inbox
          {feed.unreadCount > 0 && <span style={styles.tabBadge}>{feed.unreadCount}</span>}
        </button>
        <button
          onClick={() => setTab('PREFERENCES')}
          style={{ ...styles.tab, ...(tab === 'PREFERENCES' ? styles.tabActive : {}) }}
        >
          <SlidersHorizontal size={15} /> Preferences
        </button>
      </div>

      {error && <div style={styles.errorBanner}>{error}</div>}
      {banner && <div style={styles.infoBanner}>{banner}</div>}

      {tab === 'INBOX' ? (
        <>
          <div style={styles.filterBar}>
            <button
              onClick={() => setUnreadOnly(false)}
              style={{ ...styles.filterChip, ...(!unreadOnly ? styles.filterChipActive : {}) }}
            >
              All
            </button>
            <button
              onClick={() => setUnreadOnly(true)}
              style={{ ...styles.filterChip, ...(unreadOnly ? styles.filterChipActive : {}) }}
            >
              Unread Only
            </button>
            <select
              value={categoryFilter}
              onChange={(e) => setCategoryFilter(e.target.value)}
              style={styles.selectInput}
              aria-label="Filter by category"
            >
              <option value="">All Categories</option>
              {Object.entries(CATEGORY_META).map(([key, meta]) => (
                <option key={key} value={key}>{meta.label}</option>
              ))}
            </select>
          </div>

          {loading ? (
            <div style={styles.loading}>Loading notifications...</div>
          ) : feed.notifications.length === 0 ? (
            <div style={styles.empty}>
              <Bell size={28} color="var(--text-muted)" />
              <p>{unreadOnly ? 'You have no unread notifications.' : 'No notifications match this filter yet.'}</p>
            </div>
          ) : (
            <div style={styles.list}>
              {feed.notifications.map((n) => {
                const cat = CATEGORY_META[n.category] || CATEGORY_META.GENERAL;
                const pri = PRIORITY_META[n.priority] || PRIORITY_META.NORMAL;
                const CatIcon = cat.icon;
                return (
                  <div
                    key={n.id}
                    style={{
                      ...styles.card,
                      border: n.read ? '1px solid var(--border-hairline)' : '1px solid var(--brand-primary)',
                      backgroundColor: n.read ? 'var(--bg-surface)' : 'var(--brand-tint)',
                    }}
                  >
                    <div style={styles.cardTop}>
                      <div style={styles.pillRow}>
                        <Pill tone={cat.tone}><CatIcon size={11} style={{ marginRight: 4 }} />{cat.label}</Pill>
                        <Pill tone={pri.tone}>{pri.label}</Pill>
                        {!n.read && <Pill tone="blue">New</Pill>}
                      </div>
                      <span style={styles.timestamp}>{formatDateTime(n.createdAt)}</span>
                    </div>

                    <div style={styles.cardTitle}>{n.title}</div>
                    <div style={styles.cardMsg}>{n.message}</div>
                    {n.buildingName && <div style={styles.subText}>Building: {n.buildingName}</div>}

                    <div style={styles.actionRow}>
                      {n.actionUrl && (
                        <button onClick={() => handleOpenAction(n)} style={styles.primaryBtn}>
                          Open <ArrowUpRight size={14} />
                        </button>
                      )}
                      {!n.read && (
                        <button onClick={() => handleMarkRead(n.id)} style={styles.secondaryBtn}>
                          <Check size={14} /> Mark Read
                        </button>
                      )}
                      <button onClick={() => handleDelete(n.id)} style={styles.secondaryBtn}>
                        <Trash2 size={14} /> Dismiss
                      </button>
                    </div>
                  </div>
                );
              })}
            </div>
          )}
        </>
      ) : (
        <form onSubmit={handleSavePrefs} style={styles.prefCard}>
          <div style={{ marginBottom: '8px' }}>
            <h2 style={{ fontSize: '16px', fontWeight: 600 }}>Notification Preferences</h2>
            <p style={{ fontSize: '13px', color: 'var(--text-secondary)', marginTop: '4px' }}>
              Choose which real-time alerts and scheduled reminders BariLog sends to your inbox.
            </p>
          </div>

          {!prefs ? (
            <div style={styles.loading}>Loading preferences...</div>
          ) : (
            <>
              <div style={styles.prefList}>
                {preferenceRows.map((row) => (
                  <label key={row.key} style={styles.prefRow}>
                    <div style={{ flex: 1 }}>
                      <div style={{ fontSize: '14px', fontWeight: 600, color: 'var(--text-primary)' }}>{row.title}</div>
                      <div style={{ fontSize: '12.5px', color: 'var(--text-secondary)', marginTop: '2px' }}>{row.desc}</div>
                    </div>
                    <input
                      type="checkbox"
                      checked={Boolean(prefs[row.key])}
                      onChange={() => togglePref(row.key)}
                      style={{ width: '18px', height: '18px', accentColor: 'var(--brand-primary)', cursor: 'pointer' }}
                    />
                  </label>
                ))}
              </div>

              <div style={{ display: 'flex', justifyContent: 'flex-end', marginTop: '12px' }}>
                <button type="submit" disabled={savingPrefs} style={styles.primaryBtn}>
                  {savingPrefs ? 'Saving...' : 'Save Preferences'}
                </button>
              </div>
            </>
          )}
        </form>
      )}
    </div>
  );
};

const styles = {
  container: { display: 'flex', flexDirection: 'column', gap: '20px' },
  pageHeader: { display: 'flex', alignItems: 'center', justifyContent: 'space-between', flexWrap: 'wrap', gap: '12px' },
  pageTitle: { fontSize: '22px', fontWeight: 700, letterSpacing: '-0.02em' },
  pageSubtitle: { fontSize: '13px', color: 'var(--text-secondary)', marginTop: '4px', maxWidth: '680px' },
  primaryBtn: {
    display: 'inline-flex', alignItems: 'center', gap: '6px', padding: '8px 14px',
    backgroundColor: 'var(--brand-primary)', color: '#FFFFFF', borderRadius: '8px', fontWeight: 600, fontSize: '13px',
  },
  secondaryBtn: {
    display: 'inline-flex', alignItems: 'center', gap: '6px', padding: '8px 14px',
    backgroundColor: 'var(--bg-surface)', color: 'var(--text-primary)', border: '1px solid var(--border-strong)',
    borderRadius: '8px', fontWeight: 600, fontSize: '13px',
  },
  tabBar: { display: 'flex', gap: '4px', borderBottom: '1px solid var(--border-hairline)' },
  tab: {
    display: 'inline-flex', alignItems: 'center', gap: '6px', padding: '10px 14px', fontSize: '13.5px',
    fontWeight: 500, color: 'var(--text-secondary)', borderBottom: '2px solid transparent', marginBottom: '-1px',
  },
  tabActive: { color: 'var(--brand-primary)', borderBottom: '2px solid var(--brand-primary)', fontWeight: 600 },
  tabBadge: {
    minWidth: '18px', height: '18px', padding: '0 6px', borderRadius: '999px', display: 'inline-flex',
    alignItems: 'center', justifyContent: 'center', fontSize: '11px', fontWeight: 700,
    fontVariantNumeric: 'tabular-nums', color: '#FFFFFF', backgroundColor: 'var(--status-vacant-text)',
  },
  filterBar: { display: 'flex', gap: '8px', alignItems: 'center', flexWrap: 'wrap' },
  filterChip: {
    padding: '6px 12px', borderRadius: '999px', fontSize: '12.5px', fontWeight: 600,
    backgroundColor: 'var(--bg-surface)', color: 'var(--text-secondary)', border: '1px solid var(--border-hairline)',
  },
  filterChipActive: {
    backgroundColor: 'var(--brand-primary)', color: '#FFFFFF', border: '1px solid var(--brand-primary)',
  },
  selectInput: {
    padding: '6px 10px', borderRadius: '8px', border: '1px solid var(--border-hairline)',
    backgroundColor: 'var(--bg-surface)', color: 'var(--text-primary)', fontSize: '13px',
  },
  list: { display: 'flex', flexDirection: 'column', gap: '12px' },
  card: {
    borderRadius: '10px', padding: '16px 18px',
    display: 'flex', flexDirection: 'column', gap: '8px',
  },
  cardTop: { display: 'flex', alignItems: 'center', justifyContent: 'space-between', gap: '8px', flexWrap: 'wrap' },
  pillRow: { display: 'flex', gap: '8px', alignItems: 'center', flexWrap: 'wrap' },
  timestamp: { fontSize: '12px', color: 'var(--text-muted)', fontVariantNumeric: 'tabular-nums' },
  cardTitle: { fontSize: '15px', fontWeight: 600, color: 'var(--text-primary)' },
  cardMsg: { fontSize: '13.5px', color: 'var(--text-secondary)', lineHeight: 1.45 },
  subText: { fontSize: '12px', color: 'var(--text-muted)' },
  actionRow: { display: 'flex', gap: '8px', flexWrap: 'wrap', marginTop: '4px' },
  pill: {
    display: 'inline-flex', alignItems: 'center', padding: '2px 8px', borderRadius: '999px',
    fontSize: '11px', fontWeight: 600, letterSpacing: '0.04em', textTransform: 'uppercase', whiteSpace: 'nowrap',
  },
  prefCard: {
    backgroundColor: 'var(--bg-surface)', border: '1px solid var(--border-hairline)', borderRadius: '10px',
    padding: '20px', display: 'flex', flexDirection: 'column', gap: '12px',
  },
  prefList: { display: 'flex', flexDirection: 'column', gap: '10px' },
  prefRow: {
    display: 'flex', alignItems: 'center', gap: '16px', padding: '12px 14px', borderRadius: '8px',
    border: '1px solid var(--border-hairline)', backgroundColor: 'var(--bg-subtle)', cursor: 'pointer',
  },
  infoBanner: {
    padding: '10px 14px', borderRadius: '8px', backgroundColor: 'var(--status-rented-bg)',
    border: '1px solid var(--status-rented-border)', color: 'var(--status-rented-text)', fontSize: '13px', fontWeight: 500,
  },
  errorBanner: {
    padding: '10px 14px', borderRadius: '8px', backgroundColor: 'var(--status-vacant-bg)',
    border: '1px solid var(--status-vacant-border)', color: 'var(--status-vacant-text)', fontSize: '13px', fontWeight: 500,
  },
  empty: {
    display: 'flex', flexDirection: 'column', alignItems: 'center', gap: '12px', padding: '48px 20px',
    fontSize: '14px', color: 'var(--text-secondary)', backgroundColor: 'var(--bg-surface)',
    border: '1px dashed var(--border-strong)', borderRadius: '10px',
  },
  loading: { padding: '36px', textAlign: 'center', color: 'var(--text-muted)', fontSize: '14px' },
};

export default Notifications;
