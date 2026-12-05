import React, { useEffect, useState } from 'react';
import { Receipt, X } from 'lucide-react';
import { modalStyles } from '../../components/modals/CreateBuildingModal';
import { createExpense, updateExpense } from '../../services/api';

const todayISO = () => new Date().toISOString().slice(0, 10);

export const ExpenseEntryModal = ({
  isOpen,
  onClose,
  buildingId,
  categories = [],
  editingExpense = null,
  onSaved,
}) => {
  const isEdit = Boolean(editingExpense);

  // Create: active categories only.
  // Edit: active categories + the expense's current category (even if inactive).
  const selectableCategories = categories.filter((c) => {
    if (c.isActive) return true;
    return isEdit && Number(c.id) === Number(editingExpense?.categoryId);
  });

  const [formData, setFormData] = useState({
    categoryId: '',
    expenseDate: todayISO(),
    description: '',
    amount: '',
    vendorName: '',
    vendorContact: '',
    voucherNumber: '',
    voucherDate: '',
    notes: '',
  });
  const [saving, setSaving] = useState(false);
  const [error, setError] = useState('');

  useEffect(() => {
    if (!isOpen) return;
    setError('');
    if (editingExpense) {
      setFormData({
        categoryId: String(editingExpense.categoryId || ''),
        expenseDate: editingExpense.expenseDate || todayISO(),
        description: editingExpense.description || '',
        amount: editingExpense.amount != null ? String(editingExpense.amount) : '',
        vendorName: editingExpense.vendorName || '',
        vendorContact: editingExpense.vendorContact || '',
        voucherNumber: editingExpense.voucherNumber || '',
        voucherDate: editingExpense.voucherDate || '',
        notes: editingExpense.notes || '',
      });
    } else {
      const firstActive = categories.find((c) => c.isActive);
      setFormData({
        categoryId: firstActive ? String(firstActive.id) : '',
        expenseDate: todayISO(),
        description: '',
        amount: '',
        vendorName: '',
        vendorContact: '',
        voucherNumber: '',
        voucherDate: '',
        notes: '',
      });
    }
  }, [isOpen, editingExpense, categories]);

  if (!isOpen) return null;

  const handleSubmit = async (e) => {
    e.preventDefault();
    setError('');

    const numericAmount = Number(formData.amount);
    if (!formData.categoryId) {
      setError('Please select an operational expense category.');
      return;
    }
    if (!Number.isFinite(numericAmount) || numericAmount <= 0) {
      setError('Expense amount must be greater than zero.');
      return;
    }

    setSaving(true);
    try {
      const payload = {
        buildingId: Number(buildingId),
        categoryId: Number(formData.categoryId),
        expenseDate: formData.expenseDate,
        description: formData.description.trim(),
        amount: numericAmount,
        vendorName: formData.vendorName.trim() || null,
        vendorContact: formData.vendorContact.trim() || null,
        voucherNumber: formData.voucherNumber.trim() || null,
        voucherDate: formData.voucherDate || null,
        notes: formData.notes.trim() || null,
      };

      if (isEdit) {
        await updateExpense(editingExpense.id, payload);
      } else {
        await createExpense(payload);
      }
      if (onSaved) await onSaved(isEdit);
      onClose();
    } catch (err) {
      setError(err.message || 'Could not save expense record.');
    } finally {
      setSaving(false);
    }
  };

  return (
    <div style={modalStyles.overlay}>
      <div style={{ ...modalStyles.card, maxWidth: '620px', maxHeight: '92vh', overflowY: 'auto' }}>
        <div style={modalStyles.header}>
          <div style={{ display: 'flex', alignItems: 'center', gap: '8px' }}>
            <Receipt size={20} color="var(--brand-primary)" />
            <h3 style={{ fontSize: '17px', fontWeight: 600 }}>
              {isEdit ? 'Edit Operational Expense' : 'Record Operational Expense'}
            </h3>
          </div>
          <button type="button" onClick={onClose} style={modalStyles.closeBtn}>
            <X size={18} />
          </button>
        </div>

        {error && <div style={modalStyles.error}>{error}</div>}

        <form onSubmit={handleSubmit} style={modalStyles.form}>
          <div style={gridTwo}>
            <div style={modalStyles.formGroup}>
              <label style={modalStyles.label}>Expense Category *</label>
              <select
                required
                value={formData.categoryId}
                onChange={(e) => setFormData({ ...formData, categoryId: e.target.value })}
                style={modalStyles.input}
              >
                <option value="">Select category...</option>
                {selectableCategories.map((cat) => (
                  <option key={cat.id} value={cat.id}>
                    {cat.name}
                    {!cat.isActive ? ' (Inactive)' : ''}
                  </option>
                ))}
              </select>
            </div>

            <div style={modalStyles.formGroup}>
              <label style={modalStyles.label}>Expense Date *</label>
              <input
                type="date"
                required
                value={formData.expenseDate}
                onChange={(e) => setFormData({ ...formData, expenseDate: e.target.value })}
                style={modalStyles.input}
              />
            </div>
          </div>

          <div style={gridTwo}>
            <div style={modalStyles.formGroup}>
              <label style={modalStyles.label}>Description *</label>
              <input
                type="text"
                required
                maxLength={255}
                placeholder="e.g. Monthly generator diesel refill"
                value={formData.description}
                onChange={(e) => setFormData({ ...formData, description: e.target.value })}
                style={modalStyles.input}
              />
            </div>

            <div style={modalStyles.formGroup}>
              <label style={modalStyles.label}>Amount (৳) *</label>
              <input
                type="number"
                required
                min="0.01"
                step="0.01"
                placeholder="0.00"
                value={formData.amount}
                onChange={(e) => setFormData({ ...formData, amount: e.target.value })}
                style={modalStyles.input}
              />
            </div>
          </div>

          <div style={gridTwo}>
            <div style={modalStyles.formGroup}>
              <label style={modalStyles.label}>Vendor Name</label>
              <input
                type="text"
                maxLength={150}
                placeholder="e.g. Padma Fuel Supply"
                value={formData.vendorName}
                onChange={(e) => setFormData({ ...formData, vendorName: e.target.value })}
                style={modalStyles.input}
              />
            </div>

            <div style={modalStyles.formGroup}>
              <label style={modalStyles.label}>Vendor Contact / Details</label>
              <input
                type="text"
                maxLength={150}
                placeholder="Phone or contact info"
                value={formData.vendorContact}
                onChange={(e) => setFormData({ ...formData, vendorContact: e.target.value })}
                style={modalStyles.input}
              />
            </div>
          </div>

          <div style={gridTwo}>
            <div style={modalStyles.formGroup}>
              <label style={modalStyles.label}>Payment Voucher Number / Reference</label>
              <input
                type="text"
                maxLength={100}
                placeholder="e.g. VCH-2026-014"
                value={formData.voucherNumber}
                onChange={(e) => setFormData({ ...formData, voucherNumber: e.target.value })}
                style={modalStyles.input}
              />
            </div>

            <div style={modalStyles.formGroup}>
              <label style={modalStyles.label}>Voucher / Payment Date</label>
              <input
                type="date"
                value={formData.voucherDate}
                onChange={(e) => setFormData({ ...formData, voucherDate: e.target.value })}
                style={modalStyles.input}
              />
            </div>
          </div>

          <div style={modalStyles.formGroup}>
            <label style={modalStyles.label}>Additional Notes</label>
            <textarea
              rows={2}
              placeholder="Optional payment or verification remarks"
              value={formData.notes}
              onChange={(e) => setFormData({ ...formData, notes: e.target.value })}
              style={{ ...modalStyles.input, resize: 'vertical' }}
            />
          </div>

          <div style={voucherHintStyle}>
            Payment vouchers record reference numbers, dates, and notes only (file attachments are not stored in this module).
          </div>

          <div style={modalStyles.footer}>
            <button type="button" onClick={onClose} style={modalStyles.cancelBtn}>
              Cancel
            </button>
            <button type="submit" disabled={saving} style={modalStyles.submitBtn}>
              {saving ? 'Saving...' : isEdit ? 'Save Changes' : 'Record Expense'}
            </button>
          </div>
        </form>
      </div>
    </div>
  );
};

const gridTwo = {
  display: 'grid',
  gridTemplateColumns: 'repeat(auto-fit, minmax(220px, 1fr))',
  gap: '12px',
};

const voucherHintStyle = {
  fontSize: '12px',
  color: 'var(--text-muted)',
  backgroundColor: 'var(--bg-canvas)',
  border: '1px solid var(--border-hairline)',
  borderRadius: '8px',
  padding: '8px 12px',
};

export default ExpenseEntryModal;
