import React, { useEffect, useState } from 'react';
import { X, GraduationCap, Sofa } from 'lucide-react';
import { createMarketplaceListing, getClassLevels } from '../../services/api';
import { modalStyles } from './CreateBuildingModal';
import { UNIVERSITIES } from '../../pages/CommunityMarketplace/marketplaceShared';

/* =============================================================================
   Community Marketplace (F21): CreateListingModal (View layer)
   - Tutoring: request a tutor (class, tutor's university, monthly salary)
   - Used furniture: list an item with a description and price
   ============================================================================= */

export const CreateListingModal = ({ buildingId, onClose, onSaved }) => {
  const [category, setCategory] = useState('TUTORING');
  const [classLevels, setClassLevels] = useState([]);
  const [form, setForm] = useState({ classLevel: '', universities: [], salary: '', details: '', itemName: '', description: '', price: '' });
  const [saving, setSaving] = useState(false);
  const [error, setError] = useState('');
  const set = (key) => (e) => setForm({ ...form, [key]: e.target.value });

  useEffect(() => {
    getClassLevels().then((l) => setClassLevels(l || [])).catch(() => setClassLevels([]));
  }, []);

  const toggleUniversity = (u) =>
    setForm((f) => ({
      ...f,
      universities: f.universities.includes(u) ? f.universities.filter((x) => x !== u) : [...f.universities, u],
    }));

  const submit = async (e) => {
    e.preventDefault();
    setError('');
    if (category === 'TUTORING' && form.universities.length === 0) {
      setError('Select at least one university for the tutor.');
      return;
    }
    setSaving(true);
    try {
      const payload = category === 'TUTORING'
        ? {
            buildingId: Number(buildingId),
            category,
            classLevel: form.classLevel,
            preferredUniversities: form.universities,
            price: Number(form.salary),
            description: form.details,
          }
        : {
            buildingId: Number(buildingId),
            category,
            title: form.itemName,
            description: form.description,
            price: Number(form.price),
          };
      await createMarketplaceListing(payload);
      onSaved();
      onClose();
    } catch (err) {
      setError(err.message || 'Could not post the listing');
    } finally {
      setSaving(false);
    }
  };

  return (
    <div style={modalStyles.overlay}>
      <div style={{ ...modalStyles.card, maxHeight: '90vh', overflowY: 'auto' }}>
        <div style={modalStyles.header}>
          <h3 style={{ fontSize: '17px', fontWeight: 600 }}>Post to Marketplace</h3>
          <button onClick={onClose} style={modalStyles.closeBtn}><X size={18} /></button>
        </div>

        {error && <div style={modalStyles.error}>{error}</div>}

        <form onSubmit={submit} style={modalStyles.form}>
          <div style={styles.toggle}>
            <button type="button" onClick={() => { setCategory('TUTORING'); setError(''); }}
              style={{ ...styles.toggleBtn, ...(category === 'TUTORING' ? styles.toggleActive : {}) }}>
              <GraduationCap size={16} /> Find a Tutor
            </button>
            <button type="button" onClick={() => { setCategory('USED_FURNITURE'); setError(''); }}
              style={{ ...styles.toggleBtn, ...(category === 'USED_FURNITURE' ? styles.toggleActive : {}) }}>
              <Sofa size={16} /> Sell Furniture
            </button>
          </div>

          {category === 'TUTORING' ? (
            <>
              <div style={modalStyles.formGroup}>
                <label style={modalStyles.label}>Class</label>
                <select required value={form.classLevel} onChange={set('classLevel')} style={modalStyles.input}>
                  <option value="">Select class</option>
                  {classLevels.map((c) => <option key={c} value={c}>{c}</option>)}
                </select>
              </div>
              <div style={modalStyles.formGroup}>
                <label style={modalStyles.label}>Tutor must be from (select one or more)</label>
                <div style={styles.uniRow}>
                  {UNIVERSITIES.map((u) => (
                    <button type="button" key={u} onClick={() => toggleUniversity(u)}
                      style={{ ...styles.uniChip, ...(form.universities.includes(u) ? styles.uniChipActive : {}) }}>
                      {u}
                    </button>
                  ))}
                </div>
              </div>
              <div style={modalStyles.formGroup}>
                <label style={modalStyles.label}>Monthly Salary (BDT)</label>
                <input type="number" required min="1" step="1" value={form.salary} onChange={set('salary')} placeholder="e.g. 5000" style={modalStyles.input} />
              </div>
              <div style={modalStyles.formGroup}>
                <label style={modalStyles.label}>Details (optional)</label>
                <textarea rows={3} maxLength={1000} value={form.details} onChange={set('details')}
                  placeholder="Subjects, days per week, preferred time, etc."
                  style={{ ...modalStyles.input, resize: 'vertical' }} />
              </div>
            </>
          ) : (
            <>
              <div style={modalStyles.formGroup}>
                <label style={modalStyles.label}>Furniture Item</label>
                <input required maxLength={150} value={form.itemName} onChange={set('itemName')} placeholder="e.g. Wooden study table" style={modalStyles.input} />
              </div>
              <div style={modalStyles.formGroup}>
                <label style={modalStyles.label}>Description</label>
                <textarea required rows={4} maxLength={1000} value={form.description} onChange={set('description')}
                  placeholder="Size, material, condition, how old it is, pick-up details"
                  style={{ ...modalStyles.input, resize: 'vertical' }} />
              </div>
              <div style={modalStyles.formGroup}>
                <label style={modalStyles.label}>Price (BDT)</label>
                <input type="number" required min="0" step="1" value={form.price} onChange={set('price')} placeholder="e.g. 2500" style={modalStyles.input} />
              </div>
            </>
          )}

          <div style={modalStyles.footer}>
            <button type="button" onClick={onClose} style={modalStyles.cancelBtn}>Cancel</button>
            <button type="submit" disabled={saving} style={modalStyles.submitBtn}>
              {saving ? 'Posting...' : category === 'TUTORING' ? 'Post Tutor Request' : 'List Furniture'}
            </button>
          </div>
        </form>
      </div>
    </div>
  );
};

const styles = {
  toggle: { display: 'grid', gridTemplateColumns: '1fr 1fr', gap: '8px' },
  toggleBtn: {
    display: 'inline-flex', alignItems: 'center', justifyContent: 'center', gap: '6px', padding: '10px', borderRadius: '8px',
    border: '1px solid var(--border-hairline)', fontSize: '13.5px', fontWeight: 500, color: 'var(--text-secondary)',
    backgroundColor: 'var(--bg-surface)',
  },
  toggleActive: { borderColor: 'var(--brand-primary)', color: 'var(--brand-primary)', backgroundColor: 'var(--brand-tint)', fontWeight: 600 },
  uniRow: { display: 'flex', gap: '8px', flexWrap: 'wrap' },
  uniChip: {
    padding: '7px 16px', borderRadius: '999px', border: '1px solid var(--border-strong)', fontSize: '13px',
    fontWeight: 600, color: 'var(--text-secondary)', backgroundColor: 'var(--bg-surface)',
  },
  uniChipActive: { borderColor: 'var(--brand-primary)', color: '#FFFFFF', backgroundColor: 'var(--brand-primary)' },
};

export default CreateListingModal;
