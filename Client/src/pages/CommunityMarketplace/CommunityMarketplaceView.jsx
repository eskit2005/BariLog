import React, { useCallback, useContext, useEffect, useState } from 'react';
import { useOutletContext } from 'react-router-dom';
import { Store, Plus, Search, MessageCircle, Building2, Bell } from 'lucide-react';
import { AuthContext } from '../../context/AuthContext';
import { getMarketplaceListings, getMarketplaceActivity } from '../../services/api';
import CreateListingModal from '../../components/modals/CreateListingModal';
import ListingDetailsView from './ListingDetailsView';
import useMarketplaceBadge, { markMarketplaceSeen, readSeen, isNewPostEvent, MARKETPLACE_CHANGED } from '../../hooks/useMarketplaceBadge';
import { CATEGORIES, categoryOf, formatDate, formatPrice, Pill, StatusPill } from './marketplaceShared';

/* =============================================================================
   Resident Community Marketplace (F21): CommunityMarketplaceView (View layer)
   Tutor requests and used furniture within the building.
   ============================================================================= */

export const CommunityMarketplaceView = () => {
  const { user } = useContext(AuthContext);
  const { selectedBuildingId } = useOutletContext();
  const isManager = user?.role === 'MANAGER' || user?.role === 'ADMIN';
  const newActivity = useMarketplaceBadge(user);

  const [tab, setTab] = useState('BROWSE'); // BROWSE | MINE (residents)
  const [category, setCategory] = useState('');
  const [search, setSearch] = useState('');
  const [listings, setListings] = useState([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [showCreate, setShowCreate] = useState(false);
  const [selected, setSelected] = useState(null);
  const [activity, setActivity] = useState([]);
  const [activitySince, setActivitySince] = useState(0);
  const [browseSince, setBrowseSince] = useState(null);

  const load = useCallback(async () => {
    if (!selectedBuildingId) {
      setListings([]);
      setLoading(false);
      return;
    }
    setLoading(true);
    setError('');
    try {
      const data = await getMarketplaceListings(selectedBuildingId, {
        category,
        search: search.trim(),
        mine: !isManager && tab === 'MINE',
      });
      setListings(data || []);
      window.dispatchEvent(new Event(MARKETPLACE_CHANGED)); // keep the notification counts in sync
    } catch (err) {
      setError(err.message || 'Failed to load listings');
    } finally {
      setLoading(false);
    }
  }, [selectedBuildingId, category, search, tab, isManager]);

  useEffect(() => {
    const t = setTimeout(load, 250);
    return () => clearTimeout(t);
  }, [load]);

  // Opening "My Listings & Bookings" shows recent activity (new items highlighted) and clears the count
  useEffect(() => {
    if (tab !== 'MINE' || isManager || !user?.id) return;
    setActivitySince(readSeen(user.id, 'mine'));
    getMarketplaceActivity()
      .then((events) => setActivity((events || []).filter((e) => !isNewPostEvent(e)).slice(0, 8)))
      .catch(() => setActivity([]))
      .finally(() => markMarketplaceSeen(user.id, 'mine'));
  }, [tab, isManager, user?.id]);

  // Opening Browse marks new posts as seen; posts newer than the previous visit get a NEW tag
  useEffect(() => {
    if (tab !== 'BROWSE' || isManager || !user?.id) return;
    setBrowseSince(readSeen(user.id, 'browse'));
    markMarketplaceSeen(user.id, 'browse');
  }, [tab, isManager, user?.id]);

  const activityText = (e) => {
    const t = `"${e.listingTitle}"`;
    switch (e.type) {
      case 'APPLICATION_RECEIVED': return `A tutor applied to your request ${t}`;
      case 'ITEM_BOOKED': return `Someone booked your item ${t}`;
      case 'APPLICATION_SELECTED': return `You were selected as the tutor for ${t}`;
      case 'APPLICATION_NOT_SELECTED': return `Another tutor was chosen for ${t}`;
      case 'ITEM_SOLD': return `${t}, which you booked, has been marked sold`;
      default: return t;
    }
  };

  // Keep the open details window in sync after an action
  const refreshSelected = async () => {
    await load();
  };
  useEffect(() => {
    if (selected) {
      const fresh = listings.find((l) => l.id === selected.id);
      if (fresh && fresh !== selected) setSelected(fresh);
    }
  }, [listings]); // eslint-disable-line react-hooks/exhaustive-deps

  if (!selectedBuildingId) {
    return (
      <div style={styles.empty}>
        <Building2 size={28} color="var(--text-muted)" />
        <p>{isManager ? 'Select a building to view its marketplace.' : 'You need to be assigned to a flat to use the community marketplace.'}</p>
      </div>
    );
  }

  return (
    <div style={styles.container}>
      <div style={styles.pageHeader}>
        <div>
          <h1 style={styles.pageTitle}>Community Marketplace</h1>
          <p style={styles.pageSubtitle}>
            {isManager
              ? 'Residents post tutor requests and sell used furniture. You can hide inappropriate listings.'
              : 'Find a tutor from BRACU, NSU, DU or BUET, or buy and sell used furniture, right inside your building.'}
          </p>
        </div>
        {!isManager && (
          <button onClick={() => setShowCreate(true)} style={styles.primaryBtn}>
            <Plus size={16} /> Post a Listing
          </button>
        )}
      </div>

      {!isManager && (
        <div style={styles.tabBar}>
          {[{ key: 'BROWSE', label: 'Browse' }, { key: 'MINE', label: 'My Listings & Bookings' }].map((t) => (
            <button key={t.key} onClick={() => setTab(t.key)} style={{ ...styles.tab, ...(tab === t.key ? styles.tabActive : {}) }}>
              {t.label}
              {t.key === 'MINE' && tab !== 'MINE' && newActivity.mine > 0 && (
                <span style={styles.badge}>{newActivity.mine > 9 ? '9+' : newActivity.mine}</span>
              )}
              {t.key === 'BROWSE' && tab !== 'BROWSE' && newActivity.browse > 0 && (
                <span style={styles.badge}>{newActivity.browse > 9 ? '9+' : newActivity.browse}</span>
              )}
            </button>
          ))}
        </div>
      )}

      {!isManager && tab === 'MINE' && activity.length > 0 && (
        <div style={styles.activityBox}>
          <div style={styles.activityTitle}><Bell size={15} /> Recent activity</div>
          {activity.map((e, i) => {
            const isNew = new Date(e.at).getTime() > activitySince;
            const target = listings.find((l) => l.id === e.listingId);
            return (
              <button key={`${e.type}-${e.listingId}-${i}`} onClick={() => target && setSelected(target)}
                style={{ ...styles.activityItem, cursor: target ? 'pointer' : 'default' }}>
                {isNew && <span style={styles.newTag}>NEW</span>}
                <span style={{ flex: 1 }}>{activityText(e)}</span>
                <span style={styles.activityDate}>{formatDate(e.at)}</span>
              </button>
            );
          })}
        </div>
      )}

      <div style={styles.chips}>
        <button onClick={() => setCategory('')} style={{ ...styles.chip, ...(category === '' ? styles.chipActive : {}) }}>All</button>
        {CATEGORIES.map((c) => {
          const Icon = c.icon;
          return (
            <button key={c.key} onClick={() => setCategory(c.key)} style={{ ...styles.chip, ...(category === c.key ? styles.chipActive : {}) }}>
              <Icon size={14} /> {c.label}
            </button>
          );
        })}
      </div>

      <div style={styles.toolbar}>
        <div style={styles.searchBox}>
          <Search size={15} color="var(--text-muted)" />
          <input value={search} onChange={(e) => setSearch(e.target.value)} placeholder="Search listings..." style={styles.searchInput} />
        </div>
      </div>

      {error && <div style={styles.error}>{error}</div>}

      {loading ? (
        <div style={styles.loading}>Loading listings...</div>
      ) : listings.length === 0 ? (
        <div style={styles.empty}>
          <Store size={28} color="var(--text-muted)" />
          <p>
            {tab === 'MINE' ? 'You have no listings or bookings yet.' : search || category ? 'No listings match your filters.' : 'No listings yet. Be the first to post!'}
          </p>
          {!isManager && <button onClick={() => setShowCreate(true)} style={styles.primaryBtn}><Plus size={16} /> Post a Listing</button>}
        </div>
      ) : (
        <div style={styles.grid}>
          {listings.map((l) => {
            const cat = categoryOf(l.category);
            const Icon = cat.icon;
            const tutoring = l.category === 'TUTORING';
            return (
              <button key={l.id} onClick={() => setSelected(l)}
                style={{ ...styles.card, opacity: l.status === 'ACTIVE' || l.status === 'BOOKED' ? 1 : 0.65 }}>
                <div style={styles.cardTop}>
                  <span style={styles.catLabel}>
                    {tab === 'BROWSE' && !isManager && !l.ownedByMe && browseSince !== null && new Date(l.createdAt).getTime() > browseSince && (
                      <span style={styles.newTag}>NEW</span>
                    )}
                    <Icon size={14} /> {tutoring ? 'Tutor Wanted' : 'Used Furniture'}
                  </span>
                  <StatusPill listing={l} />
                </div>
                <div style={styles.cardTitle}>{l.title}</div>
                {tutoring ? (
                  <div style={styles.uniRow}>
                    {l.preferredUniversities.map((u) => <Pill key={u} tone="blue">{u}</Pill>)}
                  </div>
                ) : (
                  <div style={styles.cardDesc}>{l.description}</div>
                )}
                <div style={styles.cardBottom}>
                  <span style={styles.price}>{formatPrice(l)}</span>
                </div>
                <div style={styles.cardMeta}>
                  <span>{l.ownedByMe ? 'You' : l.ownerName}{l.ownerUnit ? ` · ${l.ownerUnit}` : ''} · {formatDate(l.createdAt)}</span>
                  {tutoring && (l.ownedByMe || isManager) && (
                    <span style={styles.responses}><MessageCircle size={13} /> {l.responseCount} applied</span>
                  )}
                  {tutoring && !l.ownedByMe && l.respondedByMe && (
                    <span style={{ ...styles.responded, ...(l.myApplicationStatus === 'NOT_SELECTED' ? { color: 'var(--text-muted)' } : {}) }}>
                      {l.myApplicationStatus === 'SELECTED' ? 'You were selected' : l.myApplicationStatus === 'NOT_SELECTED' ? 'Not selected' : 'Applied'}
                    </span>
                  )}
                </div>
              </button>
            );
          })}
        </div>
      )}

      {showCreate && <CreateListingModal buildingId={selectedBuildingId} onClose={() => setShowCreate(false)} onSaved={load} />}
      {selected && (
        <ListingDetailsView
          key={`${selected.id}-${selected.status}-${selected.respondedByMe}-${selected.bookedByMe}-${selected.myApplicationStatus}`}
          listing={selected}
          isManager={isManager}
          onClose={() => setSelected(null)}
          onChanged={refreshSelected}
        />
      )}
    </div>
  );
};

const styles = {
  container: { display: 'flex', flexDirection: 'column', gap: '18px' },
  pageHeader: { display: 'flex', alignItems: 'center', justifyContent: 'space-between', flexWrap: 'wrap', gap: '12px' },
  pageTitle: { fontSize: '22px', fontWeight: 700, letterSpacing: '-0.02em' },
  pageSubtitle: { fontSize: '13px', color: 'var(--text-secondary)', marginTop: '4px', maxWidth: '680px' },
  primaryBtn: {
    display: 'inline-flex', alignItems: 'center', gap: '6px', padding: '9px 16px', backgroundColor: 'var(--brand-primary)',
    color: '#FFFFFF', borderRadius: '8px', fontWeight: 600, fontSize: '13px',
  },
  tabBar: { display: 'flex', gap: '4px', borderBottom: '1px solid var(--border-hairline)' },
  tab: {
    display: 'inline-flex', alignItems: 'center', gap: '6px', padding: '10px 14px', fontSize: '13.5px', fontWeight: 500,
    color: 'var(--text-secondary)', borderBottom: '2px solid transparent', marginBottom: '-1px',
  },
  tabActive: { color: 'var(--brand-primary)', borderBottom: '2px solid var(--brand-primary)', fontWeight: 600 },
  chips: { display: 'flex', gap: '8px', flexWrap: 'wrap' },
  chip: {
    display: 'inline-flex', alignItems: 'center', gap: '6px', padding: '7px 14px', borderRadius: '999px', fontSize: '13px',
    fontWeight: 500, color: 'var(--text-secondary)', border: '1px solid var(--border-hairline)', backgroundColor: 'var(--bg-surface)',
  },
  chipActive: { color: 'var(--brand-primary)', borderColor: 'var(--brand-primary)', backgroundColor: 'var(--brand-tint)', fontWeight: 600 },
  toolbar: { display: 'flex', gap: '10px', flexWrap: 'wrap' },
  searchBox: {
    display: 'flex', alignItems: 'center', gap: '8px', flex: '1 1 240px', padding: '8px 12px', borderRadius: '8px',
    border: '1px solid var(--border-hairline)', backgroundColor: 'var(--bg-surface)',
  },
  searchInput: { flex: 1, border: 'none', outline: 'none', fontSize: '13.5px', background: 'transparent' },
  select: { padding: '8px 12px', borderRadius: '8px', border: '1px solid var(--border-hairline)', fontSize: '13.5px', backgroundColor: 'var(--bg-surface)' },
  uniRow: { display: 'flex', gap: '6px', flexWrap: 'wrap' },
  activityBox: {
    display: 'flex', flexDirection: 'column', gap: '2px', padding: '12px 14px', borderRadius: '10px',
    border: '1px solid var(--border-hairline)', backgroundColor: 'var(--bg-surface)',
  },
  activityTitle: { display: 'flex', alignItems: 'center', gap: '6px', fontWeight: 600, fontSize: '14px', marginBottom: '4px' },
  activityItem: {
    display: 'flex', alignItems: 'center', gap: '8px', padding: '7px 4px', fontSize: '13px', textAlign: 'left',
    color: 'var(--text-secondary)', borderTop: '1px solid var(--border-hairline)', width: '100%',
  },
  activityDate: { fontSize: '12px', color: 'var(--text-muted)', whiteSpace: 'nowrap' },
  newTag: {
    padding: '1px 7px', borderRadius: '999px', fontSize: '10.5px', fontWeight: 700, letterSpacing: '0.05em',
    color: '#FFFFFF', backgroundColor: 'var(--status-vacant-text)',
  },
  badge: {
    minWidth: '18px', height: '18px', padding: '0 5px', borderRadius: '999px', display: 'inline-flex', alignItems: 'center',
    justifyContent: 'center', fontSize: '11px', fontWeight: 700, color: '#FFFFFF', backgroundColor: 'var(--status-vacant-text)',
  },
  grid: { display: 'grid', gridTemplateColumns: 'repeat(auto-fill, minmax(280px, 1fr))', gap: '14px' },
  card: {
    display: 'flex', flexDirection: 'column', gap: '8px', padding: '18px', borderRadius: '10px', textAlign: 'left',
    border: '1px solid var(--border-hairline)', backgroundColor: 'var(--bg-surface)', cursor: 'pointer',
  },
  cardTop: { display: 'flex', alignItems: 'center', justifyContent: 'space-between', gap: '8px' },
  catLabel: { display: 'inline-flex', alignItems: 'center', gap: '5px', fontSize: '12px', fontWeight: 600, color: 'var(--brand-primary)' },
  cardTitle: { fontSize: '15.5px', fontWeight: 600, color: 'var(--text-primary)' },
  cardDesc: {
    fontSize: '13px', color: 'var(--text-secondary)', display: '-webkit-box', WebkitLineClamp: 2, WebkitBoxOrient: 'vertical', overflow: 'hidden',
  },
  cardBottom: { display: 'flex', alignItems: 'center', justifyContent: 'space-between', gap: '8px', marginTop: 'auto' },
  price: { fontSize: '16px', fontWeight: 700, color: 'var(--text-primary)' },
  cardMeta: { display: 'flex', alignItems: 'center', gap: '10px', fontSize: '12px', color: 'var(--text-muted)', flexWrap: 'wrap' },
  responses: { display: 'inline-flex', alignItems: 'center', gap: '4px', marginLeft: 'auto', fontWeight: 600, color: 'var(--text-secondary)' },
  responded: { marginLeft: 'auto', fontWeight: 600, color: 'var(--status-occupied-text)' },
  error: {
    padding: '10px 14px', borderRadius: '8px', fontSize: '13px', color: 'var(--status-vacant-text)',
    backgroundColor: 'var(--status-vacant-bg)', border: '1px solid var(--status-vacant-border)',
  },
  empty: {
    display: 'flex', flexDirection: 'column', alignItems: 'center', gap: '12px', padding: '48px 20px', fontSize: '14px',
    color: 'var(--text-secondary)', backgroundColor: 'var(--bg-surface)', border: '1px dashed var(--border-strong)', borderRadius: '10px',
  },
  loading: { padding: '40px', textAlign: 'center', color: 'var(--text-muted)', fontSize: '14px' },
};

export default CommunityMarketplaceView;
