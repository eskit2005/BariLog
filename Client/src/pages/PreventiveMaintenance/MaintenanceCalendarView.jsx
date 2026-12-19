import React from 'react';
import { ChevronLeft, ChevronRight, Calendar } from 'lucide-react';

const WEEKDAYS = ['Sun', 'Mon', 'Tue', 'Wed', 'Thu', 'Fri', 'Sat'];

const STATUS_BADGE = {
  COMPLETED: { bg: 'var(--status-occupied-bg)', color: 'var(--status-occupied-text)', border: 'var(--status-occupied-border)' },
  IN_PROGRESS: { bg: 'var(--status-rented-bg)', color: 'var(--status-rented-text)', border: 'var(--status-rented-border)' },
  PENDING: { bg: 'var(--status-pending-bg)', color: 'var(--status-pending-text)', border: 'var(--status-pending-border)' },
  OVERDUE: { bg: 'var(--status-vacant-bg)', color: 'var(--status-vacant-text)', border: 'var(--status-vacant-border)' },
  SCHEDULED: { bg: 'var(--bg-subtle)', color: 'var(--text-secondary)', border: 'var(--border-hairline)' },
};

export const MaintenanceCalendarView = ({
  year,
  month,
  items = [],
  loading,
  onChangeMonth,
  onSelectWorkOrder,
}) => {
  const firstDay = new Date(year, month - 1, 1);
  const daysInMonth = new Date(year, month, 0).getDate();
  const leadingBlanks = firstDay.getDay();

  const monthLabel = firstDay.toLocaleDateString('en-US', {
    month: 'long',
    year: 'numeric',
  });

  const itemsByDate = items.reduce((acc, item) => {
    const key = item.scheduledDate;
    if (!acc[key]) acc[key] = [];
    acc[key].push(item);
    return acc;
  }, {});

  const cells = [];
  for (let i = 0; i < leadingBlanks; i++) {
    cells.push({ empty: true, key: `blank-${i}` });
  }
  for (let day = 1; day <= daysInMonth; day++) {
    const iso = `${year}-${String(month).padStart(2, '0')}-${String(day).padStart(2, '0')}`;
    cells.push({ empty: false, day, iso, events: itemsByDate[iso] || [] });
  }

  const goPrev = () => {
    if (month === 1) onChangeMonth(year - 1, 12);
    else onChangeMonth(year, month - 1);
  };

  const goNext = () => {
    if (month === 12) onChangeMonth(year + 1, 1);
    else onChangeMonth(year, month + 1);
  };

  return (
    <div style={styles.stack}>
      <div style={styles.card}>
        <div style={styles.calHeader}>
          <div style={{ display: 'flex', alignItems: 'center', gap: '10px' }}>
            <Calendar size={18} color="var(--brand-primary)" />
            <h2 style={styles.title}>{monthLabel}</h2>
          </div>

          <div style={styles.navBtns}>
            <button type="button" onClick={goPrev} style={styles.navBtn} title="Previous month">
              <ChevronLeft size={16} />
            </button>
            <button
              type="button"
              onClick={() => {
                const now = new Date();
                onChangeMonth(now.getFullYear(), now.getMonth() + 1);
              }}
              style={styles.todayBtn}
            >
              Today
            </button>
            <button type="button" onClick={goNext} style={styles.navBtn} title="Next month">
              <ChevronRight size={16} />
            </button>
          </div>
        </div>

        {/* Legend */}
        <div style={styles.legendRow}>
          {[
            ['PENDING', 'Pending'],
            ['IN_PROGRESS', 'In Progress'],
            ['COMPLETED', 'Completed'],
            ['OVERDUE', 'Overdue'],
            ['SCHEDULED', 'Upcoming Schedule'],
          ].map(([key, label]) => {
            const tone = STATUS_BADGE[key];
            return (
              <span
                key={key}
                style={{
                  ...styles.legendPill,
                  backgroundColor: tone.bg,
                  color: tone.color,
                  border: `1px solid ${tone.border}`,
                }}
              >
                {label}
              </span>
            );
          })}
        </div>

        {loading ? (
          <div style={styles.emptyBox}>Loading maintenance calendar...</div>
        ) : (
          <div style={styles.grid}>
            {WEEKDAYS.map((wd) => (
              <div key={wd} style={styles.weekdayHeader}>
                {wd}
              </div>
            ))}

            {cells.map((cell) => {
              if (cell.empty) {
                return <div key={cell.key} style={styles.blankCell} />;
              }
              return (
                <div key={cell.iso} style={styles.dayCell}>
                  <div className="tabular-nums" style={styles.dayNum}>
                    {cell.day}
                  </div>
                  <div style={styles.eventsList}>
                    {cell.events.map((ev, idx) => {
                      const toneKey = ev.overdue ? 'OVERDUE' : ev.status;
                      const tone = STATUS_BADGE[toneKey] || STATUS_BADGE.SCHEDULED;
                      const clickable = ev.generated && ev.workOrderId;
                      return (
                        <button
                          key={`${ev.scheduleId}-${ev.scheduledDate}-${idx}`}
                          type="button"
                          disabled={!clickable}
                          onClick={() => clickable && onSelectWorkOrder && onSelectWorkOrder(ev.workOrderId)}
                          title={`${ev.title} (${ev.equipmentName}) - ${ev.buildingName}`}
                          style={{
                            ...styles.eventChip,
                            backgroundColor: tone.bg,
                            color: tone.color,
                            border: `1px solid ${tone.border}`,
                            cursor: clickable ? 'pointer' : 'default',
                          }}
                        >
                          <div style={{ fontWeight: 600, overflow: 'hidden', textOverflow: 'ellipsis', whiteSpace: 'nowrap' }}>
                            {ev.title}
                          </div>
                          <div style={{ fontSize: '10px', opacity: 0.9, overflow: 'hidden', textOverflow: 'ellipsis', whiteSpace: 'nowrap' }}>
                            {ev.equipmentName} · {ev.overdue ? 'OVERDUE' : ev.status}
                          </div>
                        </button>
                      );
                    })}
                  </div>
                </div>
              );
            })}
          </div>
        )}
      </div>

      {/* Upcoming & Scheduled Chronological List */}
      <div style={styles.card}>
        <h3 style={{ fontSize: '15px', fontWeight: 700, marginBottom: '12px' }}>
          Scheduled Maintenance in {monthLabel} ({items.length})
        </h3>
        {items.length === 0 ? (
          <div style={styles.emptyBox}>No preventive maintenance scheduled in {monthLabel}.</div>
        ) : (
          <div style={{ display: 'flex', flexDirection: 'column', gap: '8px' }}>
            {items.map((ev, idx) => {
              const tone = STATUS_BADGE[ev.overdue ? 'OVERDUE' : ev.status] || STATUS_BADGE.SCHEDULED;
              return (
                <div key={`${ev.scheduleId}-${ev.scheduledDate}-list-${idx}`} style={styles.listRow}>
                  <div>
                    <div style={{ fontWeight: 600, fontSize: '13.5px' }}>
                      {ev.title}{' '}
                      <span style={{ color: 'var(--text-secondary)', fontWeight: 400 }}>
                        — {ev.equipmentName}
                      </span>
                    </div>
                    <div style={{ fontSize: '12px', color: 'var(--text-muted)' }}>
                      {ev.buildingName} · Date: <span className="tabular-nums">{ev.scheduledDate}</span>
                      {ev.assignedStaffName ? ` · Staff: ${ev.assignedStaffName}` : ''}
                    </div>
                  </div>

                  <div style={{ display: 'flex', alignItems: 'center', gap: '8px' }}>
                    <span
                      style={{
                        ...styles.legendPill,
                        backgroundColor: tone.bg,
                        color: tone.color,
                        border: `1px solid ${tone.border}`,
                      }}
                    >
                      {ev.overdue ? 'OVERDUE' : ev.status}
                    </span>
                    {ev.generated && ev.workOrderId && (
                      <button
                        type="button"
                        onClick={() => onSelectWorkOrder && onSelectWorkOrder(ev.workOrderId)}
                        style={styles.openBtn}
                      >
                        Open Work Order
                      </button>
                    )}
                  </div>
                </div>
              );
            })}
          </div>
        )}
      </div>
    </div>
  );
};

const styles = {
  stack: { display: 'flex', flexDirection: 'column', gap: '18px' },
  card: {
    backgroundColor: 'var(--bg-surface)',
    border: '1px solid var(--border-hairline)',
    borderRadius: '10px',
    padding: '20px',
  },
  calHeader: {
    display: 'flex',
    justifyContent: 'space-between',
    alignItems: 'center',
    marginBottom: '12px',
  },
  title: { fontSize: '17px', fontWeight: 700, color: 'var(--text-primary)' },
  navBtns: { display: 'flex', alignItems: 'center', gap: '6px' },
  navBtn: {
    padding: '6px 8px',
    borderRadius: '6px',
    border: '1px solid var(--border-hairline)',
    backgroundColor: 'var(--bg-surface)',
    color: 'var(--text-secondary)',
    display: 'inline-flex',
    alignItems: 'center',
  },
  todayBtn: {
    padding: '6px 12px',
    borderRadius: '6px',
    border: '1px solid var(--border-hairline)',
    backgroundColor: 'var(--bg-canvas)',
    fontSize: '12.5px',
    fontWeight: 600,
    color: 'var(--text-primary)',
  },
  legendRow: {
    display: 'flex',
    flexWrap: 'wrap',
    gap: '8px',
    marginBottom: '14px',
  },
  legendPill: {
    fontSize: '11px',
    fontWeight: 600,
    padding: '2px 8px',
    borderRadius: '999px',
  },
  emptyBox: {
    padding: '24px',
    textAlign: 'center',
    color: 'var(--text-muted)',
    backgroundColor: 'var(--bg-canvas)',
    borderRadius: '8px',
    fontSize: '13.5px',
  },
  grid: {
    display: 'grid',
    gridTemplateColumns: 'repeat(7, minmax(0, 1fr))',
    borderTop: '1px solid var(--border-hairline)',
    borderLeft: '1px solid var(--border-hairline)',
    borderRadius: '8px',
    overflow: 'hidden',
  },
  weekdayHeader: {
    padding: '8px 10px',
    fontSize: '11.5px',
    fontWeight: 700,
    textTransform: 'uppercase',
    letterSpacing: '0.04em',
    color: 'var(--text-secondary)',
    backgroundColor: 'var(--bg-subtle)',
    borderRight: '1px solid var(--border-hairline)',
    borderBottom: '1px solid var(--border-hairline)',
    textAlign: 'center',
  },
  blankCell: {
    minHeight: '104px',
    backgroundColor: 'var(--bg-canvas)',
    borderRight: '1px solid var(--border-hairline)',
    borderBottom: '1px solid var(--border-hairline)',
  },
  dayCell: {
    minHeight: '104px',
    padding: '6px',
    backgroundColor: 'var(--bg-surface)',
    borderRight: '1px solid var(--border-hairline)',
    borderBottom: '1px solid var(--border-hairline)',
    display: 'flex',
    flexDirection: 'column',
    gap: '4px',
  },
  dayNum: {
    fontSize: '12px',
    fontWeight: 700,
    color: 'var(--text-secondary)',
  },
  eventsList: {
    display: 'flex',
    flexDirection: 'column',
    gap: '4px',
  },
  eventChip: {
    textAlign: 'left',
    padding: '4px 6px',
    borderRadius: '6px',
    fontSize: '11px',
    lineHeight: 1.25,
    width: '100%',
  },
  listRow: {
    display: 'flex',
    justifyContent: 'space-between',
    alignItems: 'center',
    gap: '12px',
    padding: '10px 14px',
    borderRadius: '8px',
    backgroundColor: 'var(--bg-canvas)',
    border: '1px solid var(--border-hairline)',
    flexWrap: 'wrap',
  },
  openBtn: {
    padding: '5px 10px',
    borderRadius: '6px',
    backgroundColor: 'var(--brand-tint)',
    color: 'var(--brand-primary)',
    border: '1px solid var(--border-hairline)',
    fontSize: '12px',
    fontWeight: 600,
  },
};

export default MaintenanceCalendarView;
