import React, { useCallback, useEffect, useState } from 'react';
import { useOutletContext } from 'react-router-dom';
import {
  Users,
  FileText,
  Plus,
  Search,
  Edit3,
  ClipboardCheck,
  Archive,
  Phone,
  Mail,
  ShieldAlert,
  X,
  Building2,
} from 'lucide-react';
import {
  getApartments,
  getResidentProfiles,
  createResidentProfile,
  updateResidentProfile,
  getTenancies,
  scheduleTenancyInspections,
  terminateTenancy,
} from '../../services/api';
import { modalStyles } from '../../components/modals/CreateBuildingModal';
import TenancyDetailsForm from './TenancyDetailsForm';

const EMPTY_PROFILE_FORM = {
  name: '',
  email: '',
  phoneNumber: '',
  classification: 'TENANT',
  nidPassportNumber: '',
  occupation: '',
  dateOfBirth: '',
  permanentAddress: '',
  emergencyName: '',
  emergencyRelationship: '',
  emergencyPhone: '',
};

const money = (value) =>
  value == null
    ? '—'
    : `৳ ${Number(value).toLocaleString('en-US', {
        minimumFractionDigits: 2,
        maximumFractionDigits: 2,
      })}`;

const badgeColors = {
  ACTIVE: { bg: 'var(--status-occupied-bg)', color: 'var(--status-occupied-text)', border: 'var(--status-occupied-border)' },
  ARCHIVED: { bg: 'var(--bg-subtle)', color: 'var(--text-secondary)', border: 'var(--border-hairline)' },
  OWNER: { bg: 'var(--status-occupied-bg)', color: 'var(--status-occupied-text)', border: 'var(--status-occupied-border)' },
  TENANT: { bg: 'var(--status-rented-bg)', color: 'var(--status-rented-text)', border: 'var(--status-rented-border)' },
  COMPLETED: { bg: 'var(--status-occupied-bg)', color: 'var(--status-occupied-text)', border: 'var(--status-occupied-border)' },
  SCHEDULED: { bg: 'var(--status-rented-bg)', color: 'var(--status-rented-text)', border: 'var(--status-rented-border)' },
  PENDING: { bg: '#FFFBEB', color: '#B45309', border: '#FDE68A' },
};

const Pill = ({ label }) => {
  const tone = badgeColors[label] || badgeColors.ARCHIVED;
  return (
    <span
      style={{
        display: 'inline-block',
        fontSize: '11px',
        fontWeight: 600,
        padding: '2px 8px',
        borderRadius: '12px',
        backgroundColor: tone.bg,
        color: tone.color,
        border: `1px solid ${tone.border}`,
      }}
    >
      {label}
    </span>
  );
};

export const ResidentManagementView = () => {
  const { selectedBuildingId, buildings, user } = useOutletContext();
  const isManager = user?.role === 'MANAGER' || user?.role === 'ADMIN';

  const [tab, setTab] = useState('TENANCIES');
  const [statusFilter, setStatusFilter] = useState('ACTIVE');
  const [search, setSearch] = useState('');

  const [profiles, setProfiles] = useState([]);
  const [tenancies, setTenancies] = useState([]);
  const [apartments, setApartments] = useState([]);
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState('');
  const [notice, setNotice] = useState('');

  // Resident profile create/edit modal
  const [profileModalOpen, setProfileModalOpen] = useState(false);
  const [editingProfile, setEditingProfile] = useState(null);
  const [profileForm, setProfileForm] = useState(EMPTY_PROFILE_FORM);
  const [profileSaving, setProfileSaving] = useState(false);
  const [profileError, setProfileError] = useState('');

  // Tenancy create/edit modal
  const [tenancyModalOpen, setTenancyModalOpen] = useState(false);
  const [editingTenancy, setEditingTenancy] = useState(null);

  // Inspection scheduling modal
  const [inspectionTarget, setInspectionTarget] = useState(null);
  const [inspectionForm, setInspectionForm] = useState({
    moveInInspectionDate: '',
    moveInInspectionStatus: 'PENDING',
    moveInInspectionNotes: '',
    moveOutInspectionDate: '',
    moveOutInspectionStatus: 'PENDING',
    moveOutInspectionNotes: '',
  });
  const [inspectionSaving, setInspectionSaving] = useState(false);
  const [inspectionError, setInspectionError] = useState('');

  // Terminate & Archive modal
  const [terminateTarget, setTerminateTarget] = useState(null);
  const [terminateForm, setTerminateForm] = useState({
    terminationDate: new Date().toISOString().split('T')[0],
    terminationReason: '',
    moveOutInspectionDate: '',
    moveOutInspectionStatus: 'COMPLETED',
    moveOutInspectionNotes: '',
  });
  const [terminating, setTerminating] = useState(false);
  const [terminateError, setTerminateError] = useState('');

  const loadData = useCallback(async () => {
    if (!selectedBuildingId || !isManager) return;
    setLoading(true);
    setError('');
    try {
      const [profData, tenData, aptData] = await Promise.all([
        getResidentProfiles(selectedBuildingId),
        getTenancies({ buildingId: selectedBuildingId }),
        getApartments({ buildingId: selectedBuildingId }),
      ]);
      setProfiles(Array.isArray(profData) ? profData : []);
      setTenancies(Array.isArray(tenData) ? tenData : []);
      setApartments(Array.isArray(aptData) ? aptData : []);
    } catch (err) {
      setError(err.message || 'Failed to load residency and tenancy records.');
    } finally {
      setLoading(false);
    }
  }, [selectedBuildingId, isManager]);

  useEffect(() => {
    loadData();
  }, [loadData]);

  if (!isManager) {
    return (
      <div style={styles.emptyCard}>
        <ShieldAlert size={28} color="#B45309" />
        <h2 style={{ fontSize: '18px', fontWeight: 700, marginTop: '10px' }}>Manager Access Required</h2>
        <p style={{ fontSize: '13.5px', color: 'var(--text-secondary)', marginTop: '6px' }}>
          Residency registration and tenancy agreement management are restricted to building managers and administrators.
        </p>
      </div>
    );
  }

  if (!selectedBuildingId || buildings.length === 0) {
    return (
      <div style={styles.emptyCard}>
        <Building2 size={28} color="var(--brand-primary)" />
        <h2 style={{ fontSize: '18px', fontWeight: 700, marginTop: '10px' }}>No Managed Building Selected</h2>
        <p style={{ fontSize: '13.5px', color: 'var(--text-secondary)', marginTop: '6px' }}>
          Register or select a building in Apartment Registry to manage resident profiles and tenancy agreements.
        </p>
      </div>
    );
  }

  const openCreateProfile = () => {
    setEditingProfile(null);
    setProfileForm(EMPTY_PROFILE_FORM);
    setProfileError('');
    setProfileModalOpen(true);
  };

  const openEditProfile = (profile) => {
    setEditingProfile(profile);
    setProfileForm({
      name: profile.name || '',
      email: profile.email || '',
      phoneNumber: profile.phoneNumber || '',
      classification: profile.classification || 'TENANT',
      nidPassportNumber: profile.nidPassportNumber || '',
      occupation: profile.occupation || '',
      dateOfBirth: profile.dateOfBirth || '',
      permanentAddress: profile.permanentAddress || '',
      emergencyName: profile.emergencyContact?.name || '',
      emergencyRelationship: profile.emergencyContact?.relationship || '',
      emergencyPhone: profile.emergencyContact?.phone || '',
    });
    setProfileError('');
    setProfileModalOpen(true);
  };

  const handleSaveProfile = async (e) => {
    e.preventDefault();
    setProfileSaving(true);
    setProfileError('');
    try {
      const hasEmergency =
        profileForm.emergencyName.trim() ||
        profileForm.emergencyRelationship.trim() ||
        profileForm.emergencyPhone.trim();

      const payload = {
        buildingId: Number(selectedBuildingId),
        name: profileForm.name.trim(),
        email: profileForm.email.trim(),
        phoneNumber: profileForm.phoneNumber.trim(),
        classification: profileForm.classification,
        nidPassportNumber: profileForm.nidPassportNumber.trim() || null,
        occupation: profileForm.occupation.trim() || null,
        dateOfBirth: profileForm.dateOfBirth || null,
        permanentAddress: profileForm.permanentAddress.trim() || null,
        emergencyContact: hasEmergency
          ? {
              name: profileForm.emergencyName.trim() || null,
              relationship: profileForm.emergencyRelationship.trim() || null,
              phone: profileForm.emergencyPhone.trim() || null,
            }
          : null,
      };

      if (editingProfile) {
        await updateResidentProfile(editingProfile.id, payload);
        setNotice(`Updated profile for ${payload.name}.`);
      } else {
        await createResidentProfile(payload);
        setNotice(`Registered resident profile for ${payload.name}.`);
      }
      setProfileModalOpen(false);
      await loadData();
    } catch (err) {
      setProfileError(err.message || 'Failed to save resident profile.');
    } finally {
      setProfileSaving(false);
    }
  };

  const openInspectionsModal = (tenancy) => {
    setInspectionTarget(tenancy);
    setInspectionForm({
      moveInInspectionDate: tenancy.moveInInspectionDate || '',
      moveInInspectionStatus: tenancy.moveInInspectionStatus || 'PENDING',
      moveInInspectionNotes: tenancy.moveInInspectionNotes || '',
      moveOutInspectionDate: tenancy.moveOutInspectionDate || '',
      moveOutInspectionStatus: tenancy.moveOutInspectionStatus || 'PENDING',
      moveOutInspectionNotes: tenancy.moveOutInspectionNotes || '',
    });
    setInspectionError('');
  };

  const handleSaveInspections = async (e) => {
    e.preventDefault();
    setInspectionSaving(true);
    setInspectionError('');
    try {
      await scheduleTenancyInspections(inspectionTarget.id, {
        moveInInspectionDate: inspectionForm.moveInInspectionDate || null,
        moveInInspectionStatus: inspectionForm.moveInInspectionStatus,
        moveInInspectionNotes: inspectionForm.moveInInspectionNotes.trim() || null,
        moveOutInspectionDate: inspectionForm.moveOutInspectionDate || null,
        moveOutInspectionStatus: inspectionForm.moveOutInspectionStatus,
        moveOutInspectionNotes: inspectionForm.moveOutInspectionNotes.trim() || null,
      });
      setNotice(`Updated inspection schedule for Flat ${inspectionTarget.unitNumber}.`);
      setInspectionTarget(null);
      await loadData();
    } catch (err) {
      setInspectionError(err.message || 'Failed to update inspection schedule.');
    } finally {
      setInspectionSaving(false);
    }
  };

  const openTerminateModal = (tenancy) => {
    setTerminateTarget(tenancy);
    setTerminateForm({
      terminationDate: new Date().toISOString().split('T')[0],
      terminationReason: '',
      moveOutInspectionDate: tenancy.moveOutInspectionDate || new Date().toISOString().split('T')[0],
      moveOutInspectionStatus: tenancy.moveOutInspectionStatus || 'COMPLETED',
      moveOutInspectionNotes: tenancy.moveOutInspectionNotes || '',
    });
    setTerminateError('');
  };

  const handleTerminate = async (e) => {
    e.preventDefault();
    setTerminating(true);
    setTerminateError('');
    try {
      await terminateTenancy(terminateTarget.id, {
        terminationDate: terminateForm.terminationDate || null,
        terminationReason: terminateForm.terminationReason.trim(),
        moveOutInspectionDate: terminateForm.moveOutInspectionDate || null,
        moveOutInspectionStatus: terminateForm.moveOutInspectionStatus || null,
        moveOutInspectionNotes: terminateForm.moveOutInspectionNotes.trim() || null,
      });
      setNotice(`Tenancy for Flat ${terminateTarget.unitNumber} terminated and archived.`);
      setTerminateTarget(null);
      await loadData();
    } catch (err) {
      setTerminateError(err.message || 'Failed to terminate tenancy.');
    } finally {
      setTerminating(false);
    }
  };

  const query = search.trim().toLowerCase();
  const filteredProfiles = profiles.filter((p) => {
    if (!query) return true;
    return [p.name, p.email, p.phoneNumber, p.nidPassportNumber, p.activeUnitNumber, p.classification]
      .filter(Boolean)
      .some((v) => String(v).toLowerCase().includes(query));
  });

  const filteredTenancies = tenancies.filter((t) => {
    if (statusFilter !== 'ALL' && t.status !== statusFilter) return false;
    if (!query) return true;
    return [t.unitNumber, t.residentName, t.residentEmail, t.residentClassification, t.rentalTerms]
      .filter(Boolean)
      .some((v) => String(v).toLowerCase().includes(query));
  });

  const activeCount = tenancies.filter((t) => t.status === 'ACTIVE').length;
  const archivedCount = tenancies.filter((t) => t.status === 'ARCHIVED').length;

  return (
    <div style={styles.page}>
      {/* Page Header */}
      <div style={styles.headerRow}>
        <div>
          <h1 style={styles.title}>Residency & Tenancy Management</h1>
          <p style={styles.subtitle}>
            Register resident profiles, allocate apartment units, manage tenancy terms, schedule inspections, and archive completed leases.
          </p>
        </div>
        <div style={{ display: 'flex', gap: '10px', flexWrap: 'wrap' }}>
          <button onClick={openCreateProfile} style={styles.secondaryBtn}>
            <Plus size={15} />
            <span>Register Resident</span>
          </button>
          <button
            onClick={() => {
              setEditingTenancy(null);
              setTenancyModalOpen(true);
            }}
            style={styles.primaryBtn}
          >
            <Plus size={15} />
            <span>New Tenancy Agreement</span>
          </button>
        </div>
      </div>

      {/* Summary Strip */}
      <div style={styles.kpiRow}>
        <div style={styles.kpiCard}>
          <span style={styles.kpiLabel}>Registered Residents</span>
          <span style={styles.kpiValue} className="tabular-nums">{profiles.length}</span>
        </div>
        <div style={styles.kpiCard}>
          <span style={styles.kpiLabel}>Active Tenancies</span>
          <span style={styles.kpiValue} className="tabular-nums">{activeCount}</span>
        </div>
        <div style={styles.kpiCard}>
          <span style={styles.kpiLabel}>Archived Records</span>
          <span style={styles.kpiValue} className="tabular-nums">{archivedCount}</span>
        </div>
        <div style={styles.kpiCard}>
          <span style={styles.kpiLabel}>Vacant Units Available</span>
          <span style={styles.kpiValue} className="tabular-nums">
            {apartments.filter((a) => a.occupancyStatus === 'VACANT').length}
          </span>
        </div>
      </div>

      {notice && (
        <div style={styles.successBanner}>
          <span>{notice}</span>
          <button onClick={() => setNotice('')} style={styles.dismissBtn}><X size={14} /></button>
        </div>
      )}
      {error && <div style={styles.errorBanner}>{error}</div>}

      {/* Tabs + Search Bar */}
      <div style={styles.toolbar}>
        <div style={styles.tabs}>
          <button
            onClick={() => setTab('TENANCIES')}
            style={{ ...styles.tabBtn, ...(tab === 'TENANCIES' ? styles.tabActive : {}) }}
          >
            <FileText size={15} />
            <span>Tenancy Agreements ({tenancies.length})</span>
          </button>
          <button
            onClick={() => setTab('RESIDENTS')}
            style={{ ...styles.tabBtn, ...(tab === 'RESIDENTS' ? styles.tabActive : {}) }}
          >
            <Users size={15} />
            <span>Resident Profiles ({profiles.length})</span>
          </button>
        </div>

        <div style={styles.controlsRight}>
          {tab === 'TENANCIES' && (
            <div style={styles.filterGroup}>
              {['ACTIVE', 'ARCHIVED', 'ALL'].map((st) => (
                <button
                  key={st}
                  onClick={() => setStatusFilter(st)}
                  style={{
                    ...styles.filterChip,
                    ...(statusFilter === st ? styles.filterChipActive : {}),
                  }}
                >
                  {st}
                </button>
              ))}
            </div>
          )}
          <div style={styles.searchWrap}>
            <Search size={14} color="var(--text-muted)" />
            <input
              type="text"
              placeholder={tab === 'TENANCIES' ? 'Search unit, resident, terms...' : 'Search name, email, NID, unit...'}
              value={search}
              onChange={(e) => setSearch(e.target.value)}
              style={styles.searchInput}
            />
          </div>
        </div>
      </div>

      {/* Main Content */}
      {loading ? (
        <div style={styles.tableCard}>
          <div style={styles.emptyState}>Loading residency records...</div>
        </div>
      ) : tab === 'TENANCIES' ? (
        <div style={styles.tableCard}>
          {filteredTenancies.length === 0 ? (
            <div style={styles.emptyState}>
              No tenancy agreements match the current filter.
            </div>
          ) : (
            <div style={{ overflowX: 'auto' }}>
              <table style={styles.table}>
                <thead>
                  <tr>
                    <th style={styles.th}>Unit</th>
                    <th style={styles.th}>Resident & Role</th>
                    <th style={styles.th}>Term Dates</th>
                    <th style={styles.th}>Rental Terms</th>
                    <th style={styles.th}>Inspections</th>
                    <th style={styles.th}>Status</th>
                    <th style={styles.th}>Actions</th>
                  </tr>
                </thead>
                <tbody>
                  {filteredTenancies.map((t) => (
                    <tr key={t.id} style={styles.tr}>
                      <td style={styles.td}>
                        <div style={styles.unitCell}>Flat {t.unitNumber}</div>
                        {t.floorNumber != null && (
                          <div style={styles.mutedSub}>Floor {t.floorNumber} • {t.blockWing}</div>
                        )}
                      </td>
                      <td style={styles.td}>
                        <div style={{ fontWeight: 600, color: 'var(--text-primary)' }}>{t.residentName}</div>
                        <div style={{ marginTop: '4px', display: 'flex', gap: '6px', alignItems: 'center' }}>
                          <Pill label={t.residentClassification} />
                          <span style={styles.mutedSub}>{t.residentPhone}</span>
                        </div>
                      </td>
                      <td style={styles.td}>
                        <div className="tabular-nums" style={{ fontSize: '12.5px' }}>
                          Start: <strong>{t.commencementDate}</strong>
                        </div>
                        <div className="tabular-nums" style={styles.mutedSub}>
                          Expiry: {t.expiryDate || 'Open-ended'}
                        </div>
                        {t.terminationDate && (
                          <div className="tabular-nums" style={{ fontSize: '11.5px', color: '#B91C1C', marginTop: '2px' }}>
                            Terminated: {t.terminationDate}
                          </div>
                        )}
                      </td>
                      <td style={styles.td}>
                        <div className="tabular-nums" style={{ fontWeight: 600 }}>
                          Rent: {money(t.monthlyRent)}
                        </div>
                        <div className="tabular-nums" style={styles.mutedSub}>
                          Deposit: {money(t.securityDeposit)}
                        </div>
                        {t.rentalTerms && (
                          <div style={{ ...styles.mutedSub, maxWidth: '210px', whiteSpace: 'nowrap', overflow: 'hidden', textOverflow: 'ellipsis' }} title={t.rentalTerms}>
                            {t.rentalTerms}
                          </div>
                        )}
                      </td>
                      <td style={styles.td}>
                        <div style={{ display: 'flex', flexDirection: 'column', gap: '4px' }}>
                          <div style={{ display: 'flex', alignItems: 'center', gap: '6px', fontSize: '12px' }}>
                            <span style={{ color: 'var(--text-secondary)', minWidth: '58px' }}>Move-in:</span>
                            <Pill label={t.moveInInspectionStatus} />
                            {t.moveInInspectionDate && <span className="tabular-nums" style={styles.mutedSub}>{t.moveInInspectionDate}</span>}
                          </div>
                          <div style={{ display: 'flex', alignItems: 'center', gap: '6px', fontSize: '12px' }}>
                            <span style={{ color: 'var(--text-secondary)', minWidth: '58px' }}>Move-out:</span>
                            <Pill label={t.moveOutInspectionStatus} />
                            {t.moveOutInspectionDate && <span className="tabular-nums" style={styles.mutedSub}>{t.moveOutInspectionDate}</span>}
                          </div>
                        </div>
                      </td>
                      <td style={styles.td}>
                        <Pill label={t.status} />
                        {t.terminationReason && (
                          <div style={{ ...styles.mutedSub, marginTop: '4px', maxWidth: '170px' }} title={t.terminationReason}>
                            {t.terminationReason}
                          </div>
                        )}
                      </td>
                      <td style={styles.td}>
                        {t.status === 'ACTIVE' ? (
                          <div style={{ display: 'flex', gap: '6px', flexWrap: 'wrap' }}>
                            <button
                              onClick={() => {
                                setEditingTenancy(t);
                                setTenancyModalOpen(true);
                              }}
                              style={styles.rowBtn}
                              title="Edit tenancy terms"
                            >
                              <Edit3 size={13} />
                              <span>Edit</span>
                            </button>
                            <button
                              onClick={() => openInspectionsModal(t)}
                              style={styles.rowBtn}
                              title="Schedule move-in/move-out inspections"
                            >
                              <ClipboardCheck size={13} />
                              <span>Inspect</span>
                            </button>
                            <button
                              onClick={() => openTerminateModal(t)}
                              style={styles.dangerRowBtn}
                              title="Terminate and archive tenancy"
                            >
                              <Archive size={13} />
                              <span>Terminate</span>
                            </button>
                          </div>
                        ) : (
                          <span style={{ fontSize: '11.5px', color: 'var(--text-muted)' }}>
                            Archived
                          </span>
                        )}
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          )}
        </div>
      ) : (
        <div style={styles.tableCard}>
          {filteredProfiles.length === 0 ? (
            <div style={styles.emptyState}>
              No resident profiles registered for this building yet.
            </div>
          ) : (
            <div style={{ overflowX: 'auto' }}>
              <table style={styles.table}>
                <thead>
                  <tr>
                    <th style={styles.th}>Resident</th>
                    <th style={styles.th}>Classification</th>
                    <th style={styles.th}>Personal Details</th>
                    <th style={styles.th}>Emergency Contact (R2)</th>
                    <th style={styles.th}>Allocated Unit</th>
                    <th style={styles.th}>Actions</th>
                  </tr>
                </thead>
                <tbody>
                  {filteredProfiles.map((p) => (
                    <tr key={p.id} style={styles.tr}>
                      <td style={styles.td}>
                        <div style={{ fontWeight: 600, color: 'var(--text-primary)' }}>{p.name}</div>
                        <div style={styles.iconLine}>
                          <Mail size={12} color="var(--text-muted)" />
                          <span>{p.email}</span>
                        </div>
                        <div style={styles.iconLine}>
                          <Phone size={12} color="var(--text-muted)" />
                          <span>{p.phoneNumber || '—'}</span>
                        </div>
                      </td>
                      <td style={styles.td}>
                        <Pill label={p.classification} />
                      </td>
                      <td style={styles.td}>
                        <div style={{ fontSize: '12.5px' }}>
                          NID/Passport: <strong>{p.nidPassportNumber || '—'}</strong>
                        </div>
                        <div style={styles.mutedSub}>
                          Occupation: {p.occupation || '—'} {p.dateOfBirth ? `• DOB: ${p.dateOfBirth}` : ''}
                        </div>
                        {p.permanentAddress && (
                          <div style={styles.mutedSub}>{p.permanentAddress}</div>
                        )}
                      </td>
                      <td style={styles.td}>
                        {p.emergencyContact?.name ? (
                          <div>
                            <div style={{ fontWeight: 500, fontSize: '12.5px' }}>
                              {p.emergencyContact.name}
                              {p.emergencyContact.relationship ? ` (${p.emergencyContact.relationship})` : ''}
                            </div>
                            <div style={styles.mutedSub}>{p.emergencyContact.phone}</div>
                          </div>
                        ) : (
                          <span style={styles.mutedSub}>Not recorded</span>
                        )}
                      </td>
                      <td style={styles.td}>
                        {p.activeUnitNumber ? (
                          <span style={{ fontWeight: 600, color: 'var(--brand-primary)' }}>
                            Flat {p.activeUnitNumber}
                          </span>
                        ) : (
                          <span style={styles.mutedSub}>Unassigned</span>
                        )}
                      </td>
                      <td style={styles.td}>
                        <button onClick={() => openEditProfile(p)} style={styles.rowBtn}>
                          <Edit3 size={13} />
                          <span>Edit Profile</span>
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

      {/* Create / Edit Resident Profile Modal */}
      {profileModalOpen && (
        <div style={modalStyles.overlay}>
          <div style={{ ...modalStyles.card, maxWidth: '620px', maxHeight: '90vh', overflowY: 'auto' }}>
            <div style={modalStyles.header}>
              <div style={{ display: 'flex', alignItems: 'center', gap: '8px' }}>
                <Users size={20} color="var(--brand-primary)" />
                <h3 style={{ fontSize: '17px', fontWeight: 600 }}>
                  {editingProfile ? `Edit Resident Profile — ${editingProfile.name}` : 'Register Resident Personal Profile'}
                </h3>
              </div>
              <button onClick={() => setProfileModalOpen(false)} style={modalStyles.closeBtn}>
                <X size={18} />
              </button>
            </div>

            {profileError && <div style={modalStyles.error}>{profileError}</div>}

            <form onSubmit={handleSaveProfile} style={modalStyles.form}>
              <div style={styles.grid2}>
                <div style={modalStyles.formGroup}>
                  <label style={modalStyles.label}>Full Name *</label>
                  <input
                    type="text"
                    required
                    value={profileForm.name}
                    onChange={(e) => setProfileForm({ ...profileForm, name: e.target.value })}
                    style={modalStyles.input}
                  />
                </div>
                <div style={modalStyles.formGroup}>
                  <label style={modalStyles.label}>Classification *</label>
                  <select
                    value={profileForm.classification}
                    onChange={(e) => setProfileForm({ ...profileForm, classification: e.target.value })}
                    style={modalStyles.input}
                  >
                    <option value="TENANT">TENANT</option>
                    <option value="OWNER">OWNER</option>
                  </select>
                </div>
              </div>

              <div style={styles.grid2}>
                <div style={modalStyles.formGroup}>
                  <label style={modalStyles.label}>Email Address *</label>
                  <input
                    type="email"
                    required
                    value={profileForm.email}
                    onChange={(e) => setProfileForm({ ...profileForm, email: e.target.value })}
                    style={modalStyles.input}
                  />
                </div>
                <div style={modalStyles.formGroup}>
                  <label style={modalStyles.label}>Phone Number *</label>
                  <input
                    type="text"
                    required
                    placeholder="+8801700112233"
                    value={profileForm.phoneNumber}
                    onChange={(e) => setProfileForm({ ...profileForm, phoneNumber: e.target.value })}
                    style={modalStyles.input}
                  />
                </div>
              </div>

              <div style={styles.grid3}>
                <div style={modalStyles.formGroup}>
                  <label style={modalStyles.label}>NID / Passport No.</label>
                  <input
                    type="text"
                    value={profileForm.nidPassportNumber}
                    onChange={(e) => setProfileForm({ ...profileForm, nidPassportNumber: e.target.value })}
                    style={modalStyles.input}
                  />
                </div>
                <div style={modalStyles.formGroup}>
                  <label style={modalStyles.label}>Occupation</label>
                  <input
                    type="text"
                    value={profileForm.occupation}
                    onChange={(e) => setProfileForm({ ...profileForm, occupation: e.target.value })}
                    style={modalStyles.input}
                  />
                </div>
                <div style={modalStyles.formGroup}>
                  <label style={modalStyles.label}>Date of Birth</label>
                  <input
                    type="date"
                    value={profileForm.dateOfBirth}
                    onChange={(e) => setProfileForm({ ...profileForm, dateOfBirth: e.target.value })}
                    style={modalStyles.input}
                  />
                </div>
              </div>

              <div style={modalStyles.formGroup}>
                <label style={modalStyles.label}>Permanent Address</label>
                <input
                  type="text"
                  value={profileForm.permanentAddress}
                  onChange={(e) => setProfileForm({ ...profileForm, permanentAddress: e.target.value })}
                  style={modalStyles.input}
                />
              </div>

              <div style={styles.subSection}>
                <div style={styles.subSectionTitle}>Emergency Contact (Resident Record)</div>
                <div style={styles.grid3}>
                  <div style={modalStyles.formGroup}>
                    <label style={modalStyles.label}>Contact Name</label>
                    <input
                      type="text"
                      value={profileForm.emergencyName}
                      onChange={(e) => setProfileForm({ ...profileForm, emergencyName: e.target.value })}
                      style={modalStyles.input}
                    />
                  </div>
                  <div style={modalStyles.formGroup}>
                    <label style={modalStyles.label}>Relationship</label>
                    <input
                      type="text"
                      placeholder="e.g. Spouse, Parent"
                      value={profileForm.emergencyRelationship}
                      onChange={(e) => setProfileForm({ ...profileForm, emergencyRelationship: e.target.value })}
                      style={modalStyles.input}
                    />
                  </div>
                  <div style={modalStyles.formGroup}>
                    <label style={modalStyles.label}>Contact Phone</label>
                    <input
                      type="text"
                      value={profileForm.emergencyPhone}
                      onChange={(e) => setProfileForm({ ...profileForm, emergencyPhone: e.target.value })}
                      style={modalStyles.input}
                    />
                  </div>
                </div>
              </div>

              <div style={modalStyles.footer}>
                <button type="button" onClick={() => setProfileModalOpen(false)} style={modalStyles.cancelBtn}>
                  Cancel
                </button>
                <button type="submit" disabled={profileSaving} style={modalStyles.submitBtn}>
                  {profileSaving ? 'Saving...' : editingProfile ? 'Save Changes' : 'Register Resident'}
                </button>
              </div>
            </form>
          </div>
        </div>
      )}

      {/* Tenancy Details Form (Create / Edit) */}
      <TenancyDetailsForm
        isOpen={tenancyModalOpen}
        onClose={() => setTenancyModalOpen(false)}
        apartments={apartments}
        profiles={profiles}
        initialTenancy={editingTenancy}
        onSaved={(saved) => {
          setNotice(
            editingTenancy
              ? `Updated tenancy agreement for Flat ${saved.unitNumber}.`
              : `Created tenancy agreement for Flat ${saved.unitNumber}.`
          );
          loadData();
        }}
      />

      {/* Inspection Scheduling Modal */}
      {inspectionTarget && (
        <div style={modalStyles.overlay}>
          <div style={{ ...modalStyles.card, maxWidth: '560px', maxHeight: '90vh', overflowY: 'auto' }}>
            <div style={modalStyles.header}>
              <div style={{ display: 'flex', alignItems: 'center', gap: '8px' }}>
                <ClipboardCheck size={20} color="var(--brand-primary)" />
                <h3 style={{ fontSize: '17px', fontWeight: 600 }}>
                  Schedule Inspections — Flat {inspectionTarget.unitNumber}
                </h3>
              </div>
              <button onClick={() => setInspectionTarget(null)} style={modalStyles.closeBtn}>
                <X size={18} />
              </button>
            </div>

            {inspectionError && <div style={modalStyles.error}>{inspectionError}</div>}

            <form onSubmit={handleSaveInspections} style={modalStyles.form}>
              <div style={styles.subSection}>
                <div style={styles.subSectionTitle}>Move-In Inspection</div>
                <div style={styles.grid2}>
                  <div style={modalStyles.formGroup}>
                    <label style={modalStyles.label}>Date</label>
                    <input
                      type="date"
                      value={inspectionForm.moveInInspectionDate}
                      onChange={(e) => setInspectionForm({ ...inspectionForm, moveInInspectionDate: e.target.value })}
                      style={modalStyles.input}
                    />
                  </div>
                  <div style={modalStyles.formGroup}>
                    <label style={modalStyles.label}>Status</label>
                    <select
                      value={inspectionForm.moveInInspectionStatus}
                      onChange={(e) => setInspectionForm({ ...inspectionForm, moveInInspectionStatus: e.target.value })}
                      style={modalStyles.input}
                    >
                      <option value="PENDING">PENDING</option>
                      <option value="SCHEDULED">SCHEDULED</option>
                      <option value="COMPLETED">COMPLETED</option>
                    </select>
                  </div>
                </div>
                <div style={{ ...modalStyles.formGroup, marginTop: '8px' }}>
                  <label style={modalStyles.label}>Notes</label>
                  <input
                    type="text"
                    value={inspectionForm.moveInInspectionNotes}
                    onChange={(e) => setInspectionForm({ ...inspectionForm, moveInInspectionNotes: e.target.value })}
                    style={modalStyles.input}
                  />
                </div>
              </div>

              <div style={styles.subSection}>
                <div style={styles.subSectionTitle}>Move-Out Inspection</div>
                <div style={styles.grid2}>
                  <div style={modalStyles.formGroup}>
                    <label style={modalStyles.label}>Date</label>
                    <input
                      type="date"
                      value={inspectionForm.moveOutInspectionDate}
                      onChange={(e) => setInspectionForm({ ...inspectionForm, moveOutInspectionDate: e.target.value })}
                      style={modalStyles.input}
                    />
                  </div>
                  <div style={modalStyles.formGroup}>
                    <label style={modalStyles.label}>Status</label>
                    <select
                      value={inspectionForm.moveOutInspectionStatus}
                      onChange={(e) => setInspectionForm({ ...inspectionForm, moveOutInspectionStatus: e.target.value })}
                      style={modalStyles.input}
                    >
                      <option value="PENDING">PENDING</option>
                      <option value="SCHEDULED">SCHEDULED</option>
                      <option value="COMPLETED">COMPLETED</option>
                    </select>
                  </div>
                </div>
                <div style={{ ...modalStyles.formGroup, marginTop: '8px' }}>
                  <label style={modalStyles.label}>Notes</label>
                  <input
                    type="text"
                    value={inspectionForm.moveOutInspectionNotes}
                    onChange={(e) => setInspectionForm({ ...inspectionForm, moveOutInspectionNotes: e.target.value })}
                    style={modalStyles.input}
                  />
                </div>
              </div>

              <div style={modalStyles.footer}>
                <button type="button" onClick={() => setInspectionTarget(null)} style={modalStyles.cancelBtn}>
                  Cancel
                </button>
                <button type="submit" disabled={inspectionSaving} style={modalStyles.submitBtn}>
                  {inspectionSaving ? 'Saving...' : 'Save Inspections'}
                </button>
              </div>
            </form>
          </div>
        </div>
      )}

      {/* Terminate & Archive Modal */}
      {terminateTarget && (
        <div style={modalStyles.overlay}>
          <div style={{ ...modalStyles.card, maxWidth: '520px', maxHeight: '90vh', overflowY: 'auto' }}>
            <div style={modalStyles.header}>
              <div style={{ display: 'flex', alignItems: 'center', gap: '8px' }}>
                <Archive size={20} color="#DC2626" />
                <h3 style={{ fontSize: '17px', fontWeight: 600 }}>
                  Terminate & Archive — Flat {terminateTarget.unitNumber}
                </h3>
              </div>
              <button onClick={() => setTerminateTarget(null)} style={modalStyles.closeBtn}>
                <X size={18} />
              </button>
            </div>

            {terminateError && <div style={modalStyles.error}>{terminateError}</div>}

            <form onSubmit={handleTerminate} style={modalStyles.form}>
              <p style={{ fontSize: '12.5px', color: 'var(--text-secondary)', margin: 0 }}>
                Terminating this tenancy will archive the agreement for historical records and automatically transition Flat {terminateTarget.unitNumber} to <strong>VACANT</strong> in the Apartment Registry.
              </p>

              <div style={modalStyles.formGroup}>
                <label style={modalStyles.label}>Termination Date *</label>
                <input
                  type="date"
                  required
                  value={terminateForm.terminationDate}
                  onChange={(e) => setTerminateForm({ ...terminateForm, terminationDate: e.target.value })}
                  style={modalStyles.input}
                />
              </div>

              <div style={modalStyles.formGroup}>
                <label style={modalStyles.label}>Termination Reason *</label>
                <textarea
                  rows="3"
                  required
                  placeholder="e.g. Lease term completed, keys returned, unit cleared."
                  value={terminateForm.terminationReason}
                  onChange={(e) => setTerminateForm({ ...terminateForm, terminationReason: e.target.value })}
                  style={{ ...modalStyles.input, resize: 'vertical' }}
                />
              </div>

              <div style={styles.grid2}>
                <div style={modalStyles.formGroup}>
                  <label style={modalStyles.label}>Final Move-Out Inspection Date</label>
                  <input
                    type="date"
                    value={terminateForm.moveOutInspectionDate}
                    onChange={(e) => setTerminateForm({ ...terminateForm, moveOutInspectionDate: e.target.value })}
                    style={modalStyles.input}
                  />
                </div>
                <div style={modalStyles.formGroup}>
                  <label style={modalStyles.label}>Move-Out Status</label>
                  <select
                    value={terminateForm.moveOutInspectionStatus}
                    onChange={(e) => setTerminateForm({ ...terminateForm, moveOutInspectionStatus: e.target.value })}
                    style={modalStyles.input}
                  >
                    <option value="COMPLETED">COMPLETED</option>
                    <option value="SCHEDULED">SCHEDULED</option>
                    <option value="PENDING">PENDING</option>
                  </select>
                </div>
              </div>

              <div style={modalStyles.footer}>
                <button type="button" onClick={() => setTerminateTarget(null)} style={modalStyles.cancelBtn}>
                  Cancel
                </button>
                <button
                  type="submit"
                  disabled={terminating}
                  style={{ ...modalStyles.submitBtn, backgroundColor: '#DC2626' }}
                >
                  {terminating ? 'Archiving...' : 'Confirm Termination & Archive'}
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
  page: { display: 'flex', flexDirection: 'column', gap: '20px' },
  headerRow: { display: 'flex', justifyContent: 'space-between', alignItems: 'flex-start', gap: '16px', flexWrap: 'wrap' },
  title: { fontSize: '22px', fontWeight: 700, color: 'var(--text-primary)', letterSpacing: '-0.02em', margin: 0 },
  subtitle: { fontSize: '13.5px', color: 'var(--text-secondary)', marginTop: '4px' },
  primaryBtn: {
    display: 'inline-flex', alignItems: 'center', gap: '6px', padding: '9px 15px',
    borderRadius: '8px', backgroundColor: 'var(--brand-primary)', color: '#FFFFFF', fontWeight: 600, fontSize: '13px',
  },
  secondaryBtn: {
    display: 'inline-flex', alignItems: 'center', gap: '6px', padding: '9px 15px',
    borderRadius: '8px', backgroundColor: 'var(--bg-surface)', color: 'var(--text-primary)',
    border: '1px solid var(--border-hairline)', fontWeight: 600, fontSize: '13px',
  },
  kpiRow: { display: 'grid', gridTemplateColumns: 'repeat(4, minmax(140px, 1fr))', gap: '14px' },
  kpiCard: {
    backgroundColor: 'var(--bg-surface)', border: '1px solid var(--border-hairline)', borderRadius: '10px',
    padding: '14px 16px', display: 'flex', flexDirection: 'column', gap: '4px',
  },
  kpiLabel: { fontSize: '11.5px', color: 'var(--text-secondary)', fontWeight: 500 },
  kpiValue: { fontSize: '24px', fontWeight: 700, color: 'var(--text-primary)' },
  toolbar: { display: 'flex', justifyContent: 'space-between', alignItems: 'center', gap: '12px', flexWrap: 'wrap' },
  tabs: { display: 'flex', gap: '8px' },
  tabBtn: {
    display: 'inline-flex', alignItems: 'center', gap: '7px', padding: '8px 14px', borderRadius: '8px',
    backgroundColor: 'var(--bg-surface)', border: '1px solid var(--border-hairline)',
    color: 'var(--text-secondary)', fontWeight: 600, fontSize: '13px',
  },
  tabActive: {
    backgroundColor: 'var(--brand-tint)', borderColor: 'var(--brand-primary)', color: 'var(--brand-primary)',
  },
  controlsRight: { display: 'flex', alignItems: 'center', gap: '10px', flexWrap: 'wrap' },
  filterGroup: { display: 'flex', gap: '4px', backgroundColor: 'var(--bg-subtle)', padding: '3px', borderRadius: '8px' },
  filterChip: { padding: '5px 10px', borderRadius: '6px', fontSize: '11.5px', fontWeight: 600, color: 'var(--text-secondary)' },
  filterChipActive: { backgroundColor: 'var(--bg-surface)', color: 'var(--text-primary)', boxShadow: '0 1px 2px rgba(0,0,0,0.05)' },
  searchWrap: {
    display: 'flex', alignItems: 'center', gap: '8px', padding: '7px 12px',
    backgroundColor: 'var(--bg-surface)', border: '1px solid var(--border-hairline)', borderRadius: '8px', minWidth: '240px',
  },
  searchInput: { border: 'none', outline: 'none', fontSize: '13px', width: '100%', backgroundColor: 'transparent' },
  tableCard: {
    backgroundColor: 'var(--bg-surface)', border: '1px solid var(--border-hairline)', borderRadius: '10px', overflow: 'hidden',
  },
  table: { width: '100%', borderCollapse: 'collapse', fontSize: '13px' },
  th: {
    textAlign: 'left', padding: '11px 14px', fontSize: '11.5px', fontWeight: 600, textTransform: 'uppercase',
    letterSpacing: '0.04em', color: 'var(--text-secondary)', backgroundColor: 'var(--bg-subtle)',
    borderBottom: '1px solid var(--border-hairline)',
  },
  tr: { borderBottom: '1px solid var(--border-hairline)' },
  td: { padding: '12px 14px', verticalAlign: 'top' },
  unitCell: { fontWeight: 700, color: 'var(--text-primary)' },
  mutedSub: { fontSize: '11.5px', color: 'var(--text-muted)', marginTop: '2px' },
  iconLine: { display: 'flex', alignItems: 'center', gap: '5px', fontSize: '12px', color: 'var(--text-secondary)', marginTop: '3px' },
  rowBtn: {
    display: 'inline-flex', alignItems: 'center', gap: '4px', padding: '5px 9px', borderRadius: '6px',
    border: '1px solid var(--border-hairline)', backgroundColor: 'var(--bg-surface)',
    color: 'var(--text-primary)', fontSize: '12px', fontWeight: 600,
  },
  dangerRowBtn: {
    display: 'inline-flex', alignItems: 'center', gap: '4px', padding: '5px 9px', borderRadius: '6px',
    border: '1px solid #FECACA', backgroundColor: '#FEF2F2', color: '#B91C1C', fontSize: '12px', fontWeight: 600,
  },
  emptyState: { padding: '36px 20px', textAlign: 'center', color: 'var(--text-muted)', fontSize: '13.5px' },
  emptyCard: {
    backgroundColor: 'var(--bg-surface)', border: '1px solid var(--border-hairline)', borderRadius: '10px',
    padding: '48px 24px', textAlign: 'center', display: 'flex', flexDirection: 'column', alignItems: 'center',
  },
  successBanner: {
    display: 'flex', justifyContent: 'space-between', alignItems: 'center', padding: '10px 14px',
    borderRadius: '8px', backgroundColor: 'var(--status-occupied-bg)', color: 'var(--status-occupied-text)',
    border: '1px solid var(--status-occupied-border)', fontSize: '13px', fontWeight: 500,
  },
  errorBanner: {
    padding: '10px 14px', borderRadius: '8px', backgroundColor: '#FEF2F2', color: '#B91C1C',
    border: '1px solid #FECACA', fontSize: '13px',
  },
  dismissBtn: { color: 'inherit', padding: '2px' },
  grid2: { display: 'grid', gridTemplateColumns: '1fr 1fr', gap: '12px' },
  grid3: { display: 'grid', gridTemplateColumns: '1fr 1fr 1fr', gap: '12px' },
  subSection: {
    padding: '12px', borderRadius: '8px', backgroundColor: 'var(--bg-subtle)', border: '1px solid var(--border-hairline)',
  },
  subSectionTitle: { fontSize: '12px', fontWeight: 700, color: 'var(--text-primary)', marginBottom: '8px' },
};

export default ResidentManagementView;
