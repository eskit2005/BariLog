import React, { useCallback, useEffect, useState } from 'react';
import {
  Award,
  CheckCircle2,
  Download,
  Eye,
  FileUp,
  Plus,
  Scale,
  Star,
  X,
} from 'lucide-react';
import { modalStyles } from '../../components/modals/CreateBuildingModal';
import {
  awardQuotation,
  compareJobQuotations,
  createQuotation,
  createRepairJob,
  fetchVendorAttachment,
  getPreventiveWorkOrders,
  getRepairJobs,
  uploadQuotationDocument,
} from '../../services/api';

const CURRENCY = '৳';
const MAX_BYTES = 5 * 1024 * 1024;
const ACCEPT = '.pdf,.png,.jpg,.jpeg,.webp,application/pdf,image/png,image/jpeg,image/webp';
const todayISO = () => new Date().toISOString().slice(0, 10);

const money = (value) =>
  `${CURRENCY} ${Number(value || 0).toLocaleString('en-US', {
    minimumFractionDigits: 2,
    maximumFractionDigits: 2,
  })}`;

const STATUS_BADGE = {
  AWARDED: { bg: 'var(--status-occupied-bg)', color: 'var(--status-occupied-text)', border: 'var(--status-occupied-border)' },
  SUBMITTED: { bg: 'var(--status-rented-bg)', color: 'var(--status-rented-text)', border: 'var(--status-rented-border)' },
  PENDING: { bg: 'var(--status-pending-bg)', color: 'var(--status-pending-text)', border: 'var(--status-pending-border)' },
  REJECTED: { bg: 'var(--status-vacant-bg)', color: 'var(--status-vacant-text)', border: 'var(--status-vacant-border)' },
};

export const QuotationComparisonView = ({
  buildingId,
  vendors = [],
  onChanged,
}) => {
  const [jobs, setJobs] = useState([]);
  const [selectedJobId, setSelectedJobId] = useState('');
  const [comparison, setComparison] = useState(null);
  const [workOrders, setWorkOrders] = useState([]);

  const [loading, setLoading] = useState(false);
  const [error, setError] = useState('');
  const [success, setSuccess] = useState('');

  // Create repair job modal
  const [jobModalOpen, setJobModalOpen] = useState(false);
  const [jobForm, setJobForm] = useState({
    title: '',
    equipmentName: '',
    description: '',
    workOrderId: '',
  });
  const [savingJob, setSavingJob] = useState(false);

  // Add quotation modal
  const [quoteModalOpen, setQuoteModalOpen] = useState(false);
  const [quoteForm, setQuoteForm] = useState({
    vendorId: '',
    quotedAmount: '',
    quotationDate: todayISO(),
    validUntil: '',
    status: 'SUBMITTED',
    evaluationNotes: '',
  });
  const [quoteFile, setQuoteFile] = useState(null);
  const [savingQuote, setSavingQuote] = useState(false);

  // Award modal
  const [awardTarget, setAwardTarget] = useState(null);
  const [awardForm, setAwardForm] = useState({
    awardedDate: todayISO(),
    awardNotes: '',
  });
  const [awarding, setAwarding] = useState(false);

  const loadJobs = useCallback(async () => {
    if (!buildingId) return;
    setLoading(true);
    setError('');
    try {
      const [jobList, woList] = await Promise.all([
        getRepairJobs(buildingId),
        getPreventiveWorkOrders({ buildingId }).catch(() => []),
      ]);
      const items = Array.isArray(jobList) ? jobList : [];
      setJobs(items);
      setWorkOrders(Array.isArray(woList) ? woList : []);
      setSelectedJobId((prev) => {
        if (prev && items.some((j) => String(j.id) === String(prev))) return prev;
        return items.length > 0 ? String(items[0].id) : '';
      });
    } catch (err) {
      setError(err.message || 'Could not load repair jobs.');
    } finally {
      setLoading(false);
    }
  }, [buildingId]);

  const loadComparison = useCallback(async () => {
    if (!selectedJobId) {
      setComparison(null);
      return;
    }
    setLoading(true);
    setError('');
    try {
      const data = await compareJobQuotations(selectedJobId);
      setComparison(data);
    } catch (err) {
      setError(err.message || 'Could not load quotation comparison.');
    } finally {
      setLoading(false);
    }
  }, [selectedJobId]);

  useEffect(() => {
    loadJobs();
  }, [loadJobs]);

  useEffect(() => {
    loadComparison();
  }, [loadComparison]);

  const handleCreateJob = async (e) => {
    e.preventDefault();
    setSavingJob(true);
    setError('');
    setSuccess('');
    try {
      const created = await createRepairJob({
        buildingId: Number(buildingId),
        title: jobForm.title.trim(),
        equipmentName: jobForm.equipmentName.trim() || null,
        description: jobForm.description.trim() || null,
        workOrderId: jobForm.workOrderId ? Number(jobForm.workOrderId) : null,
      });
      setJobModalOpen(false);
      setJobForm({ title: '', equipmentName: '', description: '', workOrderId: '' });
      setSuccess('Repair job reference created.');
      await loadJobs();
      if (created?.id) setSelectedJobId(String(created.id));
      if (onChanged) await onChanged();
    } catch (err) {
      setError(err.message || 'Could not create repair job.');
    } finally {
      setSavingJob(false);
    }
  };

  const handleCreateQuotation = async (e) => {
    e.preventDefault();
    setError('');
    setSuccess('');
    const amt = Number(quoteForm.quotedAmount);
    if (!Number.isFinite(amt) || amt <= 0) {
      setError('Quoted amount must be greater than zero.');
      return;
    }
    setSavingQuote(true);
    try {
      const created = await createQuotation({
        buildingId: Number(buildingId),
        repairJobId: Number(selectedJobId),
        vendorId: Number(quoteForm.vendorId),
        quotedAmount: amt,
        quotationDate: quoteForm.quotationDate,
        validUntil: quoteForm.validUntil || null,
        status: quoteForm.status,
        evaluationNotes: quoteForm.evaluationNotes.trim() || null,
      });
      if (quoteFile && created?.id) {
        await uploadQuotationDocument(created.id, quoteFile);
      }
      setQuoteModalOpen(false);
      setQuoteForm({
        vendorId: '',
        quotedAmount: '',
        quotationDate: todayISO(),
        validUntil: '',
        status: 'SUBMITTED',
        evaluationNotes: '',
      });
      setQuoteFile(null);
      setSuccess('Vendor quotation recorded.');
      await loadJobs();
      await loadComparison();
      if (onChanged) await onChanged();
    } catch (err) {
      setError(err.message || 'Could not record vendor quotation.');
    } finally {
      setSavingQuote(false);
    }
  };

  const handleAwardSubmit = async (e) => {
    e.preventDefault();
    if (!awardTarget) return;
    setAwarding(true);
    setError('');
    setSuccess('');
    try {
      await awardQuotation(awardTarget.id, {
        awardedDate: awardForm.awardedDate || todayISO(),
        awardNotes: awardForm.awardNotes.trim() || null,
      });
      setAwardTarget(null);
      setAwardForm({ awardedDate: todayISO(), awardNotes: '' });
      setSuccess(`Quotation from '${awardTarget.vendorName}' awarded.`);
      await loadJobs();
      await loadComparison();
      if (onChanged) await onChanged();
    } catch (err) {
      setError(err.message || 'Could not award quotation.');
    } finally {
      setAwarding(false);
    }
  };

  const openAttachment = async (attachmentId, fileName, inline) => {
    const tab = inline ? window.open('', '_blank') : null;
    try {
      const { blob } = await fetchVendorAttachment(attachmentId, inline, fileName);
      const url = URL.createObjectURL(blob);
      if (inline) {
        if (tab) tab.location.href = url;
        else window.open(url, '_blank');
        setTimeout(() => URL.revokeObjectURL(url), 60000);
      } else {
        const a = document.createElement('a');
        a.href = url;
        a.download = fileName || 'quotation-document';
        document.body.appendChild(a);
        a.click();
        a.remove();
        setTimeout(() => URL.revokeObjectURL(url), 10000);
      }
    } catch (err) {
      if (tab) tab.close();
      setError(err.message || 'Could not load document.');
    }
  };

  const quotations = comparison?.quotations || [];
  const jobInfo = comparison?.repairJob;
  const hasAwarded = Boolean(comparison?.awardedQuotationId);

  return (
    <div style={styles.stack}>
      {/* Job Selector & Actions */}
      <div style={styles.toolbar}>
        <div style={{ display: 'flex', alignItems: 'flex-end', gap: '12px', flexWrap: 'wrap', flex: 1 }}>
          <div style={{ ...styles.field, minWidth: '280px' }}>
            <label style={styles.label}>Repair Job / Solicitation</label>
            <select
              value={selectedJobId}
              onChange={(e) => setSelectedJobId(e.target.value)}
              style={styles.input}
            >
              {jobs.length === 0 && <option value="">No repair jobs created yet</option>}
              {jobs.map((j) => (
                <option key={j.id} value={j.id}>
                  {j.title} ({j.status} · {j.quotationCount} bids)
                </option>
              ))}
            </select>
          </div>
        </div>

        <div style={{ display: 'flex', gap: '10px', flexWrap: 'wrap' }}>
          <button
            type="button"
            onClick={() => setJobModalOpen(true)}
            style={styles.secondaryBtn}
          >
            <Plus size={15} />
            <span>New Repair Job</span>
          </button>
          {selectedJobId && (
            <button
              type="button"
              onClick={() => {
                setQuoteForm((f) => ({
                  ...f,
                  vendorId: vendors[0] ? String(vendors[0].id) : '',
                }));
                setQuoteModalOpen(true);
              }}
              style={styles.primaryBtn}
            >
              <Plus size={15} />
              <span>Add Vendor Quotation</span>
            </button>
          )}
        </div>
      </div>

      {error && <div style={styles.errorBanner}>{error}</div>}
      {success && <div style={styles.successBanner}>{success}</div>}

      {!selectedJobId ? (
        <div style={styles.emptyCard}>
          Create a repair job reference to solicit and compare quotations from your vendors.
        </div>
      ) : loading && !comparison ? (
        <div style={styles.emptyCard}>Loading quotation comparison...</div>
      ) : (
        <>
          {/* Selected Job Summary Banner */}
          {jobInfo && (
            <div style={styles.jobSummaryCard}>
              <div>
                <div style={{ display: 'flex', alignItems: 'center', gap: '8px', flexWrap: 'wrap' }}>
                  <Scale size={18} color="var(--brand-primary)" />
                  <h2 style={{ fontSize: '17px', fontWeight: 700 }}>{jobInfo.title}</h2>
                  <span style={styles.jobStatusPill}>{jobInfo.status}</span>
                </div>
                <div style={{ fontSize: '13px', color: 'var(--text-secondary)', marginTop: '4px' }}>
                  {jobInfo.equipmentName ? `Equipment: ${jobInfo.equipmentName} · ` : ''}
                  {quotations.length} {quotations.length === 1 ? 'quotation' : 'quotations'} received
                  {comparison?.lowestQuotedAmount != null
                    ? ` · Lowest bid: ${money(comparison.lowestQuotedAmount)}`
                    : ''}
                  {jobInfo.awardedVendorName ? ` · Awarded to: ${jobInfo.awardedVendorName}` : ''}
                </div>
                {jobInfo.description && (
                  <p style={{ fontSize: '12.5px', color: 'var(--text-muted)', marginTop: '6px' }}>
                    {jobInfo.description}
                  </p>
                )}
              </div>
            </div>
          )}

          {/* Side-by-Side Comparison Cards / Grid */}
          {quotations.length === 0 ? (
            <div style={styles.emptyCard}>
              No vendor quotations recorded for this job yet. Click &ldquo;Add Vendor Quotation&rdquo; to submit bids.
            </div>
          ) : (
            <>
              <div style={styles.compareGrid}>
                {quotations.map((q) => {
                  const tone = STATUS_BADGE[q.status] || STATUS_BADGE.SUBMITTED;
                  const isLowest =
                    comparison?.lowestQuotedAmount != null &&
                    Number(q.quotedAmount) === Number(comparison.lowestQuotedAmount);
                  const isAwarded = q.status === 'AWARDED';

                  return (
                    <div
                      key={q.id}
                      style={{
                        ...styles.compareCard,
                        borderColor: isAwarded
                          ? 'var(--status-occupied-border)'
                          : isLowest
                            ? 'var(--brand-primary)'
                            : 'var(--border-hairline)',
                        backgroundColor: isAwarded ? '#F9FEFB' : 'var(--bg-surface)',
                      }}
                    >
                      <div style={styles.compareTop}>
                        <div>
                          <div style={{ fontWeight: 700, fontSize: '15px' }}>{q.vendorName}</div>
                          <div style={{ fontSize: '12px', color: 'var(--text-secondary)' }}>
                            {q.vendorTradeSpecialty}
                            {q.vendorRating != null && (
                              <span style={{ marginLeft: '8px', display: 'inline-flex', alignItems: 'center', gap: '2px', color: '#D97706' }}>
                                <Star size={12} fill="#D97706" /> {Number(q.vendorRating).toFixed(1)}
                              </span>
                            )}
                          </div>
                        </div>

                        <span
                          style={{
                            ...styles.pill,
                            backgroundColor: tone.bg,
                            color: tone.color,
                            border: `1px solid ${tone.border}`,
                          }}
                        >
                          {q.status}
                        </span>
                      </div>

                      <div style={styles.priceBlock}>
                        <div className="tabular-nums" style={styles.priceText}>
                          {money(q.quotedAmount)}
                        </div>
                        {isLowest && quotations.length > 1 && (
                          <span style={styles.lowestTag}>Lowest Bid</span>
                        )}
                      </div>

                      <div style={styles.metaList}>
                        <div>
                          <span style={styles.metaLabel}>Quotation Date:</span>{' '}
                          <span className="tabular-nums">{q.quotationDate}</span>
                        </div>
                        <div>
                          <span style={styles.metaLabel}>Valid Until:</span>{' '}
                          <span className="tabular-nums">{q.validUntil || 'Not specified'}</span>
                        </div>
                        {q.evaluationNotes && (
                          <div>
                            <span style={styles.metaLabel}>Evaluation Notes:</span> {q.evaluationNotes}
                          </div>
                        )}
                      </div>

                      {q.documentAttachmentId && (
                        <div style={styles.docBox}>
                          <span style={{ fontSize: '12px', fontWeight: 500, overflow: 'hidden', textOverflow: 'ellipsis', whiteSpace: 'nowrap' }}>
                            {q.documentFileName}
                          </span>
                          <div style={{ display: 'flex', gap: '4px' }}>
                            <button
                              type="button"
                              onClick={() => openAttachment(q.documentAttachmentId, q.documentFileName, true)}
                              style={styles.miniBtn}
                              title="Preview"
                            >
                              <Eye size={13} />
                            </button>
                            <button
                              type="button"
                              onClick={() => openAttachment(q.documentAttachmentId, q.documentFileName, false)}
                              style={styles.miniBtn}
                              title="Download"
                            >
                              <Download size={13} />
                            </button>
                          </div>
                        </div>
                      )}

                      {isAwarded ? (
                        <div style={styles.awardBox}>
                          <CheckCircle2 size={16} color="#15803D" style={{ flexShrink: 0, marginTop: '2px' }} />
                          <div style={{ fontSize: '12px' }}>
                            <strong>Awarded</strong> on <span className="tabular-nums">{q.awardedDate}</span>
                            {q.awardedByName ? ` by ${q.awardedByName}` : ''}
                            {q.awardNotes && <div style={{ marginTop: '2px' }}>Decision: {q.awardNotes}</div>}
                          </div>
                        </div>
                      ) : (
                        !hasAwarded &&
                        q.status !== 'REJECTED' && (
                          <button
                            type="button"
                            onClick={() => {
                              setAwardTarget(q);
                              setAwardForm({ awardedDate: todayISO(), awardNotes: '' });
                            }}
                            style={styles.awardBtn}
                          >
                            <Award size={15} />
                            <span>Award Vendor</span>
                          </button>
                        )
                      )}
                    </div>
                  );
                })}
              </div>

              {/* Tabular Side-by-Side Comparison Matrix */}
              <div style={styles.card}>
                <h3 style={{ fontSize: '15px', fontWeight: 700, marginBottom: '10px' }}>
                  Side-by-Side Bid Matrix
                </h3>
                <div style={{ overflowX: 'auto' }}>
                  <table style={styles.table}>
                    <thead>
                      <tr>
                        <th style={styles.th}>Vendor</th>
                        <th style={styles.th}>Specialty</th>
                        <th style={styles.th}>Rating</th>
                        <th style={{ ...styles.th, textAlign: 'right' }}>Quoted Amount</th>
                        <th style={styles.th}>Quotation Date</th>
                        <th style={styles.th}>Valid Until</th>
                        <th style={styles.th}>Status</th>
                        <th style={styles.th}>Notes</th>
                      </tr>
                    </thead>
                    <tbody>
                      {quotations.map((q) => (
                        <tr key={q.id} style={styles.tr}>
                          <td style={{ ...styles.td, fontWeight: 600 }}>{q.vendorName}</td>
                          <td style={styles.td}>{q.vendorTradeSpecialty}</td>
                          <td className="tabular-nums" style={styles.td}>
                            {q.vendorRating != null ? `${Number(q.vendorRating).toFixed(1)} / 5` : '—'}
                          </td>
                          <td className="tabular-nums" style={{ ...styles.td, textAlign: 'right', fontWeight: 700 }}>
                            {money(q.quotedAmount)}
                          </td>
                          <td className="tabular-nums" style={styles.td}>{q.quotationDate}</td>
                          <td className="tabular-nums" style={styles.td}>{q.validUntil || '—'}</td>
                          <td style={styles.td}>{q.status}</td>
                          <td style={{ ...styles.td, color: 'var(--text-secondary)', fontSize: '12.5px' }}>
                            {q.awardNotes || q.evaluationNotes || '—'}
                          </td>
                        </tr>
                      ))}
                    </tbody>
                  </table>
                </div>
              </div>
            </>
          )}
        </>
      )}

      {/* Create Repair Job Modal */}
      {jobModalOpen && (
        <div style={modalStyles.overlay}>
          <div style={modalStyles.card}>
            <div style={modalStyles.header}>
              <h3 style={{ fontSize: '17px', fontWeight: 600 }}>Create Repair Job / Quotation Request</h3>
              <button type="button" onClick={() => setJobModalOpen(false)} style={modalStyles.closeBtn}>
                <X size={18} />
              </button>
            </div>
            <form onSubmit={handleCreateJob} style={modalStyles.form}>
              <div style={modalStyles.formGroup}>
                <label style={modalStyles.label}>Repair Job Title *</label>
                <input
                  type="text"
                  required
                  maxLength={180}
                  placeholder="e.g. Main Passenger Lift Motor Overhaul"
                  value={jobForm.title}
                  onChange={(e) => setJobForm({ ...jobForm, title: e.target.value })}
                  style={modalStyles.input}
                />
              </div>

              <div style={modalStyles.formGroup}>
                <label style={modalStyles.label}>Equipment / System</label>
                <input
                  type="text"
                  maxLength={150}
                  placeholder="e.g. Passenger Lift 1"
                  value={jobForm.equipmentName}
                  onChange={(e) => setJobForm({ ...jobForm, equipmentName: e.target.value })}
                  style={modalStyles.input}
                />
              </div>

              {workOrders.length > 0 && (
                <div style={modalStyles.formGroup}>
                  <label style={modalStyles.label}>Link to Preventive Work Order (Optional)</label>
                  <select
                    value={jobForm.workOrderId}
                    onChange={(e) => setJobForm({ ...jobForm, workOrderId: e.target.value })}
                    style={modalStyles.input}
                  >
                    <option value="">None</option>
                    {workOrders.map((wo) => (
                      <option key={wo.id} value={wo.id}>
                        {wo.title} ({wo.scheduledDate})
                      </option>
                    ))}
                  </select>
                </div>
              )}

              <div style={modalStyles.formGroup}>
                <label style={modalStyles.label}>Scope & Description</label>
                <textarea
                  rows={3}
                  placeholder="Scope of work for vendor bidding"
                  value={jobForm.description}
                  onChange={(e) => setJobForm({ ...jobForm, description: e.target.value })}
                  style={{ ...modalStyles.input, resize: 'vertical' }}
                />
              </div>

              <div style={modalStyles.footer}>
                <button type="button" onClick={() => setJobModalOpen(false)} style={modalStyles.cancelBtn}>
                  Cancel
                </button>
                <button type="submit" disabled={savingJob} style={modalStyles.submitBtn}>
                  {savingJob ? 'Creating...' : 'Create Repair Job'}
                </button>
              </div>
            </form>
          </div>
        </div>
      )}

      {/* Add Vendor Quotation Modal */}
      {quoteModalOpen && (
        <div style={modalStyles.overlay}>
          <div style={{ ...modalStyles.card, maxWidth: '580px', maxHeight: '92vh', overflowY: 'auto' }}>
            <div style={modalStyles.header}>
              <h3 style={{ fontSize: '17px', fontWeight: 600 }}>Record Vendor Quotation</h3>
              <button type="button" onClick={() => setQuoteModalOpen(false)} style={modalStyles.closeBtn}>
                <X size={18} />
              </button>
            </div>
            <form onSubmit={handleCreateQuotation} style={modalStyles.form}>
              <div style={modalStyles.formGroup}>
                <label style={modalStyles.label}>Vendor *</label>
                <select
                  required
                  value={quoteForm.vendorId}
                  onChange={(e) => setQuoteForm({ ...quoteForm, vendorId: e.target.value })}
                  style={modalStyles.input}
                >
                  <option value="">Select vendor...</option>
                  {vendors.map((v) => (
                    <option key={v.id} value={v.id}>
                      {v.name} ({v.tradeSpecialty}){v.isApproved ? '' : ' [Unapproved]'}
                    </option>
                  ))}
                </select>
              </div>

              <div style={twoCol}>
                <div style={modalStyles.formGroup}>
                  <label style={modalStyles.label}>Quoted Amount (৳) *</label>
                  <input
                    type="number"
                    required
                    min="0.01"
                    step="0.01"
                    value={quoteForm.quotedAmount}
                    onChange={(e) => setQuoteForm({ ...quoteForm, quotedAmount: e.target.value })}
                    style={modalStyles.input}
                  />
                </div>
                <div style={modalStyles.formGroup}>
                  <label style={modalStyles.label}>Status</label>
                  <select
                    value={quoteForm.status}
                    onChange={(e) => setQuoteForm({ ...quoteForm, status: e.target.value })}
                    style={modalStyles.input}
                  >
                    <option value="SUBMITTED">Submitted</option>
                    <option value="PENDING">Pending</option>
                  </select>
                </div>
              </div>

              <div style={twoCol}>
                <div style={modalStyles.formGroup}>
                  <label style={modalStyles.label}>Quotation Date *</label>
                  <input
                    type="date"
                    required
                    value={quoteForm.quotationDate}
                    onChange={(e) => setQuoteForm({ ...quoteForm, quotationDate: e.target.value })}
                    style={modalStyles.input}
                  />
                </div>
                <div style={modalStyles.formGroup}>
                  <label style={modalStyles.label}>Valid Until</label>
                  <input
                    type="date"
                    value={quoteForm.validUntil}
                    onChange={(e) => setQuoteForm({ ...quoteForm, validUntil: e.target.value })}
                    style={modalStyles.input}
                  />
                </div>
              </div>

              <div style={modalStyles.formGroup}>
                <label style={modalStyles.label}>Evaluation Notes</label>
                <textarea
                  rows={2}
                  placeholder="Scope, warranty terms, or comparison notes"
                  value={quoteForm.evaluationNotes}
                  onChange={(e) => setQuoteForm({ ...quoteForm, evaluationNotes: e.target.value })}
                  style={{ ...modalStyles.input, resize: 'vertical' }}
                />
              </div>

              <div style={modalStyles.formGroup}>
                <label style={modalStyles.label}>Quotation Document (PDF/Image, max 5 MB, optional)</label>
                <label style={dropZoneStyle}>
                  <FileUp size={18} color="var(--brand-primary)" />
                  <span>{quoteFile ? quoteFile.name : 'Choose quotation PDF or image'}</span>
                  <input
                    type="file"
                    accept={ACCEPT}
                    onChange={(e) => {
                      const f = e.target.files?.[0] || null;
                      if (f && f.size > MAX_BYTES) {
                        setError('File must be 5 MB or smaller.');
                        return;
                      }
                      setQuoteFile(f);
                    }}
                    style={{ display: 'none' }}
                  />
                </label>
              </div>

              <div style={modalStyles.footer}>
                <button type="button" onClick={() => setQuoteModalOpen(false)} style={modalStyles.cancelBtn}>
                  Cancel
                </button>
                <button type="submit" disabled={savingQuote} style={modalStyles.submitBtn}>
                  {savingQuote ? 'Saving...' : 'Save Quotation'}
                </button>
              </div>
            </form>
          </div>
        </div>
      )}

      {/* Award Vendor Modal */}
      {awardTarget && (
        <div style={modalStyles.overlay}>
          <div style={modalStyles.card}>
            <div style={modalStyles.header}>
              <h3 style={{ fontSize: '17px', fontWeight: 600 }}>Award Quotation</h3>
              <button type="button" onClick={() => setAwardTarget(null)} style={modalStyles.closeBtn}>
                <X size={18} />
              </button>
            </div>
            <form onSubmit={handleAwardSubmit} style={modalStyles.form}>
              <div style={{ fontSize: '13.5px', color: 'var(--text-secondary)' }}>
                Awarding <strong>{awardTarget.vendorName}</strong> for{' '}
                <strong className="tabular-nums">{money(awardTarget.quotedAmount)}</strong>. Competing open quotations on this repair job will be marked Rejected.
              </div>

              <div style={modalStyles.formGroup}>
                <label style={modalStyles.label}>Award Date *</label>
                <input
                  type="date"
                  required
                  value={awardForm.awardedDate}
                  onChange={(e) => setAwardForm({ ...awardForm, awardedDate: e.target.value })}
                  style={modalStyles.input}
                />
              </div>

              <div style={modalStyles.formGroup}>
                <label style={modalStyles.label}>Decision / Justification Notes</label>
                <textarea
                  rows={3}
                  placeholder="Why this vendor bid was selected"
                  value={awardForm.awardNotes}
                  onChange={(e) => setAwardForm({ ...awardForm, awardNotes: e.target.value })}
                  style={{ ...modalStyles.input, resize: 'vertical' }}
                />
              </div>

              <div style={modalStyles.footer}>
                <button type="button" onClick={() => setAwardTarget(null)} style={modalStyles.cancelBtn}>
                  Cancel
                </button>
                <button type="submit" disabled={awarding} style={modalStyles.submitBtn}>
                  {awarding ? 'Awarding...' : 'Confirm Award'}
                </button>
              </div>
            </form>
          </div>
        </div>
      )}
    </div>
  );
};

const twoCol = {
  display: 'grid',
  gridTemplateColumns: '1fr 1fr',
  gap: '12px',
};

const dropZoneStyle = {
  display: 'flex',
  alignItems: 'center',
  gap: '8px',
  padding: '12px',
  borderRadius: '8px',
  border: '1px dashed var(--border-strong)',
  backgroundColor: 'var(--bg-subtle)',
  fontSize: '13px',
  cursor: 'pointer',
};

const styles = {
  stack: { display: 'flex', flexDirection: 'column', gap: '16px' },
  toolbar: {
    backgroundColor: 'var(--bg-surface)',
    border: '1px solid var(--border-hairline)',
    borderRadius: '10px',
    padding: '14px 18px',
    display: 'flex',
    justifyContent: 'space-between',
    alignItems: 'flex-end',
    gap: '12px',
    flexWrap: 'wrap',
  },
  field: { display: 'flex', flexDirection: 'column', gap: '5px' },
  label: { fontSize: '12px', fontWeight: 600, color: 'var(--text-secondary)' },
  input: {
    padding: '8px 11px',
    borderRadius: '8px',
    border: '1px solid var(--border-hairline)',
    backgroundColor: 'var(--bg-surface)',
    fontSize: '13.5px',
  },
  primaryBtn: {
    display: 'inline-flex',
    alignItems: 'center',
    gap: '6px',
    padding: '9px 15px',
    borderRadius: '8px',
    backgroundColor: 'var(--brand-primary)',
    color: '#FFFFFF',
    fontSize: '13px',
    fontWeight: 600,
  },
  secondaryBtn: {
    display: 'inline-flex',
    alignItems: 'center',
    gap: '6px',
    padding: '9px 14px',
    borderRadius: '8px',
    border: '1px solid var(--border-hairline)',
    backgroundColor: 'var(--bg-surface)',
    color: 'var(--text-primary)',
    fontSize: '13px',
    fontWeight: 600,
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
    padding: '28px',
    textAlign: 'center',
    color: 'var(--text-secondary)',
    fontSize: '13.5px',
  },
  jobSummaryCard: {
    backgroundColor: 'var(--bg-surface)',
    border: '1px solid var(--border-hairline)',
    borderRadius: '10px',
    padding: '16px 20px',
  },
  jobStatusPill: {
    fontSize: '11px',
    fontWeight: 700,
    padding: '2px 8px',
    borderRadius: '999px',
    backgroundColor: 'var(--brand-tint)',
    color: 'var(--brand-primary)',
  },
  compareGrid: {
    display: 'grid',
    gridTemplateColumns: 'repeat(auto-fit, minmax(270px, 1fr))',
    gap: '16px',
  },
  compareCard: {
    border: '1px solid var(--border-hairline)',
    borderRadius: '10px',
    padding: '16px',
    display: 'flex',
    flexDirection: 'column',
    gap: '12px',
  },
  compareTop: {
    display: 'flex',
    justifyContent: 'space-between',
    alignItems: 'flex-start',
    gap: '8px',
  },
  pill: {
    fontSize: '11px',
    fontWeight: 700,
    padding: '2px 8px',
    borderRadius: '999px',
  },
  priceBlock: {
    display: 'flex',
    alignItems: 'center',
    justifyContent: 'space-between',
    padding: '10px 12px',
    borderRadius: '8px',
    backgroundColor: 'var(--bg-canvas)',
  },
  priceText: { fontSize: '20px', fontWeight: 700, color: 'var(--text-primary)' },
  lowestTag: {
    fontSize: '11px',
    fontWeight: 700,
    padding: '2px 8px',
    borderRadius: '999px',
    backgroundColor: 'var(--brand-tint)',
    color: 'var(--brand-primary)',
  },
  metaList: { display: 'flex', flexDirection: 'column', gap: '4px', fontSize: '12.5px' },
  metaLabel: { color: 'var(--text-secondary)', fontWeight: 600 },
  docBox: {
    display: 'flex',
    alignItems: 'center',
    justifyContent: 'space-between',
    gap: '8px',
    padding: '7px 10px',
    borderRadius: '8px',
    backgroundColor: 'var(--bg-subtle)',
  },
  miniBtn: {
    padding: '4px 6px',
    borderRadius: '6px',
    backgroundColor: 'var(--bg-surface)',
    border: '1px solid var(--border-hairline)',
    color: 'var(--text-secondary)',
    display: 'inline-flex',
    alignItems: 'center',
  },
  awardBox: {
    display: 'flex',
    alignItems: 'flex-start',
    gap: '8px',
    padding: '10px 12px',
    borderRadius: '8px',
    backgroundColor: 'var(--status-occupied-bg)',
    color: 'var(--status-occupied-text)',
    border: '1px solid var(--status-occupied-border)',
  },
  awardBtn: {
    marginTop: 'auto',
    display: 'inline-flex',
    alignItems: 'center',
    justifyContent: 'center',
    gap: '6px',
    padding: '9px 12px',
    borderRadius: '8px',
    backgroundColor: 'var(--brand-primary)',
    color: '#FFFFFF',
    fontSize: '13px',
    fontWeight: 600,
  },
  card: {
    backgroundColor: 'var(--bg-surface)',
    border: '1px solid var(--border-hairline)',
    borderRadius: '10px',
    padding: '18px',
  },
  table: { width: '100%', borderCollapse: 'collapse', fontSize: '13px' },
  th: {
    textAlign: 'left',
    padding: '9px 10px',
    fontSize: '11px',
    fontWeight: 600,
    textTransform: 'uppercase',
    color: 'var(--text-secondary)',
    backgroundColor: 'var(--bg-subtle)',
    borderBottom: '1px solid var(--border-hairline)',
  },
  tr: { borderBottom: '1px solid var(--border-hairline)' },
  td: { padding: '9px 10px', verticalAlign: 'top' },
};

export default QuotationComparisonView;
