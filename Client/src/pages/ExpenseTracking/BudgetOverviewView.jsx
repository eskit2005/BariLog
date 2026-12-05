import React from 'react';
import {
  AlertTriangle,
  CheckCircle2,
  TrendingDown,
  Wallet,
  PieChart,
  AlertCircle,
} from 'lucide-react';

const CURRENCY = '৳';

const money = (value) =>
  `${CURRENCY} ${Number(value || 0).toLocaleString('en-US', {
    minimumFractionDigits: 2,
    maximumFractionDigits: 2,
  })}`;

export const BudgetOverviewView = ({ overview, loading }) => {
  if (loading && !overview) {
    return (
      <div style={styles.emptyCard}>
        Loading budget allocation and expenditure monitoring...
      </div>
    );
  }

  if (!overview) {
    return (
      <div style={styles.emptyCard}>
        Select an authorized building to view budget allocations and expenses.
      </div>
    );
  }

  const isAnnual = overview.periodType === 'ANNUAL';
  const categories = overview.categorySummaries || [];
  const monthlySummaries = overview.monthlySummaries || [];
  const maxMonthSpend = Math.max(
    1,
    ...monthlySummaries.map((m) => Number(m.totalExpenditure || 0))
  );

  const overCount = Number(overview.overBudgetCategoriesCount || 0);
  const missingCount = Number(overview.missingAllocationCategoriesCount || 0);
  const hasWarnings = Boolean(overview.hasWarnings) || overCount > 0 || missingCount > 0;

  return (
    <div style={styles.stack}>
      {/* Active Period Banner */}
      <div style={styles.periodBanner}>
        <div>
          <div style={styles.periodEyebrow}>
            {isAnnual ? 'ANNUAL BUDGET MONITORING' : 'MONTHLY BUDGET MONITORING'}
          </div>
          <div style={styles.periodHeading}>
            {overview.buildingName} — {overview.periodLabel}
          </div>
        </div>
        <div style={styles.periodNote}>
          {isAnnual
            ? 'Comparing annual allocations against persisted expenses across the full year.'
            : 'Comparing monthly allocations against persisted expenses within this month.'}
        </div>
      </div>

      {/* Category-Driven Overall Warning Summary */}
      {hasWarnings && (
        <div style={styles.warningBanner}>
          <AlertTriangle size={20} color="#B91C1C" style={{ flexShrink: 0, marginTop: '2px' }} />
          <div style={{ flex: 1 }}>
            <div style={styles.warningTitle}>Budget Attention Required ({overview.periodLabel})</div>
            <div style={styles.warningDetails}>
              {overCount > 0 && (
                <span style={styles.warningChipDanger}>
                  {overCount} {overCount === 1 ? 'category' : 'categories'} over budget
                  {Number(overview.totalAllocatedOverspending || 0) > 0
                    ? ` (Allocated overspending: ${money(overview.totalAllocatedOverspending)})`
                    : ''}
                </span>
              )}
              {missingCount > 0 && (
                <span style={styles.warningChipAmber}>
                  {missingCount} {missingCount === 1 ? 'category' : 'categories'} with{' '}
                  {isAnnual ? 'no annual allocation' : 'no monthly allocation'}
                </span>
              )}
            </div>
          </div>
        </div>
      )}

      {/* Aggregate KPI Cards */}
      <div style={styles.kpiGrid}>
        <div style={styles.kpiCard}>
          <div style={styles.kpiTop}>
            <span style={styles.kpiLabel}>
              Total Allocated ({isAnnual ? 'Annual' : 'Monthly'})
            </span>
            <Wallet size={18} color="var(--brand-primary)" />
          </div>
          <div className="tabular-nums" style={styles.kpiValue}>
            {money(overview.totalAllocatedBudget)}
          </div>
          <div style={styles.kpiMeta}>Period: {overview.periodLabel}</div>
        </div>

        <div style={styles.kpiCard}>
          <div style={styles.kpiTop}>
            <span style={styles.kpiLabel}>Actual Expenditure</span>
            <TrendingDown size={18} color="#B45309" />
          </div>
          <div className="tabular-nums" style={styles.kpiValue}>
            {money(overview.totalActualExpenditure)}
          </div>
          <div style={styles.kpiMeta}>Sum of persisted expense records</div>
        </div>

        <div style={styles.kpiCard}>
          <div style={styles.kpiTop}>
            <span style={styles.kpiLabel}>Total Remaining Budget</span>
            {Number(overview.totalRemainingBudget || 0) >= 0 && !hasWarnings ? (
              <CheckCircle2 size={18} color="#15803D" />
            ) : (
              <AlertCircle
                size={18}
                color={Number(overview.totalRemainingBudget || 0) < 0 ? '#B91C1C' : '#B45309'}
              />
            )}
          </div>
          <div
            className="tabular-nums"
            style={{
              ...styles.kpiValue,
              color:
                Number(overview.totalRemainingBudget || 0) < 0
                  ? 'var(--status-vacant-text)'
                  : 'var(--text-primary)',
            }}
          >
            {money(overview.totalRemainingBudget)}
          </div>
          <div style={styles.kpiMeta}>
            {hasWarnings
              ? `${overCount} over-budget, ${missingCount} unallocated`
              : 'All categories within allocated budget'}
          </div>
        </div>

        <div style={styles.kpiCard}>
          <div style={styles.kpiTop}>
            <span style={styles.kpiLabel}>Aggregate Utilization</span>
            <PieChart size={18} color="var(--brand-primary)" />
          </div>
          <div className="tabular-nums" style={styles.kpiValue}>
            {overview.overallUtilizationPercent == null
              ? 'N/A'
              : `${Number(overview.overallUtilizationPercent).toFixed(1)}%`}
          </div>
          <div style={styles.kpiMeta}>
            {overview.overallUtilizationPercent == null
              ? 'No positive period allocation total'
              : 'Actual expenditure vs. total allocated'}
          </div>
        </div>
      </div>

      {/* Category-Wise Budget vs. Actual Breakdown */}
      <div style={styles.card}>
        <div style={styles.cardHeader}>
          <div>
            <h2 style={styles.cardTitle}>Category-Wise Budget & Variance ({overview.periodLabel})</h2>
            <p style={styles.cardSub}>
              Each category is evaluated strictly against its{' '}
              {isAnnual ? 'annual' : 'monthly'} allocation.
            </p>
          </div>
        </div>

        {categories.length === 0 ? (
          <div style={styles.emptyInline}>
            No budget allocations or expenses recorded for {overview.periodLabel}.
          </div>
        ) : (
          <div style={styles.catList}>
            {categories.map((cat) => {
              const isOver = cat.warningType === 'OVER_BUDGET';
              const isMissing =
                cat.warningType === 'NO_MONTHLY_ALLOCATION' ||
                cat.warningType === 'NO_ANNUAL_ALLOCATION';
              const isNear = cat.warningType === 'NEAR_LIMIT';

              const badgeStyle = isOver
                ? styles.badgeDanger
                : isMissing || isNear
                  ? styles.badgeAmber
                  : styles.badgeOk;

              const barColor = isOver
                ? '#DC2626'
                : isNear
                  ? '#D97706'
                  : '#0D9488';

              const barWidth =
                !cat.hasAllocation || cat.utilizationPercent == null
                  ? 0
                  : Math.min(100, Number(cat.utilizationPercent));

              return (
                <div
                  key={cat.categoryId}
                  style={{
                    ...styles.catRow,
                    borderColor: isOver
                      ? 'var(--status-vacant-border)'
                      : isMissing
                        ? 'var(--status-pending-border)'
                        : 'var(--border-hairline)',
                    backgroundColor: isOver
                      ? '#FFFDFD'
                      : isMissing
                        ? '#FFFDF7'
                        : 'var(--bg-surface)',
                  }}
                >
                  <div style={styles.catHeader}>
                    <div style={{ display: 'flex', alignItems: 'center', gap: '8px', flexWrap: 'wrap' }}>
                      <span style={styles.catName}>{cat.categoryName}</span>
                      {!cat.categoryActive && (
                        <span style={styles.inactiveTag}>Inactive</span>
                      )}
                      <span style={{ ...styles.statusPill, ...badgeStyle }}>
                        {isOver
                          ? `Over Budget (+${money(cat.overspendingAmount)})`
                          : cat.warningMessage}
                      </span>
                    </div>

                    <div className="tabular-nums" style={styles.catUtil}>
                      {cat.utilizationPercent == null
                        ? 'Utilization: N/A'
                        : `${Number(cat.utilizationPercent).toFixed(1)}% utilized`}
                    </div>
                  </div>

                  <div style={styles.metricsRow}>
                    <div>
                      <span style={styles.metricLabel}>Allocated: </span>
                      <strong className="tabular-nums" style={styles.metricVal}>
                        {cat.hasAllocation ? money(cat.allocatedAmount) : 'No allocation'}
                      </strong>
                    </div>
                    <div>
                      <span style={styles.metricLabel}>Actual: </span>
                      <strong className="tabular-nums" style={styles.metricVal}>
                        {money(cat.actualExpenditure)}
                      </strong>
                    </div>
                    <div>
                      <span style={styles.metricLabel}>Remaining: </span>
                      <strong
                        className="tabular-nums"
                        style={{
                          ...styles.metricVal,
                          color: !cat.hasAllocation
                            ? 'var(--text-muted)'
                            : Number(cat.remainingBudget) < 0
                              ? 'var(--status-vacant-text)'
                              : 'var(--status-occupied-text)',
                        }}
                      >
                        {!cat.hasAllocation || cat.remainingBudget == null
                          ? 'N/A'
                          : money(cat.remainingBudget)}
                      </strong>
                    </div>
                    {isOver && (
                      <div>
                        <span style={styles.metricLabel}>Overspending: </span>
                        <strong className="tabular-nums" style={{ ...styles.metricVal, color: '#B91C1C' }}>
                          {money(cat.overspendingAmount)}
                        </strong>
                      </div>
                    )}
                  </div>

                  {cat.hasAllocation && Number(cat.allocatedAmount) > 0 && (
                    <div style={styles.progressTrack}>
                      <div
                        style={{
                          ...styles.progressFill,
                          width: `${barWidth}%`,
                          backgroundColor: barColor,
                        }}
                      />
                    </div>
                  )}
                </div>
              );
            })}
          </div>
        )}
      </div>

      {/* Monthly / Annual Expenditure Summary */}
      <div style={styles.card}>
        <div style={styles.cardHeader}>
          <div>
            <h2 style={styles.cardTitle}>
              {isAnnual
                ? `${overview.budgetYear} Monthly Expenditure Summary`
                : `${overview.periodLabel} Expenditure Summary`}
            </h2>
            <p style={styles.cardSub}>
              Persisted operational expenses grouped by month.
            </p>
          </div>
        </div>

        {isAnnual ? (
          <div style={styles.chartWrap}>
            {monthlySummaries.map((pt) => {
              const pct = Math.round((Number(pt.totalExpenditure || 0) / maxMonthSpend) * 100);
              return (
                <div key={pt.monthKey} style={styles.chartCol}>
                  <div style={styles.barWrap}>
                    <div
                      title={`${pt.label}: ${money(pt.totalExpenditure)} (${pt.expenseCount} entries)`}
                      style={{
                        ...styles.bar,
                        height: `${Math.max(pct, Number(pt.totalExpenditure) > 0 ? 6 : 0)}%`,
                      }}
                    />
                  </div>
                  <div style={styles.chartLabel}>{pt.label.slice(0, 3)}</div>
                  <div className="tabular-nums" style={styles.chartVal}>
                    {Number(pt.totalExpenditure || 0).toLocaleString('en-US', {
                      maximumFractionDigits: 0,
                    })}
                  </div>
                </div>
              );
            })}
          </div>
        ) : (
          <div style={styles.singleMonthRow}>
            {monthlySummaries.map((pt) => (
              <div key={pt.monthKey} style={styles.singleMonthStat}>
                <span style={{ color: 'var(--text-secondary)', fontSize: '13.5px' }}>
                  {pt.label} — {pt.expenseCount} recorded {pt.expenseCount === 1 ? 'expense' : 'expenses'}
                </span>
                <strong className="tabular-nums" style={{ fontSize: '16px' }}>
                  {money(pt.totalExpenditure)}
                </strong>
              </div>
            ))}
          </div>
        )}
      </div>
    </div>
  );
};

const styles = {
  stack: {
    display: 'flex',
    flexDirection: 'column',
    gap: '20px',
  },
  emptyCard: {
    backgroundColor: 'var(--bg-surface)',
    border: '1px solid var(--border-hairline)',
    borderRadius: '10px',
    padding: '32px',
    textAlign: 'center',
    color: 'var(--text-secondary)',
    fontSize: '14px',
  },
  periodBanner: {
    backgroundColor: 'var(--bg-surface)',
    border: '1px solid var(--border-hairline)',
    borderRadius: '10px',
    padding: '14px 18px',
    display: 'flex',
    justifyContent: 'space-between',
    alignItems: 'center',
    flexWrap: 'wrap',
    gap: '12px',
  },
  periodEyebrow: {
    fontSize: '11px',
    fontWeight: 700,
    letterSpacing: '0.06em',
    color: 'var(--brand-primary)',
  },
  periodHeading: {
    fontSize: '16px',
    fontWeight: 700,
    color: 'var(--text-primary)',
    marginTop: '2px',
  },
  periodNote: {
    fontSize: '12.5px',
    color: 'var(--text-secondary)',
  },
  warningBanner: {
    display: 'flex',
    alignItems: 'flex-start',
    gap: '12px',
    padding: '14px 18px',
    borderRadius: '10px',
    backgroundColor: 'var(--status-vacant-bg)',
    border: '1px solid var(--status-vacant-border)',
  },
  warningTitle: {
    fontSize: '14px',
    fontWeight: 700,
    color: '#991B1B',
  },
  warningDetails: {
    display: 'flex',
    flexWrap: 'wrap',
    gap: '8px',
    marginTop: '6px',
  },
  warningChipDanger: {
    fontSize: '12px',
    fontWeight: 600,
    padding: '3px 10px',
    borderRadius: '999px',
    backgroundColor: '#FEE2E2',
    color: '#991B1B',
    border: '1px solid #FECACA',
  },
  warningChipAmber: {
    fontSize: '12px',
    fontWeight: 600,
    padding: '3px 10px',
    borderRadius: '999px',
    backgroundColor: '#FFFBEB',
    color: '#B45309',
    border: '1px solid #FDE68A',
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
    padding: '18px 20px',
    display: 'flex',
    flexDirection: 'column',
    gap: '6px',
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
    fontSize: '24px',
    fontWeight: 700,
    color: 'var(--text-primary)',
    marginTop: '4px',
  },
  kpiMeta: {
    fontSize: '12px',
    color: 'var(--text-muted)',
  },
  card: {
    backgroundColor: 'var(--bg-surface)',
    border: '1px solid var(--border-hairline)',
    borderRadius: '10px',
    padding: '20px',
  },
  cardHeader: {
    display: 'flex',
    justifyContent: 'space-between',
    alignItems: 'flex-start',
    marginBottom: '16px',
  },
  cardTitle: {
    fontSize: '16px',
    fontWeight: 700,
    color: 'var(--text-primary)',
  },
  cardSub: {
    fontSize: '12.5px',
    color: 'var(--text-secondary)',
    marginTop: '2px',
  },
  emptyInline: {
    padding: '20px',
    textAlign: 'center',
    color: 'var(--text-muted)',
    fontSize: '13.5px',
    backgroundColor: 'var(--bg-canvas)',
    borderRadius: '8px',
  },
  catList: {
    display: 'flex',
    flexDirection: 'column',
    gap: '12px',
  },
  catRow: {
    border: '1px solid var(--border-hairline)',
    borderRadius: '8px',
    padding: '14px 16px',
    display: 'flex',
    flexDirection: 'column',
    gap: '10px',
  },
  catHeader: {
    display: 'flex',
    justifyContent: 'space-between',
    alignItems: 'center',
    gap: '12px',
    flexWrap: 'wrap',
  },
  catName: {
    fontSize: '14.5px',
    fontWeight: 600,
    color: 'var(--text-primary)',
  },
  inactiveTag: {
    fontSize: '11px',
    fontWeight: 600,
    padding: '2px 7px',
    borderRadius: '999px',
    backgroundColor: 'var(--bg-subtle)',
    color: 'var(--text-muted)',
  },
  statusPill: {
    fontSize: '11.5px',
    fontWeight: 600,
    padding: '2px 9px',
    borderRadius: '999px',
  },
  badgeDanger: {
    backgroundColor: 'var(--status-vacant-bg)',
    color: 'var(--status-vacant-text)',
    border: '1px solid var(--status-vacant-border)',
  },
  badgeAmber: {
    backgroundColor: 'var(--status-pending-bg)',
    color: 'var(--status-pending-text)',
    border: '1px solid var(--status-pending-border)',
  },
  badgeOk: {
    backgroundColor: 'var(--status-occupied-bg)',
    color: 'var(--status-occupied-text)',
    border: '1px solid var(--status-occupied-border)',
  },
  catUtil: {
    fontSize: '12.5px',
    fontWeight: 600,
    color: 'var(--text-secondary)',
  },
  metricsRow: {
    display: 'flex',
    flexWrap: 'wrap',
    gap: '20px',
    fontSize: '13px',
  },
  metricLabel: {
    color: 'var(--text-secondary)',
  },
  metricVal: {
    color: 'var(--text-primary)',
  },
  progressTrack: {
    height: '8px',
    borderRadius: '999px',
    backgroundColor: 'var(--bg-subtle)',
    overflow: 'hidden',
  },
  progressFill: {
    height: '100%',
    borderRadius: '999px',
    transition: 'width 0.2s ease',
  },
  chartWrap: {
    display: 'grid',
    gridTemplateColumns: 'repeat(12, 1fr)',
    gap: '8px',
    alignItems: 'end',
    paddingTop: '12px',
  },
  chartCol: {
    display: 'flex',
    flexDirection: 'column',
    alignItems: 'center',
    gap: '6px',
  },
  barWrap: {
    width: '100%',
    height: '120px',
    display: 'flex',
    alignItems: 'flex-end',
    justifyContent: 'center',
    backgroundColor: 'var(--bg-canvas)',
    borderRadius: '6px',
    padding: '4px',
  },
  bar: {
    width: '70%',
    backgroundColor: 'var(--brand-primary)',
    borderRadius: '4px 4px 0 0',
    transition: 'height 0.2s ease',
  },
  chartLabel: {
    fontSize: '11.5px',
    fontWeight: 600,
    color: 'var(--text-secondary)',
  },
  chartVal: {
    fontSize: '11px',
    color: 'var(--text-muted)',
  },
  singleMonthRow: {
    padding: '12px 16px',
    borderRadius: '8px',
    backgroundColor: 'var(--bg-canvas)',
    border: '1px solid var(--border-hairline)',
  },
  singleMonthStat: {
    display: 'flex',
    justifyContent: 'space-between',
    alignItems: 'center',
  },
};

export default BudgetOverviewView;
