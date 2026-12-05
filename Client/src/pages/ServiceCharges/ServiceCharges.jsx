import React, { useCallback, useContext, useEffect, useState } from 'react';
import {
  Receipt,
  Plus,
  Trash2,
  Play,
  CreditCard,
  Upload,
  FileDown,
  CheckCircle2,
  XCircle,
  Paperclip,
  Banknote,
} from 'lucide-react';
import { AuthContext } from '../../context/AuthContext';
import {
  getBuildings,
  getChargeRules,
  createChargeRule,
  setChargeRuleActive,
  deleteChargeRule,
  generateServiceCharges,
  getServiceCharges,
  getMyServiceCharges,
  payServiceChargeOnline,
  submitManualPayment,
  recordOfflinePayment,
  getPendingPayments,
  verifyBillPayment,
  downloadPaymentSlip,
  downloadPaymentReceiptPdf,
} from '../../services/api';

const CURRENCY = '৳';

const RULE_TYPES = [
  { value: 'FIXED', label: 'Fixed fee per flat', hint: 'The same amount is charged to every flat.' },
  { value: 'PER_SQFT', label: 'Per square foot', hint: 'Rate multiplied by each flat\u2019s gross area.' },
  { value: 'SHARED_UTILITY', label: 'Shared utility split', hint: 'A total bill divided between flats by size.' },
];

const PAYER_LABELS = {
  RESIDENT: 'Tenant / occupant bill',
  OWNER: 'Owner bill',
};

const ONLINE_CHANNELS = [
  { value: 'ONLINE_SIMULATION', channel: 'Card / SSLCommerz Sandbox', label: 'Card / SSLCommerz (Sandbox)' },
  { value: 'BKASH', channel: 'bKash Sandbox', label: 'bKash (Sandbox)' },
  { value: 'NAGAD', channel: 'Nagad Sandbox', label: 'Nagad (Sandbox)' },
];

const MANUAL_METHODS = [
  { value: 'BANK_TRANSFER', label: 'Bank Transfer' },
  { value: 'BKASH', label: 'bKash' },
  { value: 'NAGAD', label: 'Nagad' },
  { value: 'CASH', label: 'Cash Deposit' },
  { value: 'CHEQUE', label: 'Cheque' },
];

const OFFLINE_METHODS = [
  { value: 'CASH', label: 'Cash' },
  { value: 'BANK_TRANSFER', label: 'Bank Transfer' },
  { value: 'BKASH', label: 'bKash' },
  { value: 'NAGAD', label: 'Nagad' },
  { value: 'CHEQUE', label: 'Cheque' },
];

const emptyForm = {
  name: '',
  ruleType: 'FIXED',
  amount: '',
  applyToVacant: true,
  applyToTenant: true,
  applyToOwner: false,
};

const STATUS_STYLES = {
  PENDING: { backgroundColor: '#FEF3C7', color: '#92400E' },
  PAID: { backgroundColor: '#D1FAE5', color: '#065F46' },
  CANCELLED: { backgroundColor: '#E2E8F0', color: '#475569' },
  PENDING_VERIFICATION: { backgroundColor: '#DBEAFE', color: '#1E40AF' },
  VERIFIED: { backgroundColor: '#D1FAE5', color: '#065F46' },
  REJECTED: { backgroundColor: '#FEE2E2', color: '#991B1B' },
};

const money = (value) =>
  `${CURRENCY} ${Number(value || 0).toLocaleString('en-US', {
    minimumFractionDigits: 2,
    maximumFractionDigits: 2,
  })}`;

const currentMonth = () => {
  const d = new Date();
  return `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}`;
};

const formatMonth = (isoDate) => {
  if (!isoDate) return '';
  const d = new Date(`${isoDate}T00:00:00`);
  return d.toLocaleDateString('en-US', { month: 'short', year: 'numeric' });
};

const formatTimestamp = (iso) => {
  if (!iso) return '';
  return new Date(iso).toLocaleString('en-US', {
    month: 'short',
    day: 'numeric',
    year: 'numeric',
    hour: '2-digit',
    minute: '2-digit',
  });
};

const typeLabel = (value) => RULE_TYPES.find((t) => t.value === value)?.label || value;

const methodLabel = (value) => {
  const all = [...ONLINE_CHANNELS, ...MANUAL_METHODS, ...OFFLINE_METHODS];
  return all.find((m) => m.value === value)?.label || value;
};

const amountLabel = (type) => {
  if (type === 'PER_SQFT') return `Rate per sq ft (${CURRENCY})`;
  if (type === 'SHARED_UTILITY') return `Total bill to split (${CURRENCY})`;
  return `Amount per flat (${CURRENCY})`;
};

const ruleAmountText = (rule) => {
  if (rule.ruleType === 'PER_SQFT') return `${money(rule.amount)} / sq ft`;
  if (rule.ruleType === 'SHARED_UTILITY') return `${money(rule.amount)} total`;
  return `${money(rule.amount)} / flat`;
};

const triggerBlobDownload = ({ blob, filename }) => {
  const url = window.URL.createObjectURL(blob);
  const a = document.createElement('a');
  a.href = url;
  a.download = filename;
  document.body.appendChild(a);
  a.click();
  a.remove();
  window.URL.revokeObjectURL(url);
};

const StatusBadge = ({ status }) => (
  <span style={{ ...styles.badge, ...(STATUS_STYLES[status] || STATUS_STYLES.CANCELLED) }}>
    {String(status || '').replace('_', ' ')}
  </span>
);

const Breakdown = ({ items }) => (
  <div>
    {(items || []).map((item, i) => (
      <div key={i} style={styles.itemLine}>
        {item.ruleName}: <span className="tabular-nums" style={styles.num}>{money(item.amount)}</span>
      </div>
    ))}
  </div>
);

/* ------------------------------------------------------------------ */
/* Manager / Admin view                                                */
/* ------------------------------------------------------------------ */
function ManagerView() {
  const [buildings, setBuildings] = useState([]);
  const [buildingId, setBuildingId] = useState('');
  const [rules, setRules] = useState([]);
  const [charges, setCharges] = useState([]);
  const [pendingPayments, setPendingPayments] = useState([]);
  const [form, setForm] = useState(emptyForm);
  const [genMonth, setGenMonth] = useState(currentMonth());
  const [filterMonth, setFilterMonth] = useState(currentMonth());
  const [statusFilter, setStatusFilter] = useState('ALL');
  const [verifyNotes, setVerifyNotes] = useState({});
  const [recordModalCharge, setRecordModalCharge] = useState(null);
  const [recordForm, setRecordForm] = useState({ paymentMethod: 'CASH', transactionReference: '', notes: '' });
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');
  const [success, setSuccess] = useState('');

  useEffect(() => {
    getBuildings()
      .then((data) => {
        const list = Array.isArray(data) ? data : [];
        setBuildings(list);
        if (list.length > 0) setBuildingId(String(list[0].id));
      })
      .catch((err) => setError(err.message || 'Could not load buildings'));
  }, []);

  const loadRules = useCallback(async () => {
    if (!buildingId) return;
    try {
      setRules(await getChargeRules(buildingId));
    } catch (err) {
      setError(err.message || 'Could not load charge rules');
    }
  }, [buildingId]);

  const loadCharges = useCallback(async () => {
    if (!buildingId) return;
    try {
      setCharges(await getServiceCharges(buildingId, filterMonth));
    } catch (err) {
      setError(err.message || 'Could not load charges');
    }
  }, [buildingId, filterMonth]);

  const loadPendingPayments = useCallback(async () => {
    if (!buildingId) return;
    try {
      setPendingPayments(await getPendingPayments(buildingId));
    } catch (err) {
      setError(err.message || 'Could not load pending payment verifications');
    }
  }, [buildingId]);

  useEffect(() => {
    loadRules();
  }, [loadRules]);

  useEffect(() => {
    loadCharges();
  }, [loadCharges]);

  useEffect(() => {
    loadPendingPayments();
  }, [loadPendingPayments]);

  const clearMessages = () => {
    setError('');
    setSuccess('');
  };

  const handleAddRule = async (e) => {
    e.preventDefault();
    clearMessages();
    if (!form.name.trim()) {
      setError('Please enter a rule name.');
      return;
    }
    if (form.amount === '' || Number.isNaN(Number(form.amount)) || Number(form.amount) < 0) {
      setError('Please enter a valid amount (zero or more).');
      return;
    }
    if (!form.applyToTenant && !form.applyToOwner) {
      setError('Pick who pays: the tenant / occupant, the flat owner, or both.');
      return;
    }
    setBusy(true);
    try {
      await createChargeRule({
        buildingId: Number(buildingId),
        name: form.name.trim(),
        ruleType: form.ruleType,
        amount: Number(form.amount),
        applyToVacant: form.applyToVacant,
        applyToTenant: form.applyToTenant,
        applyToOwner: form.applyToOwner,
      });
      setForm(emptyForm);
      setSuccess('Charge rule added.');
      await loadRules();
    } catch (err) {
      setError(err.message || 'Could not add the rule.');
    } finally {
      setBusy(false);
    }
  };

  const handleToggle = async (rule) => {
    clearMessages();
    try {
      await setChargeRuleActive(rule.id, !rule.active);
      await loadRules();
    } catch (err) {
      setError(err.message || 'Could not update the rule.');
    }
  };

  const handleDelete = async (rule) => {
    if (!window.confirm(`Delete the rule "${rule.name}"? Bills already generated keep their own copy.`)) return;
    clearMessages();
    try {
      await deleteChargeRule(rule.id);
      await loadRules();
    } catch (err) {
      setError(err.message || 'Could not delete the rule.');
    }
  };

  const handleGenerate = async () => {
    clearMessages();
    if (!genMonth) {
      setError('Please choose a billing month.');
      return;
    }
    setBusy(true);
    try {
      const result = await generateServiceCharges(Number(buildingId), genMonth);
      setSuccess(
        `Generated ${result.generatedCount} bill(s) for ${formatMonth(result.billingMonth)}. ` +
          `Skipped ${result.skippedCount} (already billed or no applicable rule). ` +
          `Total billed: ${money(result.totalBilled)}.`
      );
      if (filterMonth === genMonth) {
        await loadCharges();
      } else {
        setFilterMonth(genMonth);
      }
    } catch (err) {
      setError(err.message || 'Could not generate charges.');
    } finally {
      setBusy(false);
    }
  };

  const handleVerify = async (payment, approved) => {
    clearMessages();
    const note = (verifyNotes[payment.id] || '').trim();
    if (!approved && !note) {
      setError('Please enter a short reason before rejecting a payment slip.');
      return;
    }
    setBusy(true);
    try {
      const updated = await verifyBillPayment(payment.id, { approved, verificationNote: note });
      setVerifyNotes((prev) => {
        const next = { ...prev };
        delete next[payment.id];
        return next;
      });
      setSuccess(
        approved
          ? `Payment verified for Unit ${payment.unitNumber}. Receipt ${updated.receiptNumber} generated.`
          : `Payment slip for Unit ${payment.unitNumber} was rejected.`
      );
      await Promise.all([loadPendingPayments(), loadCharges()]);
    } catch (err) {
      setError(err.message || 'Could not process payment verification.');
    } finally {
      setBusy(false);
    }
  };

  const handleRecordOffline = async (e) => {
    e.preventDefault();
    if (!recordModalCharge) return;
    clearMessages();
    setBusy(true);
    try {
      const payment = await recordOfflinePayment(recordModalCharge.id, recordForm);
      setRecordModalCharge(null);
      setRecordForm({ paymentMethod: 'CASH', transactionReference: '', notes: '' });
      setSuccess(`Recorded payment for Unit ${recordModalCharge.unitNumber}. Receipt ${payment.receiptNumber} issued.`);
      await Promise.all([loadPendingPayments(), loadCharges()]);
    } catch (err) {
      setError(err.message || 'Could not record payment.');
    } finally {
      setBusy(false);
    }
  };

  const handleDownloadSlip = async (payment) => {
    clearMessages();
    try {
      const file = await downloadPaymentSlip(payment.id, payment.slipFileName || `slip-${payment.id}`);
      triggerBlobDownload(file);
    } catch (err) {
      setError(err.message || 'Could not download payment slip.');
    }
  };

  const handleDownloadReceipt = async (payment) => {
    clearMessages();
    try {
      const file = await downloadPaymentReceiptPdf(
        payment.id,
        `barilog-receipt-${payment.receiptNumber || payment.id}.pdf`
      );
      triggerBlobDownload(file);
    } catch (err) {
      setError(err.message || 'Could not download PDF receipt.');
    }
  };

  const visibleCharges = charges.filter((c) => statusFilter === 'ALL' || c.status === statusFilter);
  const totalShown = visibleCharges.reduce((sum, c) => sum + Number(c.totalAmount || 0), 0);
  const selectedType = RULE_TYPES.find((t) => t.value === form.ruleType);

  if (buildings.length === 0 && !error) {
    return (
      <div style={styles.card}>
        <div style={styles.empty}>
          No buildings found yet. Register a building in Apartment Registry first, then come back here.
        </div>
      </div>
    );
  }

  return (
    <>
      {error && <div style={styles.errorBanner}>{error}</div>}
      {success && <div style={styles.successBanner}>{success}</div>}

      {/* Building picker */}
      <div style={styles.card}>
        <label style={styles.label}>Building</label>
        <select
          style={{ ...styles.input, minWidth: '260px' }}
          value={buildingId}
          onChange={(e) => {
            clearMessages();
            setBuildingId(e.target.value);
          }}
        >
          {buildings.map((b) => (
            <option key={b.id} value={b.id}>
              {b.name}
            </option>
          ))}
        </select>
      </div>

      {/* Pending Payment Verifications */}
      <div style={styles.card}>
        <div style={styles.ledgerHeader}>
          <div>
            <h2 style={styles.cardTitle}>
              Payment Verification Queue ({pendingPayments.length})
            </h2>
            <p style={{ ...styles.cardSub, marginBottom: 0 }}>
              Review manual payment slips uploaded by residents. Approving issues an official PDF receipt and marks the
              bill as paid.
            </p>
          </div>
        </div>

        <div style={styles.tableWrap}>
          <table style={styles.table}>
            <thead>
              <tr>
                <th style={styles.th}>Unit / Invoice</th>
                <th style={styles.th}>Submitted By</th>
                <th style={styles.th}>Method &amp; Ref</th>
                <th style={{ ...styles.th, textAlign: 'right' }}>Amount</th>
                <th style={styles.th}>Slip</th>
                <th style={styles.th}>Verification</th>
              </tr>
            </thead>
            <tbody>
              {pendingPayments.length === 0 && (
                <tr>
                  <td style={styles.td} colSpan={6}>
                    <span style={styles.muted}>No manual payment slips awaiting verification.</span>
                  </td>
                </tr>
              )}
              {pendingPayments.map((p) => (
                <tr key={p.id}>
                  <td style={styles.td}>
                    <div style={{ fontWeight: 600 }}>Unit {p.unitNumber}</div>
                    <div style={styles.itemLine}>
                      {p.invoiceNumber} &middot; {formatMonth(p.billingMonth)}
                    </div>
                  </td>
                  <td style={styles.td}>
                    <div>{p.paidByName || 'Resident'}</div>
                    <div style={styles.itemLine}>{formatTimestamp(p.submittedAt)}</div>
                  </td>
                  <td style={styles.td}>
                    <div>{methodLabel(p.paymentMethod)}</div>
                    {p.transactionReference && <div style={styles.itemLine}>Ref: {p.transactionReference}</div>}
                    {p.notes && <div style={styles.itemLine}>Note: {p.notes}</div>}
                  </td>
                  <td style={{ ...styles.td, textAlign: 'right', fontWeight: 600 }} className="tabular-nums">
                    {money(p.amount)}
                  </td>
                  <td style={styles.td}>
                    {p.hasSlip ? (
                      <button style={styles.secondaryBtn} onClick={() => handleDownloadSlip(p)}>
                        <Paperclip size={14} /> {p.slipFileName || 'Download slip'}
                      </button>
                    ) : (
                      <span style={styles.muted}>No file</span>
                    )}
                  </td>
                  <td style={styles.td}>
                    <div style={styles.verifyActions}>
                      <input
                        style={{ ...styles.input, padding: '6px 10px', fontSize: '12.5px', minWidth: '170px' }}
                        placeholder="Note (required to reject)"
                        value={verifyNotes[p.id] || ''}
                        onChange={(e) => setVerifyNotes((prev) => ({ ...prev, [p.id]: e.target.value }))}
                      />
                      <button
                        style={styles.approveBtn}
                        disabled={busy}
                        onClick={() => handleVerify(p, true)}
                      >
                        <CheckCircle2 size={14} /> Verify
                      </button>
                      <button
                        style={styles.rejectBtn}
                        disabled={busy}
                        onClick={() => handleVerify(p, false)}
                      >
                        <XCircle size={14} /> Reject
                      </button>
                    </div>
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      </div>

      {/* Charge rules */}
      <div style={styles.card}>
        <h2 style={styles.cardTitle}>Charge Rules</h2>
        <p style={styles.cardSub}>
          Rules are added together to make each flat&rsquo;s monthly bill. Each rule is billed to the tenant, the
          flat owner, or both. Turn a rule off to leave it out of future generations.
        </p>

        <div style={styles.tableWrap}>
          <table style={styles.table}>
            <thead>
              <tr>
                <th style={styles.th}>Rule</th>
                <th style={styles.th}>Type</th>
                <th style={styles.th}>Amount</th>
                <th style={styles.th}>Vacant flats</th>
                <th style={styles.th}>Flat tenant</th>
                <th style={styles.th}>Flat owner</th>
                <th style={styles.th}>Active</th>
                <th style={styles.th}></th>
              </tr>
            </thead>
            <tbody>
              {rules.length === 0 && (
                <tr>
                  <td style={styles.td} colSpan={8}>
                    <span style={styles.muted}>No charge rules yet. Add one below.</span>
                  </td>
                </tr>
              )}
              {rules.map((rule) => (
                <tr key={rule.id} style={rule.active ? undefined : { opacity: 0.55 }}>
                  <td style={{ ...styles.td, fontWeight: 600 }}>{rule.name}</td>
                  <td style={styles.td}>{typeLabel(rule.ruleType)}</td>
                  <td style={styles.td} className="tabular-nums">
                    <span style={styles.num}>{ruleAmountText(rule)}</span>
                  </td>
                  <td style={styles.td}>{rule.applyToVacant ? 'Charged' : 'Not charged'}</td>
                  <td style={styles.td}>{rule.applyToTenant ? 'Charged' : 'Not charged'}</td>
                  <td style={styles.td}>{rule.applyToOwner ? 'Charged' : 'Not charged'}</td>
                  <td style={styles.td}>
                    <input type="checkbox" checked={!!rule.active} onChange={() => handleToggle(rule)} />
                  </td>
                  <td style={styles.td}>
                    <button style={styles.iconBtn} title="Delete rule" onClick={() => handleDelete(rule)}>
                      <Trash2 size={15} />
                    </button>
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>

        <form onSubmit={handleAddRule} style={styles.formRow}>
          <div style={styles.field}>
            <label style={styles.label}>Rule name</label>
            <input
              style={styles.input}
              placeholder="e.g. Monthly maintenance"
              value={form.name}
              onChange={(e) => setForm({ ...form, name: e.target.value })}
            />
          </div>
          <div style={styles.field}>
            <label style={styles.label}>Type</label>
            <select
              style={styles.input}
              value={form.ruleType}
              onChange={(e) => setForm({ ...form, ruleType: e.target.value })}
            >
              {RULE_TYPES.map((t) => (
                <option key={t.value} value={t.value}>
                  {t.label}
                </option>
              ))}
            </select>
          </div>
          <div style={styles.field}>
            <label style={styles.label}>{amountLabel(form.ruleType)}</label>
            <input
              style={styles.input}
              type="number"
              min="0"
              step="0.01"
              placeholder="0.00"
              value={form.amount}
              onChange={(e) => setForm({ ...form, amount: e.target.value })}
            />
          </div>
          <label style={styles.checkLabel}>
            <input
              type="checkbox"
              checked={form.applyToVacant}
              onChange={(e) => setForm({ ...form, applyToVacant: e.target.checked })}
            />
            Charge vacant flats too
          </label>
          <label style={styles.checkLabel}>
            <input
              type="checkbox"
              checked={form.applyToTenant}
              onChange={(e) => setForm({ ...form, applyToTenant: e.target.checked })}
            />
            Charge flat tenant
          </label>
          <label style={styles.checkLabel}>
            <input
              type="checkbox"
              checked={form.applyToOwner}
              onChange={(e) => setForm({ ...form, applyToOwner: e.target.checked })}
            />
            Charge flat owner
          </label>
          <button type="submit" style={styles.primaryBtn} disabled={busy || !buildingId}>
            <Plus size={15} /> Add rule
          </button>
        </form>
        {selectedType && <div style={styles.hint}>{selectedType.hint}</div>}
        {form.applyToTenant && form.applyToOwner && (
          <div style={styles.hint}>
            Charged to whoever lives in the flat: the tenant on the tenant bill, or the owner on the separate
            owner bill when the owner lives there. An owner is never billed for a flat they rent out.
          </div>
        )}
        {!form.applyToTenant && form.applyToOwner && (
          <div style={styles.hint}>
            Billed to the owner only, and only for the flat they live in. A flat rented out to someone else
            gets no owner bill.
          </div>
        )}
        {form.applyToTenant && !form.applyToOwner && (
          <div style={styles.hint}>
            Billed to the flat&rsquo;s tenant only. If the owner lives in the flat there is no tenant, so this
            rule is not charged for it.
          </div>
        )}
      </div>

      {/* Generate */}
      <div style={styles.card}>
        <h2 style={styles.cardTitle}>Generate Monthly Charges</h2>
        <p style={styles.cardSub}>
          Creates one bill per flat from the active rules. Running the same month again will not create duplicates.
        </p>
        <div style={styles.formRow}>
          <div style={styles.field}>
            <label style={styles.label}>Billing month</label>
            <input type="month" style={styles.input} value={genMonth} onChange={(e) => setGenMonth(e.target.value)} />
          </div>
          <button style={styles.primaryBtn} onClick={handleGenerate} disabled={busy || !buildingId}>
            <Play size={15} /> {busy ? 'Working...' : 'Generate charges'}
          </button>
        </div>
      </div>

      {/* Ledger */}
      <div style={styles.card}>
        <div style={styles.ledgerHeader}>
          <div>
            <h2 style={styles.cardTitle}>Billing &amp; Payment Ledger</h2>
            <p style={{ ...styles.cardSub, marginBottom: 0 }}>Clear the month to see every month.</p>
          </div>
          <div style={{ display: 'flex', gap: '12px', flexWrap: 'wrap' }}>
            <div style={styles.field}>
              <label style={styles.label}>Status</label>
              <select
                style={styles.input}
                value={statusFilter}
                onChange={(e) => setStatusFilter(e.target.value)}
              >
                <option value="ALL">All statuses</option>
                <option value="PENDING">Pending</option>
                <option value="PAID">Paid</option>
                <option value="CANCELLED">Cancelled</option>
              </select>
            </div>
            <div style={styles.field}>
              <label style={styles.label}>Month</label>
              <input
                type="month"
                style={styles.input}
                value={filterMonth}
                onChange={(e) => setFilterMonth(e.target.value)}
              />
            </div>
          </div>
        </div>

        <div style={styles.tableWrap}>
          <table style={styles.table}>
            <thead>
              <tr>
                <th style={styles.th}>Unit &amp; Invoice</th>
                <th style={styles.th}>Month</th>
                <th style={styles.th}>Breakdown</th>
                <th style={{ ...styles.th, textAlign: 'right' }}>Total</th>
                <th style={styles.th}>Status &amp; Payment</th>
                <th style={styles.th}>Actions</th>
              </tr>
            </thead>
            <tbody>
              {visibleCharges.length === 0 && (
                <tr>
                  <td style={styles.td} colSpan={6}>
                    <span style={styles.muted}>No bills for this selection yet.</span>
                  </td>
                </tr>
              )}
              {visibleCharges.map((c) => {
                const payments = c.payments || [];
                const verifiedPayment = payments.find((p) => p.status === 'VERIFIED');
                const pendingPayment = payments.find((p) => p.status === 'PENDING_VERIFICATION');
                const latestSlipPayment = payments.find((p) => p.hasSlip);
                return (
                  <tr key={c.id}>
                    <td style={styles.td}>
                      <div style={{ fontWeight: 600 }}>{c.unitNumber}</div>
                      {c.invoiceNumber && <div style={styles.monoSmall}>{c.invoiceNumber}</div>}
                      <span style={c.payerType === 'OWNER' ? styles.ownerPayerTag : styles.payerTag}>
                        {PAYER_LABELS[c.payerType] || PAYER_LABELS.RESIDENT}
                      </span>
                    </td>
                    <td style={styles.td}>{formatMonth(c.billingMonth)}</td>
                    <td style={styles.td}>
                      <Breakdown items={c.items} />
                    </td>
                    <td style={{ ...styles.td, textAlign: 'right', fontWeight: 600 }} className="tabular-nums">
                      <span style={styles.num}>{money(c.totalAmount)}</span>
                    </td>
                    <td style={styles.td}>
                      <StatusBadge status={c.status} />
                      {verifiedPayment && (
                        <div style={styles.itemLine}>
                          Receipt: <strong>{verifiedPayment.receiptNumber}</strong> ({methodLabel(verifiedPayment.paymentMethod)})
                        </div>
                      )}
                      {pendingPayment && (
                        <div style={styles.itemLine}>
                          Slip pending verification ({methodLabel(pendingPayment.paymentMethod)})
                        </div>
                      )}
                    </td>
                    <td style={styles.td}>
                      <div style={{ display: 'flex', gap: '8px', flexWrap: 'wrap' }}>
                        {c.status === 'PENDING' && !pendingPayment && (
                          <button
                            style={styles.secondaryBtn}
                            onClick={() => {
                              clearMessages();
                              setRecordModalCharge(c);
                            }}
                          >
                            <Banknote size={14} /> Record payment
                          </button>
                        )}
                        {verifiedPayment && (
                          <button style={styles.secondaryBtn} onClick={() => handleDownloadReceipt(verifiedPayment)}>
                            <FileDown size={14} /> Receipt PDF
                          </button>
                        )}
                        {latestSlipPayment && (
                          <button style={styles.secondaryBtn} onClick={() => handleDownloadSlip(latestSlipPayment)}>
                            <Paperclip size={14} /> Slip
                          </button>
                        )}
                      </div>
                    </td>
                  </tr>
                );
              })}
            </tbody>
            {visibleCharges.length > 0 && (
              <tfoot>
                <tr>
                  <td style={{ ...styles.td, fontWeight: 700 }} colSpan={3}>
                    Total ({visibleCharges.length} bills)
                  </td>
                  <td style={{ ...styles.td, textAlign: 'right', fontWeight: 700 }} className="tabular-nums">
                    <span style={styles.num}>{money(totalShown)}</span>
                  </td>
                  <td style={styles.td} colSpan={2}></td>
                </tr>
              </tfoot>
            )}
          </table>
        </div>
      </div>

      {/* Record offline payment modal */}
      {recordModalCharge && (
        <div style={styles.modalBackdrop}>
          <div style={styles.modal}>
            <h3 style={styles.cardTitle}>Record Offline Payment</h3>
            <p style={styles.cardSub}>
              Unit {recordModalCharge.unitNumber} &middot; {formatMonth(recordModalCharge.billingMonth)} &middot;{' '}
              <strong>{money(recordModalCharge.totalAmount)}</strong> ({recordModalCharge.invoiceNumber})
            </p>
            <form onSubmit={handleRecordOffline} style={{ display: 'flex', flexDirection: 'column', gap: '12px' }}>
              <div style={styles.field}>
                <label style={styles.label}>Payment Method</label>
                <select
                  style={styles.input}
                  value={recordForm.paymentMethod}
                  onChange={(e) => setRecordForm({ ...recordForm, paymentMethod: e.target.value })}
                >
                  {OFFLINE_METHODS.map((m) => (
                    <option key={m.value} value={m.value}>
                      {m.label}
                    </option>
                  ))}
                </select>
              </div>
              <div style={styles.field}>
                <label style={styles.label}>Transaction / Receipt Reference (optional)</label>
                <input
                  style={styles.input}
                  placeholder="e.g. Cash book #104 or bank txn ID"
                  value={recordForm.transactionReference}
                  onChange={(e) => setRecordForm({ ...recordForm, transactionReference: e.target.value })}
                />
              </div>
              <div style={styles.field}>
                <label style={styles.label}>Notes (optional)</label>
                <input
                  style={styles.input}
                  placeholder="Received at management office"
                  value={recordForm.notes}
                  onChange={(e) => setRecordForm({ ...recordForm, notes: e.target.value })}
                />
              </div>
              <div style={styles.modalActions}>
                <button
                  type="button"
                  style={styles.secondaryBtn}
                  onClick={() => setRecordModalCharge(null)}
                  disabled={busy}
                >
                  Cancel
                </button>
                <button type="submit" style={styles.primaryBtn} disabled={busy}>
                  <CheckCircle2 size={15} /> {busy ? 'Saving...' : 'Confirm & Issue Receipt'}
                </button>
              </div>
            </form>
          </div>
        </div>
      )}
    </>
  );
}

/* ------------------------------------------------------------------ */
/* Resident view                                                       */
/* ------------------------------------------------------------------ */
function ResidentView() {
  const [charges, setCharges] = useState([]);
  const [loading, setLoading] = useState(true);
  const [statusFilter, setStatusFilter] = useState('ALL');
  const [onlineModalCharge, setOnlineModalCharge] = useState(null);
  const [onlineChannel, setOnlineChannel] = useState(ONLINE_CHANNELS[0].value);
  const [onlineNote, setOnlineNote] = useState('');
  const [slipModalCharge, setSlipModalCharge] = useState(null);
  const [slipMethod, setSlipMethod] = useState(MANUAL_METHODS[0].value);
  const [slipRef, setSlipRef] = useState('');
  const [slipNote, setSlipNote] = useState('');
  const [slipFile, setSlipFile] = useState(null);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');
  const [success, setSuccess] = useState('');

  const loadMyCharges = useCallback(async () => {
    try {
      const data = await getMyServiceCharges();
      setCharges(Array.isArray(data) ? data : []);
    } catch (err) {
      setError(err.message || 'Could not load your charges.');
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    loadMyCharges();
  }, [loadMyCharges]);

  const clearMessages = () => {
    setError('');
    setSuccess('');
  };

  const handlePayOnline = async (e) => {
    e.preventDefault();
    if (!onlineModalCharge) return;
    clearMessages();
    setBusy(true);
    try {
      const selected = ONLINE_CHANNELS.find((c) => c.value === onlineChannel) || ONLINE_CHANNELS[0];
      const payment = await payServiceChargeOnline(onlineModalCharge.id, {
        paymentMethod: selected.value,
        gatewayChannel: selected.channel,
        notes: onlineNote,
      });
      setOnlineModalCharge(null);
      setOnlineNote('');
      setSuccess(
        `Online payment successful (${payment.transactionReference}). Receipt ${payment.receiptNumber} is ready to download.`
      );
      await loadMyCharges();
    } catch (err) {
      setError(err.message || 'Online payment simulation failed.');
    } finally {
      setBusy(false);
    }
  };

  const handleSubmitSlip = async (e) => {
    e.preventDefault();
    if (!slipModalCharge) return;
    clearMessages();
    if (!slipFile) {
      setError('Please select a payment slip image or PDF to upload.');
      return;
    }
    setBusy(true);
    try {
      const fd = new FormData();
      fd.append('paymentMethod', slipMethod);
      if (slipRef.trim()) fd.append('transactionReference', slipRef.trim());
      if (slipNote.trim()) fd.append('notes', slipNote.trim());
      fd.append('file', slipFile);

      await submitManualPayment(slipModalCharge.id, fd);
      setSlipModalCharge(null);
      setSlipRef('');
      setSlipNote('');
      setSlipFile(null);
      setSuccess('Payment slip uploaded and sent to your building manager for verification.');
      await loadMyCharges();
    } catch (err) {
      setError(err.message || 'Could not upload payment slip.');
    } finally {
      setBusy(false);
    }
  };

  const handleDownloadReceipt = async (payment) => {
    clearMessages();
    try {
      const file = await downloadPaymentReceiptPdf(
        payment.id,
        `barilog-receipt-${payment.receiptNumber || payment.id}.pdf`
      );
      triggerBlobDownload(file);
    } catch (err) {
      setError(err.message || 'Could not download receipt PDF.');
    }
  };

  const handleDownloadSlip = async (payment) => {
    clearMessages();
    try {
      const file = await downloadPaymentSlip(payment.id, payment.slipFileName || `slip-${payment.id}`);
      triggerBlobDownload(file);
    } catch (err) {
      setError(err.message || 'Could not download slip.');
    }
  };

  if (loading) {
    return <div style={styles.card}>Loading your bills...</div>;
  }

  const totalPending = charges
    .filter((c) => c.status === 'PENDING')
    .reduce((sum, c) => sum + Number(c.totalAmount || 0), 0);
  const totalPaid = charges
    .filter((c) => c.status === 'PAID')
    .reduce((sum, c) => sum + Number(c.totalAmount || 0), 0);
  const awaitingVerificationCount = charges.filter((c) =>
    (c.payments || []).some((p) => p.status === 'PENDING_VERIFICATION')
  ).length;

  const visibleCharges = charges.filter((c) => statusFilter === 'ALL' || c.status === statusFilter);

  return (
    <>
      {error && <div style={styles.errorBanner}>{error}</div>}
      {success && <div style={styles.successBanner}>{success}</div>}

      {charges.length > 0 && (
        <div style={styles.summaryGrid}>
          <div style={styles.summaryCard}>
            <div style={styles.summaryLabel}>Outstanding Dues</div>
            <div style={styles.summaryValue} className="tabular-nums">
              {money(totalPending)}
            </div>
          </div>
          <div style={styles.summaryCard}>
            <div style={styles.summaryLabel}>Total Paid</div>
            <div style={{ ...styles.summaryValue, color: '#065F46' }} className="tabular-nums">
              {money(totalPaid)}
            </div>
          </div>
          <div style={styles.summaryCard}>
            <div style={styles.summaryLabel}>Awaiting Manager Verification</div>
            <div style={styles.summaryValue}>{awaitingVerificationCount}</div>
          </div>
          <div style={{ ...styles.summaryCard, justifyContent: 'center' }}>
            <label style={styles.label}>Filter Bills</label>
            <select
              style={styles.input}
              value={statusFilter}
              onChange={(e) => setStatusFilter(e.target.value)}
            >
              <option value="ALL">All bills ({charges.length})</option>
              <option value="PENDING">Pending</option>
              <option value="PAID">Paid</option>
            </select>
          </div>
        </div>
      )}

      {visibleCharges.length === 0 && !error && (
        <div style={styles.card}>
          <div style={styles.empty}>
            {charges.length === 0 ? 'You have no service charges yet.' : 'No bills match the selected status.'}
          </div>
        </div>
      )}

      {visibleCharges.map((c) => {
        const payments = c.payments || [];
        const verifiedPayment = payments.find((p) => p.status === 'VERIFIED');
        const pendingPayment = payments.find((p) => p.status === 'PENDING_VERIFICATION');
        const canPay = c.status === 'PENDING' && !pendingPayment;

        return (
          <div key={c.id} style={styles.card}>
            <div style={styles.ledgerHeader}>
              <div>
                <h2 style={styles.cardTitle}>
                  {formatMonth(c.billingMonth)} &middot; Unit {c.unitNumber}
                </h2>
                {c.invoiceNumber && <div style={styles.monoSmall}>Invoice: {c.invoiceNumber}</div>}
                <span style={c.payerType === 'OWNER' ? styles.ownerPayerTag : styles.payerTag}>
                  {c.payerType === 'OWNER' ? 'Flat owner charge' : 'Occupant bill'}
                </span>
              </div>
              <StatusBadge status={c.status} />
            </div>

            <Breakdown items={c.items} />

            <div style={styles.residentFooter}>
              <div style={styles.residentTotalText} className="tabular-nums">
                Total due: <span style={styles.num}>{money(c.totalAmount)}</span>
              </div>

              <div style={{ display: 'flex', gap: '10px', flexWrap: 'wrap' }}>
                {canPay && (
                  <>
                    <button
                      style={styles.primaryBtn}
                      onClick={() => {
                        clearMessages();
                        setOnlineModalCharge(c);
                      }}
                    >
                      <CreditCard size={15} /> Pay Online
                    </button>
                    <button
                      style={styles.secondaryBtn}
                      onClick={() => {
                        clearMessages();
                        setSlipModalCharge(c);
                      }}
                    >
                      <Upload size={15} /> Upload Payment Slip
                    </button>
                  </>
                )}
                {verifiedPayment && (
                  <button style={styles.primaryBtn} onClick={() => handleDownloadReceipt(verifiedPayment)}>
                    <FileDown size={15} /> Download Receipt PDF
                  </button>
                )}
              </div>
            </div>

            {payments.length > 0 && (
              <div style={styles.paymentHistoryBox}>
                <div style={styles.paymentHistoryTitle}>Payment History</div>
                {payments.map((p) => (
                  <div key={p.id} style={styles.paymentRow}>
                    <div>
                      <div style={{ display: 'flex', alignItems: 'center', gap: '8px', flexWrap: 'wrap' }}>
                        <StatusBadge status={p.status} />
                        <span style={{ fontWeight: 600, fontSize: '13px' }}>{methodLabel(p.paymentMethod)}</span>
                        <span style={styles.itemLine}>{formatTimestamp(p.submittedAt)}</span>
                      </div>
                      {p.transactionReference && (
                        <div style={styles.itemLine}>Ref: {p.transactionReference}</div>
                      )}
                      {p.receiptNumber && (
                        <div style={styles.itemLine}>
                          Receipt #: <strong>{p.receiptNumber}</strong>
                        </div>
                      )}
                      {p.verificationNote && (
                        <div style={styles.itemLine}>Manager note: {p.verificationNote}</div>
                      )}
                    </div>
                    <div style={{ display: 'flex', gap: '8px', alignItems: 'center' }}>
                      {p.hasSlip && (
                        <button style={styles.secondaryBtn} onClick={() => handleDownloadSlip(p)}>
                          <Paperclip size={14} /> Slip
                        </button>
                      )}
                      {p.status === 'VERIFIED' && (
                        <button style={styles.secondaryBtn} onClick={() => handleDownloadReceipt(p)}>
                          <FileDown size={14} /> PDF
                        </button>
                      )}
                    </div>
                  </div>
                ))}
              </div>
            )}
          </div>
        );
      })}

      {/* Online Payment Simulation Modal */}
      {onlineModalCharge && (
        <div style={styles.modalBackdrop}>
          <div style={styles.modal}>
            <h3 style={styles.cardTitle}>Online Payment Simulation</h3>
            <p style={styles.cardSub}>
              {onlineModalCharge.invoiceNumber} &middot; {formatMonth(onlineModalCharge.billingMonth)} &middot;{' '}
              <strong>{money(onlineModalCharge.totalAmount)}</strong>
            </p>
            <form onSubmit={handlePayOnline} style={{ display: 'flex', flexDirection: 'column', gap: '12px' }}>
              <div style={styles.field}>
                <label style={styles.label}>Simulated Payment Gateway</label>
                <select
                  style={styles.input}
                  value={onlineChannel}
                  onChange={(e) => setOnlineChannel(e.target.value)}
                >
                  {ONLINE_CHANNELS.map((c) => (
                    <option key={c.value} value={c.value}>
                      {c.label}
                    </option>
                  ))}
                </select>
              </div>
              <div style={styles.field}>
                <label style={styles.label}>Reference / Note (optional)</label>
                <input
                  style={styles.input}
                  placeholder="e.g. Paid for December dues"
                  value={onlineNote}
                  onChange={(e) => setOnlineNote(e.target.value)}
                />
              </div>
              <div style={styles.hint}>
                Simulates an instant gateway checkout, generates a transaction reference, marks the bill PAID, and issues
                your PDF receipt.
              </div>
              <div style={styles.modalActions}>
                <button
                  type="button"
                  style={styles.secondaryBtn}
                  onClick={() => setOnlineModalCharge(null)}
                  disabled={busy}
                >
                  Cancel
                </button>
                <button type="submit" style={styles.primaryBtn} disabled={busy}>
                  <CreditCard size={15} /> {busy ? 'Processing...' : `Pay ${money(onlineModalCharge.totalAmount)}`}
                </button>
              </div>
            </form>
          </div>
        </div>
      )}

      {/* Manual Payment Slip Upload Modal */}
      {slipModalCharge && (
        <div style={styles.modalBackdrop}>
          <div style={styles.modal}>
            <h3 style={styles.cardTitle}>Upload Manual Payment Slip</h3>
            <p style={styles.cardSub}>
              {slipModalCharge.invoiceNumber} &middot; {formatMonth(slipModalCharge.billingMonth)} &middot;{' '}
              <strong>{money(slipModalCharge.totalAmount)}</strong>
            </p>
            <form onSubmit={handleSubmitSlip} style={{ display: 'flex', flexDirection: 'column', gap: '12px' }}>
              <div style={styles.field}>
                <label style={styles.label}>Payment Method</label>
                <select
                  style={styles.input}
                  value={slipMethod}
                  onChange={(e) => setSlipMethod(e.target.value)}
                >
                  {MANUAL_METHODS.map((m) => (
                    <option key={m.value} value={m.value}>
                      {m.label}
                    </option>
                  ))}
                </select>
              </div>
              <div style={styles.field}>
                <label style={styles.label}>Transaction / Deposit Reference</label>
                <input
                  style={styles.input}
                  placeholder="e.g. TXN-994821 or Bank Slip #12"
                  value={slipRef}
                  onChange={(e) => setSlipRef(e.target.value)}
                />
              </div>
              <div style={styles.field}>
                <label style={styles.label}>Payment Slip (PNG, JPG, WEBP, or PDF — max 2 MB)</label>
                <input
                  type="file"
                  accept="image/png,image/jpeg,image/webp,application/pdf"
                  onChange={(e) => setSlipFile(e.target.files?.[0] || null)}
                />
              </div>
              <div style={styles.field}>
                <label style={styles.label}>Notes (optional)</label>
                <input
                  style={styles.input}
                  placeholder="Any details for the building manager"
                  value={slipNote}
                  onChange={(e) => setSlipNote(e.target.value)}
                />
              </div>
              <div style={styles.modalActions}>
                <button
                  type="button"
                  style={styles.secondaryBtn}
                  onClick={() => setSlipModalCharge(null)}
                  disabled={busy}
                >
                  Cancel
                </button>
                <button type="submit" style={styles.primaryBtn} disabled={busy}>
                  <Upload size={15} /> {busy ? 'Uploading...' : 'Submit for Verification'}
                </button>
              </div>
            </form>
          </div>
        </div>
      )}
    </>
  );
}

/* ------------------------------------------------------------------ */
/* Page                                                                */
/* ------------------------------------------------------------------ */
export default function ServiceCharges() {
  const { user } = useContext(AuthContext);
  const role = String(user?.role || '');
  const isManager = role.includes('MANAGER') || role.includes('ADMIN');

  return (
    <div style={styles.page}>
      <div style={styles.header}>
        <div style={styles.headerIcon}>
          <Receipt size={20} />
        </div>
        <div>
          <h1 style={styles.title}>Service Charges &amp; Bill Payments</h1>
          <p style={styles.subtitle}>
            {isManager
              ? 'Configure charge rules, generate monthly bills, verify resident payment slips, and issue PDF receipts.'
              : 'View your monthly dues, pay online or upload a payment slip, and download official PDF receipts.'}
          </p>
        </div>
      </div>
      {isManager ? <ManagerView /> : <ResidentView />}
    </div>
  );
}

const styles = {
  page: {
    display: 'flex',
    flexDirection: 'column',
    gap: '20px',
  },
  header: {
    display: 'flex',
    alignItems: 'center',
    gap: '14px',
  },
  headerIcon: {
    width: '40px',
    height: '40px',
    borderRadius: '10px',
    backgroundColor: 'var(--brand-tint)',
    color: 'var(--brand-primary)',
    display: 'flex',
    alignItems: 'center',
    justifyContent: 'center',
    flexShrink: 0,
  },
  title: {
    margin: 0,
    fontSize: '22px',
    fontWeight: 700,
    color: 'var(--text-primary)',
  },
  subtitle: {
    margin: '2px 0 0',
    fontSize: '13.5px',
    color: 'var(--text-secondary)',
  },
  card: {
    backgroundColor: 'var(--bg-surface)',
    border: '1px solid var(--border-hairline)',
    borderRadius: '12px',
    padding: '20px',
  },
  summaryGrid: {
    display: 'grid',
    gridTemplateColumns: 'repeat(auto-fit, minmax(190px, 1fr))',
    gap: '14px',
  },
  summaryCard: {
    backgroundColor: 'var(--bg-surface)',
    border: '1px solid var(--border-hairline)',
    borderRadius: '12px',
    padding: '16px 18px',
    display: 'flex',
    flexDirection: 'column',
    gap: '6px',
  },
  summaryLabel: {
    fontSize: '12px',
    fontWeight: 600,
    color: 'var(--text-muted)',
    textTransform: 'uppercase',
    letterSpacing: '0.04em',
  },
  summaryValue: {
    fontSize: '20px',
    fontWeight: 700,
    color: 'var(--text-primary)',
  },
  payerTag: {
    display: 'inline-block',
    marginTop: '4px',
    padding: '2px 8px',
    borderRadius: '999px',
    fontSize: '11px',
    fontWeight: 600,
    backgroundColor: 'var(--bg-surface-raised, #F1F5F9)',
    color: 'var(--text-secondary)',
    border: '1px solid var(--border-hairline)',
  },
  ownerPayerTag: {
    display: 'inline-block',
    marginTop: '4px',
    padding: '2px 8px',
    borderRadius: '999px',
    fontSize: '11px',
    fontWeight: 600,
    backgroundColor: 'var(--brand-tint)',
    color: 'var(--brand-primary)',
    border: '1px solid var(--border-hairline)',
  },
  cardTitle: {
    margin: '0 0 4px',
    fontSize: '16px',
    fontWeight: 700,
    color: 'var(--text-primary)',
  },
  cardSub: {
    margin: '0 0 16px',
    fontSize: '13px',
    color: 'var(--text-secondary)',
  },
  label: {
    display: 'block',
    fontSize: '12px',
    fontWeight: 600,
    color: 'var(--text-secondary)',
    marginBottom: '6px',
  },
  input: {
    padding: '9px 12px',
    border: '1px solid var(--border-hairline)',
    borderRadius: '8px',
    fontSize: '13.5px',
    backgroundColor: 'var(--bg-surface)',
    color: 'var(--text-primary)',
    fontFamily: 'inherit',
  },
  field: {
    display: 'flex',
    flexDirection: 'column',
  },
  formRow: {
    display: 'flex',
    flexWrap: 'wrap',
    alignItems: 'flex-end',
    gap: '14px',
    marginTop: '16px',
  },
  checkLabel: {
    display: 'flex',
    alignItems: 'center',
    gap: '8px',
    fontSize: '13px',
    color: 'var(--text-secondary)',
    paddingBottom: '10px',
  },
  hint: {
    marginTop: '10px',
    fontSize: '12px',
    color: 'var(--text-muted)',
  },
  primaryBtn: {
    display: 'inline-flex',
    alignItems: 'center',
    gap: '6px',
    padding: '9px 15px',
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
    padding: '7px 12px',
    borderRadius: '8px',
    border: '1px solid var(--border-hairline)',
    backgroundColor: 'var(--bg-surface)',
    color: 'var(--text-primary)',
    fontSize: '12.5px',
    fontWeight: 600,
    cursor: 'pointer',
  },
  approveBtn: {
    display: 'inline-flex',
    alignItems: 'center',
    gap: '5px',
    padding: '6px 11px',
    borderRadius: '7px',
    border: 'none',
    backgroundColor: '#059669',
    color: '#FFFFFF',
    fontSize: '12.5px',
    fontWeight: 600,
    cursor: 'pointer',
  },
  rejectBtn: {
    display: 'inline-flex',
    alignItems: 'center',
    gap: '5px',
    padding: '6px 11px',
    borderRadius: '7px',
    border: 'none',
    backgroundColor: '#DC2626',
    color: '#FFFFFF',
    fontSize: '12.5px',
    fontWeight: 600,
    cursor: 'pointer',
  },
  verifyActions: {
    display: 'flex',
    alignItems: 'center',
    gap: '6px',
    flexWrap: 'wrap',
  },
  iconBtn: {
    padding: '6px',
    borderRadius: '6px',
    border: 'none',
    background: 'transparent',
    color: 'var(--text-secondary)',
    cursor: 'pointer',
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
    fontSize: '11px',
    fontWeight: 600,
    letterSpacing: '0.04em',
    textTransform: 'uppercase',
    color: 'var(--text-muted)',
    padding: '8px 12px',
  },
  td: {
    padding: '10px 12px',
    borderTop: '1px solid var(--border-hairline)',
    fontSize: '13.5px',
    color: 'var(--text-primary)',
    verticalAlign: 'top',
  },
  num: {
    fontVariantNumeric: 'tabular-nums',
  },
  monoSmall: {
    fontSize: '11.5px',
    color: 'var(--text-muted)',
    fontFamily: 'monospace',
    marginTop: '2px',
  },
  itemLine: {
    fontSize: '12.5px',
    color: 'var(--text-secondary)',
    lineHeight: 1.6,
  },
  muted: {
    color: 'var(--text-muted)',
  },
  badge: {
    display: 'inline-block',
    fontSize: '11px',
    fontWeight: 700,
    padding: '3px 10px',
    borderRadius: '999px',
  },
  ledgerHeader: {
    display: 'flex',
    justifyContent: 'space-between',
    alignItems: 'flex-end',
    gap: '14px',
    marginBottom: '12px',
    flexWrap: 'wrap',
  },
  residentFooter: {
    marginTop: '14px',
    paddingTop: '12px',
    borderTop: '1px solid var(--border-hairline)',
    display: 'flex',
    justifyContent: 'space-between',
    alignItems: 'center',
    gap: '12px',
    flexWrap: 'wrap',
  },
  residentTotalText: {
    fontSize: '15px',
    fontWeight: 700,
    color: 'var(--text-primary)',
  },
  paymentHistoryBox: {
    marginTop: '14px',
    padding: '12px 14px',
    borderRadius: '8px',
    backgroundColor: 'var(--bg-canvas)',
    border: '1px solid var(--border-hairline)',
    display: 'flex',
    flexDirection: 'column',
    gap: '10px',
  },
  paymentHistoryTitle: {
    fontSize: '11.5px',
    fontWeight: 700,
    textTransform: 'uppercase',
    letterSpacing: '0.04em',
    color: 'var(--text-muted)',
  },
  paymentRow: {
    display: 'flex',
    justifyContent: 'space-between',
    alignItems: 'center',
    gap: '12px',
    flexWrap: 'wrap',
    paddingTop: '6px',
    borderTop: '1px solid var(--border-hairline)',
  },
  empty: {
    padding: '24px',
    textAlign: 'center',
    fontSize: '14px',
    color: 'var(--text-muted)',
  },
  errorBanner: {
    padding: '12px 16px',
    borderRadius: '8px',
    backgroundColor: '#FEE2E2',
    color: '#991B1B',
    fontSize: '13.5px',
  },
  successBanner: {
    padding: '12px 16px',
    borderRadius: '8px',
    backgroundColor: '#D1FAE5',
    color: '#065F46',
    fontSize: '13.5px',
  },
  modalBackdrop: {
    position: 'fixed',
    inset: 0,
    backgroundColor: 'rgba(15, 23, 42, 0.45)',
    display: 'flex',
    alignItems: 'center',
    justifyContent: 'center',
    zIndex: 1000,
    padding: '16px',
  },
  modal: {
    width: '100%',
    maxWidth: '460px',
    backgroundColor: 'var(--bg-surface)',
    borderRadius: '14px',
    padding: '22px',
    border: '1px solid var(--border-hairline)',
    boxShadow: '0 20px 45px rgba(15, 23, 42, 0.2)',
  },
  modalActions: {
    display: 'flex',
    justifyContent: 'flex-end',
    gap: '10px',
    marginTop: '8px',
  },
};
