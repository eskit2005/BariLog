import React, { useEffect, useState } from 'react';
import { CheckCircle2, ClipboardCheck, X } from 'lucide-react';
import { modalStyles } from '../../components/modals/CreateBuildingModal';
import {
  completePreventiveWorkOrder,
  updateWorkOrderChecklist,
} from '../../services/api';

const RESULT_OPTIONS = [
  { value: 'PENDING', label: 'Pending' },
  { value: 'PASS', label: 'Pass' },
  { value: 'FAIL', label: 'Fail' },
  { value: 'NA', label: 'N/A' },
];

export const WorkOrderInspectionModal = ({
  isOpen,
  onClose,
  workOrder,
  onUpdated,
}) => {
  const [resultsState, setResultsState] = useState([]);
  const [completionNotes, setCompletionNotes] = useState('');
  const [saving, setSaving] = useState(false);
  const [error, setError] = useState('');

  useEffect(() => {
    if (!isOpen || !workOrder) return;
    setError('');
    setCompletionNotes(workOrder.completionNotes || '');
    setResultsState(
      (workOrder.checklistResults || []).map((r) => ({
        resultId: r.id,
        itemLabel: r.itemLabel,
        isRequired: Boolean(r.isRequired),
        resultStatus: r.resultStatus || 'PENDING',
        notes: r.notes || '',
      }))
    );
  }, [isOpen, workOrder]);

  if (!isOpen || !workOrder) return null;

  const isCompleted = workOrder.status === 'COMPLETED';

  const updateRow = (idx, patch) => {
    setResultsState((prev) =>
      prev.map((row, i) => (i === idx ? { ...row, ...patch } : row))
    );
  };

  const handleSaveProgress = async () => {
    setError('');
    setSaving(true);
    try {
      await updateWorkOrderChecklist(workOrder.id, {
        results: resultsState.map((r) => ({
          resultId: r.resultId,
          resultStatus: r.resultStatus,
          notes: r.notes.trim() || null,
        })),
      });
      if (onUpdated) await onUpdated('Checklist progress saved.');
      onClose();
    } catch (err) {
      setError(err.message || 'Could not save checklist results.');
    } finally {
      setSaving(false);
    }
  };

  const handleCompleteSignOff = async (e) => {
    e.preventDefault();
    setError('');
    setSaving(true);
    try {
      await completePreventiveWorkOrder(workOrder.id, {
        completionNotes: completionNotes.trim() || null,
        results: resultsState.map((r) => ({
          resultId: r.resultId,
          resultStatus: r.resultStatus,
          notes: r.notes.trim() || null,
        })),
      });
      if (onUpdated) await onUpdated('Maintenance work order signed off and completed.');
      onClose();
    } catch (err) {
      setError(err.message || 'Could not complete sign-off.');
    } finally {
      setSaving(false);
    }
  };

  return (
    <div style={modalStyles.overlay}>
      <div style={{ ...modalStyles.card, maxWidth: '680px', maxHeight: '92vh', overflowY: 'auto' }}>
        <div style={modalStyles.header}>
          <div style={{ display: 'flex', alignItems: 'center', gap: '8px' }}>
            <ClipboardCheck size={20} color="var(--brand-primary)" />
            <div>
              <h3 style={{ fontSize: '17px', fontWeight: 600 }}>{workOrder.title}</h3>
              <div style={{ fontSize: '12px', color: 'var(--text-secondary)' }}>
                {workOrder.buildingName} · {workOrder.equipmentName} · Scheduled {workOrder.scheduledDate}
              </div>
            </div>
          </div>
          <button type="button" onClick={onClose} style={modalStyles.closeBtn}>
            <X size={18} />
          </button>
        </div>

        {error && <div style={modalStyles.error}>{error}</div>}

        <form onSubmit={handleCompleteSignOff} style={modalStyles.form}>
          {workOrder.instructions && (
            <div style={instructionsBox}>
              <strong>Instructions:</strong> {workOrder.instructions}
            </div>
          )}

          {isCompleted && (
            <div style={completedBox}>
              <CheckCircle2 size={18} color="#15803D" style={{ flexShrink: 0 }} />
              <div style={{ fontSize: '13px' }}>
                <strong>Completed & Signed Off</strong> by {workOrder.completedByName || 'Staff'}{' '}
                {workOrder.completedAt
                  ? `on ${new Date(workOrder.completedAt).toLocaleString()}`
                  : ''}
                {workOrder.completionNotes && (
                  <div style={{ marginTop: '4px', color: 'var(--text-secondary)' }}>
                    Notes: {workOrder.completionNotes}
                  </div>
                )}
              </div>
            </div>
          )}

          {/* Checklist Results */}
          <div>
            <div style={{ fontSize: '13px', fontWeight: 700, marginBottom: '8px' }}>
              Inspection Checklist
            </div>

            {resultsState.length === 0 ? (
              <div style={emptyChecklistStyle}>
                No checklist items configured for this maintenance routine.
              </div>
            ) : (
              <div style={{ display: 'flex', flexDirection: 'column', gap: '10px' }}>
                {resultsState.map((row, idx) => (
                  <div key={row.resultId} style={checkRowCard}>
                    <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', gap: '10px' }}>
                      <span style={{ fontSize: '13.5px', fontWeight: 600 }}>
                        {row.itemLabel}
                        {row.isRequired && (
                          <span style={{ color: '#B91C1C', marginLeft: '4px' }}>*</span>
                        )}
                      </span>
                      <select
                        disabled={isCompleted}
                        value={row.resultStatus}
                        onChange={(e) => updateRow(idx, { resultStatus: e.target.value })}
                        style={{ ...modalStyles.input, width: '125px', padding: '6px 8px' }}
                      >
                        {RESULT_OPTIONS.map((opt) => (
                          <option key={opt.value} value={opt.value}>
                            {opt.label}
                          </option>
                        ))}
                      </select>
                    </div>
                    <input
                      type="text"
                      disabled={isCompleted}
                      maxLength={500}
                      placeholder="Inspection notes or observations..."
                      value={row.notes}
                      onChange={(e) => updateRow(idx, { notes: e.target.value })}
                      style={{ ...modalStyles.input, padding: '7px 10px', fontSize: '12.5px' }}
                    />
                  </div>
                ))}
              </div>
            )}
          </div>

          {!isCompleted && (
            <div style={modalStyles.formGroup}>
              <label style={modalStyles.label}>Completion Sign-Off Notes</label>
              <textarea
                rows={2}
                maxLength={2000}
                placeholder="Summary of maintenance performed, parts checked, or follow-up observations"
                value={completionNotes}
                onChange={(e) => setCompletionNotes(e.target.value)}
                style={{ ...modalStyles.input, resize: 'vertical' }}
              />
            </div>
          )}

          <div style={modalStyles.footer}>
            <button type="button" onClick={onClose} style={modalStyles.cancelBtn}>
              Close
            </button>
            {!isCompleted && (
              <>
                {resultsState.length > 0 && (
                  <button
                    type="button"
                    disabled={saving}
                    onClick={handleSaveProgress}
                    style={secondaryBtn}
                  >
                    Save Progress
                  </button>
                )}
                <button type="submit" disabled={saving} style={modalStyles.submitBtn}>
                  {saving ? 'Submitting...' : 'Complete & Sign Off'}
                </button>
              </>
            )}
          </div>
        </form>
      </div>
    </div>
  );
};

const instructionsBox = {
  padding: '10px 12px',
  borderRadius: '8px',
  backgroundColor: 'var(--bg-canvas)',
  border: '1px solid var(--border-hairline)',
  fontSize: '13px',
  color: 'var(--text-secondary)',
};

const completedBox = {
  display: 'flex',
  alignItems: 'flex-start',
  gap: '10px',
  padding: '12px 14px',
  borderRadius: '8px',
  backgroundColor: 'var(--status-occupied-bg)',
  border: '1px solid var(--status-occupied-border)',
  color: 'var(--status-occupied-text)',
};

const emptyChecklistStyle = {
  padding: '12px',
  borderRadius: '8px',
  backgroundColor: 'var(--bg-canvas)',
  border: '1px solid var(--border-hairline)',
  fontSize: '13px',
  color: 'var(--text-muted)',
};

const checkRowCard = {
  display: 'flex',
  flexDirection: 'column',
  gap: '8px',
  padding: '10px 12px',
  borderRadius: '8px',
  backgroundColor: 'var(--bg-canvas)',
  border: '1px solid var(--border-hairline)',
};

const secondaryBtn = {
  padding: '9px 14px',
  borderRadius: '8px',
  border: '1px solid var(--brand-primary)',
  color: 'var(--brand-primary)',
  backgroundColor: 'var(--brand-tint)',
  fontWeight: 600,
  fontSize: '13px',
};

export default WorkOrderInspectionModal;
