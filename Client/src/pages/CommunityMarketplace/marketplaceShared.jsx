import React from 'react';
import { GraduationCap, Sofa } from 'lucide-react';

/* Shared labels and small UI pieces for the Community Marketplace (F21) */

export const CATEGORIES = [
  { key: 'TUTORING', label: 'Tutoring', icon: GraduationCap },
  { key: 'USED_FURNITURE', label: 'Used Furniture', icon: Sofa },
];

export const UNIVERSITIES = ['BRACU', 'NSU', 'DU', 'BUET'];

export const categoryOf = (key) => CATEGORIES.find((c) => c.key === key) || CATEGORIES[0];

export const formatTaka = (value) => `৳${Number(value || 0).toLocaleString('en-IN', { maximumFractionDigits: 2 })}`;

export const formatPrice = (listing) =>
  listing.category === 'TUTORING' ? `${formatTaka(listing.price)}/month` : formatTaka(listing.price);

export const formatDate = (value) =>
  value ? new Date(value).toLocaleDateString('en-GB', { day: '2-digit', month: 'short', year: 'numeric' }) : '';

export const Pill = ({ tone = 'neutral', children }) => {
  const tones = {
    green: { color: 'var(--status-occupied-text)', bg: 'var(--status-occupied-bg)', border: 'var(--status-occupied-border)' },
    blue: { color: 'var(--status-rented-text)', bg: 'var(--status-rented-bg)', border: 'var(--status-rented-border)' },
    amber: { color: 'var(--status-pending-text)', bg: 'var(--status-pending-bg)', border: 'var(--status-pending-border)' },
    red: { color: 'var(--status-vacant-text)', bg: 'var(--status-vacant-bg)', border: 'var(--status-vacant-border)' },
    neutral: { color: 'var(--text-secondary)', bg: 'var(--bg-subtle)', border: 'var(--border-hairline)' },
  };
  const t = tones[tone] || tones.neutral;
  return (
    <span
      style={{
        display: 'inline-flex', alignItems: 'center', gap: '4px', padding: '2px 8px', borderRadius: '999px',
        border: '1px solid', fontSize: '11px', fontWeight: 600, letterSpacing: '0.03em', whiteSpace: 'nowrap',
        color: t.color, backgroundColor: t.bg, borderColor: t.border,
      }}
    >
      {children}
    </span>
  );
};

export const StatusPill = ({ listing }) => {
  switch (listing.status) {
    case 'BOOKED':
      return <Pill tone="amber">{listing.bookedByMe ? 'Booked by you' : 'Booked'}</Pill>;
    case 'CLOSED':
      if (listing.category !== 'TUTORING' && listing.bookedByMe) return <Pill tone="green">Sold to you</Pill>;
      return <Pill>{listing.category === 'TUTORING' ? (listing.selectedTutorName || listing.myApplicationStatus === 'SELECTED' ? 'Tutor selected' : 'Closed') : 'Sold'}</Pill>;
    case 'HIDDEN':
      return <Pill tone="red">Hidden by manager</Pill>;
    default:
      return <Pill tone="green">{listing.category === 'TUTORING' ? 'Open' : 'Available'}</Pill>;
  }
};
