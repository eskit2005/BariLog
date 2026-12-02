import React, { useEffect, useState } from 'react';
import { X, FileCheck2 } from 'lucide-react';
import { createTenancy, updateTenancy } from '../../services/api';
import { modalStyles } from '../../components/modals/CreateBuildingModal';

const todayStr = () => new Date().toISOString().split('T')[0];

export const TenancyDetailsForm = ({
  isOpen,
  onClose,
  onSaved,
  apartments = [],
  profiles = [],
  initialTenancy = null,
}) => {
  const isEditing = Boolean(initialTenancy?.id);

  const [apartmentId, setApartmentId] = useState('');
  const [residentProfileId, setResidentProfileId] = useState('');
  const [residentClassification, setResidentClassification] = useState('TENANT');
  const [commencementDate, setCommencementDate] = useState(todayStr());
  const [expiryDate, setExpiryDate] = useState('');
  const [monthlyRent, setMonthlyRent] = useState('');
  const [securityDeposit, setSecurityDeposit] = useState('');
  const [rentalTerms, setRentalTerms] = useState('');
  const [moveInInspectionDate, setMoveInInspectionDate] = useState('');
  const [moveInInspectionNotes, setMoveInInspectionNotes] = useState('');
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState('');

  const vacantApartments = apartments.filter(
    (a) => a.isActive !== false && a.occupancyStatus === 'VACANT'
  );

  useEffect(() => {
    if (!isOpen) return;
    setError('');
    if (initialTenancy) {
      setApartmentId(initialTenancy.apartmentId ? String(initialTenancy.apartmentId) : '');
      setResidentProfileId(initialTenancy.residentProfileId ? String(initialTenancy.residentProfileId) : '');
      setResidentClassification(initialTenancy.residentClassification || 'TENANT');
      setCommencementDate(initialTenancy.commencementDate || todayStr());
      setExpiryDate(initialTenancy.expiryDate || '');
      setMonthlyRent(initialTenancy.monthlyRent != null ? String(initialTenancy.monthlyRent) : '');
      setSecurityDeposit(initialTenancy.securityDeposit != null ? String(initialTenancy.securityDeposit) : '');
      setRentalTerms(initialTenancy.rentalTerms || '');
      setMoveInInspectionDate(initialTenancy.moveInInspectionDate || '');
      setMoveInInspectionNotes(initialTenancy.moveInInspectionNotes || '');
    } else {
      setApartmentId(vacantApartments[0] ? String(vacantApartments[0].id) : '');
      const firstProfile = profiles[0];
      setResidentProfileId(firstProfile ? String(firstProfile.id) : '');
      setResidentClassification(firstProfile?.classification || 'TENANT');
      setCommencementDate(todayStr());
      setExpiryDate('');
      setMonthlyRent('');
      setSecurityDeposit('');
      setRentalTerms('');
      setMoveInInspectionDate('');
      setMoveInInspectionNotes('');
    }
  }, [isOpen, initialTenancy]); // eslint-disable-line react-hooks/exhaustive-deps

  if (!isOpen) return null;

  const handleProfileChange = (value) => {
    setResidentProfileId(value);
    const matched = profiles.find((p) => String(p.id) === String(value));
    if (matched?.classification && !isEditing) {
      setResidentClassification(matched.classification);
    }
  };

  const handleSubmit = async (e) => {
    e.preventDefault();
    setError('');

    if (!apartmentId || !residentProfileId) {
      setError('Please select both an apartment unit and a resident profile.');
      return;
    }
    if (expiryDate && commencementDate && expiryDate < commencementDate) {
      setError('Expiry date cannot be earlier than commencement date.');
      return;
    }
    if (monthlyRent !== '' && Number(monthlyRent) < 0) {
      setError('Monthly rent must be zero or greater.');
      return;
    }
    if (securityDeposit !== '' && Number(securityDeposit) < 0) {
      setError('Security deposit must be zero or greater.');
      return;
    }

    setLoading(true);
    try {
      const payload = {
        apartmentId: Number(apartmentId),
        residentProfileId: Number(residentProfileId),
        residentClassification,
        commencementDate,
        expiryDate: expiryDate || null,
        monthlyRent: monthlyRent !== '' ? Number(monthlyRent) : null,
        securityDeposit: securityDeposit !== '' ? Number(securityDeposit) : null,
        rentalTerms: rentalTerms.trim() || null,
        moveInInspectionDate: moveInInspectionDate || null,
        moveInInspectionNotes: moveInInspectionNotes.trim() || null,
      };
      const saved = isEditing
        ? await updateTenancy(initialTenancy.id, payload)
        : await createTenancy(payload);
      onSaved(saved);
      onClose();
    } catch (err) {
      setError(err.message || 'Failed to save tenancy agreement.');
    } finally {
      setLoading(false);
    }
  };

  return (
    <div style={modalStyles.overlay}>
      <div style={{ ...modalStyles.card, maxWidth: '620px', maxHeight: '90vh', overflowY: 'auto' }}>
        <div style={modalStyles.header}>
          <div style={{ display: 'flex', alignItems: 'center', gap: '8px' }}>
            <FileCheck2 size={20} color="var(--brand-primary)" />
            <h3 style={{ fontSize: '17px', fontWeight: 600 }}>
              {isEditing
                ? `Edit Tenancy Agreement — Unit ${initialTenancy.unitNumber}`
                : 'New Tenancy Agreement & Unit Allocation'}
            </h3>
          </div>
          <button onClick={onClose} style={modalStyles.closeBtn} aria-label="Close">
            <X size={18} />
          </button>
        </div>

        {error && <div style={modalStyles.error}>{error}</div>}

        <form onSubmit={handleSubmit} style={modalStyles.form}>
          <div style={grid2}>
            <div style={modalStyles.formGroup}>
              <label style={modalStyles.label}>Apartment Unit *</label>
              {isEditing ? (
                <input
                  type="text"
                  disabled
                  value={`Flat ${initialTenancy.unitNumber}`}
                  style={{ ...modalStyles.input, backgroundColor: 'var(--bg-subtle)' }}
                />
              ) : (
                <select
                  required
                  value={apartmentId}
                  onChange={(e) => setApartmentId(e.target.value)}
                  style={modalStyles.input}
                >
                  <option value="">-- Select Vacant Unit --</option>
                  {vacantApartments.map((apt) => (
                    <option key={apt.id} value={apt.id}>
                      Flat {apt.unitNumber} (Floor {apt.floorNumber} • {apt.bhkType})
                    </option>
                  ))}
                </select>
              )}
              {!isEditing && vacantApartments.length === 0 && (
                <span style={{ fontSize: '11.5px', color: '#B45309' }}>
                  No vacant apartments available in this building.
                </span>
              )}
            </div>

            <div style={modalStyles.formGroup}>
              <label style={modalStyles.label}>Resident Profile *</label>
              {isEditing ? (
                <input
                  type="text"
                  disabled
                  value={initialTenancy.residentName}
                  style={{ ...modalStyles.input, backgroundColor: 'var(--bg-subtle)' }}
                />
              ) : (
                <select
                  required
                  value={residentProfileId}
                  onChange={(e) => handleProfileChange(e.target.value)}
                  style={modalStyles.input}
                >
                  <option value="">-- Select Registered Resident --</option>
                  {profiles.map((p) => (
                    <option key={p.id} value={p.id}>
                      {p.name} ({p.classification}) — {p.phoneNumber}
                    </option>
                  ))}
                </select>
              )}
            </div>
          </div>

          <div style={grid3}>
            <div style={modalStyles.formGroup}>
              <label style={modalStyles.label}>Classification *</label>
              <select
                value={residentClassification}
                onChange={(e) => setResidentClassification(e.target.value)}
                style={modalStyles.input}
              >
                <option value="TENANT">TENANT (Rented)</option>
                <option value="OWNER">OWNER (Owner-Occupied)</option>
              </select>
            </div>

            <div style={modalStyles.formGroup}>
              <label style={modalStyles.label}>Commencement Date *</label>
              <input
                type="date"
                required
                value={commencementDate}
                onChange={(e) => setCommencementDate(e.target.value)}
                style={modalStyles.input}
              />
            </div>

            <div style={modalStyles.formGroup}>
              <label style={modalStyles.label}>
                Expiry Date {residentClassification === 'TENANT' ? '*' : '(Optional)'}
              </label>
              <input
                type="date"
                required={residentClassification === 'TENANT'}
                value={expiryDate}
                onChange={(e) => setExpiryDate(e.target.value)}
                style={modalStyles.input}
              />
            </div>
          </div>

          <div style={grid2}>
            <div style={modalStyles.formGroup}>
              <label style={modalStyles.label}>Monthly Rent (BDT)</label>
              <input
                type="number"
                min="0"
                step="0.01"
                placeholder="e.g. 32000"
                value={monthlyRent}
                onChange={(e) => setMonthlyRent(e.target.value)}
                style={modalStyles.input}
              />
            </div>

            <div style={modalStyles.formGroup}>
              <label style={modalStyles.label}>Security Deposit (BDT)</label>
              <input
                type="number"
                min="0"
                step="0.01"
                placeholder="e.g. 64000"
                value={securityDeposit}
                onChange={(e) => setSecurityDeposit(e.target.value)}
                style={modalStyles.input}
              />
            </div>
          </div>

          <div style={modalStyles.formGroup}>
            <label style={modalStyles.label}>Rental Terms & Clauses</label>
            <textarea
              rows="3"
              placeholder="e.g. 12-month lease, rent payable by the 5th, 2 months notice required."
              value={rentalTerms}
              onChange={(e) => setRentalTerms(e.target.value)}
              style={{ ...modalStyles.input, resize: 'vertical' }}
            />
          </div>

          <div style={grid2}>
            <div style={modalStyles.formGroup}>
              <label style={modalStyles.label}>Move-In Inspection Date</label>
              <input
                type="date"
                value={moveInInspectionDate}
                onChange={(e) => setMoveInInspectionDate(e.target.value)}
                style={modalStyles.input}
              />
            </div>

            <div style={modalStyles.formGroup}>
              <label style={modalStyles.label}>Move-In Inspection Notes</label>
              <input
                type="text"
                placeholder="e.g. Key handover & meter reading"
                value={moveInInspectionNotes}
                onChange={(e) => setMoveInInspectionNotes(e.target.value)}
                style={modalStyles.input}
              />
            </div>
          </div>

          <div style={modalStyles.footer}>
            <button type="button" onClick={onClose} style={modalStyles.cancelBtn}>
              Cancel
            </button>
            <button
              type="submit"
              disabled={loading || (!isEditing && (vacantApartments.length === 0 || profiles.length === 0))}
              style={modalStyles.submitBtn}
            >
              {loading ? 'Saving...' : isEditing ? 'Update Tenancy' : 'Create Tenancy & Allocate Unit'}
            </button>
          </div>
        </form>
      </div>
    </div>
  );
};

const grid2 = { display: 'grid', gridTemplateColumns: '1fr 1fr', gap: '12px' };
const grid3 = { display: 'grid', gridTemplateColumns: '1fr 1fr 1fr', gap: '12px' };

export default TenancyDetailsForm;
