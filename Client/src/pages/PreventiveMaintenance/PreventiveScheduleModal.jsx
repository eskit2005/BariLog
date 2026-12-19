import React, { useEffect, useState } from 'react';
import { Plus, Trash2, Wrench, X } from 'lucide-react';
import { modalStyles } from '../../components/modals/CreateBuildingModal';
import { createPreventiveSchedule, updatePreventiveSchedule } from '../../services/api';

const todayISO = () => new Date().toISOString().slice(0, 10);

const CHECKLIST_PRESETS = {
  'Lift Safety Check': {
    title: 'Elevator Safety & Brake Inspection',
    equipmentName: 'Passenger & Service Lifts',
    checklistName: 'Lift Safety Check',
    items: [
      { itemLabel: 'Test emergency alarm bell and intercom', isRequired: true },
      { itemLabel: 'Inspect door interlocks and light curtains', isRequired: true },
      { itemLabel: 'Check brake stopping alignment and leveling', isRequired: true },
      { itemLabel: 'Verify machine room ventilation and oil level', isRequired: false },
    ],
  },
  'Water-Tank Sanitation': {
    title: 'Overhead & Underground Tank Cleaning',
    equipmentName: 'Main Water Reservoir & Pump',
    checklistName: 'Water-Tank Sanitation',
    items: [
      { itemLabel: 'Drain sediment and scrub interior tank walls', isRequired: true },
      { itemLabel: 'Sanitize and flush supply lines', isRequired: true },
      { itemLabel: 'Inspect float valve and tank hatch seal', isRequired: true },
    ],
  },
  'Generator Load Test': {
    title: 'Backup Generator Load & Fuel Check',
    equipmentName: 'Standby Diesel Generator',
    checklistName: 'Generator Load Test',
    items: [
      { itemLabel: 'Check diesel tank level and fuel filter', isRequired: true },
      { itemLabel: 'Run 15-minute load transfer test', isRequired: true },
      { itemLabel: 'Inspect battery voltage, coolant, and oil pressure', isRequired: true },
    ],
  },
  'Fire Safety Inspection': {
    title: 'Fire Extinguisher & Hydrant Audit',
    equipmentName: 'Floor Fire Safety Systems',
    checklistName: 'Fire Safety Equipment Inspection',
    items: [
      { itemLabel: 'Verify extinguisher pressure gauges on all floors', isRequired: true },
      { itemLabel: 'Check hose reel valves and unobstructed access', isRequired: true },
      { itemLabel: 'Test smoke detector panel status', isRequired: true },
    ],
  },
};

export const PreventiveScheduleModal = ({
  isOpen,
  onClose,
  buildingId,
  staffUsers = [],
  editingSchedule = null,
  onSaved,
}) => {
  const isEdit = Boolean(editingSchedule);

  const [formData, setFormData] = useState({
    title: '',
    equipmentName: '',
    description: '',
    recurrencePattern: 'MONTHLY',
    startDate: todayISO(),
    assignedStaffId: '',
    checklistName: '',
    checklistItems: [{ itemLabel: '', isRequired: true }],
  });
  const [saving, setSaving] = useState(false);
  const [error, setError] = useState('');

  useEffect(() => {
    if (!isOpen) return;
    setError('');
    if (editingSchedule) {
      setFormData({
        title: editingSchedule.title || '',
        equipmentName: editingSchedule.equipmentName || '',
        description: editingSchedule.description || '',
        recurrencePattern: editingSchedule.recurrencePattern || 'MONTHLY',
        startDate: editingSchedule.startDate || todayISO(),
        assignedStaffId: editingSchedule.assignedStaffId ? String(editingSchedule.assignedStaffId) : '',
        checklistName: editingSchedule.checklistName || '',
        checklistItems:
          editingSchedule.checklistItems && editingSchedule.checklistItems.length > 0
            ? editingSchedule.checklistItems.map((i) => ({
                itemLabel: i.itemLabel,
                isRequired: Boolean(i.isRequired),
              }))
            : [{ itemLabel: '', isRequired: true }],
      });
    } else {
      setFormData({
        title: '',
        equipmentName: '',
        description: '',
        recurrencePattern: 'MONTHLY',
        startDate: todayISO(),
        assignedStaffId: '',
        checklistName: '',
        checklistItems: [{ itemLabel: '', isRequired: true }],
      });
    }
  }, [isOpen, editingSchedule]);

  if (!isOpen) return null;

  const applyPreset = (presetKey) => {
    const preset = CHECKLIST_PRESETS[presetKey];
    if (!preset) return;
    setFormData((prev) => ({
      ...prev,
      title: prev.title || preset.title,
      equipmentName: prev.equipmentName || preset.equipmentName,
      checklistName: preset.checklistName,
      checklistItems: preset.items.map((item) => ({ ...item })),
    }));
  };

  const updateItem = (idx, patch) => {
    setFormData((prev) => ({
      ...prev,
      checklistItems: prev.checklistItems.map((it, i) => (i === idx ? { ...it, ...patch } : it)),
    }));
  };

  const addItem = () => {
    setFormData((prev) => ({
      ...prev,
      checklistItems: [...prev.checklistItems, { itemLabel: '', isRequired: true }],
    }));
  };

  const removeItem = (idx) => {
    setFormData((prev) => ({
      ...prev,
      checklistItems:
        prev.checklistItems.length > 1
          ? prev.checklistItems.filter((_, i) => i !== idx)
          : [{ itemLabel: '', isRequired: true }],
    }));
  };

  const handleSubmit = async (e) => {
    e.preventDefault();
    setError('');

    const validItems = formData.checklistItems
      .map((it) => ({
        itemLabel: it.itemLabel.trim(),
        isRequired: Boolean(it.isRequired),
      }))
      .filter((it) => it.itemLabel.length > 0);

    setSaving(true);
    try {
      const payload = {
        buildingId: Number(buildingId),
        title: formData.title.trim(),
        equipmentName: formData.equipmentName.trim(),
        description: formData.description.trim() || null,
        recurrencePattern: formData.recurrencePattern,
        startDate: formData.startDate,
        assignedStaffId: formData.assignedStaffId ? Number(formData.assignedStaffId) : null,
        checklistName: formData.checklistName.trim() || null,
        checklistItems: validItems,
      };

      if (isEdit) {
        await updatePreventiveSchedule(editingSchedule.id, payload);
      } else {
        await createPreventiveSchedule(payload);
      }
      if (onSaved) await onSaved(isEdit);
      onClose();
    } catch (err) {
      setError(err.message || 'Could not save preventive maintenance schedule.');
    } finally {
      setSaving(false);
    }
  };

  return (
    <div style={modalStyles.overlay}>
      <div style={{ ...modalStyles.card, maxWidth: '680px', maxHeight: '92vh', overflowY: 'auto' }}>
        <div style={modalStyles.header}>
          <div style={{ display: 'flex', alignItems: 'center', gap: '8px' }}>
            <Wrench size={20} color="var(--brand-primary)" />
            <h3 style={{ fontSize: '17px', fontWeight: 600 }}>
              {isEdit ? 'Edit Preventive Maintenance Schedule' : 'New Preventive Maintenance Schedule'}
            </h3>
          </div>
          <button type="button" onClick={onClose} style={modalStyles.closeBtn}>
            <X size={18} />
          </button>
        </div>

        {error && <div style={modalStyles.error}>{error}</div>}

        <form onSubmit={handleSubmit} style={modalStyles.form}>
          {!isEdit && (
            <div style={presetBar}>
              <span style={{ fontSize: '12px', fontWeight: 600, color: 'var(--text-secondary)' }}>
                Quick templates:
              </span>
              {Object.keys(CHECKLIST_PRESETS).map((key) => (
                <button
                  key={key}
                  type="button"
                  onClick={() => applyPreset(key)}
                  style={presetChip}
                >
                  {key}
                </button>
              ))}
            </div>
          )}

          <div style={gridTwo}>
            <div style={modalStyles.formGroup}>
              <label style={modalStyles.label}>Routine Title *</label>
              <input
                type="text"
                required
                maxLength={150}
                placeholder="e.g. Monthly Lift Safety Inspection"
                value={formData.title}
                onChange={(e) => setFormData({ ...formData, title: e.target.value })}
                style={modalStyles.input}
              />
            </div>

            <div style={modalStyles.formGroup}>
              <label style={modalStyles.label}>Infrastructure / Equipment *</label>
              <input
                type="text"
                required
                maxLength={150}
                placeholder="e.g. Passenger Lift A"
                value={formData.equipmentName}
                onChange={(e) => setFormData({ ...formData, equipmentName: e.target.value })}
                style={modalStyles.input}
              />
            </div>
          </div>

          <div style={gridThree}>
            <div style={modalStyles.formGroup}>
              <label style={modalStyles.label}>Recurrence Interval *</label>
              <select
                required
                value={formData.recurrencePattern}
                onChange={(e) => setFormData({ ...formData, recurrencePattern: e.target.value })}
                style={modalStyles.input}
              >
                <option value="WEEKLY">Weekly</option>
                <option value="MONTHLY">Monthly</option>
                <option value="QUARTERLY">Quarterly</option>
                <option value="ANNUALLY">Annually</option>
              </select>
            </div>

            <div style={modalStyles.formGroup}>
              <label style={modalStyles.label}>Start Date *</label>
              <input
                type="date"
                required
                value={formData.startDate}
                onChange={(e) => setFormData({ ...formData, startDate: e.target.value })}
                style={modalStyles.input}
              />
            </div>

            <div style={modalStyles.formGroup}>
              <label style={modalStyles.label}>Assigned Maintenance Staff</label>
              <select
                value={formData.assignedStaffId}
                onChange={(e) => setFormData({ ...formData, assignedStaffId: e.target.value })}
                style={modalStyles.input}
              >
                <option value="">Unassigned</option>
                {staffUsers.map((st) => (
                  <option key={st.id} value={st.id}>
                    {st.name}
                  </option>
                ))}
              </select>
            </div>
          </div>

          <div style={modalStyles.formGroup}>
            <label style={modalStyles.label}>Instructions / Notes</label>
            <textarea
              rows={2}
              placeholder="Maintenance procedure and safety precautions"
              value={formData.description}
              onChange={(e) => setFormData({ ...formData, description: e.target.value })}
              style={{ ...modalStyles.input, resize: 'vertical' }}
            />
          </div>

          {/* Inspection Checklist Section */}
          <div style={checklistBox}>
            <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: '10px' }}>
              <label style={{ ...modalStyles.label, margin: 0 }}>Inspection Checklist</label>
              <button type="button" onClick={addItem} style={addItemBtn}>
                <Plus size={14} />
                <span>Add Check Item</span>
              </button>
            </div>

            <div style={{ ...modalStyles.formGroup, marginBottom: '10px' }}>
              <input
                type="text"
                maxLength={150}
                placeholder="Checklist Name (optional, defaults to routine title)"
                value={formData.checklistName}
                onChange={(e) => setFormData({ ...formData, checklistName: e.target.value })}
                style={modalStyles.input}
              />
            </div>

            <div style={{ display: 'flex', flexDirection: 'column', gap: '8px' }}>
              {formData.checklistItems.map((item, idx) => (
                <div key={idx} style={itemRow}>
                  <input
                    type="text"
                    maxLength={255}
                    placeholder={`Inspection item #${idx + 1}`}
                    value={item.itemLabel}
                    onChange={(e) => updateItem(idx, { itemLabel: e.target.value })}
                    style={{ ...modalStyles.input, flex: 1 }}
                  />
                  <label style={reqCheckLabel}>
                    <input
                      type="checkbox"
                      checked={item.isRequired}
                      onChange={(e) => updateItem(idx, { isRequired: e.target.checked })}
                    />
                    <span>Required</span>
                  </label>
                  <button
                    type="button"
                    onClick={() => removeItem(idx)}
                    style={removeBtn}
                    title="Remove item"
                  >
                    <Trash2 size={14} />
                  </button>
                </div>
              ))}
            </div>
          </div>

          <div style={modalStyles.footer}>
            <button type="button" onClick={onClose} style={modalStyles.cancelBtn}>
              Cancel
            </button>
            <button type="submit" disabled={saving} style={modalStyles.submitBtn}>
              {saving ? 'Saving...' : isEdit ? 'Update Schedule' : 'Create Schedule'}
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

const gridThree = {
  display: 'grid',
  gridTemplateColumns: 'repeat(auto-fit, minmax(170px, 1fr))',
  gap: '12px',
};

const presetBar = {
  display: 'flex',
  alignItems: 'center',
  flexWrap: 'wrap',
  gap: '6px',
  padding: '8px 10px',
  borderRadius: '8px',
  backgroundColor: 'var(--bg-canvas)',
  border: '1px solid var(--border-hairline)',
};

const presetChip = {
  fontSize: '11.5px',
  fontWeight: 600,
  padding: '4px 9px',
  borderRadius: '999px',
  backgroundColor: 'var(--brand-tint)',
  color: 'var(--brand-primary)',
  border: '1px solid var(--border-hairline)',
};

const checklistBox = {
  padding: '14px',
  borderRadius: '8px',
  backgroundColor: 'var(--bg-canvas)',
  border: '1px solid var(--border-hairline)',
};

const addItemBtn = {
  display: 'inline-flex',
  alignItems: 'center',
  gap: '4px',
  fontSize: '12px',
  fontWeight: 600,
  color: 'var(--brand-primary)',
  padding: '4px 8px',
  borderRadius: '6px',
  backgroundColor: 'var(--brand-tint)',
};

const itemRow = {
  display: 'flex',
  alignItems: 'center',
  gap: '8px',
};

const reqCheckLabel = {
  display: 'inline-flex',
  alignItems: 'center',
  gap: '5px',
  fontSize: '12px',
  color: 'var(--text-secondary)',
  whiteSpace: 'nowrap',
};

const removeBtn = {
  padding: '6px',
  borderRadius: '6px',
  color: 'var(--status-vacant-text)',
  border: '1px solid var(--border-hairline)',
  backgroundColor: 'var(--bg-surface)',
};

export default PreventiveScheduleModal;
