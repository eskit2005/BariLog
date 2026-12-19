import React, { useCallback, useContext, useEffect, useState } from 'react';
import { useOutletContext } from 'react-router-dom';
import {
  Briefcase,
  Download,
  Edit3,
  Eye,
  FileText,
  FileUp,
  Plus,
  Scale,
  Search,
  ShieldAlert,
  ShieldCheck,
  Star,
  X,
} from 'lucide-react';
import { AuthContext } from '../../context/AuthContext';
import { modalStyles } from '../../components/modals/CreateBuildingModal';
import {
  createVendor,
  createVendorInvoice,
  createWarrantyRecord,
  fetchVendorAttachment,
  getPreventiveSchedules,
  getRepairJobs,
  getVendor,
  getVendorInvoices,
  getVendorQuotations,
  getVendors,
  getWarrantyRecords,
  updateVendor,
  updateVendorInvoice,
  updateWarrantyRecord,
  uploadInvoiceDocument,
  uploadInvoiceReceipt,
  uploadWarrantyDocument,
} from '../../services/api';
import QuotationComparisonView from './QuotationComparisonView';

const CURRENCY = '৳';
const MAX_BYTES = 5 * 1024 * 1024;
const ACCEPT = '.pdf,.png,.jpg,.jpeg,.webp,application/pdf,image/png,image/jpeg,image/webp';
const todayISO = () => new Date().toISOString().slice(0, 10);

const SPECIALTY_SUGGESTIONS = [
  'Plumbing',
  'Electrical',
  'Elevator Maintenance',
  'Generator Maintenance',
  'General Repairs',
  'Cleaning & Sanitation',
  'Fire Safety',
];

const money = (value) =>
  `${CURRENCY} ${Number(value || 0).toLocaleString('en-US', {
    minimumFractionDigits: 2,
    maximumFractionDigits: 2,
  })}`;

export const VendorDirectoryView = () => {
  const { user } = useContext(AuthContext);
  const { selectedBuildingId, buildings } = useOutletContext();
  const isManager = user?.role === 'MANAGER' || user?.role === 'ADMIN';

  const activeBuildingId = selectedBuildingId || buildings?.[0]?.id || null;
  const currentBuilding = buildings?.find((b) => Number(b.id) === Number(activeBuildingId));

  const [tab, setTab] = useState('VENDORS');
  const [vendors, setVendors] = useState([]);
  const [invoices, setInvoices] = useState([]);
  const [warranties, setWarranties] = useState([]);
  const [jobs, setJobs] = useState([]);
  const [quotations, setQuotations] = useState([]);
  const [schedules, setSchedules] = useState([]);

  const [search, setSearch] = useState('');
  const [approvedOnly, setApprovedOnly] = useState(false);

  const [loading, setLoading] = useState(false);
  const [error, setError] = useState('');
  const [success, setSuccess] = useState('');

  // Vendor Create / Edit Modal
  const [vendorModalOpen, setVendorModalOpen] = useState(false);
  const [editingVendor, setEditingVendor] = useState(null);
  const [vendorForm, setVendorForm] = useState({
    name: '',
    companyName: '',
    tradeSpecialty: 'Plumbing',
    contactPerson: '',
    phoneNumber: '',
    email: '',
    address: '',
    rating: '',
    isApproved: true,
    notes: '',
  });
  const [savingVendor, setSavingVendor] = useState(false);

  // Vendor Detail Modal
  const [detailVendor, setDetailVendor] = useState(null);

  // Invoice Modal
  const [invoiceModalOpen, setInvoiceModalOpen] = useState(false);
  const [editingInvoice, setEditingInvoice] = useState(null);
  const [invoiceForm, setInvoiceForm] = useState({
    vendorId: '',
    repairJobId: '',
    quotationId: '',
    invoiceNumber: '',
    invoiceDate: todayISO(),
    amount: '',
    paymentStatus: 'UNPAID',
    paymentDate: '',
    notes: '',
  });
  const [invoiceFile, setInvoiceFile] = useState(null);
  const [receiptFile, setReceiptFile] = useState(null);
  const [savingInvoice, setSavingInvoice] = useState(false);

  // Warranty Modal
  const [warrantyModalOpen, setWarrantyModalOpen] = useState(false);
  const [editingWarranty, setEditingWarranty] = useState(null);
  const [warrantyForm, setWarrantyForm] = useState({
    equipmentName: '',
    preventiveScheduleId: '',
    vendorId: '',
    supplierName: '',
    warrantyNumber: '',
    startDate: todayISO(),
    expiryDate: '',
    notes: '',
  });
  const [warrantyFile, setWarrantyFile] = useState(null);
  const [savingWarranty, setSavingWarranty] = useState(false);

  const loadAll = useCallback(async () => {
    if (!activeBuildingId || !isManager) return;
    setLoading(true);
    setError('');
    try {
      const [vList, invList, warList, jobList, qList, schedList] = await Promise.all([
        getVendors(activeBuildingId, { approvedOnly, search: search.trim() }),
        getVendorInvoices(activeBuildingId),
        getWarrantyRecords(activeBuildingId),
        getRepairJobs(activeBuildingId),
        getVendorQuotations(activeBuildingId),
        getPreventiveSchedules(activeBuildingId).catch(() => []),
      ]);
      setVendors(Array.isArray(vList) ? vList : []);
      setInvoices(Array.isArray(invList) ? invList : []);
      setWarranties(Array.isArray(warList) ? warList : []);
      setJobs(Array.isArray(jobList) ? jobList : []);
      setQuotations(Array.isArray(qList) ? qList : []);
      setSchedules(Array.isArray(schedList) ? schedList : []);
    } catch (err) {
      setError(err.message || 'Could not load vendor management data.');
    } finally {
      setLoading(false);
    }
  }, [activeBuildingId, isManager, approvedOnly, search]);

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
          Repair Vendor and Quotation Management is restricted to Building Managers and System Administrators.
        </p>
      </div>
    );
  }

  const openVendorModal = (vendor = null) => {
    setError('');
    setSuccess('');
    setEditingVendor(vendor);
    if (vendor) {
      setVendorForm({
        name: vendor.name || '',
        companyName: vendor.companyName || '',
        tradeSpecialty: vendor.tradeSpecialty || 'Plumbing',
        contactPerson: vendor.contactPerson || '',
        phoneNumber: vendor.phoneNumber || '',
        email: vendor.email || '',
        address: vendor.address || '',
        rating: vendor.rating != null ? String(vendor.rating) : '',
        isApproved: Boolean(vendor.isApproved),
        notes: vendor.notes || '',
      });
    } else {
      setVendorForm({
        name: '',
        companyName: '',
        tradeSpecialty: 'Plumbing',
        contactPerson: '',
        phoneNumber: '',
        email: '',
        address: '',
        rating: '',
        isApproved: true,
        notes: '',
      });
    }
    setVendorModalOpen(true);
  };

  const handleSaveVendor = async (e) => {
    e.preventDefault();
    setSavingVendor(true);
    setError('');
    setSuccess('');
    try {
      const payload = {
        buildingId: Number(activeBuildingId),
        name: vendorForm.name.trim(),
        companyName: vendorForm.companyName.trim() || null,
        tradeSpecialty: vendorForm.tradeSpecialty.trim(),
        contactPerson: vendorForm.contactPerson.trim() || null,
        phoneNumber: vendorForm.phoneNumber.trim(),
        email: vendorForm.email.trim() || null,
        address: vendorForm.address.trim() || null,
        rating: vendorForm.rating !== '' ? Number(vendorForm.rating) : null,
        isApproved: Boolean(vendorForm.isApproved),
        notes: vendorForm.notes.trim() || null,
      };
      if (editingVendor) {
        await updateVendor(editingVendor.id, payload);
        setSuccess('Vendor profile updated.');
      } else {
        await createVendor(payload);
        setSuccess('Vendor registered in approved directory.');
      }
      setVendorModalOpen(false);
      await loadAll();
    } catch (err) {
      setError(err.message || 'Could not save vendor profile.');
    } finally {
      setSavingVendor(false);
    }
  };

  const handleViewVendorDetails = async (vendorId) => {
    setError('');
    try {
      const fresh = await getVendor(vendorId);
      setDetailVendor(fresh);
    } catch (err) {
      setError(err.message || 'Could not load vendor profile.');
    }
  };

  const openInvoiceModal = (inv = null) => {
    setError('');
    setSuccess('');
    setEditingInvoice(inv);
    setInvoiceFile(null);
    setReceiptFile(null);
    if (inv) {
      setInvoiceForm({
        vendorId: String(inv.vendorId || ''),
        repairJobId: inv.repairJobId ? String(inv.repairJobId) : '',
        quotationId: inv.quotationId ? String(inv.quotationId) : '',
        invoiceNumber: inv.invoiceNumber || '',
        invoiceDate: inv.invoiceDate || todayISO(),
        amount: inv.amount != null ? String(inv.amount) : '',
        paymentStatus: inv.paymentStatus || 'UNPAID',
        paymentDate: inv.paymentDate || '',
        notes: inv.notes || '',
      });
    } else {
      setInvoiceForm({
        vendorId: vendors[0] ? String(vendors[0].id) : '',
        repairJobId: '',
        quotationId: '',
        invoiceNumber: '',
        invoiceDate: todayISO(),
        amount: '',
        paymentStatus: 'UNPAID',
        paymentDate: '',
        notes: '',
      });
    }
    setInvoiceModalOpen(true);
  };

  const handleSaveInvoice = async (e) => {
    e.preventDefault();
    setSavingInvoice(true);
    setError('');
    setSuccess('');
    try {
      const payload = {
        buildingId: Number(activeBuildingId),
        vendorId: Number(invoiceForm.vendorId),
        repairJobId: invoiceForm.repairJobId ? Number(invoiceForm.repairJobId) : null,
        quotationId: invoiceForm.quotationId ? Number(invoiceForm.quotationId) : null,
        invoiceNumber: invoiceForm.invoiceNumber.trim(),
        invoiceDate: invoiceForm.invoiceDate,
        amount: Number(invoiceForm.amount),
        paymentStatus: invoiceForm.paymentStatus,
        paymentDate: invoiceForm.paymentDate || null,
        notes: invoiceForm.notes.trim() || null,
      };
      const saved = editingInvoice
        ? await updateVendorInvoice(editingInvoice.id, payload)
        : await createVendorInvoice(payload);

      if (invoiceFile && saved?.id) {
        await uploadInvoiceDocument(saved.id, invoiceFile);
      }
      if (receiptFile && saved?.id) {
        await uploadInvoiceReceipt(saved.id, receiptFile);
      }

      setInvoiceModalOpen(false);
      setSuccess(editingInvoice ? 'Vendor invoice updated.' : 'Vendor invoice archived.');
      await loadAll();
    } catch (err) {
      setError(err.message || 'Could not save vendor invoice.');
    } finally {
      setSavingInvoice(false);
    }
  };

  const openWarrantyModal = (war = null) => {
    setError('');
    setSuccess('');
    setEditingWarranty(war);
    setWarrantyFile(null);
    if (war) {
      setWarrantyForm({
        equipmentName: war.equipmentName || '',
        preventiveScheduleId: war.preventiveScheduleId ? String(war.preventiveScheduleId) : '',
        vendorId: war.vendorId ? String(war.vendorId) : '',
        supplierName: war.supplierName || '',
        warrantyNumber: war.warrantyNumber || '',
        startDate: war.startDate || todayISO(),
        expiryDate: war.expiryDate || '',
        notes: war.notes || '',
      });
    } else {
      setWarrantyForm({
        equipmentName: '',
        preventiveScheduleId: '',
        vendorId: '',
        supplierName: '',
        warrantyNumber: '',
        startDate: todayISO(),
        expiryDate: '',
        notes: '',
      });
    }
    setWarrantyModalOpen(true);
  };

  const handleSaveWarranty = async (e) => {
    e.preventDefault();
    setSavingWarranty(true);
    setError('');
    setSuccess('');
    try {
      const payload = {
        buildingId: Number(activeBuildingId),
        equipmentName: warrantyForm.equipmentName.trim(),
        preventiveScheduleId: warrantyForm.preventiveScheduleId
          ? Number(warrantyForm.preventiveScheduleId)
          : null,
        vendorId: warrantyForm.vendorId ? Number(warrantyForm.vendorId) : null,
        supplierName: warrantyForm.supplierName.trim() || null,
        warrantyNumber: warrantyForm.warrantyNumber.trim(),
        startDate: warrantyForm.startDate,
        expiryDate: warrantyForm.expiryDate,
        notes: warrantyForm.notes.trim() || null,
      };
      const saved = editingWarranty
        ? await updateWarrantyRecord(editingWarranty.id, payload)
        : await createWarrantyRecord(payload);

      if (warrantyFile && saved?.id) {
        await uploadWarrantyDocument(saved.id, warrantyFile);
      }

      setWarrantyModalOpen(false);
      setSuccess(editingWarranty ? 'Warranty record updated.' : 'Warranty record saved.');
      await loadAll();
    } catch (err) {
      setError(err.message || 'Could not save warranty record.');
    } finally {
      setSavingWarranty(false);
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
        a.download = fileName || 'document';
        document.body.appendChild(a);
        a.click();
        a.remove();
        setTimeout(() => URL.revokeObjectURL(url), 10000);
      }
    } catch (err) {
      if (tab) tab.close();
      setError(err.message || 'Could not open attachment.');
    }
  };

  const pickOptionalFile = (setter) => (e) => {
    const f = e.target.files?.[0] || null;
    if (f && f.size > MAX_BYTES) {
      setError('File must be 5 MB or smaller.');
      return;
    }
    setter(f);
  };

  return (
    <div style={styles.page}>
      {/* Page Header */}
      <div style={styles.header}>
        <div>
          <div style={styles.eyebrow}>FEATURE 12 · REPAIR VENDOR & QUOTATION MANAGEMENT</div>
          <h1 style={styles.title}>Vendors, Quotations & Warranties</h1>
          <p style={styles.subtitle}>
            Approved repair vendor directory, side-by-side bid comparison, archived invoices/receipts, and equipment warranties for{' '}
            <strong>{currentBuilding ? currentBuilding.name : 'your selected building'}</strong>.
          </p>
        </div>

        {activeBuildingId && tab === 'VENDORS' && (
          <button type="button" onClick={() => openVendorModal(null)} style={styles.primaryBtn}>
            <Plus size={16} />
            <span>Register Vendor</span>
          </button>
        )}
        {activeBuildingId && tab === 'INVOICES' && (
          <button type="button" onClick={() => openInvoiceModal(null)} style={styles.primaryBtn}>
            <Plus size={16} />
            <span>Archive Invoice</span>
          </button>
        )}
        {activeBuildingId && tab === 'WARRANTIES' && (
          <button type="button" onClick={() => openWarrantyModal(null)} style={styles.primaryBtn}>
            <Plus size={16} />
            <span>Add Warranty</span>
          </button>
        )}
      </div>

      {/* Navigation Tabs */}
      <div style={styles.toolbar}>
        <div style={styles.tabGroup}>
          {[
            { id: 'VENDORS', label: `Vendor Directory (${vendors.length})`, icon: Briefcase },
            { id: 'QUOTATIONS', label: `Quotations & Comparison (${jobs.length})`, icon: Scale },
            { id: 'INVOICES', label: `Invoices & Receipts (${invoices.length})`, icon: FileText },
            { id: 'WARRANTIES', label: `Equipment Warranties (${warranties.length})`, icon: ShieldCheck },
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

        {tab === 'VENDORS' && (
          <div style={{ display: 'flex', alignItems: 'center', gap: '10px', flexWrap: 'wrap' }}>
            <div style={styles.searchBox}>
              <Search size={14} color="var(--text-muted)" />
              <input
                type="text"
                placeholder="Search vendor or trade..."
                value={search}
                onChange={(e) => setSearch(e.target.value)}
                style={styles.searchInput}
              />
            </div>
            <label style={styles.checkLabel}>
              <input
                type="checkbox"
                checked={approvedOnly}
                onChange={(e) => setApprovedOnly(e.target.checked)}
              />
              <span>Approved only</span>
            </label>
          </div>
        )}
      </div>

      {error && <div style={styles.errorBanner}>{error}</div>}
      {success && <div style={styles.successBanner}>{success}</div>}

      {!activeBuildingId ? (
        <div style={styles.emptyCard}>
          Select or create a managed building from the header to manage vendors and quotations.
        </div>
      ) : (
        <>
          {/* TAB 1: VENDOR DIRECTORY */}
          {tab === 'VENDORS' && (
            <div style={styles.card}>
              {loading && vendors.length === 0 ? (
                <div style={styles.emptyInline}>Loading vendor directory...</div>
              ) : vendors.length === 0 ? (
                <div style={styles.emptyInline}>
                  No repair vendors registered yet. Click &ldquo;Register Vendor&rdquo; to add one.
                </div>
              ) : (
                <div style={styles.tableWrap}>
                  <table style={styles.table}>
                    <thead>
                      <tr>
                        <th style={styles.th}>Vendor</th>
                        <th style={styles.th}>Trade Specialty</th>
                        <th style={styles.th}>Contact</th>
                        <th style={styles.th}>Rating</th>
                        <th style={styles.th}>Status</th>
                        <th style={{ ...styles.th, textAlign: 'right' }}>Actions</th>
                      </tr>
                    </thead>
                    <tbody>
                      {vendors.map((v) => (
                        <tr key={v.id} style={styles.tr}>
                          <td style={styles.td}>
                            <div style={{ fontWeight: 600 }}>{v.name}</div>
                            {v.companyName && (
                              <div style={{ fontSize: '12px', color: 'var(--text-secondary)' }}>
                                {v.companyName}
                              </div>
                            )}
                          </td>
                          <td style={styles.td}>
                            <span style={styles.specialtyPill}>{v.tradeSpecialty}</span>
                          </td>
                          <td style={styles.td}>
                            <div>{v.contactPerson || '—'}</div>
                            <div className="tabular-nums" style={{ fontSize: '12px', color: 'var(--text-secondary)' }}>
                              {v.phoneNumber}
                              {v.email ? ` · ${v.email}` : ''}
                            </div>
                          </td>
                          <td className="tabular-nums" style={styles.td}>
                            {v.rating != null ? (
                              <span style={{ display: 'inline-flex', alignItems: 'center', gap: '4px', fontWeight: 600 }}>
                                <Star size={13} color="#D97706" fill="#D97706" />
                                {Number(v.rating).toFixed(1)}
                              </span>
                            ) : (
                              '—'
                            )}
                          </td>
                          <td style={styles.td}>
                            <span style={v.isApproved ? styles.approvedPill : styles.unapprovedPill}>
                              {v.isApproved ? 'Approved' : 'Unapproved'}
                            </span>
                          </td>
                          <td style={{ ...styles.td, textAlign: 'right' }}>
                            <div style={{ display: 'inline-flex', gap: '6px' }}>
                              <button
                                type="button"
                                onClick={() => handleViewVendorDetails(v.id)}
                                style={styles.iconBtn}
                              >
                                <Eye size={13} />
                                <span>Profile</span>
                              </button>
                              <button
                                type="button"
                                onClick={() => openVendorModal(v)}
                                style={styles.iconBtn}
                              >
                                <Edit3 size={13} />
                                <span>Edit</span>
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

          {/* TAB 2: QUOTATIONS & COMPARISON */}
          {tab === 'QUOTATIONS' && (
            <QuotationComparisonView
              buildingId={activeBuildingId}
              vendors={vendors}
              onChanged={loadAll}
            />
          )}

          {/* TAB 3: INVOICES & RECEIPTS */}
          {tab === 'INVOICES' && (
            <div style={styles.card}>
              <h2 style={styles.cardTitle}>Archived Vendor Invoices & Payment Receipts</h2>
              <p style={styles.cardSub}>
                Maintain finalized vendor bills, payment statuses, and attached invoice/receipt documents.
              </p>

              {invoices.length === 0 ? (
                <div style={styles.emptyInline}>No vendor invoices archived yet.</div>
              ) : (
                <div style={styles.tableWrap}>
                  <table style={styles.table}>
                    <thead>
                      <tr>
                        <th style={styles.th}>Invoice #</th>
                        <th style={styles.th}>Vendor & Job</th>
                        <th style={styles.th}>Invoice Date</th>
                        <th style={{ ...styles.th, textAlign: 'right' }}>Amount</th>
                        <th style={styles.th}>Payment Status</th>
                        <th style={styles.th}>Documents</th>
                        <th style={{ ...styles.th, textAlign: 'right' }}>Action</th>
                      </tr>
                    </thead>
                    <tbody>
                      {invoices.map((inv) => (
                        <tr key={inv.id} style={styles.tr}>
                          <td className="tabular-nums" style={{ ...styles.td, fontWeight: 600 }}>
                            {inv.invoiceNumber}
                          </td>
                          <td style={styles.td}>
                            <div style={{ fontWeight: 600 }}>{inv.vendorName}</div>
                            {inv.repairJobTitle && (
                              <div style={{ fontSize: '12px', color: 'var(--text-secondary)' }}>
                                Job: {inv.repairJobTitle}
                              </div>
                            )}
                          </td>
                          <td className="tabular-nums" style={styles.td}>{inv.invoiceDate}</td>
                          <td className="tabular-nums" style={{ ...styles.td, textAlign: 'right', fontWeight: 700 }}>
                            {money(inv.amount)}
                          </td>
                          <td style={styles.td}>
                            <span
                              style={
                                inv.paymentStatus === 'PAID'
                                  ? styles.approvedPill
                                  : styles.pendingPill
                              }
                            >
                              {inv.paymentStatus}
                            </span>
                            {inv.paymentDate && (
                              <div className="tabular-nums" style={{ fontSize: '11.5px', color: 'var(--text-muted)', marginTop: '2px' }}>
                                {inv.paymentDate}
                              </div>
                            )}
                          </td>
                          <td style={styles.td}>
                            <div style={{ display: 'flex', flexDirection: 'column', gap: '4px' }}>
                              {inv.invoiceAttachmentId ? (
                                <div style={{ display: 'flex', alignItems: 'center', gap: '6px' }}>
                                  <span style={{ fontSize: '12px' }}>Invoice:</span>
                                  <button
                                    type="button"
                                    onClick={() => openAttachment(inv.invoiceAttachmentId, inv.invoiceFileName, true)}
                                    style={styles.linkBtn}
                                  >
                                    Preview
                                  </button>
                                  <button
                                    type="button"
                                    onClick={() => openAttachment(inv.invoiceAttachmentId, inv.invoiceFileName, false)}
                                    style={styles.linkBtn}
                                  >
                                    <Download size={12} />
                                  </button>
                                </div>
                              ) : (
                                <span style={{ fontSize: '12px', color: 'var(--text-muted)' }}>No invoice file</span>
                              )}
                              {inv.receiptAttachmentId ? (
                                <div style={{ display: 'flex', alignItems: 'center', gap: '6px' }}>
                                  <span style={{ fontSize: '12px' }}>Receipt:</span>
                                  <button
                                    type="button"
                                    onClick={() => openAttachment(inv.receiptAttachmentId, inv.receiptFileName, true)}
                                    style={styles.linkBtn}
                                  >
                                    Preview
                                  </button>
                                  <button
                                    type="button"
                                    onClick={() => openAttachment(inv.receiptAttachmentId, inv.receiptFileName, false)}
                                    style={styles.linkBtn}
                                  >
                                    <Download size={12} />
                                  </button>
                                </div>
                              ) : (
                                <span style={{ fontSize: '12px', color: 'var(--text-muted)' }}>No receipt file</span>
                              )}
                            </div>
                          </td>
                          <td style={{ ...styles.td, textAlign: 'right' }}>
                            <button
                              type="button"
                              onClick={() => openInvoiceModal(inv)}
                              style={styles.iconBtn}
                            >
                              <Edit3 size={13} />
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

          {/* TAB 4: EQUIPMENT WARRANTIES */}
          {tab === 'WARRANTIES' && (
            <div style={styles.card}>
              <h2 style={styles.cardTitle}>Equipment Warranty Records</h2>
              <p style={styles.cardSub}>
                Track equipment coverage dates, supplier/vendor references, and uploaded warranty certificates.
              </p>

              {warranties.length === 0 ? (
                <div style={styles.emptyInline}>No equipment warranty records saved yet.</div>
              ) : (
                <div style={styles.tableWrap}>
                  <table style={styles.table}>
                    <thead>
                      <tr>
                        <th style={styles.th}>Equipment</th>
                        <th style={styles.th}>Warranty #</th>
                        <th style={styles.th}>Vendor / Supplier</th>
                        <th style={styles.th}>Coverage Period</th>
                        <th style={styles.th}>Status</th>
                        <th style={styles.th}>Document</th>
                        <th style={{ ...styles.th, textAlign: 'right' }}>Action</th>
                      </tr>
                    </thead>
                    <tbody>
                      {warranties.map((w) => (
                        <tr key={w.id} style={styles.tr}>
                          <td style={styles.td}>
                            <div style={{ fontWeight: 600 }}>{w.equipmentName}</div>
                            {w.preventiveScheduleTitle && (
                              <div style={{ fontSize: '12px', color: 'var(--text-secondary)' }}>
                                Schedule: {w.preventiveScheduleTitle}
                              </div>
                            )}
                          </td>
                          <td className="tabular-nums" style={styles.td}>{w.warrantyNumber}</td>
                          <td style={styles.td}>{w.vendorName || w.supplierName || '—'}</td>
                          <td className="tabular-nums" style={styles.td}>
                            {w.startDate} → {w.expiryDate}
                          </td>
                          <td style={styles.td}>
                            {w.expired ? (
                              <span style={styles.unapprovedPill}>Expired</span>
                            ) : w.daysUntilExpiry <= 30 ? (
                              <span style={styles.pendingPill}>Expires in {w.daysUntilExpiry}d</span>
                            ) : (
                              <span style={styles.approvedPill}>Active</span>
                            )}
                          </td>
                          <td style={styles.td}>
                            {w.documentAttachmentId ? (
                              <div style={{ display: 'inline-flex', gap: '6px' }}>
                                <button
                                  type="button"
                                  onClick={() => openAttachment(w.documentAttachmentId, w.documentFileName, true)}
                                  style={styles.linkBtn}
                                >
                                  Preview
                                </button>
                                <button
                                  type="button"
                                  onClick={() => openAttachment(w.documentAttachmentId, w.documentFileName, false)}
                                  style={styles.linkBtn}
                                >
                                  <Download size={12} />
                                </button>
                              </div>
                            ) : (
                              <span style={{ fontSize: '12px', color: 'var(--text-muted)' }}>None</span>
                            )}
                          </td>
                          <td style={{ ...styles.td, textAlign: 'right' }}>
                            <button
                              type="button"
                              onClick={() => openWarrantyModal(w)}
                              style={styles.iconBtn}
                            >
                              <Edit3 size={13} />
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
        </>
      )}

      {/* Register / Edit Vendor Modal */}
      {vendorModalOpen && (
        <div style={modalStyles.overlay}>
          <div style={{ ...modalStyles.card, maxWidth: '620px', maxHeight: '92vh', overflowY: 'auto' }}>
            <div style={modalStyles.header}>
              <h3 style={{ fontSize: '17px', fontWeight: 600 }}>
                {editingVendor ? 'Edit Vendor Profile' : 'Register Repair Vendor'}
              </h3>
              <button type="button" onClick={() => setVendorModalOpen(false)} style={modalStyles.closeBtn}>
                <X size={18} />
              </button>
            </div>
            <form onSubmit={handleSaveVendor} style={modalStyles.form}>
              <div style={twoCol}>
                <div style={modalStyles.formGroup}>
                  <label style={modalStyles.label}>Vendor Name *</label>
                  <input
                    type="text"
                    required
                    maxLength={150}
                    value={vendorForm.name}
                    onChange={(e) => setVendorForm({ ...vendorForm, name: e.target.value })}
                    style={modalStyles.input}
                  />
                </div>
                <div style={modalStyles.formGroup}>
                  <label style={modalStyles.label}>Company Name</label>
                  <input
                    type="text"
                    maxLength={150}
                    value={vendorForm.companyName}
                    onChange={(e) => setVendorForm({ ...vendorForm, companyName: e.target.value })}
                    style={modalStyles.input}
                  />
                </div>
              </div>

              <div style={twoCol}>
                <div style={modalStyles.formGroup}>
                  <label style={modalStyles.label}>Trade Specialty *</label>
                  <input
                    type="text"
                    required
                    list="vendor-trade-specialties"
                    maxLength={100}
                    value={vendorForm.tradeSpecialty}
                    onChange={(e) => setVendorForm({ ...vendorForm, tradeSpecialty: e.target.value })}
                    style={modalStyles.input}
                  />
                  <datalist id="vendor-trade-specialties">
                    {SPECIALTY_SUGGESTIONS.map((s) => (
                      <option key={s} value={s} />
                    ))}
                  </datalist>
                </div>
                <div style={modalStyles.formGroup}>
                  <label style={modalStyles.label}>Contact Person</label>
                  <input
                    type="text"
                    maxLength={150}
                    value={vendorForm.contactPerson}
                    onChange={(e) => setVendorForm({ ...vendorForm, contactPerson: e.target.value })}
                    style={modalStyles.input}
                  />
                </div>
              </div>

              <div style={twoCol}>
                <div style={modalStyles.formGroup}>
                  <label style={modalStyles.label}>Phone Number *</label>
                  <input
                    type="text"
                    required
                    maxLength={40}
                    value={vendorForm.phoneNumber}
                    onChange={(e) => setVendorForm({ ...vendorForm, phoneNumber: e.target.value })}
                    style={modalStyles.input}
                  />
                </div>
                <div style={modalStyles.formGroup}>
                  <label style={modalStyles.label}>Email</label>
                  <input
                    type="email"
                    maxLength={150}
                    value={vendorForm.email}
                    onChange={(e) => setVendorForm({ ...vendorForm, email: e.target.value })}
                    style={modalStyles.input}
                  />
                </div>
              </div>

              <div style={twoCol}>
                <div style={modalStyles.formGroup}>
                  <label style={modalStyles.label}>Address</label>
                  <input
                    type="text"
                    maxLength={255}
                    value={vendorForm.address}
                    onChange={(e) => setVendorForm({ ...vendorForm, address: e.target.value })}
                    style={modalStyles.input}
                  />
                </div>
                <div style={modalStyles.formGroup}>
                  <label style={modalStyles.label}>Rating (1.0 – 5.0)</label>
                  <input
                    type="number"
                    min="1.0"
                    max="5.0"
                    step="0.1"
                    placeholder="e.g. 4.5"
                    value={vendorForm.rating}
                    onChange={(e) => setVendorForm({ ...vendorForm, rating: e.target.value })}
                    style={modalStyles.input}
                  />
                </div>
              </div>

              <label style={styles.checkLabel}>
                <input
                  type="checkbox"
                  checked={vendorForm.isApproved}
                  onChange={(e) => setVendorForm({ ...vendorForm, isApproved: e.target.checked })}
                />
                <span>Include in Approved Vendor Directory</span>
              </label>

              <div style={modalStyles.formGroup}>
                <label style={modalStyles.label}>Notes</label>
                <textarea
                  rows={2}
                  value={vendorForm.notes}
                  onChange={(e) => setVendorForm({ ...vendorForm, notes: e.target.value })}
                  style={{ ...modalStyles.input, resize: 'vertical' }}
                />
              </div>

              <div style={modalStyles.footer}>
                <button type="button" onClick={() => setVendorModalOpen(false)} style={modalStyles.cancelBtn}>
                  Cancel
                </button>
                <button type="submit" disabled={savingVendor} style={modalStyles.submitBtn}>
                  {savingVendor ? 'Saving...' : editingVendor ? 'Update Vendor' : 'Register Vendor'}
                </button>
              </div>
            </form>
          </div>
        </div>
      )}

      {/* Vendor Detail Profile Modal */}
      {detailVendor && (
        <div style={modalStyles.overlay}>
          <div style={{ ...modalStyles.card, maxWidth: '620px', maxHeight: '90vh', overflowY: 'auto' }}>
            <div style={modalStyles.header}>
              <div>
                <h3 style={{ fontSize: '17px', fontWeight: 700 }}>{detailVendor.name}</h3>
                <div style={{ fontSize: '12px', color: 'var(--text-secondary)' }}>
                  {detailVendor.tradeSpecialty}
                  {detailVendor.companyName ? ` · ${detailVendor.companyName}` : ''}
                </div>
              </div>
              <button type="button" onClick={() => setDetailVendor(null)} style={modalStyles.closeBtn}>
                <X size={18} />
              </button>
            </div>
            <div style={{ padding: '20px 24px', display: 'flex', flexDirection: 'column', gap: '14px', fontSize: '13.5px' }}>
              <div style={twoCol}>
                <div><strong>Contact Person:</strong> {detailVendor.contactPerson || '—'}</div>
                <div><strong>Phone:</strong> <span className="tabular-nums">{detailVendor.phoneNumber}</span></div>
                <div><strong>Email:</strong> {detailVendor.email || '—'}</div>
                <div><strong>Rating:</strong> {detailVendor.rating != null ? `${Number(detailVendor.rating).toFixed(1)} / 5.0` : 'Unrated'}</div>
                <div><strong>Directory Status:</strong> {detailVendor.isApproved ? 'Approved' : 'Unapproved'}</div>
                <div><strong>Address:</strong> {detailVendor.address || '—'}</div>
              </div>
              {detailVendor.notes && (
                <div style={{ padding: '10px 12px', borderRadius: '8px', backgroundColor: 'var(--bg-canvas)', border: '1px solid var(--border-hairline)' }}>
                  <strong>Notes:</strong> {detailVendor.notes}
                </div>
              )}

              <div style={{ borderTop: '1px solid var(--border-hairline)', paddingTop: '12px' }}>
                <div style={{ fontWeight: 700, marginBottom: '6px' }}>
                  Activity Summary
                </div>
                <div style={{ fontSize: '13px', color: 'var(--text-secondary)' }}>
                  Quotations submitted: {quotations.filter((q) => q.vendorId === detailVendor.id).length} ·
                  Archived invoices: {invoices.filter((i) => i.vendorId === detailVendor.id).length} ·
                  Warranty records: {warranties.filter((w) => w.vendorId === detailVendor.id).length}
                </div>
              </div>

              <div style={modalStyles.footer}>
                <button type="button" onClick={() => setDetailVendor(null)} style={modalStyles.cancelBtn}>
                  Close
                </button>
                <button
                  type="button"
                  onClick={() => {
                    const v = detailVendor;
                    setDetailVendor(null);
                    openVendorModal(v);
                  }}
                  style={modalStyles.submitBtn}
                >
                  Edit Vendor
                </button>
              </div>
            </div>
          </div>
        </div>
      )}

      {/* Archive / Edit Invoice Modal */}
      {invoiceModalOpen && (
        <div style={modalStyles.overlay}>
          <div style={{ ...modalStyles.card, maxWidth: '620px', maxHeight: '92vh', overflowY: 'auto' }}>
            <div style={modalStyles.header}>
              <h3 style={{ fontSize: '17px', fontWeight: 600 }}>
                {editingInvoice ? 'Edit Vendor Invoice' : 'Archive Vendor Invoice & Receipt'}
              </h3>
              <button type="button" onClick={() => setInvoiceModalOpen(false)} style={modalStyles.closeBtn}>
                <X size={18} />
              </button>
            </div>
            <form onSubmit={handleSaveInvoice} style={modalStyles.form}>
              <div style={twoCol}>
                <div style={modalStyles.formGroup}>
                  <label style={modalStyles.label}>Vendor *</label>
                  <select
                    required
                    value={invoiceForm.vendorId}
                    onChange={(e) => setInvoiceForm({ ...invoiceForm, vendorId: e.target.value })}
                    style={modalStyles.input}
                  >
                    <option value="">Select vendor...</option>
                    {vendors.map((v) => (
                      <option key={v.id} value={v.id}>
                        {v.name}
                      </option>
                    ))}
                  </select>
                </div>
                <div style={modalStyles.formGroup}>
                  <label style={modalStyles.label}>Invoice Number *</label>
                  <input
                    type="text"
                    required
                    maxLength={100}
                    value={invoiceForm.invoiceNumber}
                    onChange={(e) => setInvoiceForm({ ...invoiceForm, invoiceNumber: e.target.value })}
                    style={modalStyles.input}
                  />
                </div>
              </div>

              <div style={twoCol}>
                <div style={modalStyles.formGroup}>
                  <label style={modalStyles.label}>Repair Job (Optional)</label>
                  <select
                    value={invoiceForm.repairJobId}
                    onChange={(e) => setInvoiceForm({ ...invoiceForm, repairJobId: e.target.value, quotationId: '' })}
                    style={modalStyles.input}
                  >
                    <option value="">None</option>
                    {jobs.map((j) => (
                      <option key={j.id} value={j.id}>
                        {j.title}
                      </option>
                    ))}
                  </select>
                </div>
                <div style={modalStyles.formGroup}>
                  <label style={modalStyles.label}>Quotation (Optional)</label>
                  <select
                    value={invoiceForm.quotationId}
                    onChange={(e) => setInvoiceForm({ ...invoiceForm, quotationId: e.target.value })}
                    style={modalStyles.input}
                  >
                    <option value="">None</option>
                    {quotations
                      .filter((q) => !invoiceForm.repairJobId || String(q.repairJobId) === invoiceForm.repairJobId)
                      .map((q) => (
                        <option key={q.id} value={q.id}>
                          {q.repairJobTitle} — {q.vendorName} ({money(q.quotedAmount)}) [{q.status}]
                        </option>
                      ))}
                  </select>
                </div>
              </div>

              <div style={twoCol}>
                <div style={modalStyles.formGroup}>
                  <label style={modalStyles.label}>Invoice Date *</label>
                  <input
                    type="date"
                    required
                    value={invoiceForm.invoiceDate}
                    onChange={(e) => setInvoiceForm({ ...invoiceForm, invoiceDate: e.target.value })}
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
                    value={invoiceForm.amount}
                    onChange={(e) => setInvoiceForm({ ...invoiceForm, amount: e.target.value })}
                    style={modalStyles.input}
                  />
                </div>
              </div>

              <div style={twoCol}>
                <div style={modalStyles.formGroup}>
                  <label style={modalStyles.label}>Payment Status</label>
                  <select
                    value={invoiceForm.paymentStatus}
                    onChange={(e) => setInvoiceForm({ ...invoiceForm, paymentStatus: e.target.value })}
                    style={modalStyles.input}
                  >
                    <option value="UNPAID">Unpaid</option>
                    <option value="PARTIALLY_PAID">Partially Paid</option>
                    <option value="PAID">Paid</option>
                  </select>
                </div>
                <div style={modalStyles.formGroup}>
                  <label style={modalStyles.label}>Payment Date</label>
                  <input
                    type="date"
                    value={invoiceForm.paymentDate}
                    onChange={(e) => setInvoiceForm({ ...invoiceForm, paymentDate: e.target.value })}
                    style={modalStyles.input}
                  />
                </div>
              </div>

              <div style={twoCol}>
                <div style={modalStyles.formGroup}>
                  <label style={modalStyles.label}>Invoice Document (PDF/Image)</label>
                  <label style={dropZoneStyle}>
                    <FileUp size={16} color="var(--brand-primary)" />
                    <span>{invoiceFile ? invoiceFile.name : editingInvoice?.invoiceFileName || 'Upload invoice'}</span>
                    <input type="file" accept={ACCEPT} onChange={pickOptionalFile(setInvoiceFile)} style={{ display: 'none' }} />
                  </label>
                </div>
                <div style={modalStyles.formGroup}>
                  <label style={modalStyles.label}>Payment Receipt (PDF/Image)</label>
                  <label style={dropZoneStyle}>
                    <FileUp size={16} color="var(--brand-primary)" />
                    <span>{receiptFile ? receiptFile.name : editingInvoice?.receiptFileName || 'Upload receipt'}</span>
                    <input type="file" accept={ACCEPT} onChange={pickOptionalFile(setReceiptFile)} style={{ display: 'none' }} />
                  </label>
                </div>
              </div>

              <div style={modalStyles.formGroup}>
                <label style={modalStyles.label}>Notes</label>
                <textarea
                  rows={2}
                  value={invoiceForm.notes}
                  onChange={(e) => setInvoiceForm({ ...invoiceForm, notes: e.target.value })}
                  style={{ ...modalStyles.input, resize: 'vertical' }}
                />
              </div>

              <div style={modalStyles.footer}>
                <button type="button" onClick={() => setInvoiceModalOpen(false)} style={modalStyles.cancelBtn}>
                  Cancel
                </button>
                <button type="submit" disabled={savingInvoice} style={modalStyles.submitBtn}>
                  {savingInvoice ? 'Saving...' : 'Save Invoice'}
                </button>
              </div>
            </form>
          </div>
        </div>
      )}

      {/* Add / Edit Warranty Modal */}
      {warrantyModalOpen && (
        <div style={modalStyles.overlay}>
          <div style={{ ...modalStyles.card, maxWidth: '600px', maxHeight: '92vh', overflowY: 'auto' }}>
            <div style={modalStyles.header}>
              <h3 style={{ fontSize: '17px', fontWeight: 600 }}>
                {editingWarranty ? 'Edit Warranty Record' : 'Add Equipment Warranty Record'}
              </h3>
              <button type="button" onClick={() => setWarrantyModalOpen(false)} style={modalStyles.closeBtn}>
                <X size={18} />
              </button>
            </div>
            <form onSubmit={handleSaveWarranty} style={modalStyles.form}>
              <div style={twoCol}>
                <div style={modalStyles.formGroup}>
                  <label style={modalStyles.label}>Equipment Name *</label>
                  <input
                    type="text"
                    required
                    maxLength={150}
                    placeholder="e.g. Standby Diesel Generator 150kVA"
                    value={warrantyForm.equipmentName}
                    onChange={(e) => setWarrantyForm({ ...warrantyForm, equipmentName: e.target.value })}
                    style={modalStyles.input}
                  />
                </div>
                <div style={modalStyles.formGroup}>
                  <label style={modalStyles.label}>Warranty / Reference Number *</label>
                  <input
                    type="text"
                    required
                    maxLength={100}
                    value={warrantyForm.warrantyNumber}
                    onChange={(e) => setWarrantyForm({ ...warrantyForm, warrantyNumber: e.target.value })}
                    style={modalStyles.input}
                  />
                </div>
              </div>

              <div style={twoCol}>
                <div style={modalStyles.formGroup}>
                  <label style={modalStyles.label}>Vendor (Optional)</label>
                  <select
                    value={warrantyForm.vendorId}
                    onChange={(e) => setWarrantyForm({ ...warrantyForm, vendorId: e.target.value })}
                    style={modalStyles.input}
                  >
                    <option value="">None / External Supplier</option>
                    {vendors.map((v) => (
                      <option key={v.id} value={v.id}>
                        {v.name}
                      </option>
                    ))}
                  </select>
                </div>
                <div style={modalStyles.formGroup}>
                  <label style={modalStyles.label}>Supplier Name (Optional)</label>
                  <input
                    type="text"
                    maxLength={150}
                    value={warrantyForm.supplierName}
                    onChange={(e) => setWarrantyForm({ ...warrantyForm, supplierName: e.target.value })}
                    style={modalStyles.input}
                  />
                </div>
              </div>

              {schedules.length > 0 && (
                <div style={modalStyles.formGroup}>
                  <label style={modalStyles.label}>Link to Preventive Maintenance Asset (Optional)</label>
                  <select
                    value={warrantyForm.preventiveScheduleId}
                    onChange={(e) => {
                      const id = e.target.value;
                      const match = schedules.find((s) => String(s.id) === id);
                      setWarrantyForm((prev) => ({
                        ...prev,
                        preventiveScheduleId: id,
                        equipmentName: prev.equipmentName || (match ? match.equipmentName : ''),
                      }));
                    }}
                    style={modalStyles.input}
                  >
                    <option value="">None</option>
                    {schedules.map((s) => (
                      <option key={s.id} value={s.id}>
                        {s.equipmentName} — {s.title}
                      </option>
                    ))}
                  </select>
                </div>
              )}

              <div style={twoCol}>
                <div style={modalStyles.formGroup}>
                  <label style={modalStyles.label}>Start Date *</label>
                  <input
                    type="date"
                    required
                    value={warrantyForm.startDate}
                    onChange={(e) => setWarrantyForm({ ...warrantyForm, startDate: e.target.value })}
                    style={modalStyles.input}
                  />
                </div>
                <div style={modalStyles.formGroup}>
                  <label style={modalStyles.label}>Expiry Date *</label>
                  <input
                    type="date"
                    required
                    value={warrantyForm.expiryDate}
                    onChange={(e) => setWarrantyForm({ ...warrantyForm, expiryDate: e.target.value })}
                    style={modalStyles.input}
                  />
                </div>
              </div>

              <div style={modalStyles.formGroup}>
                <label style={modalStyles.label}>Warranty Document (PDF/Image, optional)</label>
                <label style={dropZoneStyle}>
                  <FileUp size={16} color="var(--brand-primary)" />
                  <span>{warrantyFile ? warrantyFile.name : editingWarranty?.documentFileName || 'Upload warranty certificate'}</span>
                  <input type="file" accept={ACCEPT} onChange={pickOptionalFile(setWarrantyFile)} style={{ display: 'none' }} />
                </label>
              </div>

              <div style={modalStyles.formGroup}>
                <label style={modalStyles.label}>Warranty Terms & Notes</label>
                <textarea
                  rows={2}
                  value={warrantyForm.notes}
                  onChange={(e) => setWarrantyForm({ ...warrantyForm, notes: e.target.value })}
                  style={{ ...modalStyles.input, resize: 'vertical' }}
                />
              </div>

              <div style={modalStyles.footer}>
                <button type="button" onClick={() => setWarrantyModalOpen(false)} style={modalStyles.cancelBtn}>
                  Cancel
                </button>
                <button type="submit" disabled={savingWarranty} style={modalStyles.submitBtn}>
                  {savingWarranty ? 'Saving...' : 'Save Warranty'}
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
  padding: '10px 12px',
  borderRadius: '8px',
  border: '1px dashed var(--border-strong)',
  backgroundColor: 'var(--bg-subtle)',
  fontSize: '12.5px',
  cursor: 'pointer',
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
  eyebrow: { fontSize: '11px', fontWeight: 700, letterSpacing: '0.07em', color: 'var(--brand-primary)' },
  title: { fontSize: '24px', fontWeight: 700, color: 'var(--text-primary)', marginTop: '4px', letterSpacing: '-0.02em' },
  subtitle: { fontSize: '13.5px', color: 'var(--text-secondary)', marginTop: '4px' },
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
  searchBox: {
    display: 'flex',
    alignItems: 'center',
    gap: '6px',
    padding: '7px 10px',
    borderRadius: '8px',
    border: '1px solid var(--border-hairline)',
    backgroundColor: 'var(--bg-surface)',
  },
  searchInput: { border: 'none', outline: 'none', fontSize: '13px', width: '170px' },
  checkLabel: { display: 'inline-flex', alignItems: 'center', gap: '6px', fontSize: '13px', color: 'var(--text-secondary)' },
  primaryBtn: {
    display: 'inline-flex',
    alignItems: 'center',
    gap: '6px',
    padding: '9px 16px',
    borderRadius: '8px',
    backgroundColor: 'var(--brand-primary)',
    color: '#FFFFFF',
    fontSize: '13.5px',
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
  specialtyPill: {
    display: 'inline-block',
    padding: '2px 8px',
    borderRadius: '6px',
    backgroundColor: 'var(--brand-tint)',
    color: 'var(--brand-primary)',
    fontSize: '12px',
    fontWeight: 600,
  },
  approvedPill: {
    fontSize: '11.5px',
    fontWeight: 600,
    padding: '2px 8px',
    borderRadius: '999px',
    backgroundColor: 'var(--status-occupied-bg)',
    color: 'var(--status-occupied-text)',
  },
  pendingPill: {
    fontSize: '11.5px',
    fontWeight: 600,
    padding: '2px 8px',
    borderRadius: '999px',
    backgroundColor: 'var(--status-pending-bg)',
    color: 'var(--status-pending-text)',
  },
  unapprovedPill: {
    fontSize: '11.5px',
    fontWeight: 600,
    padding: '2px 8px',
    borderRadius: '999px',
    backgroundColor: 'var(--status-vacant-bg)',
    color: 'var(--status-vacant-text)',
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
  linkBtn: {
    display: 'inline-flex',
    alignItems: 'center',
    gap: '3px',
    fontSize: '12px',
    fontWeight: 600,
    color: 'var(--brand-primary)',
    textDecoration: 'underline',
  },
};

export default VendorDirectoryView;
