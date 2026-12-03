import React, { useCallback, useContext, useEffect, useState } from 'react';
import {
  Landmark,
  TrendingUp,
  TrendingDown,
  Wallet,
  Download,
  FileSpreadsheet,
  Plus,
  Trash2,
  ShieldAlert,
  SlidersHorizontal,
  X,
} from 'lucide-react';
import { AuthContext } from '../../context/AuthContext';
import {
  getBuildings,
  getFinancialTransparency,
  createFinancialRecord,
  deleteFinancialRecord,
  updateReserveFunds,
  downloadFinancialReport,
} from '../../services/api';

const CURRENCY = '৳';

const EXPENSE_CATEGORIES = [
  'Security Payroll',
  'Generator Fuel',
  'Elevator Maintenance',
  'Cleaning & Sanitation',
  'Common Utilities',
  'Repairs & Plumbing',
  'Gardening & Grounds',
  'Other Expense',
];

const INCOME_CATEGORIES = [
  'Parking Fee',
  'Facility Booking',
  'Late Payment Fee',
  'Vendor Rebate',
  'Other Income',
];

const money = (value) =>
  `${CURRENCY} ${Number(value || 0).toLocaleString('en-US', {
    minimumFractionDigits: 2,
    maximumFractionDigits: 2,
  })}`;

const currentMonth = () => {
  const d = new Date();
  return `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}`;
};

const currentDate = () => new Date().toISOString().slice(0, 10);

export const FinancialTransparency = () => {
  const { user } = useContext(AuthContext);
  const isManager = user?.role === 'MANAGER' || user?.role === 'ADMIN';

  const [buildings, setBuildings] = useState([]);
  const [buildingId, setBuildingId] = useState('');
  const [period, setPeriod] = useState('MONTHLY');
  const [month, setMonth] = useState(currentMonth());
  const [year, setYear] = useState(new Date().getFullYear());

  const [data, setData] = useState(null);
  const [loading, setLoading] = useState(false);
  const [downloading, setDownloading] = useState('');
  const [error, setError] = useState('');
  const [success, setSuccess] = useState('');

  // Modals (Manager/Admin)
  const [showRecordModal, setShowRecordModal] = useState(false);
  const [showReserveModal, setShowReserveModal] = useState(false);
  const [busy, setBusy] = useState(false);

  const [recordForm, setRecordForm] = useState({
    entryType: 'EXPENSE',
    category: EXPENSE_CATEGORIES[0],
    title: '',
    vendorOrSource: '',
    amount: '',
    entryDate: currentDate(),
    notes: '',
  });

  const [reserveForm, setReserveForm] = useState({
    sinkingFundBalance: '0.00',
    reserveFundBalance: '0.00',
    monthlySinkingContribution: '0.00',
    notes: '',
  });

  useEffect(() => {
    getBuildings()
      .then((list) => {
        const items = Array.isArray(list) ? list : [];
        setBuildings(items);
        if (items.length > 0) setBuildingId(String(items[0].id));
      })
      .catch((err) => setError(err.message || 'Could not load buildings'));
  }, []);

  const loadDashboard = useCallback(async () => {
    if (!buildingId) return;
    setLoading(true);
    setError('');
    try {
      const res = await getFinancialTransparency({ buildingId, period, month, year });
      setData(res);
      if (res?.reserveFunds) {
        setReserveForm({
          sinkingFundBalance: String(res.reserveFunds.sinkingFundBalance ?? 0),
          reserveFundBalance: String(res.reserveFunds.reserveFundBalance ?? 0),
          monthlySinkingContribution: String(res.reserveFunds.monthlySinkingContribution ?? 0),
          notes: res.reserveFunds.notes || '',
        });
      }
    } catch (err) {
      setError(err.message || 'Could not load financial transparency data');
      setData(null);
    } finally {
      setLoading(false);
    }
  }, [buildingId, period, month, year]);

  useEffect(() => {
    loadDashboard();
  }, [loadDashboard]);

  const handleDownload = async (format) => {
    if (!buildingId) return;
    setDownloading(format);
    setError('');
    try {
      const { blob, filename } = await downloadFinancialReport(format, {
        buildingId,
        period,
        month,
        year,
      });
      const url = window.URL.createObjectURL(blob);
      const a = document.createElement('a');
      a.href = url;
      a.download = filename;
      document.body.appendChild(a);
      a.click();
      a.remove();
      window.URL.revokeObjectURL(url);
    } catch (err) {
      setError(err.message || `Failed to download ${format.toUpperCase()} statement`);
    } finally {
      setDownloading('');
    }
  };

  const handleCreateRecord = async (e) => {
    e.preventDefault();
    setBusy(true);
    setError('');
    setSuccess('');
    try {
      await createFinancialRecord({
        buildingId: Number(buildingId),
        entryType: recordForm.entryType,
        category: recordForm.category,
        title: recordForm.title,
        vendorOrSource: recordForm.vendorOrSource,
        amount: Number(recordForm.amount),
        entryDate: recordForm.entryDate,
        notes: recordForm.notes,
      });
      setShowRecordModal(false);
      setRecordForm({
        entryType: 'EXPENSE',
        category: EXPENSE_CATEGORIES[0],
        title: '',
        vendorOrSource: '',
        amount: '',
        entryDate: currentDate(),
        notes: '',
      });
      setSuccess('Approved financial record added to the ledger.');
      await loadDashboard();
    } catch (err) {
      setError(err.message || 'Could not save financial record');
    } finally {
      setBusy(false);
    }
  };

  const handleDeleteRecord = async (id) => {
    setError('');
    setSuccess('');
    try {
      await deleteFinancialRecord(id);
      setSuccess('Financial record removed.');
      await loadDashboard();
    } catch (err) {
      setError(err.message || 'Could not delete record');
    }
  };

  const handleUpdateReserves = async (e) => {
    e.preventDefault();
    setBusy(true);
    setError('');
    setSuccess('');
    try {
      await updateReserveFunds({
        buildingId: Number(buildingId),
        sinkingFundBalance: Number(reserveForm.sinkingFundBalance),
        reserveFundBalance: Number(reserveForm.reserveFundBalance),
        monthlySinkingContribution: Number(reserveForm.monthlySinkingContribution),
        notes: reserveForm.notes,
      });
      setShowReserveModal(false);
      setSuccess('Sinking and reserve fund balances updated.');
      await loadDashboard();
    } catch (err) {
      setError(err.message || 'Could not update reserve funds');
    } finally {
      setBusy(false);
    }
  };

  const summary = data?.summary;
  const reserves = data?.reserveFunds;
  const dues = data?.outstandingDues;
  const comparisons = data?.monthlyComparisons || [];
  const categories = data?.categoryBreakdown || [];
  const records = data?.approvedRecords || [];

  const maxChartVal = Math.max(
    1,
    ...comparisons.flatMap((c) => [Number(c.totalIncome || 0), Number(c.totalExpense || 0)])
  );

  return (
    <div style={styles.page}>
      {/* Header */}
      <div style={styles.header}>
        <div>
          <div style={styles.eyebrow}>FEATURE 08 · FINANCIAL TRANSPARENCY</div>
          <h1 style={styles.title}>Financial Transparency Dashboard</h1>
          <p style={styles.subtitle}>
            Read-only public ledger of approved monthly income, building expenditure, reserve balances, and anonymized dues.
          </p>
        </div>

        <div style={styles.headerActions}>
          <button
            type="button"
            onClick={() => handleDownload('pdf')}
            disabled={!buildingId || !!downloading}
            style={styles.secondaryBtn}
          >
            <Download size={15} />
            <span>{downloading === 'pdf' ? 'Exporting...' : 'Download PDF'}</span>
          </button>
          <button
            type="button"
            onClick={() => handleDownload('csv')}
            disabled={!buildingId || !!downloading}
            style={styles.primaryBtn}
          >
            <FileSpreadsheet size={15} />
            <span>{downloading === 'csv' ? 'Exporting...' : 'Download Excel (CSV)'}</span>
          </button>
        </div>
      </div>

      {/* Filter & Manager Bar */}
      <div style={styles.toolbar}>
        <div style={styles.filterGroup}>
          <div style={styles.field}>
            <label style={styles.label}>Building</label>
            <select
              value={buildingId}
              onChange={(e) => setBuildingId(e.target.value)}
              style={styles.input}
              disabled={buildings.length === 0}
            >
              {buildings.length === 0 && <option value="">No accessible buildings</option>}
              {buildings.map((b) => (
                <option key={b.id} value={b.id}>
                  {b.name}
                </option>
              ))}
            </select>
          </div>

          <div style={styles.field}>
            <label style={styles.label}>Statement View</label>
            <div style={styles.segmented}>
              <button
                type="button"
                onClick={() => setPeriod('MONTHLY')}
                style={{
                  ...styles.segBtn,
                  ...(period === 'MONTHLY' ? styles.segBtnActive : {}),
                }}
              >
                Monthly
              </button>
              <button
                type="button"
                onClick={() => setPeriod('ANNUAL')}
                style={{
                  ...styles.segBtn,
                  ...(period === 'ANNUAL' ? styles.segBtnActive : {}),
                }}
              >
                Annual
              </button>
            </div>
          </div>

          {period === 'MONTHLY' ? (
            <div style={styles.field}>
              <label style={styles.label}>Month</label>
              <input
                type="month"
                value={month}
                onChange={(e) => setMonth(e.target.value)}
                style={styles.input}
              />
            </div>
          ) : (
            <div style={styles.field}>
              <label style={styles.label}>Year</label>
              <input
                type="number"
                min="2000"
                max="2100"
                value={year}
                onChange={(e) => setYear(Number(e.target.value))}
                style={{ ...styles.input, width: '110px' }}
              />
            </div>
          )}
        </div>

        {isManager && buildingId && (
          <div style={styles.managerActions}>
            <button
              type="button"
              onClick={() => setShowReserveModal(true)}
              style={styles.secondaryBtn}
            >
              <SlidersHorizontal size={15} />
              <span>Update Reserves</span>
            </button>
            <button
              type="button"
              onClick={() => setShowRecordModal(true)}
              style={styles.primaryBtn}
            >
              <Plus size={15} />
              <span>Record Approved Entry</span>
            </button>
          </div>
        )}
      </div>

      {error && <div style={styles.errorBanner}>{error}</div>}
      {success && <div style={styles.successBanner}>{success}</div>}

      {loading && !data ? (
        <div style={styles.emptyCard}>Loading financial transparency ledger...</div>
      ) : !data ? (
        <div style={styles.emptyCard}>
          Select an authorized building to view its financial transparency dashboard.
        </div>
      ) : (
        <>
          {/* KPI Grid */}
          <div style={styles.kpiGrid}>
            <div style={styles.kpiCard}>
              <div style={styles.kpiTop}>
                <span style={styles.kpiLabel}>Approved Income ({data.periodLabel})</span>
                <TrendingUp size={18} color="#15803D" />
              </div>
              <div className="tabular-nums" style={styles.kpiValue}>
                {money(summary?.totalApprovedIncome)}
              </div>
              <div style={styles.kpiMeta}>
                Charges: {money(summary?.approvedServiceChargeIncome)} · Other: {money(summary?.approvedOtherIncome)}
              </div>
            </div>

            <div style={styles.kpiCard}>
              <div style={styles.kpiTop}>
                <span style={styles.kpiLabel}>Approved Expenses ({data.periodLabel})</span>
                <TrendingDown size={18} color="#B45309" />
              </div>
              <div className="tabular-nums" style={styles.kpiValue}>
                {money(summary?.totalApprovedExpense)}
              </div>
              <div style={styles.kpiMeta}>
                Service Charge Collection Rate: <strong className="tabular-nums">{Number(summary?.collectionRatePercent || 0).toFixed(1)}%</strong>
              </div>
            </div>

            <div style={styles.kpiCard}>
              <div style={styles.kpiTop}>
                <span style={styles.kpiLabel}>Net Operating Balance</span>
                <Wallet size={18} color="var(--brand-primary)" />
              </div>
              <div
                className="tabular-nums"
                style={{
                  ...styles.kpiValue,
                  color: Number(summary?.netBalance || 0) >= 0 ? '#15803D' : '#B91C1C',
                }}
              >
                {money(summary?.netBalance)}
              </div>
              <div style={styles.kpiMeta}>
                {Number(summary?.netBalance || 0) >= 0 ? 'Operating Surplus' : 'Operating Deficit'}
              </div>
            </div>

            <div style={styles.kpiCard}>
              <div style={styles.kpiTop}>
                <span style={styles.kpiLabel}>Sinking & Reserve Funds</span>
                <Landmark size={18} color="var(--brand-primary)" />
              </div>
              <div className="tabular-nums" style={styles.kpiValue}>
                {money(reserves?.totalReserves)}
              </div>
              <div style={styles.kpiMeta}>
                Sinking: {money(reserves?.sinkingFundBalance)} · Reserve: {money(reserves?.reserveFundBalance)}
              </div>
            </div>
          </div>

          {/* Monthly Comparison Chart */}
          <div style={styles.card}>
            <div style={styles.cardHeader}>
              <div>
                <h2 style={styles.cardTitle}>
                  Monthly Income vs. Expenditure ({period === 'ANNUAL' ? `${year} Full Year` : '6-Month Trend'})
                </h2>
                <p style={styles.cardSub}>
                  Comparing approved building collections and other income against approved operational expenses.
                </p>
              </div>
              <div style={styles.legend}>
                <span style={styles.legendItem}>
                  <span style={{ ...styles.legendDot, backgroundColor: '#0D9488' }} />
                  Approved Income
                </span>
                <span style={styles.legendItem}>
                  <span style={{ ...styles.legendDot, backgroundColor: '#D97706' }} />
                  Approved Expense
                </span>
              </div>
            </div>

            <div style={styles.chartWrap}>
              {comparisons.map((pt) => {
                const incPct = Math.round((Number(pt.totalIncome || 0) / maxChartVal) * 100);
                const expPct = Math.round((Number(pt.totalExpense || 0) / maxChartVal) * 100);
                return (
                  <div key={pt.month} style={styles.chartCol}>
                    <div style={styles.barPair}>
                      <div
                        title={`Income: ${money(pt.totalIncome)}`}
                        style={{
                          ...styles.bar,
                          height: `${Math.max(incPct, pt.totalIncome > 0 ? 4 : 0)}%`,
                          backgroundColor: '#0D9488',
                        }}
                      />
                      <div
                        title={`Expense: ${money(pt.totalExpense)}`}
                        style={{
                          ...styles.bar,
                          height: `${Math.max(expPct, pt.totalExpense > 0 ? 4 : 0)}%`,
                          backgroundColor: '#D97706',
                        }}
                      />
                    </div>
                    <div style={styles.chartLabel}>{pt.label}</div>
                    <div className="tabular-nums" style={styles.chartNet}>
                      {Number(pt.netBalance || 0) >= 0 ? '+' : ''}
                      {Number(pt.netBalance || 0).toLocaleString('en-US', { maximumFractionDigits: 0 })}
                    </div>
                  </div>
                );
              })}
            </div>
          </div>

          {/* Mid 2-column grid: Category Breakdown + Aggregate Outstanding Dues */}
          <div style={styles.twoCol}>
            {/* Category Breakdown */}
            <div style={styles.card}>
              <h2 style={styles.cardTitle}>Approved Category Breakdown</h2>
              <p style={styles.cardSub}>Distribution of approved income and expenditures for {data.periodLabel}.</p>

              {categories.length === 0 ? (
                <div style={styles.emptyInline}>No approved category activity recorded for this period.</div>
              ) : (
                <div style={styles.catList}>
                  {categories.map((cat) => {
                    const isIncome = cat.entryType === 'INCOME';
                    return (
                      <div key={`${cat.entryType}-${cat.category}`} style={styles.catRow}>
                        <div style={styles.catRowTop}>
                          <div style={{ display: 'flex', alignItems: 'center', gap: '8px' }}>
                            <span
                              style={{
                                ...styles.pill,
                                backgroundColor: isIncome ? '#F0FDF4' : '#FFFBEB',
                                color: isIncome ? '#15803D' : '#B45309',
                                border: `1px solid ${isIncome ? '#BBF7D0' : '#FDE68A'}`,
                              }}
                            >
                              {cat.entryType}
                            </span>
                            <span style={{ fontWeight: 500, fontSize: '13.5px' }}>{cat.category}</span>
                          </div>
                          <span className="tabular-nums" style={{ fontSize: '13.5px', fontWeight: 600 }}>
                            {money(cat.totalAmount)}{' '}
                            <span style={{ color: 'var(--text-muted)', fontWeight: 400 }}>
                              ({Number(cat.percentage || 0).toFixed(1)}%)
                            </span>
                          </span>
                        </div>
                        <div style={styles.progressTrack}>
                          <div
                            style={{
                              ...styles.progressFill,
                              width: `${Math.min(100, Number(cat.percentage || 0))}%`,
                              backgroundColor: isIncome ? '#0D9488' : '#D97706',
                            }}
                          />
                        </div>
                      </div>
                    );
                  })}
                </div>
              )}
            </div>

            {/* Aggregate Outstanding Dues */}
            <div style={styles.card}>
              <div style={{ display: 'flex', alignItems: 'center', justifyContent: 'space-between', gap: '12px' }}>
                <div>
                  <h2 style={styles.cardTitle}>Aggregate Outstanding Dues</h2>
                  <p style={styles.cardSub}>Privacy-protected building totals (individual flat numbers are hidden).</p>
                </div>
                <ShieldAlert size={18} color="var(--accent-amber)" />
              </div>

              <div style={styles.duesSummaryBox}>
                <div>
                  <div style={styles.duesMetricLabel}>Total Building Pending</div>
                  <div className="tabular-nums" style={styles.duesMetricVal}>
                    {money(dues?.totalOutstandingAmount)}
                  </div>
                  <div style={styles.duesMetricSub}>
                    {dues?.pendingBillsCount || 0} pending bills across {dues?.pendingUnitsCount || 0} units
                  </div>
                </div>
                {user?.role === 'RESIDENT' && (
                  <div style={styles.personalDueBox}>
                    <div style={styles.duesMetricLabel}>Your Personal Pending</div>
                    <div className="tabular-nums" style={{ ...styles.duesMetricVal, fontSize: '18px' }}>
                      {money(dues?.currentUserOutstandingAmount)}
                    </div>
                    <div style={styles.duesMetricSub}>
                      {dues?.currentUserPendingBillsCount || 0} unpaid bill(s)
                    </div>
                  </div>
                )}
              </div>

              {(!dues?.monthlyBreakdown || dues.monthlyBreakdown.length === 0) ? (
                <div style={styles.emptyInline}>No pending service charge dues across this building.</div>
              ) : (
                <div style={styles.tableWrap}>
                  <table style={styles.table}>
                    <thead>
                      <tr>
                        <th style={styles.th}>Billing Month</th>
                        <th style={styles.th}>Pending Units</th>
                        <th style={{ ...styles.th, textAlign: 'right' }}>Aggregate Due</th>
                      </tr>
                    </thead>
                    <tbody>
                      {dues.monthlyBreakdown.map((row) => (
                        <tr key={row.month}>
                          <td style={styles.td}>{row.label}</td>
                          <td className="tabular-nums" style={styles.td}>{row.pendingUnitsCount} units</td>
                          <td className="tabular-nums" style={{ ...styles.td, textAlign: 'right', fontWeight: 600 }}>
                            {money(row.totalPendingAmount)}
                          </td>
                        </tr>
                      ))}
                    </tbody>
                  </table>
                </div>
              )}
            </div>
          </div>

          {/* Approved Ledger Transactions */}
          <div style={styles.card}>
            <h2 style={styles.cardTitle}>Approved Ledger Entries ({data.periodLabel})</h2>
            <p style={styles.cardSub}>
              Verified building income and expenditure records approved by management.
            </p>

            {records.length === 0 ? (
              <div style={styles.emptyInline}>No approved ledger entries recorded for {data.periodLabel}.</div>
            ) : (
              <div style={styles.tableWrap}>
                <table style={styles.table}>
                  <thead>
                    <tr>
                      <th style={styles.th}>Date</th>
                      <th style={styles.th}>Type</th>
                      <th style={styles.th}>Category</th>
                      <th style={styles.th}>Description</th>
                      <th style={styles.th}>Vendor / Source</th>
                      <th style={{ ...styles.th, textAlign: 'right' }}>Amount</th>
                      {isManager && <th style={{ ...styles.th, textAlign: 'right' }}>Action</th>}
                    </tr>
                  </thead>
                  <tbody>
                    {records.map((rec) => (
                      <tr key={rec.id}>
                        <td className="tabular-nums" style={styles.td}>{rec.entryDate}</td>
                        <td style={styles.td}>
                          <span
                            style={{
                              ...styles.pill,
                              backgroundColor: rec.entryType === 'INCOME' ? '#F0FDF4' : '#FFFBEB',
                              color: rec.entryType === 'INCOME' ? '#15803D' : '#B45309',
                              border: `1px solid ${rec.entryType === 'INCOME' ? '#BBF7D0' : '#FDE68A'}`,
                            }}
                          >
                            {rec.entryType}
                          </span>
                        </td>
                        <td style={styles.td}>{rec.category}</td>
                        <td style={styles.td}>
                          <div style={{ fontWeight: 500 }}>{rec.title}</div>
                          {rec.notes && <div style={{ fontSize: '12px', color: 'var(--text-muted)' }}>{rec.notes}</div>}
                        </td>
                        <td style={styles.td}>{rec.vendorOrSource || '—'}</td>
                        <td className="tabular-nums" style={{ ...styles.td, textAlign: 'right', fontWeight: 600 }}>
                          {money(rec.amount)}
                        </td>
                        {isManager && (
                          <td style={{ ...styles.td, textAlign: 'right' }}>
                            <button
                              type="button"
                              onClick={() => handleDeleteRecord(rec.id)}
                              style={styles.iconBtn}
                              title="Delete entry"
                            >
                              <Trash2 size={15} />
                            </button>
                          </td>
                        )}
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
            )}
          </div>
        </>
      )}

      {/* Modal: Record Approved Entry (Manager/Admin) */}
      {showRecordModal && (
        <div style={styles.modalBackdrop}>
          <div style={styles.modal}>
            <div style={styles.modalHeader}>
              <h3 style={styles.modalTitle}>Record Approved Ledger Entry</h3>
              <button type="button" onClick={() => setShowRecordModal(false)} style={styles.iconBtn}>
                <X size={18} />
              </button>
            </div>
            <form onSubmit={handleCreateRecord} style={styles.form}>
              <div style={styles.formRow}>
                <div style={styles.field}>
                  <label style={styles.label}>Entry Type</label>
                  <select
                    value={recordForm.entryType}
                    onChange={(e) => {
                      const nextType = e.target.value;
                      setRecordForm({
                        ...recordForm,
                        entryType: nextType,
                        category: nextType === 'EXPENSE' ? EXPENSE_CATEGORIES[0] : INCOME_CATEGORIES[0],
                      });
                    }}
                    style={styles.input}
                  >
                    <option value="EXPENSE">Expense</option>
                    <option value="INCOME">Other Income</option>
                  </select>
                </div>
                <div style={styles.field}>
                  <label style={styles.label}>Category</label>
                  <select
                    value={recordForm.category}
                    onChange={(e) => setRecordForm({ ...recordForm, category: e.target.value })}
                    style={styles.input}
                  >
                    {(recordForm.entryType === 'EXPENSE' ? EXPENSE_CATEGORIES : INCOME_CATEGORIES).map((c) => (
                      <option key={c} value={c}>{c}</option>
                    ))}
                  </select>
                </div>
              </div>

              <div style={styles.field}>
                <label style={styles.label}>Title / Description</label>
                <input
                  type="text"
                  required
                  value={recordForm.title}
                  onChange={(e) => setRecordForm({ ...recordForm, title: e.target.value })}
                  placeholder="e.g., Monthly elevator servicing"
                  style={styles.input}
                />
              </div>

              <div style={styles.formRow}>
                <div style={styles.field}>
                  <label style={styles.label}>Amount ({CURRENCY})</label>
                  <input
                    type="number"
                    step="0.01"
                    min="0"
                    required
                    value={recordForm.amount}
                    onChange={(e) => setRecordForm({ ...recordForm, amount: e.target.value })}
                    style={styles.input}
                  />
                </div>
                <div style={styles.field}>
                  <label style={styles.label}>Entry Date</label>
                  <input
                    type="date"
                    required
                    value={recordForm.entryDate}
                    onChange={(e) => setRecordForm({ ...recordForm, entryDate: e.target.value })}
                    style={styles.input}
                  />
                </div>
              </div>

              <div style={styles.field}>
                <label style={styles.label}>Vendor / Source (Optional)</label>
                <input
                  type="text"
                  value={recordForm.vendorOrSource}
                  onChange={(e) => setRecordForm({ ...recordForm, vendorOrSource: e.target.value })}
                  placeholder="e.g., Otis Elevators Ltd."
                  style={styles.input}
                />
              </div>

              <div style={styles.field}>
                <label style={styles.label}>Notes / Voucher Ref (Optional)</label>
                <input
                  type="text"
                  value={recordForm.notes}
                  onChange={(e) => setRecordForm({ ...recordForm, notes: e.target.value })}
                  placeholder="e.g., Voucher #2026-88"
                  style={styles.input}
                />
              </div>

              <div style={styles.modalFooter}>
                <button type="button" onClick={() => setShowRecordModal(false)} style={styles.secondaryBtn}>
                  Cancel
                </button>
                <button type="submit" disabled={busy} style={styles.primaryBtn}>
                  {busy ? 'Saving...' : 'Save Approved Entry'}
                </button>
              </div>
            </form>
          </div>
        </div>
      )}

      {/* Modal: Update Reserve & Sinking Funds (Manager/Admin) */}
      {showReserveModal && (
        <div style={styles.modalBackdrop}>
          <div style={styles.modal}>
            <div style={styles.modalHeader}>
              <h3 style={styles.modalTitle}>Update Sinking & Reserve Funds</h3>
              <button type="button" onClick={() => setShowReserveModal(false)} style={styles.iconBtn}>
                <X size={18} />
              </button>
            </div>
            <form onSubmit={handleUpdateReserves} style={styles.form}>
              <div style={styles.field}>
                <label style={styles.label}>Sinking Fund Balance ({CURRENCY})</label>
                <input
                  type="number"
                  step="0.01"
                  min="0"
                  required
                  value={reserveForm.sinkingFundBalance}
                  onChange={(e) => setReserveForm({ ...reserveForm, sinkingFundBalance: e.target.value })}
                  style={styles.input}
                />
              </div>

              <div style={styles.field}>
                <label style={styles.label}>General Reserve Fund Balance ({CURRENCY})</label>
                <input
                  type="number"
                  step="0.01"
                  min="0"
                  required
                  value={reserveForm.reserveFundBalance}
                  onChange={(e) => setReserveForm({ ...reserveForm, reserveFundBalance: e.target.value })}
                  style={styles.input}
                />
              </div>

              <div style={styles.field}>
                <label style={styles.label}>Monthly Sinking Contribution ({CURRENCY})</label>
                <input
                  type="number"
                  step="0.01"
                  min="0"
                  required
                  value={reserveForm.monthlySinkingContribution}
                  onChange={(e) => setReserveForm({ ...reserveForm, monthlySinkingContribution: e.target.value })}
                  style={styles.input}
                />
              </div>

              <div style={styles.field}>
                <label style={styles.label}>Audit Notes (Optional)</label>
                <input
                  type="text"
                  value={reserveForm.notes}
                  onChange={(e) => setReserveForm({ ...reserveForm, notes: e.target.value })}
                  placeholder="e.g., Verified against bank statement"
                  style={styles.input}
                />
              </div>

              <div style={styles.modalFooter}>
                <button type="button" onClick={() => setShowReserveModal(false)} style={styles.secondaryBtn}>
                  Cancel
                </button>
                <button type="submit" disabled={busy} style={styles.primaryBtn}>
                  {busy ? 'Updating...' : 'Update Balances'}
                </button>
              </div>
            </form>
          </div>
        </div>
      )}
    </div>
  );
};

const styles = {
  page: {
    display: 'flex',
    flexDirection: 'column',
    gap: '20px',
  },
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
    letterSpacing: '0.08em',
    color: 'var(--brand-primary)',
    marginBottom: '4px',
  },
  title: {
    fontSize: '24px',
    fontWeight: 600,
    letterSpacing: '-0.02em',
    color: 'var(--text-primary)',
    margin: 0,
  },
  subtitle: {
    fontSize: '13.5px',
    color: 'var(--text-secondary)',
    marginTop: '4px',
  },
  headerActions: {
    display: 'flex',
    gap: '10px',
    flexWrap: 'wrap',
  },
  toolbar: {
    display: 'flex',
    justifyContent: 'space-between',
    alignItems: 'flex-end',
    gap: '16px',
    flexWrap: 'wrap',
    backgroundColor: 'var(--bg-surface)',
    border: '1px solid var(--border-hairline)',
    borderRadius: '10px',
    padding: '16px 20px',
  },
  filterGroup: {
    display: 'flex',
    alignItems: 'flex-end',
    gap: '14px',
    flexWrap: 'wrap',
  },
  managerActions: {
    display: 'flex',
    gap: '10px',
    flexWrap: 'wrap',
  },
  field: {
    display: 'flex',
    flexDirection: 'column',
    gap: '6px',
    flex: '0 0 auto',
  },
  label: {
    fontSize: '12px',
    fontWeight: 600,
    color: 'var(--text-secondary)',
  },
  input: {
    padding: '8px 12px',
    borderRadius: '8px',
    border: '1px solid var(--border-strong)',
    backgroundColor: 'var(--bg-surface)',
    color: 'var(--text-primary)',
    fontSize: '13.5px',
  },
  segmented: {
    display: 'inline-flex',
    border: '1px solid var(--border-strong)',
    borderRadius: '8px',
    overflow: 'hidden',
  },
  segBtn: {
    padding: '8px 14px',
    border: 'none',
    backgroundColor: 'var(--bg-surface)',
    color: 'var(--text-secondary)',
    fontSize: '13px',
    fontWeight: 500,
    cursor: 'pointer',
  },
  segBtnActive: {
    backgroundColor: 'var(--brand-primary)',
    color: '#FFFFFF',
    fontWeight: 600,
  },
  primaryBtn: {
    display: 'inline-flex',
    alignItems: 'center',
    gap: '6px',
    padding: '9px 14px',
    borderRadius: '8px',
    border: 'none',
    backgroundColor: 'var(--brand-primary)',
    color: '#FFFFFF',
    fontSize: '13px',
    fontWeight: 600,
    cursor: 'pointer',
  },
  secondaryBtn: {
    display: 'inline-flex',
    alignItems: 'center',
    gap: '6px',
    padding: '9px 14px',
    borderRadius: '8px',
    border: '1px solid var(--border-strong)',
    backgroundColor: 'var(--bg-surface)',
    color: 'var(--text-primary)',
    fontSize: '13px',
    fontWeight: 600,
    cursor: 'pointer',
  },
  kpiGrid: {
    display: 'grid',
    gridTemplateColumns: 'repeat(auto-fit, minmax(220px, 1fr))',
    gap: '16px',
  },
  kpiCard: {
    backgroundColor: 'var(--bg-surface)',
    border: '1px solid var(--border-hairline)',
    borderRadius: '10px',
    boxShadow: 'none',
    padding: '20px',
    display: 'flex',
    flexDirection: 'column',
    gap: '8px',
  },
  kpiTop: {
    display: 'flex',
    justifyContent: 'space-between',
    alignItems: 'center',
  },
  kpiLabel: {
    fontSize: '12.5px',
    fontWeight: 600,
    color: 'var(--text-secondary)',
  },
  kpiValue: {
    fontSize: '28px',
    fontWeight: 700,
    color: 'var(--text-primary)',
    letterSpacing: '-0.02em',
  },
  kpiMeta: {
    fontSize: '12px',
    color: 'var(--text-muted)',
  },
  card: {
    backgroundColor: 'var(--bg-surface)',
    border: '1px solid var(--border-hairline)',
    borderRadius: '10px',
    boxShadow: 'none',
    padding: '20px',
  },
  cardHeader: {
    display: 'flex',
    justifyContent: 'space-between',
    alignItems: 'flex-start',
    gap: '12px',
    flexWrap: 'wrap',
    marginBottom: '16px',
  },
  cardTitle: {
    fontSize: '16px',
    fontWeight: 600,
    letterSpacing: '-0.01em',
    color: 'var(--text-primary)',
    margin: 0,
  },
  cardSub: {
    fontSize: '13px',
    color: 'var(--text-secondary)',
    marginTop: '4px',
    marginBottom: '14px',
  },
  legend: {
    display: 'flex',
    gap: '14px',
    fontSize: '12.5px',
    color: 'var(--text-secondary)',
  },
  legendItem: {
    display: 'inline-flex',
    alignItems: 'center',
    gap: '6px',
  },
  legendDot: {
    width: '10px',
    height: '10px',
    borderRadius: '3px',
    display: 'inline-block',
  },
  chartWrap: {
    display: 'grid',
    gridTemplateColumns: 'repeat(auto-fit, minmax(64px, 1fr))',
    gap: '12px',
    alignItems: 'end',
    paddingTop: '12px',
    borderTop: '1px solid var(--border-hairline)',
  },
  chartCol: {
    display: 'flex',
    flexDirection: 'column',
    alignItems: 'center',
    gap: '6px',
  },
  barPair: {
    height: '140px',
    display: 'flex',
    alignItems: 'flex-end',
    gap: '5px',
    width: '100%',
    justifyContent: 'center',
    borderBottom: '1px solid var(--border-hairline)',
    paddingBottom: '4px',
  },
  bar: {
    width: '14px',
    borderRadius: '3px 3px 0 0',
    transition: 'height 0.2s ease',
  },
  chartLabel: {
    fontSize: '11.5px',
    fontWeight: 500,
    color: 'var(--text-secondary)',
    textAlign: 'center',
  },
  chartNet: {
    fontSize: '11px',
    color: 'var(--text-muted)',
  },
  twoCol: {
    display: 'grid',
    gridTemplateColumns: 'repeat(auto-fit, minmax(340px, 1fr))',
    gap: '16px',
  },
  catList: {
    display: 'flex',
    flexDirection: 'column',
    gap: '12px',
  },
  catRow: {
    display: 'flex',
    flexDirection: 'column',
    gap: '6px',
  },
  catRowTop: {
    display: 'flex',
    justifyContent: 'space-between',
    alignItems: 'center',
    gap: '8px',
  },
  progressTrack: {
    height: '6px',
    backgroundColor: 'var(--bg-subtle)',
    borderRadius: '999px',
    overflow: 'hidden',
  },
  progressFill: {
    height: '100%',
    borderRadius: '999px',
  },
  duesSummaryBox: {
    display: 'flex',
    justifyContent: 'space-between',
    gap: '14px',
    flexWrap: 'wrap',
    padding: '14px 16px',
    borderRadius: '8px',
    backgroundColor: 'var(--bg-subtle)',
    marginBottom: '14px',
  },
  personalDueBox: {
    borderLeft: '1px solid var(--border-strong)',
    paddingLeft: '14px',
  },
  duesMetricLabel: {
    fontSize: '11.5px',
    fontWeight: 600,
    color: 'var(--text-secondary)',
    textTransform: 'uppercase',
    letterSpacing: '0.04em',
  },
  duesMetricVal: {
    fontSize: '20px',
    fontWeight: 700,
    color: '#B45309',
    marginTop: '2px',
  },
  duesMetricSub: {
    fontSize: '12px',
    color: 'var(--text-muted)',
  },
  tableWrap: {
    overflowX: 'auto',
  },
  table: {
    width: '100%',
    borderCollapse: 'collapse',
  },
  th: {
    textAlign: 'left',
    fontSize: '12px',
    fontWeight: 500,
    letterSpacing: '0.04em',
    textTransform: 'uppercase',
    color: 'var(--text-muted)',
    padding: '8px 10px',
  },
  td: {
    padding: '10px',
    borderTop: '1px solid var(--border-hairline)',
    fontSize: '14px',
    color: 'var(--text-primary)',
    verticalAlign: 'top',
  },
  pill: {
    display: 'inline-block',
    fontSize: '11px',
    fontWeight: 700,
    padding: '2px 8px',
    borderRadius: '999px',
  },
  iconBtn: {
    padding: '6px',
    border: 'none',
    background: 'transparent',
    color: 'var(--text-secondary)',
    cursor: 'pointer',
    borderRadius: '6px',
  },
  emptyCard: {
    backgroundColor: 'var(--bg-surface)',
    border: '1px solid var(--border-hairline)',
    borderRadius: '10px',
    padding: '32px',
    textAlign: 'center',
    color: 'var(--text-muted)',
    fontSize: '14px',
  },
  emptyInline: {
    padding: '18px 0',
    textAlign: 'center',
    color: 'var(--text-muted)',
    fontSize: '13.5px',
  },
  errorBanner: {
    padding: '12px 16px',
    borderRadius: '8px',
    backgroundColor: '#FEF2F2',
    border: '1px solid #FECACA',
    color: '#B91C1C',
    fontSize: '13.5px',
  },
  successBanner: {
    padding: '12px 16px',
    borderRadius: '8px',
    backgroundColor: '#F0FDF4',
    border: '1px solid #BBF7D0',
    color: '#15803D',
    fontSize: '13.5px',
  },
  modalBackdrop: {
    position: 'fixed',
    inset: 0,
    backgroundColor: 'rgba(15, 23, 42, 0.45)',
    display: 'flex',
    alignItems: 'center',
    justifyContent: 'center',
    zIndex: 200,
    padding: '16px',
  },
  modal: {
    width: '100%',
    maxWidth: '480px',
    backgroundColor: 'var(--bg-surface)',
    borderRadius: '12px',
    border: '1px solid var(--border-hairline)',
    padding: '20px',
  },
  modalHeader: {
    display: 'flex',
    justifyContent: 'space-between',
    alignItems: 'center',
    marginBottom: '16px',
  },
  modalTitle: {
    fontSize: '16px',
    fontWeight: 600,
    margin: 0,
    color: 'var(--text-primary)',
  },
  form: {
    display: 'flex',
    flexDirection: 'column',
    gap: '12px',
  },
  formRow: {
    display: 'grid',
    gridTemplateColumns: '1fr 1fr',
    gap: '12px',
  },
  modalFooter: {
    display: 'flex',
    justifyContent: 'flex-end',
    gap: '10px',
    marginTop: '8px',
  },
};

export default FinancialTransparency;
