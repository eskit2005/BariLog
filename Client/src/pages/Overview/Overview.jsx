import React, { useContext } from 'react';
import { useNavigate } from 'react-router-dom';
import { Building2, Users, Receipt, Wrench, Megaphone, ArrowRight, Store, FileText, Landmark, Car, Package, Siren, Calendar } from 'lucide-react';
import { AuthContext } from '../../context/AuthContext';

export const Overview = () => {
  const navigate = useNavigate();
  const { user } = useContext(AuthContext);
  const isManager = user?.role === 'MANAGER' || user?.role === 'ADMIN';

  const modules = [
    {
      title: 'Resident Directory',
      feature: 'Feature 04 (Active)',
      desc: 'Building-scoped resident phonebook, contact sharing preferences, and authorized emergency contacts register.',
      icon: Users,
      path: '/directory',
      ready: true,
    },
    {
      title: isManager ? 'Apartment Registry & Occupancy' : 'Building Directory & Units',
      feature: 'Feature 01 (Active)',
      desc: isManager
        ? 'Physical building elevation, floor wings, unit specs (sqft, BHK), and real-time occupancy status (Vacant / Owner / Rented).'
        : 'View building elevation layout, flat numbers, physical specifications, and authorized community directory.',
      icon: Building2,
      path: '/apartments',
      ready: true,
    },
    {
      title: 'Document Repository',
      feature: 'Feature 03 (Active)',
      desc: 'Official building files (bylaws, leases, contracts, insurance) with Public or Managers-only access, preview, download and expiry reminders.',
      icon: FileText,
      path: '/documents',
      ready: true,
    },
    {
      title: 'Community Marketplace',
      feature: 'Feature 21 (Active)',
      desc: 'Residents request tutors from BRACU, NSU, DU or BUET and buy or sell used furniture within their building, with manager moderation.',
      icon: Store,
      path: '/marketplace',
      ready: true,
    },
    {
      title: 'CommuteMate',
      feature: 'CommuteMate (Active)',
      desc: 'Residents going the same way share rides: post a ride for any date with seats, fare and car number, and neighbours book a seat with their phone number.',
      icon: Car,
      path: '/commutemate',
      ready: true,
    },
    {
      title: 'Financial Transparency',
      feature: 'Feature 08 (Active)',
      desc: 'Read-only building ledger of approved income vs. expenses, reserve funds, anonymized dues, and downloadable PDF/CSV statements.',
      icon: Landmark,
      path: '/transparency',
      ready: true,
    },
    {
      title: 'Service Charge Billing',
      feature: 'Feature 05 (Active)',
      desc: 'Configurable charge rules (fixed, per-sqft, shared utility) and automated monthly service charge generation.',
      icon: Receipt,
      path: '/finance',
      ready: true,
    },
    {
      title: 'Maintenance & SLA',
      feature: 'Feature 09 (Active)',
      desc: 'Residents raise maintenance complaints with category, flat or common-area location, priority, description and photos. Managers assign staff and track the ticket lifecycle.',
      icon: Wrench,
      path: '/maintenance',
      ready: true,
    },
    {
      title: 'Shared Facilities',
      feature: 'Feature 13 (Active)',
      desc: 'Residents check the slot availability calendar for the community hall, rooftop garden, BBQ patio or guest parking, book a slot with the cleaning fee shown, and track approval requests.',
      icon: Calendar,
      path: '/facilities',
      ready: true,
    },
    {
      title: 'Parcel Register',
      feature: 'Feature 15 (Active)',
      desc: 'Security logs parcels at the gate for a flat; the resident collects it with a 4-digit pickup code shown only to them.',
      icon: Package,
      path: '/parcels',
      ready: true,
    },
    {
      title: 'Incident Reporting',
      feature: 'Feature 17 (Active)',
      desc: 'Residents, security and managers report water leaks, power failures or security concerns; the building manager marks them resolved.',
      icon: Siren,
      path: '/incidents',
      ready: true,
    },
    {
      title: 'Notices, Polls & Decisions',
      feature: 'Feature 16 (Active)',
      desc: 'Managers publish building notices, create resident polls, and record AGM minutes and binding resolutions. Residents confirm notices, vote once, and confirm they read each resolution.',
      icon: Megaphone,
      path: '/community',
      ready: true,
    },
  ];

  return (
    <div style={styles.container}>
      {/* Welcome Banner */}
      <div style={styles.banner}>
        <div>
          <span style={styles.badge}>
            {isManager ? 'MANAGEMENT CONSOLE' : 'RESIDENT PORTAL'}
          </span>
          <h1 style={styles.bannerTitle}>
            {isManager ? 'BariLog Operations Platform' : `Welcome, ${user?.name || 'Resident'}`}
          </h1>
          <p style={styles.bannerSubtitle}>
            {isManager
              ? 'A centralized system for 50–100 apartment communities, replacing WhatsApp complaints and spreadsheet records.'
              : 'Your building operations portal. Inspect floor directories, check shared facilities, and keep track of community notices.'}
          </p>
        </div>
        <button onClick={() => navigate('/apartments')} style={styles.bannerBtn}>
          <span>{isManager ? 'Open Apartment Registry' : 'View Building Directory'}</span>
          <ArrowRight size={16} />
        </button>
      </div>

      {/* Module Grid */}
      <div style={styles.grid}>
        {modules.map((m) => {
          const Icon = m.icon;
          return (
            <div
              key={m.title}
              style={{
                ...styles.card,
                ...(m.ready ? styles.cardActive : styles.cardDisabled),
              }}
              onClick={() => m.ready && navigate(m.path)}
            >
              <div style={styles.cardHeader}>
                <div style={styles.iconBox}>
                  <Icon size={22} color={m.ready ? 'var(--brand-primary)' : 'var(--text-muted)'} />
                </div>
                <span
                  style={{
                    ...styles.featureTag,
                    color: m.ready ? 'var(--brand-primary)' : 'var(--text-muted)',
                    backgroundColor: m.ready ? 'var(--brand-tint)' : 'var(--bg-subtle)',
                  }}
                >
                  {m.feature}
                </span>
              </div>
              <h3 style={styles.cardTitle}>{m.title}</h3>
              <p style={styles.cardDesc}>{m.desc}</p>
              <div style={styles.cardFooter}>
                <span style={{ fontSize: '13px', fontWeight: 600, color: m.ready ? 'var(--brand-primary)' : 'var(--text-muted)' }}>
                  {m.ready ? 'Launch Module →' : 'In Next Release'}
                </span>
              </div>
            </div>
          );
        })}
      </div>
    </div>
  );
};

const styles = {
  container: {
    display: 'flex',
    flexDirection: 'column',
    gap: '24px',
  },
  banner: {
    backgroundColor: '#0F172A',
    color: '#FFFFFF',
    borderRadius: '12px',
    padding: '32px 36px',
    display: 'flex',
    alignItems: 'center',
    justifyContent: 'space-between',
    gap: '24px',
  },
  badge: {
    fontSize: '11px',
    fontWeight: 700,
    letterSpacing: '0.08em',
    color: 'var(--brand-primary)',
  },
  bannerTitle: {
    fontSize: '24px',
    fontWeight: 700,
    marginTop: '6px',
    color: '#FFFFFF',
    letterSpacing: '-0.02em',
  },
  bannerSubtitle: {
    fontSize: '13.5px',
    color: '#94A3B8',
    marginTop: '6px',
    maxWidth: '560px',
  },
  bannerBtn: {
    display: 'inline-flex',
    alignItems: 'center',
    gap: '8px',
    padding: '12px 20px',
    backgroundColor: 'var(--brand-primary)',
    color: '#FFFFFF',
    borderRadius: '8px',
    fontWeight: 600,
    fontSize: '13.5px',
    whiteSpace: 'nowrap',
  },
  grid: {
    display: 'grid',
    gridTemplateColumns: 'repeat(2, 1fr)',
    gap: '20px',
  },
  card: {
    backgroundColor: 'var(--bg-surface)',
    border: '1px solid var(--border-hairline)',
    borderRadius: '12px',
    padding: '24px',
    display: 'flex',
    flexDirection: 'column',
    gap: '12px',
    transition: 'all 0.15s ease',
  },
  cardActive: {
    cursor: 'pointer',
    borderColor: 'var(--border-hairline)',
  },
  cardDisabled: {
    opacity: 0.85,
  },
  cardHeader: {
    display: 'flex',
    alignItems: 'center',
    justifyContent: 'space-between',
  },
  iconBox: {
    width: '42px',
    height: '42px',
    borderRadius: '10px',
    backgroundColor: 'var(--bg-subtle)',
    display: 'flex',
    alignItems: 'center',
    justifyContent: 'center',
  },
  featureTag: {
    fontSize: '11px',
    fontWeight: 600,
    padding: '3px 8px',
    borderRadius: '12px',
  },
  cardTitle: {
    fontSize: '16px',
    fontWeight: 700,
    color: 'var(--text-primary)',
    letterSpacing: '-0.01em',
  },
  cardDesc: {
    fontSize: '13px',
    color: 'var(--text-secondary)',
    lineHeight: 1.5,
    flex: 1,
  },
  cardFooter: {
    marginTop: '12px',
    paddingTop: '12px',
    borderTop: '1px solid var(--border-hairline)',
  },
};

export default Overview;
