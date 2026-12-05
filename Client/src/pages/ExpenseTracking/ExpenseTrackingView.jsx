import React, { useCallback, useContext, useEffect, useState } from 'react';
import { useOutletContext } from 'react-router-dom';
import {
  Plus,
  Edit3,
  Trash2,
  ShieldAlert,
  Wallet,
  Receipt,
  Tags,
  BarChart3,
  Power,
} from 'lucide-react';
import { AuthContext } from '../../context/AuthContext';
import {
  getBudgetCategories,
  createBudgetCategory,
  updateBudgetCategory,
  setBudgetCategoryActive,
  deleteBudgetCategory,
  getBudgetAllocations,
  createBudgetAllocation,
  updateBudgetAllocation,
  getExpenses,
  getBudgetOverview,
} from '../../services/api';
import BudgetOverviewView from './BudgetOverviewView';
import ExpenseEntryModal from './ExpenseEntryModal';

const CURRENCY = '৳';

const money = (value) =>
  `${CURRENCY} ${Number(value || 0).toLocaleString('en-US', {
    minimumFractionDigits: 2,
    maximumFractionDigits: 2,
  })}`;

const currentYearMonth = () => {
  const d = new Date();
  return {
    year: d.getFullYear(),
    month: d.getMonth() + 1,
    monthInput: `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}`,
  };
};

export const ExpenseTrackingView = () => {
  const { user } = useContext(AuthContext);
  const { selectedBuildingId, buildings } = useOutletContext();
  const isManager = user?.role === 'MANAGER' || user?.role === 'ADMIN';

  const activeBuildingId = selectedBuildingId || buildings?.[0]?.id || null;
  const currentBuilding = buildings?.find((b) => Number(b.id) === Number(activeBuildingId));

  const initialDate = currentYearMonth();
  const [tab, setTab] = useState('OVERVIEW');
  const [period, setPeriod] = useState('MONTHLY');
  const [monthInput, setMonthInput] = useState(initialDate.monthInput);
  const [year, setYear] = useState(initialDate.year);

  const [categories, setCategories] = useState([]);
  const [allocations, setAllocations] = useState([]);
  const [expenses, setExpenses] = useState([]);
  const [overview, setOverview] = useState(null);
  const [expenseCategoryFilter, setExpenseCategoryFilter] = useState('');

  const [loading, setLoading] = useState(false);
  const [error, setError] = useState('');
  const [success, setSuccess] = useState('');

  // Expense modal state
  const [expenseModalOpen, setExpenseModalOpen] = useState(false);
  const [editingExpense, setEditingExpense] = useState(null);

  // Allocation form state
  const [allocForm, setAllocForm] = useState({
    categoryId: '',
    allocatedAmount: '',
    notes: '',
  });
  const [editingAllocId, setEditingAllocId] = useState(null);
  const [allocSaving, setAllocSaving] = useState(false);

  // Category form state
  const [catForm, setCatForm] = useState({ name: '', description: '' });
  const [editingCatId, setEditingCatId] = useState(null);
  const [catSaving, setCatSaving] = useState(false);

  const parsedMonth = Number(monthInput.split('-')[1] || initialDate.month);
  const parsedYear = Number(monthInput.split('-')[0] || initialDate.year);
  const effectiveYear = period === 'MONTHLY' ? parsedYear : Number(year);
  const effectiveMonth = period === 'MONTHLY' ? parsedMonth : undefined;

  const loadAll = useCallback(async () => {
    if (!activeBuildingId || !isManager) return;
    setLoading(true);
    setError('');
    try {
      const [catList, allocList, expList, overviewData] = await Promise.all([
        getBudgetCategories(activeBuildingId, true),
        getBudgetAllocations({
          buildingId: activeBuildingId,
          period,
          year: effectiveYear,
          month: effectiveMonth,
        }),
        getExpenses({
          buildingId: activeBuildingId,
          period,
          year: effectiveYear,
          month: effectiveMonth,
          categoryId: expenseCategoryFilter || undefined,
        }),
        getBudgetOverview({
          buildingId: activeBuildingId,
          period,
          year: effectiveYear,
          month: effectiveMonth,
        }),
      ]);
      setCategories(Array.isArray(catList) ? catList : []);
      setAllocations(Array.isArray(allocList) ? allocList : []);
      setExpenses(Array.isArray(expList) ? expList : []);
      setOverview(overviewData || null);
    } catch (err) {
      setError(err.message || 'Could not load expense and budget data.');
    } finally {
      setLoading(false);
    }
  }, [activeBuildingId, isManager, period, effectiveYear, effectiveMonth, expenseCategoryFilter]);

  useEffect(() => {
    loadAll();
  }, [loadAll]);

  if (!isManager) {
    return (
      <div style={styles.restrictedCard}>
        <ShieldAlert size={28} color="var(--status-vacant-text)" />
        <h2 style={{ fontSize: '18px', fontWeight: 700, marginTop: '10px' }}>
          Access Restricted
        </h2>
        <p style={{ fontSize: '13.5px', color: 'var(--text-secondary)', marginTop: '6px' }}>
          Only Building Managers and System Administrators can access Expense and Budget Tracking.
        </p>
      </div>
    );
  }

  const handleSaveAllocation = async (e) => {
    e.preventDefault();
    setError('');
    setSuccess('');

    const amt = Number(allocForm.allocatedAmount);
    if (!Number.isFinite(amt) || amt < 0) {
      setError('Allocated budget amount must be zero or greater.');
      return;
    }
    if (!editingAllocId && !allocForm.categoryId) {
      setError('Please select an active category for this budget allocation.');
      return;
    }

    setAllocSaving(true);
    try {
      if (editingAllocId) {
        await updateBudgetAllocation(editingAllocId, {
          allocatedAmount: amt,
          notes: allocForm.notes.trim() || null,
        });
        setSuccess('Budget allocation updated.');
      } else {
        await createBudgetAllocation({
          buildingId: Number(activeBuildingId),
          categoryId: Number(allocForm.categoryId),
          periodType: period,
          budgetYear: effectiveYear,
          budgetMonth: period === 'MONTHLY' ? effectiveMonth : null,
          allocatedAmount: amt,
          notes: allocForm.notes.trim() || null,
        });
        setSuccess('Budget allocation created.');
      }
      setEditingAllocId(null);
      setAllocForm({ categoryId: '', allocatedAmount: '', notes: '' });
      await loadAll();
    } catch (err) {
      setError(err.message || 'Could not save budget allocation.');
    } finally {
      setAllocSaving(false);
    }
  };

  const handleStartEditAlloc = (alloc) => {
    setEditingAllocId(alloc.id);
    setAllocForm({
      categoryId: String(alloc.categoryId),
      allocatedAmount: String(alloc.allocatedAmount),
      notes: alloc.notes || '',
    });
    setError('');
    setSuccess('');
  };

  const handleSaveCategory = async (e) => {
    e.preventDefault();
    setError('');
    setSuccess('');
    if (!catForm.name.trim()) {
      setError('Category name is required.');
      return;
    }
    setCatSaving(true);
    try {
      if (editingCatId) {
        await updateBudgetCategory(editingCatId, {
          name: catForm.name.trim(),
          description: catForm.description.trim() || null,
        });
        setSuccess('Custom category updated.');
      } else {
        await createBudgetCategory({
          buildingId: Number(activeBuildingId),
          name: catForm.name.trim(),
          description: catForm.description.trim() || null,
        });
        setSuccess('Custom category created.');
      }
      setEditingCatId(null);
      setCatForm({ name: '', description: '' });
      await loadAll();
    } catch (err) {
      setError(err.message || 'Could not save budget category.');
    } finally {
      setCatSaving(false);
    }
  };

  const handleToggleCategoryActive = async (cat) => {
    setError('');
    setSuccess('');
    try {
      await setBudgetCategoryActive(cat.id, !cat.isActive);
      setSuccess(
        `Category '${cat.name}' ${!cat.isActive ? 'activated' : 'deactivated'}.`
      );
      await loadAll();
    } catch (err) {
      setError(err.message || 'Could not update category status.');
    }
  };

  const handleDeleteCategory = async (cat) => {
    setError('');
    setSuccess('');
    try {
      await deleteBudgetCategory(cat.id);
      setSuccess(`Custom category '${cat.name}' deleted.`);
      await loadAll();
    } catch (err) {
      setError(err.message || 'Could not delete category.');
    }
  };

  const activeCategories = categories.filter((c) => c.isActive);

  return (
    <div style={styles.page}>
      {/* Page Header */}
      <div style={styles.header}>
        <div>
          <div style={styles.eyebrow}>FEATURE 07 · EXPENSE & BUDGET TRACKING</div>
          <h1 style={styles.title}>Operational Expenses & Budgets</h1>
          <p style={styles.subtitle}>
            Manage operational categories, monthly/annual budget allocations, and recorded expenses for{' '}
            <strong>{currentBuilding ? currentBuilding.name : 'your selected building'}</strong>.
          </p>
        </div>

        {activeBuildingId && (
          <button
            type="button"
            onClick={() => {
              setEditingExpense(null);
              setExpenseModalOpen(true);
            }}
            style={styles.primaryBtn}
          >
            <Plus size={16} />
            <span>Record Expense</span>
          </button>
        )}
      </div>

      {/* Period Filter Toolbar */}
      <div style={styles.toolbar}>
        <div style={styles.filterGroup}>
          <div style={styles.field}>
            <label style={styles.label}>Budget Period</label>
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
                value={monthInput}
                onChange={(e) => setMonthInput(e.target.value)}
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

        {/* Navigation Tabs */}
        <div style={styles.tabGroup}>
          {[
            { id: 'OVERVIEW', label: 'Budget Overview', icon: BarChart3 },
            { id: 'EXPENSES', label: `Expenses (${expenses.length})`, icon: Receipt },
            { id: 'ALLOCATIONS', label: `Allocations (${allocations.length})`, icon: Wallet },
            { id: 'CATEGORIES', label: `Categories (${categories.length})`, icon: Tags },
          ].map((item) => {
            const Icon = item.icon;
            const active = tab === item.id;
            return (
              <button
                key={item.id}
                type="button"
                onClick={() => setTab(item.id)}
                style={{
                  ...styles.tabBtn,
                  ...(active ? styles.tabBtnActive : {}),
                }}
              >
                <Icon size={15} />
                <span>{item.label}</span>
              </button>
            );
          })}
        </div>
      </div>

      {error && <div style={styles.errorBanner}>{error}</div>}
      {success && <div style={styles.successBanner}>{success}</div>}

      {!activeBuildingId ? (
        <div style={styles.emptyCard}>
          No accessible building found. Create or select a managed building from the header.
        </div>
      ) : (
        <>
          {tab === 'OVERVIEW' && (
            <BudgetOverviewView overview={overview} loading={loading} />
          )}

          {tab === 'EXPENSES' && (
            <div style={styles.card}>
              <div style={styles.cardHeaderRow}>
                <div>
                  <h2 style={styles.cardTitle}>
                    Recorded Operational Expenses ({overview?.periodLabel || effectiveYear})
                  </h2>
                  <p style={styles.cardSub}>
                    Persisted expenses within the selected {period === 'ANNUAL' ? 'year' : 'month'}.
                  </p>
                </div>
                <div style={styles.field}>
                  <select
                    value={expenseCategoryFilter}
                    onChange={(e) => setExpenseCategoryFilter(e.target.value)}
                    style={styles.input}
                  >
                    <option value="">All Categories</option>
                    {categories.map((c) => (
                      <option key={c.id} value={c.id}>
                        {c.name}{!c.isActive ? ' (Inactive)' : ''}
                      </option>
                    ))}
                  </select>
                </div>
              </div>

              {expenses.length === 0 ? (
                <div style={styles.emptyInline}>
                  No operational expenses recorded for this period.
                </div>
              ) : (
                <div style={styles.tableWrap}>
                  <table style={styles.table}>
                    <thead>
                      <tr>
                        <th style={styles.th}>Date</th>
                        <th style={styles.th}>Category</th>
                        <th style={styles.th}>Description</th>
                        <th style={styles.th}>Vendor</th>
                        <th style={styles.th}>Voucher</th>
                        <th style={{ ...styles.th, textAlign: 'right' }}>Amount</th>
                        <th style={{ ...styles.th, textAlign: 'right' }}>Action</th>
                      </tr>
                    </thead>
                    <tbody>
                      {expenses.map((exp) => (
                        <tr key={exp.id} style={styles.tr}>
                          <td className="tabular-nums" style={styles.td}>
                            {exp.expenseDate}
                          </td>
                          <td style={styles.td}>
                            <span style={styles.catBadge}>{exp.categoryName}</span>
                            {!exp.categoryActive && (
                              <span style={styles.inactiveMini}>Inactive</span>
                            )}
                          </td>
                          <td style={styles.td}>
                            <div style={{ fontWeight: 500 }}>{exp.description}</div>
                            {exp.notes && (
                              <div style={{ fontSize: '12px', color: 'var(--text-muted)' }}>
                                {exp.notes}
                              </div>
                            )}
                          </td>
                          <td style={styles.td}>
                            <div>{exp.vendorName || '—'}</div>
                            {exp.vendorContact && (
                              <div style={{ fontSize: '12px', color: 'var(--text-muted)' }}>
                                {exp.vendorContact}
                              </div>
                            )}
                          </td>
                          <td style={styles.td}>
                            <div className="tabular-nums">{exp.voucherNumber || '—'}</div>
                            {exp.voucherDate && (
                              <div style={{ fontSize: '12px', color: 'var(--text-muted)' }}>
                                {exp.voucherDate}
                              </div>
                            )}
                          </td>
                          <td className="tabular-nums" style={{ ...styles.td, textAlign: 'right', fontWeight: 600 }}>
                            {money(exp.amount)}
                          </td>
                          <td style={{ ...styles.td, textAlign: 'right' }}>
                            <button
                              type="button"
                              onClick={() => {
                                setEditingExpense(exp);
                                setExpenseModalOpen(true);
                              }}
                              style={styles.iconActionBtn}
                              title="Edit expense"
                            >
                              <Edit3 size={14} />
                              <span>Edit</span>
                            </button>
                          </td>
                        </tr>
                      ))}
                    </tbody>
                  </table>
                </div>
              )}
            </div>
          )}

          {tab === 'ALLOCATIONS' && (
            <div style={styles.twoCol}>
              {/* Allocation Form */}
              <div style={styles.card}>
                <h2 style={styles.cardTitle}>
                  {editingAllocId ? 'Update Budget Allocation' : `Create ${period === 'ANNUAL' ? 'Annual' : 'Monthly'} Allocation`}
                </h2>
                <p style={styles.cardSub}>
                  Target period: <strong>{overview?.periodLabel || effectiveYear}</strong> ({period})
                </p>

                <form onSubmit={handleSaveAllocation} style={styles.formStack}>
                  <div style={styles.field}>
                    <label style={styles.label}>Category *</label>
                    <select
                      required
                      disabled={Boolean(editingAllocId)}
                      value={allocForm.categoryId}
                      onChange={(e) => setAllocForm({ ...allocForm, categoryId: e.target.value })}
                      style={styles.input}
                    >
                      <option value="">Select active category...</option>
                      {activeCategories.map((c) => (
                        <option key={c.id} value={c.id}>
                          {c.name}
                        </option>
                      ))}
                      {editingAllocId &&
                        !activeCategories.some((c) => String(c.id) === allocForm.categoryId) &&
                        categories
                          .filter((c) => String(c.id) === allocForm.categoryId)
                          .map((c) => (
                            <option key={c.id} value={c.id}>
                              {c.name} (Inactive)
                            </option>
                          ))}
                    </select>
                  </div>

                  <div style={styles.field}>
                    <label style={styles.label}>Allocated Budget Amount (৳) *</label>
                    <input
                      type="number"
                      required
                      min="0"
                      step="0.01"
                      placeholder="0.00"
                      value={allocForm.allocatedAmount}
                      onChange={(e) =>
                        setAllocForm({ ...allocForm, allocatedAmount: e.target.value })
                      }
                      style={styles.input}
                    />
                  </div>

                  <div style={styles.field}>
                    <label style={styles.label}>Description / Notes</label>
                    <textarea
                      rows={2}
                      placeholder="Budget rationale or assumptions"
                      value={allocForm.notes}
                      onChange={(e) => setAllocForm({ ...allocForm, notes: e.target.value })}
                      style={{ ...styles.input, resize: 'vertical' }}
                    />
                  </div>

                  <div style={{ display: 'flex', gap: '8px', justifyContent: 'flex-end' }}>
                    {editingAllocId && (
                      <button
                        type="button"
                        onClick={() => {
                          setEditingAllocId(null);
                          setAllocForm({ categoryId: '', allocatedAmount: '', notes: '' });
                        }}
                        style={styles.secondaryBtn}
                      >
                        Cancel
                      </button>
                    )}
                    <button type="submit" disabled={allocSaving} style={styles.primaryBtn}>
                      {allocSaving
                        ? 'Saving...'
                        : editingAllocId
                          ? 'Update Allocation'
                          : 'Save Allocation'}
                    </button>
                  </div>
                </form>
              </div>

              {/* Existing Allocations Table */}
              <div style={styles.card}>
                <h2 style={styles.cardTitle}>
                  Existing {period === 'ANNUAL' ? 'Annual' : 'Monthly'} Allocations ({overview?.periodLabel || effectiveYear})
                </h2>
                <p style={styles.cardSub}>
                  Duplicate allocations for the same building, category, and period are prevented.
                </p>

                {allocations.length === 0 ? (
                  <div style={styles.emptyInline}>
                    No {period.toLowerCase()} allocations configured for this period yet.
                  </div>
                ) : (
                  <div style={styles.tableWrap}>
                    <table style={styles.table}>
                      <thead>
                        <tr>
                          <th style={styles.th}>Category</th>
                          <th style={{ ...styles.th, textAlign: 'right' }}>Allocated</th>
                          <th style={styles.th}>Notes</th>
                          <th style={{ ...styles.th, textAlign: 'right' }}>Action</th>
                        </tr>
                      </thead>
                      <tbody>
                        {allocations.map((alloc) => (
                          <tr key={alloc.id} style={styles.tr}>
                            <td style={styles.td}>
                              <span style={{ fontWeight: 600 }}>{alloc.categoryName}</span>
                              {!alloc.categoryActive && (
                                <span style={styles.inactiveMini}>Inactive</span>
                              )}
                            </td>
                            <td className="tabular-nums" style={{ ...styles.td, textAlign: 'right', fontWeight: 600 }}>
                              {money(alloc.allocatedAmount)}
                            </td>
                            <td style={{ ...styles.td, color: 'var(--text-secondary)', fontSize: '12.5px' }}>
                              {alloc.notes || '—'}
                            </td>
                            <td style={{ ...styles.td, textAlign: 'right' }}>
                              <button
                                type="button"
                                onClick={() => handleStartEditAlloc(alloc)}
                                style={styles.iconActionBtn}
                              >
                                <Edit3 size={14} />
                                <span>Edit</span>
                              </button>
                            </td>
                          </tr>
                        ))}
                      </tbody>
                    </table>
                  </div>
                )}
              </div>
            </div>
          )}

          {tab === 'CATEGORIES' && (
            <div style={styles.twoCol}>
              {/* Custom Category Form */}
              <div style={styles.card}>
                <h2 style={styles.cardTitle}>
                  {editingCatId ? 'Rename / Edit Custom Category' : 'Add Custom Expense Category'}
                </h2>
                <p style={styles.cardSub}>
                  The 5 core categories are preserved automatically. Custom categories can be renamed, deactivated, or deleted if unused.
                </p>

                <form onSubmit={handleSaveCategory} style={styles.formStack}>
                  <div style={styles.field}>
                    <label style={styles.label}>Category Name *</label>
                    <input
                      type="text"
                      required
                      maxLength={100}
                      placeholder="e.g. Pest Control"
                      value={catForm.name}
                      onChange={(e) => setCatForm({ ...catForm, name: e.target.value })}
                      style={styles.input}
                    />
                  </div>

                  <div style={styles.field}>
                    <label style={styles.label}>Description</label>
                    <input
                      type="text"
                      maxLength={255}
                      placeholder="Optional description"
                      value={catForm.description}
                      onChange={(e) => setCatForm({ ...catForm, description: e.target.value })}
                      style={styles.input}
                    />
                  </div>

                  <div style={{ display: 'flex', gap: '8px', justifyContent: 'flex-end' }}>
                    {editingCatId && (
                      <button
                        type="button"
                        onClick={() => {
                          setEditingCatId(null);
                          setCatForm({ name: '', description: '' });
                        }}
                        style={styles.secondaryBtn}
                      >
                        Cancel
                      </button>
                    )}
                    <button type="submit" disabled={catSaving} style={styles.primaryBtn}>
                      {catSaving
                        ? 'Saving...'
                        : editingCatId
                          ? 'Update Category'
                          : 'Add Category'}
                    </button>
                  </div>
                </form>
              </div>

              {/* Categories List */}
              <div style={styles.card}>
                <h2 style={styles.cardTitle}>Building Expense Categories</h2>
                <p style={styles.cardSub}>
                  Inactive categories cannot receive new expenses or allocations, while historical records remain intact.
                </p>

                <div style={styles.tableWrap}>
                  <table style={styles.table}>
                    <thead>
                      <tr>
                        <th style={styles.th}>Category</th>
                        <th style={styles.th}>Type</th>
                        <th style={styles.th}>Status</th>
                        <th style={{ ...styles.th, textAlign: 'right' }}>Actions</th>
                      </tr>
                    </thead>
                    <tbody>
                      {categories.map((cat) => (
                        <tr key={cat.id} style={styles.tr}>
                          <td style={styles.td}>
                            <div style={{ fontWeight: 600 }}>{cat.name}</div>
                            {cat.description && (
                              <div style={{ fontSize: '12px', color: 'var(--text-muted)' }}>
                                {cat.description}
                              </div>
                            )}
                          </td>
                          <td style={styles.td}>
                            <span style={cat.isDefault ? styles.defaultTag : styles.customTag}>
                              {cat.isDefault ? 'Required Default' : 'Custom'}
                            </span>
                          </td>
                          <td style={styles.td}>
                            <span style={cat.isActive ? styles.activePill : styles.inactivePill}>
                              {cat.isActive ? 'Active' : 'Inactive'}
                            </span>
                          </td>
                          <td style={{ ...styles.td, textAlign: 'right' }}>
                            {cat.isDefault ? (
                              <span style={{ fontSize: '12px', color: 'var(--text-muted)' }}>
                                Protected
                              </span>
                            ) : (
                              <div style={{ display: 'inline-flex', gap: '6px' }}>
                                <button
                                  type="button"
                                  onClick={() => {
                                    setEditingCatId(cat.id);
                                    setCatForm({
                                      name: cat.name,
                                      description: cat.description || '',
                                    });
                                  }}
                                  style={styles.iconActionBtn}
                                  title="Rename custom category"
                                >
                                  <Edit3 size={13} />
                                </button>
                                <button
                                  type="button"
                                  onClick={() => handleToggleCategoryActive(cat)}
                                  style={styles.iconActionBtn}
                                  title={cat.isActive ? 'Deactivate category' : 'Activate category'}
                                >
                                  <Power size={13} />
                                </button>
                                <button
                                  type="button"
                                  onClick={() => handleDeleteCategory(cat)}
                                  style={{ ...styles.iconActionBtn, color: 'var(--status-vacant-text)' }}
                                  title="Delete unused custom category"
                                >
                                  <Trash2 size={13} />
                                </button>
                              </div>
                            )}
                          </td>
                        </tr>
                      ))}
                    </tbody>
                  </table>
                </div>
              </div>
            </div>
          )}
        </>
      )}

      <ExpenseEntryModal
        isOpen={expenseModalOpen}
        onClose={() => {
          setExpenseModalOpen(false);
          setEditingExpense(null);
        }}
        buildingId={activeBuildingId}
        categories={categories}
        editingExpense={editingExpense}
        onSaved={async (wasEdit) => {
          setSuccess(wasEdit ? 'Expense record updated.' : 'Operational expense recorded.');
          await loadAll();
        }}
      />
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
    padding: '14px 18px',
    display: 'flex',
    justifyContent: 'space-between',
    alignItems: 'flex-end',
    flexWrap: 'wrap',
    gap: '16px',
  },
  filterGroup: {
    display: 'flex',
    alignItems: 'flex-end',
    gap: '14px',
    flexWrap: 'wrap',
  },
  field: {
    display: 'flex',
    flexDirection: 'column',
    gap: '5px',
  },
  label: {
    fontSize: '12px',
    fontWeight: 600,
    color: 'var(--text-secondary)',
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
  segmented: {
    display: 'inline-flex',
    backgroundColor: 'var(--bg-subtle)',
    padding: '3px',
    borderRadius: '8px',
    border: '1px solid var(--border-hairline)',
  },
  segBtn: {
    padding: '6px 12px',
    borderRadius: '6px',
    fontSize: '13px',
    fontWeight: 500,
    color: 'var(--text-secondary)',
  },
  segBtnActive: {
    backgroundColor: 'var(--bg-surface)',
    color: 'var(--brand-primary)',
    fontWeight: 600,
    boxShadow: '0 1px 2px rgba(15, 23, 42, 0.06)',
  },
  tabGroup: {
    display: 'flex',
    gap: '6px',
    flexWrap: 'wrap',
  },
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
    color: 'var(--text-secondary)',
    fontSize: '13px',
    fontWeight: 500,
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
  emptyCard: {
    backgroundColor: 'var(--bg-surface)',
    border: '1px solid var(--border-hairline)',
    borderRadius: '10px',
    padding: '32px',
    textAlign: 'center',
    color: 'var(--text-secondary)',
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
  twoCol: {
    display: 'grid',
    gridTemplateColumns: 'minmax(290px, 380px) 1fr',
    gap: '20px',
    alignItems: 'start',
  },
  card: {
    backgroundColor: 'var(--bg-surface)',
    border: '1px solid var(--border-hairline)',
    borderRadius: '10px',
    padding: '20px',
  },
  cardHeaderRow: {
    display: 'flex',
    justifyContent: 'space-between',
    alignItems: 'center',
    gap: '12px',
    marginBottom: '16px',
    flexWrap: 'wrap',
  },
  cardTitle: {
    fontSize: '16px',
    fontWeight: 700,
    color: 'var(--text-primary)',
  },
  cardSub: {
    fontSize: '12.5px',
    color: 'var(--text-secondary)',
    marginTop: '3px',
  },
  formStack: {
    display: 'flex',
    flexDirection: 'column',
    gap: '14px',
    marginTop: '14px',
  },
  emptyInline: {
    padding: '20px',
    marginTop: '12px',
    textAlign: 'center',
    color: 'var(--text-muted)',
    backgroundColor: 'var(--bg-canvas)',
    borderRadius: '8px',
    fontSize: '13.5px',
  },
  tableWrap: {
    overflowX: 'auto',
    marginTop: '12px',
  },
  table: {
    width: '100%',
    borderCollapse: 'collapse',
    fontSize: '13.5px',
  },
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
  tr: {
    borderBottom: '1px solid var(--border-hairline)',
  },
  td: {
    padding: '11px 12px',
    verticalAlign: 'top',
    color: 'var(--text-primary)',
  },
  catBadge: {
    display: 'inline-block',
    padding: '2px 8px',
    borderRadius: '6px',
    backgroundColor: 'var(--brand-tint)',
    color: 'var(--brand-primary)',
    fontSize: '12px',
    fontWeight: 600,
  },
  inactiveMini: {
    marginLeft: '6px',
    fontSize: '11px',
    color: 'var(--text-muted)',
  },
  defaultTag: {
    fontSize: '11.5px',
    fontWeight: 600,
    padding: '2px 8px',
    borderRadius: '999px',
    backgroundColor: 'var(--bg-subtle)',
    color: 'var(--text-secondary)',
  },
  customTag: {
    fontSize: '11.5px',
    fontWeight: 600,
    padding: '2px 8px',
    borderRadius: '999px',
    backgroundColor: 'var(--status-rented-bg)',
    color: 'var(--status-rented-text)',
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
  iconActionBtn: {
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
};

export default ExpenseTrackingView;
