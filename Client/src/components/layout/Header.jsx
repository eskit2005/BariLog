import React from 'react';
import { useLocation, useNavigate } from 'react-router-dom';
import { Bell, Building2, ChevronDown } from 'lucide-react';
import useNotificationBadge from '../../hooks/useNotificationBadge';

export const Header = ({ buildings = [], selectedBuildingId, onSelectBuilding, user }) => {
  const navigate = useNavigate();
  const location = useLocation();
  const unreadCount = useNotificationBadge(user);
  const isNotificationsActive = location.pathname === '/notifications';
  const currentBuilding = buildings.find((b) => b.id === Number(selectedBuildingId)) || buildings[0];

  const getRoleBadgeStyle = (role) => {
    switch (role) {
      case 'MANAGER':
        return { backgroundColor: '#0D9488', color: '#FFFFFF' };
      case 'ADMIN':
        return { backgroundColor: '#4338CA', color: '#FFFFFF' };
      case 'STAFF':
        return { backgroundColor: '#0284C7', color: '#FFFFFF' };
      case 'SECURITY':
        return { backgroundColor: '#D97706', color: '#FFFFFF' };
      case 'RESIDENT':
      default:
        return { backgroundColor: '#475569', color: '#FFFFFF' };
    }
  };

  return (
    <header style={styles.header}>
      {/* Left: Building Context Switcher */}
      <div style={styles.left}>
        <div style={styles.buildingSelectorWrapper}>
          <Building2 size={18} color="var(--brand-primary)" />
          {buildings.length > 1 ? (
            <div style={styles.selectContainer}>
              <select
                value={selectedBuildingId || ''}
                onChange={(e) => onSelectBuilding && onSelectBuilding(Number(e.target.value))}
                style={styles.select}
              >
                {buildings.map((b) => (
                  <option key={b.id} value={b.id}>
                    {b.name}
                  </option>
                ))}
              </select>
              <ChevronDown size={14} style={styles.selectArrow} />
            </div>
          ) : (
            <span style={styles.buildingName}>
              {currentBuilding ? currentBuilding.name : 'No Building Configured'}
            </span>
          )}
        </div>

        {currentBuilding && (
          <span style={styles.buildingAddress}>
            {currentBuilding.address} • {currentBuilding.totalFloors} Floors
          </span>
        )}
      </div>

      {/* Right: Operational Status Pill & Notification Bell */}
      <div style={styles.right}>
        <button
          type="button"
          onClick={() => navigate('/notifications')}
          title={unreadCount > 0 ? `${unreadCount} unread notifications` : 'Notifications'}
          aria-label="Notifications"
          style={{
            ...styles.bellButton,
            ...(isNotificationsActive ? styles.bellButtonActive : {}),
          }}
        >
          <Bell size={18} />
          {unreadCount > 0 && (
            <span style={styles.bellBadge}>{unreadCount > 99 ? '99+' : unreadCount}</span>
          )}
        </button>
        <div style={styles.statusPill}>
          <span style={styles.statusDot}></span>
          <span>Operations Active</span>
        </div>
        <div style={{ ...styles.roleTag, ...getRoleBadgeStyle(user?.role) }}>
          {user?.role || 'RESIDENT'}
        </div>
      </div>
    </header>
  );
};

const styles = {
  header: {
    height: '60px',
    backgroundColor: 'var(--bg-surface)',
    borderBottom: '1px solid var(--border-hairline)',
    display: 'flex',
    alignItems: 'center',
    justifyContent: 'space-between',
    padding: '0 28px',
    position: 'sticky',
    top: 0,
    zIndex: 90,
  },
  left: {
    display: 'flex',
    alignItems: 'center',
    gap: '16px',
    minWidth: 0,
    flex: 1,
  },
  buildingSelectorWrapper: {
    display: 'flex',
    alignItems: 'center',
    gap: '8px',
    padding: '6px 12px',
    borderRadius: '8px',
    backgroundColor: 'var(--bg-subtle)',
    border: '1px solid var(--border-hairline)',
  },
  selectContainer: {
    position: 'relative',
    display: 'flex',
    alignItems: 'center',
  },
  select: {
    border: 'none',
    background: 'transparent',
    fontWeight: 600,
    fontSize: '13.5px',
    color: 'var(--text-primary)',
    paddingRight: '20px',
    cursor: 'pointer',
    outline: 'none',
    appearance: 'none',
  },
  selectArrow: {
    position: 'absolute',
    right: 0,
    pointerEvents: 'none',
    color: 'var(--text-secondary)',
  },
  bellButton: {
    position: 'relative',
    width: '36px',
    height: '36px',
    borderRadius: '8px',
    border: '1px solid var(--border-hairline)',
    backgroundColor: 'var(--bg-subtle)',
    color: 'var(--text-secondary)',
    display: 'inline-flex',
    alignItems: 'center',
    justifyContent: 'center',
    cursor: 'pointer',
  },
  bellButtonActive: {
    border: '1px solid var(--brand-primary)',
    color: 'var(--brand-primary)',
    backgroundColor: 'var(--brand-tint)',
  },
  bellBadge: {
    position: 'absolute',
    top: '-5px',
    right: '-5px',
    minWidth: '18px',
    height: '18px',
    padding: '0 5px',
    borderRadius: '999px',
    backgroundColor: 'var(--status-vacant-text)',
    color: '#FFFFFF',
    fontSize: '10.5px',
    fontWeight: 700,
    fontVariantNumeric: 'tabular-nums',
    display: 'inline-flex',
    alignItems: 'center',
    justifyContent: 'center',
    lineHeight: 1,
    border: '2px solid var(--bg-surface)',
  },
  buildingName: {
    fontWeight: 600,
    fontSize: '13.5px',
    color: 'var(--text-primary)',
  },
  buildingAddress: {
    fontSize: '12.5px',
    color: 'var(--text-secondary)',
  },
  right: {
    display: 'flex',
    alignItems: 'center',
    gap: '12px',
  },
  statusPill: {
    display: 'flex',
    alignItems: 'center',
    gap: '6px',
    fontSize: '12px',
    fontWeight: 500,
    padding: '4px 10px',
    borderRadius: '20px',
    backgroundColor: 'var(--status-occupied-bg)',
    color: 'var(--status-occupied-text)',
    border: '1px solid var(--status-occupied-border)',
  },
  statusDot: {
    width: '6px',
    height: '6px',
    borderRadius: '50%',
    backgroundColor: 'var(--status-occupied-text)',
  },
  roleTag: {
    fontSize: '11px',
    fontWeight: 600,
    padding: '4px 8px',
    borderRadius: '6px',
    backgroundColor: '#0F172A',
    color: '#FFFFFF',
    letterSpacing: '0.04em',
  },
};

export default Header;
