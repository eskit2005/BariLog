import React, { useEffect, useState } from 'react';
import { X, CheckCircle2, EyeOff, Eye, Send, ShoppingBag, Users, UserCheck } from 'lucide-react';
import {
  applyAsTutor,
  getTutorApplications,
  selectTutor,
  bookFurniture,
  cancelFurnitureBooking,
  closeMarketplaceListing,
  hideMarketplaceListing,
  restoreMarketplaceListing,
} from '../../services/api';
import { modalStyles } from '../../components/modals/CreateBuildingModal';
import { categoryOf, formatDate, formatPrice, Pill, StatusPill } from './marketplaceShared';

/* =============================================================================
   Community Marketplace (F21): ListingDetailsView (View layer)
   Tutoring:  others apply (university + message); poster selects one tutor (others are not selected)
   Furniture: others book; booker or seller can cancel the booking; seller marks "Sold"
   Manager:   reads everything, hides or restores listings
   ============================================================================= */

export const ListingDetailsView = ({ listing, isManager, onClose, onChanged }) => {
  const cat = categoryOf(listing.category);
  const Icon = cat.icon;
  const tutoring = listing.category === 'TUTORING';
  const open = listing.status === 'ACTIVE';
  const isResidentViewer = !isManager;

  const [applications, setApplications] = useState([]);
  const [university, setUniversity] = useState(listing.preferredUniversities?.[0] || '');
  const [message, setMessage] = useState('');
  const [note, setNote] = useState('');
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');

  const canSeeApplications = tutoring && (listing.ownedByMe || isManager);
  const canApply = tutoring && isResidentViewer && !listing.ownedByMe && open && !listing.respondedByMe;
  const canBook = !tutoring && isResidentViewer && !listing.ownedByMe && open;
  const canCancelBooking = !tutoring && listing.status === 'BOOKED' && (listing.bookedByMe || listing.ownedByMe);

  useEffect(() => {
    if (!canSeeApplications) return;
    getTutorApplications(listing.id).then((l) => setApplications(l || [])).catch(() => setApplications([]));
  }, [listing.id, canSeeApplications]);

  const run = async (fn, closeAfter = false) => {
    setBusy(true);
    setError('');
    try {
      await fn();
      await onChanged();
      if (closeAfter) onClose();
    } catch (err) {
      setError(err.message || 'Something went wrong');
    } finally {
      setBusy(false);
    }
  };

  const confirmRun = (text, fn, closeAfter) => {
    if (window.confirm(text)) run(fn, closeAfter);
  };

  return (
    <div style={modalStyles.overlay}>
      <div style={{ ...modalStyles.card, maxWidth: '560px', maxHeight: '90vh', overflowY: 'auto' }}>
        <div style={modalStyles.header}>
          <div style={{ display: 'flex', alignItems: 'center', gap: '8px' }}>
            <Icon size={20} color="var(--brand-primary)" />
            <h3 style={{ fontSize: '17px', fontWeight: 600 }}>{tutoring ? 'Tutor Request' : 'Used Furniture'}</h3>
          </div>
          <button onClick={onClose} style={modalStyles.closeBtn}><X size={18} /></button>
        </div>

        {error && <div style={modalStyles.error}>{error}</div>}

        <div style={styles.body}>
          <div style={styles.topRow}>
            <StatusPill listing={listing} />
            <span style={styles.price}>{formatPrice(listing)}</span>
          </div>
          <h2 style={styles.title}>{listing.title}</h2>

          {tutoring && (
            <div style={styles.facts}>
              <div><span style={styles.factLabel}>Class</span>{listing.classLevel}</div>
              <div>
                <span style={styles.factLabel}>Tutor from</span>
                <span style={styles.uniRow}>{listing.preferredUniversities.map((u) => <Pill key={u} tone="blue">{u}</Pill>)}</span>
              </div>
              <div><span style={styles.factLabel}>Salary</span>{formatPrice(listing)}</div>
            </div>
          )}

          {listing.description && <p style={styles.description}>{listing.description}</p>}
          <div style={styles.meta}>
            Posted by {listing.ownedByMe ? 'you' : listing.ownerName}{listing.ownerUnit ? ` · Flat ${listing.ownerUnit}` : ''} · {formatDate(listing.createdAt)}
          </div>
          {listing.status === 'HIDDEN' && listing.moderationNote && <div style={styles.warn}>Manager note: {listing.moderationNote}</div>}

          {/* ---------- Tutoring: apply ---------- */}
          {canApply && (
            <form onSubmit={(e) => { e.preventDefault(); run(() => applyAsTutor(listing.id, university, message)); }} style={styles.box}>
              <div style={{ fontWeight: 600, fontSize: '14px' }}>Apply as Tutor</div>
              <label style={modalStyles.label}>Your university</label>
              <select required value={university} onChange={(e) => setUniversity(e.target.value)} style={modalStyles.input}>
                {listing.preferredUniversities.map((u) => <option key={u} value={u}>{u}</option>)}
              </select>
              <label style={modalStyles.label}>Message</label>
              <textarea required rows={3} maxLength={500} value={message} onChange={(e) => setMessage(e.target.value)}
                placeholder="e.g. CSE student at BRACU, can teach Maths and Science 3 days a week. I live in 6C."
                style={{ ...modalStyles.input, resize: 'vertical' }} />
              <button type="submit" disabled={busy} style={{ ...modalStyles.submitBtn, alignSelf: 'flex-end', display: 'inline-flex', alignItems: 'center', gap: '6px' }}>
                <Send size={14} /> {busy ? 'Sending...' : 'Send Application'}
              </button>
            </form>
          )}
          {tutoring && listing.respondedByMe && !listing.ownedByMe && listing.myApplicationStatus === 'PENDING' && (
            <div style={styles.success}><CheckCircle2 size={15} /> You applied. The resident will see your name, flat and university.</div>
          )}
          {tutoring && listing.myApplicationStatus === 'SELECTED' && (
            <div style={styles.success}>
              <UserCheck size={15} /> You were selected as the tutor! Contact {listing.ownerName}{listing.ownerUnit ? ` (Flat ${listing.ownerUnit})` : ''} to arrange classes.
            </div>
          )}
          {tutoring && listing.myApplicationStatus === 'NOT_SELECTED' && (
            <div style={styles.neutralBox}>Another tutor was chosen for this request. Thank you for applying.</div>
          )}

          {/* Chosen tutor (poster / manager) */}
          {tutoring && listing.selectedTutorName && (listing.ownedByMe || isManager) && (
            <div style={styles.success}>
              <UserCheck size={15} /> Tutor selected: <strong>{listing.selectedTutorName}</strong>
              {listing.selectedTutorUnit ? ` · Flat ${listing.selectedTutorUnit}` : ''} · {listing.selectedTutorUniversity}
            </div>
          )}

          {/* ---------- Tutoring: applications (poster / manager) ---------- */}
          {canSeeApplications && (
            <div>
              <div style={styles.sectionTitle}><Users size={15} /> Applications ({applications.length})</div>
              {applications.length === 0 ? (
                <div style={styles.meta}>No tutors have applied yet.</div>
              ) : (
                <div style={styles.list}>
                  {applications.map((a) => (
                    <div key={a.id} style={styles.appCard}>
                      <div style={{ display: 'flex', alignItems: 'center', gap: '8px', flexWrap: 'wrap' }}>
                        <strong style={{ fontSize: '13.5px' }}>{a.responderName}</strong>
                        {a.responderUnit && <span style={styles.meta}>Flat {a.responderUnit}</span>}
                        <Pill tone="blue">{a.university}</Pill>
                        {a.status === 'SELECTED' && <Pill tone="green">Selected</Pill>}
                        {a.status === 'NOT_SELECTED' && <Pill>Not selected</Pill>}
                      </div>
                      <div style={{ fontSize: '13.5px', whiteSpace: 'pre-wrap' }}>{a.message}</div>
                      <div style={{ display: 'flex', alignItems: 'center', justifyContent: 'space-between', gap: '8px' }}>
                        <span style={styles.meta}>{formatDate(a.createdAt)}</span>
                        {listing.ownedByMe && open && a.status === 'PENDING' && (
                          <button disabled={busy}
                            onClick={() => confirmRun(`Select ${a.responderName} as your tutor? The request will close and other applicants will be told they were not selected.`,
                              () => selectTutor(listing.id, a.id), true)}
                            style={styles.selectBtn}>
                            <UserCheck size={14} /> Select
                          </button>
                        )}
                      </div>
                    </div>
                  ))}
                </div>
              )}
            </div>
          )}

          {/* ---------- Furniture: book / booking info ---------- */}
          {canBook && (
            <button disabled={busy} onClick={() => confirmRun(`Book "${listing.title}" for ${formatPrice(listing)}? The seller will see your name and flat.`, () => bookFurniture(listing.id))}
              style={{ ...modalStyles.submitBtn, display: 'inline-flex', alignItems: 'center', gap: '6px', alignSelf: 'flex-start' }}>
              <ShoppingBag size={15} /> Book This Item
            </button>
          )}
          {!tutoring && listing.status === 'BOOKED' && listing.bookedByMe && (
            <div style={styles.success}><CheckCircle2 size={15} /> You booked this item. Contact {listing.ownerName}{listing.ownerUnit ? ` (Flat ${listing.ownerUnit})` : ''} to collect it.</div>
          )}
          {!tutoring && listing.status === 'BOOKED' && (listing.ownedByMe || isManager) && listing.bookedByName && (
            <div style={styles.bookedBox}>
              <ShoppingBag size={15} /> Booked by <strong>{listing.bookedByName}</strong>
              {listing.bookedByUnit ? ` · Flat ${listing.bookedByUnit}` : ''} · {formatDate(listing.bookedAt)}
            </div>
          )}
          {!tutoring && listing.status === 'BOOKED' && !listing.bookedByMe && !listing.ownedByMe && !isManager && (
            <div style={styles.meta}>This item has been booked by another resident.</div>
          )}

          {/* ---------- Actions ---------- */}
          <div style={styles.actions}>
            {canCancelBooking && (
              <button disabled={busy} onClick={() => confirmRun(listing.bookedByMe ? 'Cancel your booking?' : 'Release this booking? The item becomes available again.', () => cancelFurnitureBooking(listing.id))}
                style={styles.outlineBtn}>
                {listing.bookedByMe ? 'Cancel My Booking' : 'Release Booking'}
              </button>
            )}
            {listing.ownedByMe && (listing.status === 'ACTIVE' || listing.status === 'BOOKED') && (
              <button disabled={busy} onClick={() => confirmRun(tutoring ? 'Close this request without selecting anyone? Applicants will be told they were not selected.' : 'Mark this item as sold?', () => closeMarketplaceListing(listing.id), true)}
                style={styles.outlineBtn}>
                <CheckCircle2 size={15} /> {tutoring ? 'Close Without Selecting' : 'Mark as Sold'}
              </button>
            )}
          </div>

          {/* ---------- Manager moderation ---------- */}
          {isManager && listing.status !== 'HIDDEN' && (
            <div style={styles.moderation}>
              <label style={modalStyles.label}>Hide this listing (optional reason)</label>
              <div style={{ display: 'flex', gap: '8px' }}>
                <input maxLength={255} value={note} onChange={(e) => setNote(e.target.value)} placeholder="e.g. Commercial advertising is not allowed"
                  style={{ ...modalStyles.input, flex: 1 }} />
                <button disabled={busy} onClick={() => run(() => hideMarketplaceListing(listing.id, note), true)} style={styles.dangerBtn}>
                  <EyeOff size={14} /> Hide
                </button>
              </div>
            </div>
          )}
          {isManager && listing.status === 'HIDDEN' && (
            <button disabled={busy} onClick={() => run(() => restoreMarketplaceListing(listing.id), true)} style={styles.outlineBtn}>
              <Eye size={15} /> Restore Listing
            </button>
          )}
        </div>
      </div>
    </div>
  );
};

const styles = {
  body: { display: 'flex', flexDirection: 'column', gap: '12px', padding: '4px 2px' },
  topRow: { display: 'flex', alignItems: 'center', gap: '8px' },
  price: { marginLeft: 'auto', fontSize: '18px', fontWeight: 700, color: 'var(--text-primary)' },
  title: { fontSize: '19px', fontWeight: 700 },
  facts: {
    display: 'flex', flexDirection: 'column', gap: '8px', padding: '12px 14px', borderRadius: '10px',
    border: '1px solid var(--border-hairline)', backgroundColor: 'var(--bg-subtle)', fontSize: '13.5px',
  },
  factLabel: { display: 'inline-block', width: '90px', fontSize: '12px', fontWeight: 600, color: 'var(--text-muted)', textTransform: 'uppercase', letterSpacing: '0.04em' },
  uniRow: { display: 'inline-flex', gap: '6px', flexWrap: 'wrap' },
  description: { fontSize: '14px', color: 'var(--text-secondary)', whiteSpace: 'pre-wrap', lineHeight: 1.55 },
  meta: { fontSize: '12px', color: 'var(--text-muted)' },
  warn: {
    fontSize: '13px', padding: '8px 12px', borderRadius: '8px', color: 'var(--status-vacant-text)',
    backgroundColor: 'var(--status-vacant-bg)', border: '1px solid var(--status-vacant-border)',
  },
  box: {
    display: 'flex', flexDirection: 'column', gap: '8px', padding: '14px', borderRadius: '10px',
    border: '1px solid var(--border-hairline)', backgroundColor: 'var(--bg-subtle)',
  },
  success: {
    display: 'flex', alignItems: 'center', gap: '8px', fontSize: '13px', padding: '10px 12px', borderRadius: '8px',
    color: 'var(--status-occupied-text)', backgroundColor: 'var(--status-occupied-bg)', border: '1px solid var(--status-occupied-border)',
  },
  neutralBox: {
    fontSize: '13px', padding: '10px 12px', borderRadius: '8px', color: 'var(--text-secondary)',
    backgroundColor: 'var(--bg-subtle)', border: '1px solid var(--border-hairline)',
  },
  selectBtn: {
    display: 'inline-flex', alignItems: 'center', gap: '5px', padding: '6px 12px', borderRadius: '6px', fontSize: '12.5px',
    fontWeight: 600, color: '#FFFFFF', backgroundColor: 'var(--brand-primary)',
  },
  bookedBox: {
    display: 'flex', alignItems: 'center', gap: '6px', flexWrap: 'wrap', fontSize: '13px', padding: '10px 12px', borderRadius: '8px',
    color: 'var(--status-pending-text)', backgroundColor: 'var(--status-pending-bg)', border: '1px solid var(--status-pending-border)',
  },
  sectionTitle: { display: 'flex', alignItems: 'center', gap: '6px', fontWeight: 600, fontSize: '14px', marginBottom: '8px' },
  list: { display: 'flex', flexDirection: 'column', gap: '8px' },
  appCard: {
    display: 'flex', flexDirection: 'column', gap: '4px', padding: '10px 12px', borderRadius: '8px',
    border: '1px solid var(--border-hairline)', backgroundColor: 'var(--bg-surface)',
  },
  actions: { display: 'flex', gap: '8px', flexWrap: 'wrap' },
  outlineBtn: {
    display: 'inline-flex', alignItems: 'center', gap: '6px', padding: '8px 14px', borderRadius: '8px',
    border: '1px solid var(--border-strong)', fontSize: '13px', fontWeight: 600, color: 'var(--text-primary)', alignSelf: 'flex-start',
  },
  moderation: { display: 'flex', flexDirection: 'column', gap: '6px', paddingTop: '8px', borderTop: '1px solid var(--border-hairline)' },
  dangerBtn: {
    display: 'inline-flex', alignItems: 'center', gap: '5px', padding: '8px 14px', borderRadius: '8px', fontSize: '13px',
    fontWeight: 600, color: 'var(--status-vacant-text)', border: '1px solid var(--status-vacant-border)', backgroundColor: 'var(--status-vacant-bg)',
  },
};

export default ListingDetailsView;
