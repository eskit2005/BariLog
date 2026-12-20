import React from 'react';
import { NavLink, Link, useNavigate } from 'react-router-dom';
import { 
  Building2, 
  Home, 
  Landmark,
  Receipt, 
  Wallet,
  Users,
  FileText,
  Wrench, 
  Calendar,
  Briefcase,
  ShieldCheck, 
  DoorOpen, 
  Package,
  Siren,
  Store,
  Car,
  Bell,
  BarChart3,
  LogOut
} from 'lucide-react';
import Logo from '../common/Logo';
import useGuestAshbeBadge from '../../hooks/useGuestAshbeBadge';
import useMarketplaceBadge from '../../hooks/useMarketplaceBadge';
import useCommuteMateBadge from '../../hooks/useCommuteMateBadge';
import useNotificationBadge from '../../hooks/useNotificationBadge';

export const Sidebar = ({ user, onLogout }) => {
  const navigate = useNavigate();

  const handleLogout = async (e) => {
    e?.preventDefault();
    try {
      if (onLogout) {
        await onLogout();
      }
    } finally {
      navigate('/login', { replace: true });
    }
  };

  const isManager = user?.role === 'MANAGER' || user?.role === 'ADMIN';
  const guestAshbeCount = useGuestAshbeBadge(user);
  const marketplaceCount = useMarketplaceBadge(user);
  const commuteMateCount = useCommuteMateBadge(user);
  const notificationCount = useNotificationBadge(user);

  const navItems = [
    { label: 'Overview', to: '/', icon: Home, end: true },
    { label: 'Apartment Registry', to: '/apartments', icon: Building2 },
    ...(isManager ? [{ label: 'Residency & Tenancy', to: '/residents', icon: Users }] : []),
    ...(user?.role !== 'STAFF' ? [{ label: 'Resident Directory', to: '/directory', icon: ShieldCheck }] : []),
    ...(['RESIDENT', 'MANAGER', 'ADMIN'].includes(user?.role)
      ? [{ label: 'Document Repository', to: '/documents', icon: FileText }]
      : []),
    { label: 'Finance & Ledger', to: '/finance', icon: Receipt },
    ...(isManager ? [{ label: 'Expense & Budget', to: '/expenses', icon: Wallet }] : []),
    ...(['RESIDENT', 'MANAGER', 'ADMIN'].includes(user?.role)
      ? [{ label: 'Financial Transparency', to: '/transparency', icon: Landmark }]
      : []),
    ...(['RESIDENT', 'MANAGER', 'ADMIN', 'STAFF'].includes(user?.role)
      ? [{ label: 'Maintenance & SLA', to: '/maintenance', icon: Wrench }]
      : []),
    ...(['MANAGER', 'ADMIN', 'STAFF'].includes(user?.role)
      ? [{ label: 'Preventive Maintenance', to: '/preventive-maintenance', icon: Calendar }]
      : []),
    ...(isManager ? [{ label: 'Vendors & Quotations', to: '/vendors', icon: Briefcase }] : []),
    ...(['RESIDENT', 'MANAGER', 'ADMIN'].includes(user?.role)
      ? [{ label: 'Shared Facilities', to: '/facilities', icon: Calendar }]
      : []),
    ...(['RESIDENT', 'MANAGER', 'ADMIN', 'SECURITY'].includes(user?.role)
      ? [{ label: 'Guest Ashbe', to: '/guests', icon: DoorOpen, count: guestAshbeCount }]
      : []),
    ...(['RESIDENT', 'MANAGER', 'ADMIN', 'SECURITY'].includes(user?.role)
      ? [{ label: 'Parcel Register', to: '/parcels', icon: Package }]
      : []),
    ...(['RESIDENT', 'MANAGER', 'ADMIN', 'SECURITY'].includes(user?.role)
      ? [{ label: 'Incident Reporting', to: '/incidents', icon: Siren }]
      : []),
    ...(['RESIDENT', 'MANAGER', 'ADMIN'].includes(user?.role)
      ? [{ label: 'Community Marketplace', to: '/marketplace', icon: Store, count: marketplaceCount.total }]
      : []),
    ...(['RESIDENT', 'MANAGER', 'ADMIN'].includes(user?.role)
      ? [{ label: 'CommuteMate', to: '/commutemate', icon: Car, count: commuteMateCount }]
      : []),
    { label: 'Notifications', to: '/notifications', icon: Bell, count: notificationCount },
    { label: 'Audit & Analytics', to: '/analytics', icon: BarChart3, badge: 'Soon' },
  ];

  return (
    <aside style={styles.sidebar}>
      {/* Brand Header */}
      <div style={styles.brandContainer}>
        <Link to="/" style={{ textDecoration: 'none', color: 'inherit', display: 'inline-flex' }}>
          <Logo size={28} showWordmark={true} />
        </Link>
      </div>

      {/* Navigation Groups */}
      <div style={styles.navSection}>
        <div style={styles.sectionHeader}>OPERATIONAL MODULES</div>
        <nav style={styles.navList}>
          {navItems.map((item) => {
            const Icon = item.icon;
            return (
              <NavLink
                key={item.to}
                to={item.to}
                end={item.end}
                style={({ isActive }) => ({
                  ...styles.navLink,
                  ...(isActive ? styles.navLinkActive : {}),
                })}
              >
                <Icon size={18} style={styles.navIcon} />
                <span style={{ flex: 1 }}>{item.label}</span>
                {item.badge && <span style={styles.badge}>{item.badge}</span>}
                {item.count > 0 && (
                  <span style={countBadgeStyle} title={`${item.count} new`}>
                    {item.count > 9 ? '9+' : item.count}
                  </span>
                )}
              </NavLink>
            );
          })}
        </nav>
      </div>

      {/* User Footer Profile */}
      <div style={styles.footer}>
        <div style={styles.userInfo}>
          <div style={styles.avatar}>
            {user?.name ? user.name.charAt(0).toUpperCase() : 'U'}
          </div>
          <div style={styles.userDetails}>
            <div style={styles.userName}>{user?.name || 'User'}</div>
            <div style={styles.userRole}>{user?.role || 'Guest'}</div>
          </div>
        </div>
        <button onClick={handleLogout} style={styles.logoutBtn} title="Sign Out">
          <LogOut size={16} />
        </button>
      </div>
    </aside>
  );
};

const styles = {
  sidebar: {
    width: '240px',
    height: '100vh',
    backgroundColor: 'var(--bg-surface)',
    borderRight: '1px solid var(--border-hairline)',
    display: 'flex',
    flexDirection: 'column',
    position: 'fixed',
    left: 0,
    top: 0,
    zIndex: 100,
  },
  brandContainer: {
    padding: '24px 20px',
    borderBottom: '1px solid var(--border-hairline)',
  },
  navSection: {
    padding: '20px 12px',
    flex: 1,
    overflowY: 'auto',
  },
  sectionHeader: {
    fontSize: '11px',
    fontWeight: 600,
    letterSpacing: '0.05em',
    color: 'var(--text-muted)',
    padding: '0 12px 10px',
  },
  navList: {
    display: 'flex',
    flexDirection: 'column',
    gap: '4px',
  },
  navLink: {
    display: 'flex',
    alignItems: 'center',
    gap: '12px',
    padding: '9px 12px',
    borderRadius: '8px',
    color: 'var(--text-secondary)',
    textDecoration: 'none',
    fontSize: '13.5px',
    fontWeight: 500,
    transition: 'all 0.15s ease',
  },
  navLinkActive: {
    backgroundColor: 'var(--brand-tint)',
    color: 'var(--brand-primary)',
    fontWeight: 600,
  },
  navIcon: {
    flexShrink: 0,
  },
  badge: {
    fontSize: '10px',
    fontWeight: 600,
    padding: '2px 6px',
    borderRadius: '10px',
    backgroundColor: 'var(--bg-subtle)',
    color: 'var(--text-muted)',
  },
  footer: {
    padding: '16px 16px',
    borderTop: '1px solid var(--border-hairline)',
    display: 'flex',
    alignItems: 'center',
    justifyContent: 'space-between',
    backgroundColor: 'var(--bg-canvas)',
  },
  userInfo: {
    display: 'flex',
    alignItems: 'center',
    gap: '10px',
    overflow: 'hidden',
  },
  avatar: {
    width: '32px',
    height: '32px',
    borderRadius: '8px',
    backgroundColor: '#0F172A',
    color: '#FFFFFF',
    display: 'flex',
    alignItems: 'center',
    justifyContent: 'center',
    fontWeight: 700,
    fontSize: '13px',
    flexShrink: 0,
  },
  userDetails: {
    overflow: 'hidden',
    lineHeight: 1.2,
  },
  userName: {
    fontSize: '13px',
    fontWeight: 600,
    color: 'var(--text-primary)',
    whiteSpace: 'nowrap',
    overflow: 'hidden',
    textOverflow: 'ellipsis',
  },
  userRole: {
    fontSize: '11px',
    fontWeight: 500,
    color: 'var(--brand-primary)',
  },
  logoutBtn: {
    padding: '6px',
    borderRadius: '6px',
    color: 'var(--text-secondary)',
    display: 'flex',
    alignItems: 'center',
    justifyContent: 'center',
    transition: 'background 0.15s',
  },
};

export default Sidebar;

// Red notification count (used by Guest Ashbe)
const countBadgeStyle = {
  minWidth: '20px',
  height: '20px',
  padding: '0 6px',
  borderRadius: '999px',
  display: 'inline-flex',
  alignItems: 'center',
  justifyContent: 'center',
  fontSize: '11px',
  fontWeight: 700,
  color: '#FFFFFF',
  backgroundColor: 'var(--status-vacant-text)',
};
