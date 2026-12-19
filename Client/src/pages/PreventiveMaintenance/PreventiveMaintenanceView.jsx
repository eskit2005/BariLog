import React, { useCallback, useContext, useEffect, useState } from 'react';
import { useOutletContext } from 'react-router-dom';
import {
  Calendar,
  ClipboardCheck,
  Edit3,
  Play,
  Plus,
  Power,
  ShieldAlert,
  Wrench,
} from 'lucide-react';
import { AuthContext } from '../../context/AuthContext';
import {
  assignWorkOrderStaff,
  generateDueWorkOrders,
  getMaintenanceCalendar,
  getPreventiveSchedules,
  getPreventiveWorkOrder,
  getPreventiveWorkOrders,
  getUsers,
  setPreventiveScheduleActive,
} from '../../services/api';
import PreventiveScheduleModal from './PreventiveScheduleModal';
import WorkOrderInspectionModal from './WorkOrderInspectionModal';
import MaintenanceCalendarView from './MaintenanceCalendarView';

const RECURRENCE_LABELS = {
  WEEKLY: 'Weekly',
  MONTHLY: 'Monthly',
  QUARTERLY: 'Quarterly',
  ANNUALLY: 'Annually',
};

const WORK_ORDER_BADGES = {
  PENDING: { bg: 'var(--status-pending-bg)', color: 'var(--status-pending-text)', border: 'var(--status-pending-border)' },
  IN_PROGRESS: { bg: 'var(--status-rented-bg)', color: 'var(--status-rented-text)', border: 'var(--status-rented-border)' },
  COMPLETED: { bg: 'var(--status-occupied-bg)', color: 'var(--status-occupied-text)', border: 'var(--status-occupied-border)' },
};

export const PreventiveMaintenanceView = () => {
  const { user } = useContext(AuthContext);
  const { selectedBuildingId, buildings } = useOutletContext();

  const isManager = user?.role === 'MANAGER' || user?.role === 'ADMIN';
  const isStaff = user?.role === 'STAFF';
  const hasAccess = isManager || isStaff;

  const activeBuildingId = isManager ? (selectedBuildingId || buildings?.[0]?.id || null) : null;
  const currentBuilding = buildings?.find((b) => Number(b.id) === Number(activeBuildingId));

  const now = new Date();
  const [tab, setTab] = useState(isStaff ? 'WORK_ORDERS' : 'SCHEDULES');
  const [calYear, setCalYear] = useState(now.getFullYear());
  const [calMonth, setCalMonth] = useState(now.getMonth() + 1);
  const [statusFilter, setStatusFilter] = useState('');

  const [schedules, setSchedules] = useState([]);
  const [workOrders, setWorkOrders] = useState([]);
  const [calendarItems, setCalendarItems] = useState([]);
  const [staffUsers, setStaffUsers] = useState([]);

  const [loading, setLoading] = useState(false);
  const [generating, setGenerating] = useState(false);
  const [error, setError] = useState('');
  const [success, setSuccess] = useState('');

  const [scheduleModalOpen, setScheduleModalOpen] = useState(false);
  const [editingSchedule, setEditingSchedule] = useState(null);
  const [selectedWorkOrder, setSelectedWorkOrder] = useState(null);

  useEffect(() => {
    if (isStaff && tab === 'SCHEDULES') {
      setTab('WORK_ORDERS');
    }
  }, [isStaff, tab]);

  const loadData = useCallback(async () => {
    if (!hasAccess) return;
    if (isManager && !activeBuildingId) return;

    setLoading(true);
    setError('');
    try {
      const requests = [
        getPreventiveWorkOrders({
          buildingId: activeBuildingId || undefined,
          status: statusFilter || undefined,
        }),
        getMaintenanceCalendar({
          year: calYear,
          month: calMonth,
          buildingId: activeBuildingId || undefined,
        }),
      ];

      if (isManager) {
        requests.push(getPreventiveSchedules(activeBuildingId));
        requests.push(getUsers());
      }

      const results = await Promise.all(requests);
      setWorkOrders(Array.isArray(results[0]) ? results[0] : []);
      setCalendarItems(Array.isArray(results[1]) ? results[1] : []);

      if (isManager) {
        setSchedules(Array.isArray(results[2]) ? results[2] : []);
        const allUsers = Array.isArray(results[3]) ? results[3] : [];
        setStaffUsers(allUsers.filter((u) => u.role === 'STAFF'));
      }
    } catch (err) {
      setError(err.message || 'Could not load preventive maintenance data.');
    } finally {
      setLoading(false);
    }
  }, [hasAccess, isManager, activeBuildingId, statusFilter, calYear, calMonth]);

  useEffect(() => {
    loadData();
  }, [loadData]);

  if (!hasAccess) {
    return (
      <div style={styles.restrictedCard}>
        <ShieldAlert size={28} color="var(--status-vacant-text)" />
        <h2 style={{ fontSize: '18px', fontWeight: 700, marginTop: '10px' }}>
          Access Restricted
        </h2>
        <p style={{ fontSize: '13.5px', color: 'var(--text-secondary)', marginTop: '6px' }}>
          Preventive Maintenance Scheduling is restricted to Building Managers, Administrators, and Maintenance Staff.
        </p>
      </div>
    );
  }

  const handleToggleSchedule = async (sched) => {
    setError('');
    setSuccess('');
    try {
      await setPreventiveScheduleActive(sched.id, !sched.isActive);
      setSuccess(`Schedule '${sched.title}' ${!sched.isActive ? 'activated' : 'deactivated'}.`);
      await loadData();
    } catch (err) {
      setError(err.message || 'Could not update schedule status.');
    }
  };

  const handleGenerateDue = async () => {
    setError('');
    setSuccess('');
    setGenerating(true);
    try {
      const res = await generateDueWorkOrders({ buildingId: activeBuildingId });
      const count = res?.generatedCount ?? 0;
      setSuccess(
        count > 0
          ? `Generated ${count} due preventive maintenance work ${count === 1 ? 'order' : 'orders'}.`
          : 'No overdue or due schedules require work order generation today.'
      );
      await loadData();
    } catch (err) {
      setError(err.message || 'Could not generate due work orders.');
    } finally {
      setGenerating(false);
    }
  };

  const handleAssignStaff = async (woId, staffId) => {
    setError('');
    setSuccess('');
    try {
      await assignWorkOrderStaff(woId, staffId ? Number(staffId) : null);
      setSuccess('Staff assignment updated.');
      await loadData();
    } catch (err) {
      setError(err.message || 'Could not update staff assignment.');
    }
  };

  const handleOpenWorkOrderById = async (woId) => {
    setError('');
    try {
      const wo = await getPreventiveWorkOrder(woId);
      setSelectedWorkOrder(wo);
    } catch (err) {
      setError(err.message || 'Could not load work order details.');
    }
  };

  return (
    <div style={styles.page}>
      {/* Header */}
      <div style={styles.header}>
        <div>
          <div style={styles.eyebrow}>FEATURE 11 · PREVENTIVE MAINTENANCE SCHEDULER</div>
          <h1 style={styles.title}>
            {isStaff ? 'Assigned Maintenance Work Orders' : 'Preventive Maintenance Scheduler'}
          </h1>
          <p style={styles.subtitle}>
            {isStaff
              ? 'Inspect assigned building routines, record checklist results, and submit completion sign-offs.'
              : `Configure recurring building maintenance schedules, inspection checklists, and automatic work orders for ${currentBuilding ? currentBuilding.name : 'your building'}.`}
          </p>
        </div>

        {isManager && activeBuildingId && (
          <div style={{ display: 'flex', gap: '10px', flexWrap: 'wrap' }}>
            <button
              type="button"
              disabled={generating}
              onClick={handleGenerateDue}
              style={styles.secondaryBtn}
            >
              <Play size={15} />
              <span>{generating ? 'Checking...' : 'Generate Due Work Orders'}</span>
            </button>
            <button
              type="button"
              onClick={() => {
                setEditingSchedule(null);
                setScheduleModalOpen(true);
              }}
              style={styles.primaryBtn}
            >
              <Plus size={16} />
              <span>New Schedule</span>
            </button>
          </div>
        )}
      </div>

      {/* Tabs */}
      <div style={styles.toolbar}>
        <div style={styles.tabGroup}>
          {isManager && (
            <button
              type="button"
              onClick={() => setTab('SCHEDULES')}
              style={{
                ...styles.tabBtn,
                ...(tab === 'SCHEDULES' ? styles.tabBtnActive : {}),
              }}
            >
              <Wrench size={15} />
              <span>Schedules ({schedules.length})</span>
            </button>
          )}
          <button
            type="button"
            onClick={() => setTab('WORK_ORDERS')}
            style={{
              ...styles.tabBtn,
              ...(tab === 'WORK_ORDERS' ? styles.tabBtnActive : {}),
            }}
          >
            <ClipboardCheck size={15} />
            <span>{isStaff ? `My Work Orders (${workOrders.length})` : `Work Orders (${workOrders.length})`}</span>
          </button>
          <button
            type="button"
            onClick={() => setTab('CALENDAR')}
            style={{
              ...styles.tabBtn,
              ...(tab === 'CALENDAR' ? styles.tabBtnActive : {}),
            }}
          >
            <Calendar size={15} />
            <span>Maintenance Calendar</span>
          </button>
        </div>

        {tab === 'WORK_ORDERS' && (
          <select
            value={statusFilter}
            onChange={(e) => setStatusFilter(e.target.value)}
            style={styles.input}
          >
            <option value="">All Statuses</option>
            <option value="PENDING">Pending</option>
            <option value="IN_PROGRESS">In Progress</option>
            <option value="COMPLETED">Completed</option>
          </select>
        )}
      </div>

      {error && <div style={styles.errorBanner}>{error}</div>}
      {success && <div style={styles.successBanner}>{success}</div>}

      {isManager && !activeBuildingId ? (
        <div style={styles.emptyCard}>
          Select or create a managed building from the header to manage preventive maintenance.
        </div>
      ) : (
        <>
          {tab === 'SCHEDULES' && isManager && (
            <div style={styles.card}>
              <h2 style={styles.cardTitle}>Recurring Maintenance Schedules</h2>
              <p style={styles.cardSub}>
                Active schedules automatically generate work orders when their due date arrives.
              </p>

              {loading && schedules.length === 0 ? (
                <div style={styles.emptyInline}>Loading preventive schedules...</div>
              ) : schedules.length === 0 ? (
                <div style={styles.emptyInline}>
                  No preventive maintenance schedules configured yet. Click &ldquo;New Schedule&rdquo; to create one.
                </div>
              ) : (
                <div style={styles.tableWrap}>
                  <table style={styles.table}>
                    <thead>
                      <tr>
                        <th style={styles.th}>Routine & Equipment</th>
                        <th style={styles.th}>Interval</th>
                        <th style={styles.th}>Next Due</th>
                        <th style={styles.th}>Checklist</th>
                        <th style={styles.th}>Assigned Staff</th>
                        <th style={styles.th}>Status</th>
                        <th style={{ ...styles.th, textAlign: 'right' }}>Actions</th>
                      </tr>
                    </thead>
                    <tbody>
                      {schedules.map((sched) => (
                        <tr key={sched.id} style={styles.tr}>
                          <td style={styles.td}>
                            <div style={{ fontWeight: 600 }}>{sched.title}</div>
                            <div style={{ fontSize: '12px', color: 'var(--text-secondary)' }}>
                              {sched.equipmentName}
                            </div>
                          </td>
                          <td style={styles.td}>
                            <span style={styles.intervalBadge}>
                              {RECURRENCE_LABELS[sched.recurrencePattern] || sched.recurrencePattern}
                            </span>
                          </td>
                          <td className="tabular-nums" style={styles.td}>
                            {sched.nextDueDate}
                          </td>
                          <td style={styles.td}>
                            <div style={{ fontSize: '12.5px' }}>{sched.checklistName}</div>
                            <div style={{ fontSize: '11.5px', color: 'var(--text-muted)' }}>
                              {sched.checklistItems?.length || 0} items
                            </div>
                          </td>
                          <td style={styles.td}>
                            {sched.assignedStaffName || (
                              <span style={{ color: 'var(--text-muted)' }}>Unassigned</span>
                            )}
                          </td>
                          <td style={styles.td}>
                            <span style={sched.isActive ? styles.activePill : styles.inactivePill}>
                              {sched.isActive ? 'Active' : 'Inactive'}
                            </span>
                          </td>
                          <td style={{ ...styles.td, textAlign: 'right' }}>
                            <div style={{ display: 'inline-flex', gap: '6px' }}>
                              <button
                                type="button"
                                onClick={() => {
                                  setEditingSchedule(sched);
                                  setScheduleModalOpen(true);
                                }}
                                style={styles.iconBtn}
                                title="Edit schedule"
                              >
                                <Edit3 size={13} />
                                <span>Edit</span>
                              </button>
                              <button
                                type="button"
                                onClick={() => handleToggleSchedule(sched)}
                                style={styles.iconBtn}
                                title={sched.isActive ? 'Deactivate schedule' : 'Activate schedule'}
                              >
                                <Power size={13} />
                                <span>{sched.isActive ? 'Deactivate' : 'Activate'}</span>
                              </button>
                            </div>
                          </td>
                        </tr>
                      ))}
                    </tbody>
                  </table>
                </div>
              )}
            </div>
          )}

          {tab === 'WORK_ORDERS' && (
            <div style={styles.card}>
              <h2 style={styles.cardTitle}>
                {isStaff ? 'My Preventive Maintenance Work Orders' : 'Generated Maintenance Work Orders'}
              </h2>
              <p style={styles.cardSub}>
                Open a work order to inspect its checklist items, record results, and submit completion sign-off.
              </p>

              {loading && workOrders.length === 0 ? (
                <div style={styles.emptyInline}>Loading work orders...</div>
              ) : workOrders.length === 0 ? (
                <div style={styles.emptyInline}>
                  {isStaff
                    ? 'No preventive maintenance work orders are currently assigned to you.'
                    : 'No preventive maintenance work orders generated yet.'}
                </div>
              ) : (
                <div style={styles.tableWrap}>
                  <table style={styles.table}>
                    <thead>
                      <tr>
                        <th style={styles.th}>Scheduled</th>
                        <th style={styles.th}>Routine & Equipment</th>
                        {isStaff && <th style={styles.th}>Building</th>}
                        <th style={styles.th}>Assigned Staff</th>
                        <th style={styles.th}>Checklist</th>
                        <th style={styles.th}>Status</th>
                        <th style={{ ...styles.th, textAlign: 'right' }}>Action</th>
                      </tr>
                    </thead>
                    <tbody>
                      {workOrders.map((wo) => {
                        const tone = WORK_ORDER_BADGES[wo.status] || WORK_ORDER_BADGES.PENDING;
                        const totalItems = wo.checklistResults?.length || 0;
                        const doneItems = (wo.checklistResults || []).filter(
                          (r) => r.resultStatus !== 'PENDING'
                        ).length;
                        return (
                          <tr key={wo.id} style={styles.tr}>
                            <td className="tabular-nums" style={styles.td}>
                              <div>{wo.scheduledDate}</div>
                              {wo.overdue && (
                                <span style={styles.overdueTag}>Overdue</span>
                              )}
                            </td>
                            <td style={styles.td}>
                              <div style={{ fontWeight: 600 }}>{wo.title}</div>
                              <div style={{ fontSize: '12px', color: 'var(--text-secondary)' }}>
                                {wo.equipmentName}
                              </div>
                            </td>
                            {isStaff && <td style={styles.td}>{wo.buildingName}</td>}
                            <td style={styles.td}>
                              {isManager && wo.status !== 'COMPLETED' ? (
                                <select
                                  value={wo.assignedStaffId ? String(wo.assignedStaffId) : ''}
                                  onChange={(e) => handleAssignStaff(wo.id, e.target.value)}
                                  style={{ ...styles.input, padding: '5px 8px', fontSize: '12.5px' }}
                                >
                                  <option value="">Unassigned</option>
                                  {staffUsers.map((st) => (
                                    <option key={st.id} value={st.id}>
                                      {st.name}
                                    </option>
                                  ))}
                                </select>
                              ) : (
                                wo.assignedStaffName || (
                                  <span style={{ color: 'var(--text-muted)' }}>Unassigned</span>
                                )
                              )}
                            </td>
                            <td className="tabular-nums" style={styles.td}>
                              {doneItems}/{totalItems} checked
                            </td>
                            <td style={styles.td}>
                              <span
                                style={{
                                  ...styles.statusPill,
                                  backgroundColor: tone.bg,
                                  color: tone.color,
                                  border: `1px solid ${tone.border}`,
                                }}
                              >
                                {wo.status}
                              </span>
                            </td>
                            <td style={{ ...styles.td, textAlign: 'right' }}>
                              <button
                                type="button"
                                onClick={() => setSelectedWorkOrder(wo)}
                                style={styles.primarySmallBtn}
                              >
                                {wo.status === 'COMPLETED' ? 'View Sign-Off' : 'Inspect & Sign Off'}
                              </button>
                            </td>
                          </tr>
                        );
                      })}
                    </tbody>
                  </table>
                </div>
              )}
            </div>
          )}

          {tab === 'CALENDAR' && (
            <MaintenanceCalendarView
              year={calYear}
              month={calMonth}
              items={calendarItems}
              loading={loading}
              onChangeMonth={(y, m) => {
                setCalYear(y);
                setCalMonth(m);
              }}
              onSelectWorkOrder={handleOpenWorkOrderById}
            />
          )}
        </>
      )}

      {isManager && (
        <PreventiveScheduleModal
          isOpen={scheduleModalOpen}
          onClose={() => {
            setScheduleModalOpen(false);
            setEditingSchedule(null);
          }}
          buildingId={activeBuildingId}
          staffUsers={staffUsers}
          editingSchedule={editingSchedule}
          onSaved={async (wasEdit) => {
            setSuccess(
              wasEdit
                ? 'Preventive maintenance schedule updated.'
                : 'Preventive maintenance schedule created.'
            );
            await loadData();
          }}
        />
      )}

      <WorkOrderInspectionModal
        isOpen={Boolean(selectedWorkOrder)}
        onClose={() => setSelectedWorkOrder(null)}
        workOrder={selectedWorkOrder}
        onUpdated={async (msg) => {
          setSuccess(msg);
          await loadData();
        }}
      />
    </div>
  );
};

const styles = {
  page: { display: 'flex', flexDirection: 'column', gap: '20px' },
  header: {
    display: 'flex',
    justifyContent: 'space-between',
    alignItems: 'flex-start',
    gap: '16px',
    flexWrap: 'wrap',
  },
  eyebrow: {
    fontSize: '11px',
    fontWeight: 700,
    letterSpacing: '0.07em',
    color: 'var(--brand-primary)',
  },
  title: {
    fontSize: '24px',
    fontWeight: 700,
    color: 'var(--text-primary)',
    marginTop: '4px',
    letterSpacing: '-0.02em',
  },
  subtitle: {
    fontSize: '13.5px',
    color: 'var(--text-secondary)',
    marginTop: '4px',
  },
  toolbar: {
    backgroundColor: 'var(--bg-surface)',
    border: '1px solid var(--border-hairline)',
    borderRadius: '10px',
    padding: '12px 16px',
    display: 'flex',
    justifyContent: 'space-between',
    alignItems: 'center',
    flexWrap: 'wrap',
    gap: '12px',
  },
  tabGroup: { display: 'flex', gap: '8px', flexWrap: 'wrap' },
  tabBtn: {
    display: 'inline-flex',
    alignItems: 'center',
    gap: '6px',
    padding: '8px 12px',
    borderRadius: '8px',
    fontSize: '13px',
    fontWeight: 500,
    color: 'var(--text-secondary)',
    border: '1px solid var(--border-hairline)',
    backgroundColor: 'var(--bg-canvas)',
  },
  tabBtnActive: {
    backgroundColor: 'var(--brand-tint)',
    color: 'var(--brand-primary)',
    borderColor: 'var(--brand-primary)',
    fontWeight: 600,
  },
  input: {
    padding: '8px 11px',
    borderRadius: '8px',
    border: '1px solid var(--border-hairline)',
    backgroundColor: 'var(--bg-surface)',
    fontSize: '13.5px',
    color: 'var(--text-primary)',
    outline: 'none',
  },
  primaryBtn: {
    display: 'inline-flex',
    alignItems: 'center',
    gap: '7px',
    padding: '9px 16px',
    borderRadius: '8px',
    backgroundColor: 'var(--brand-primary)',
    color: '#FFFFFF',
    fontSize: '13.5px',
    fontWeight: 600,
  },
  secondaryBtn: {
    display: 'inline-flex',
    alignItems: 'center',
    gap: '7px',
    padding: '9px 14px',
    borderRadius: '8px',
    border: '1px solid var(--border-hairline)',
    backgroundColor: 'var(--bg-surface)',
    color: 'var(--text-primary)',
    fontSize: '13px',
    fontWeight: 600,
  },
  primarySmallBtn: {
    padding: '6px 11px',
    borderRadius: '6px',
    backgroundColor: 'var(--brand-tint)',
    color: 'var(--brand-primary)',
    border: '1px solid var(--border-hairline)',
    fontSize: '12px',
    fontWeight: 600,
  },
  iconBtn: {
    display: 'inline-flex',
    alignItems: 'center',
    gap: '4px',
    padding: '5px 9px',
    borderRadius: '6px',
    border: '1px solid var(--border-hairline)',
    fontSize: '12px',
    fontWeight: 500,
    color: 'var(--text-secondary)',
    backgroundColor: 'var(--bg-surface)',
  },
  errorBanner: {
    padding: '12px 16px',
    borderRadius: '8px',
    backgroundColor: 'var(--status-vacant-bg)',
    color: 'var(--status-vacant-text)',
    border: '1px solid var(--status-vacant-border)',
    fontSize: '13.5px',
  },
  successBanner: {
    padding: '12px 16px',
    borderRadius: '8px',
    backgroundColor: 'var(--status-occupied-bg)',
    color: 'var(--status-occupied-text)',
    border: '1px solid var(--status-occupied-border)',
    fontSize: '13.5px',
  },
  restrictedCard: {
    backgroundColor: 'var(--bg-surface)',
    border: '1px solid var(--status-vacant-border)',
    borderRadius: '10px',
    padding: '36px',
    textAlign: 'center',
    maxWidth: '520px',
    margin: '40px auto',
  },
  emptyCard: {
    backgroundColor: 'var(--bg-surface)',
    border: '1px solid var(--border-hairline)',
    borderRadius: '10px',
    padding: '32px',
    textAlign: 'center',
    color: 'var(--text-secondary)',
  },
  card: {
    backgroundColor: 'var(--bg-surface)',
    border: '1px solid var(--border-hairline)',
    borderRadius: '10px',
    padding: '20px',
  },
  cardTitle: { fontSize: '16px', fontWeight: 700, color: 'var(--text-primary)' },
  cardSub: { fontSize: '12.5px', color: 'var(--text-secondary)', marginTop: '3px' },
  emptyInline: {
    padding: '22px',
    marginTop: '14px',
    textAlign: 'center',
    color: 'var(--text-muted)',
    backgroundColor: 'var(--bg-canvas)',
    borderRadius: '8px',
    fontSize: '13.5px',
  },
  tableWrap: { overflowX: 'auto', marginTop: '14px' },
  table: { width: '100%', borderCollapse: 'collapse', fontSize: '13.5px' },
  th: {
    textAlign: 'left',
    padding: '10px 12px',
    fontSize: '11.5px',
    fontWeight: 600,
    textTransform: 'uppercase',
    letterSpacing: '0.04em',
    color: 'var(--text-secondary)',
    backgroundColor: 'var(--bg-subtle)',
    borderBottom: '1px solid var(--border-hairline)',
  },
  tr: { borderBottom: '1px solid var(--border-hairline)' },
  td: { padding: '11px 12px', verticalAlign: 'top', color: 'var(--text-primary)' },
  intervalBadge: {
    display: 'inline-block',
    padding: '2px 8px',
    borderRadius: '6px',
    backgroundColor: 'var(--brand-tint)',
    color: 'var(--brand-primary)',
    fontSize: '12px',
    fontWeight: 600,
  },
  activePill: {
    fontSize: '11.5px',
    fontWeight: 600,
    padding: '2px 8px',
    borderRadius: '999px',
    backgroundColor: 'var(--status-occupied-bg)',
    color: 'var(--status-occupied-text)',
  },
  inactivePill: {
    fontSize: '11.5px',
    fontWeight: 600,
    padding: '2px 8px',
    borderRadius: '999px',
    backgroundColor: 'var(--bg-subtle)',
    color: 'var(--text-muted)',
  },
  statusPill: {
    fontSize: '11px',
    fontWeight: 600,
    padding: '2px 8px',
    borderRadius: '999px',
  },
  overdueTag: {
    display: 'inline-block',
    marginTop: '3px',
    fontSize: '10.5px',
    fontWeight: 700,
    padding: '1px 6px',
    borderRadius: '999px',
    backgroundColor: 'var(--status-vacant-bg)',
    color: 'var(--status-vacant-text)',
    border: '1px solid var(--status-vacant-border)',
  },
};

export default PreventiveMaintenanceView;
