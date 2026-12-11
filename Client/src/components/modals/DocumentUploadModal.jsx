import React, { useState } from 'react';
import { X, Upload, Pencil, FileUp } from 'lucide-react';
import { uploadDocument, updateDocument } from '../../services/api';
import { modalStyles } from './CreateBuildingModal';

/* =============================================================================
   Feature 03: DocumentUploadModal (View layer)
   Upload a new building document, or edit an existing document's details.
   ============================================================================= */

const MAX_BYTES = 5 * 1024 * 1024;
const ACCEPT = '.pdf,.png,.jpg,.jpeg,.webp,application/pdf,image/png,image/jpeg,image/webp';

const toLocalISO = (d) => new Date(d.getTime() - d.getTimezoneOffset() * 60000).toISOString().slice(0, 10);

export const DocumentUploadModal = ({ buildingId, categories, document, onClose, onSaved }) => {
  const editing = Boolean(document);
  const [form, setForm] = useState({
    title: document?.title || '',
    description: document?.description || '',
    categoryId: document?.categoryId ? String(document.categoryId) : '',
    accessLevel: document?.accessLevel || 'MANAGER_ONLY',
    expiryDate: document?.expiryDate || '',
  });
  const [file, setFile] = useState(null);
  const [saving, setSaving] = useState(false);
  const [error, setError] = useState('');

  const set = (key) => (e) => setForm({ ...form, [key]: e.target.value });

  const pickFile = (e) => {
    const chosen = e.target.files?.[0] || null;
    setError('');
    if (chosen && chosen.size > MAX_BYTES) {
      setError('File must be 5 MB or smaller.');
      setFile(null);
      e.target.value = '';
      return;
    }
    setFile(chosen);
    if (chosen && !form.title) {
      setForm((f) => ({ ...f, title: chosen.name.replace(/\.[^.]+$/, '') }));
    }
  };

  const submit = async (e) => {
    e.preventDefault();
    setError('');
    if (!editing && !file) {
      setError('Please choose a file to upload.');
      return;
    }
    setSaving(true);
    try {
      if (editing) {
        await updateDocument(document.id, {
          title: form.title,
          description: form.description,
          categoryId: Number(form.categoryId),
          accessLevel: form.accessLevel,
          expiryDate: form.expiryDate || null,
        });
      } else {
        const data = new FormData();
        data.append('buildingId', buildingId);
        data.append('title', form.title);
        if (form.description) data.append('description', form.description);
        data.append('categoryId', form.categoryId);
        data.append('accessLevel', form.accessLevel);
        if (form.expiryDate) data.append('expiryDate', form.expiryDate);
        data.append('file', file);
        await uploadDocument(data);
      }
      onSaved();
      onClose();
    } catch (err) {
      setError(err.message || 'Could not save the document');
    } finally {
      setSaving(false);
    }
  };

  return (
    <div style={modalStyles.overlay}>
      <div style={{ ...modalStyles.card, maxHeight: '90vh', overflowY: 'auto' }}>
        <div style={modalStyles.header}>
          <div style={{ display: 'flex', alignItems: 'center', gap: '8px' }}>
            {editing ? <Pencil size={20} color="var(--brand-primary)" /> : <Upload size={20} color="var(--brand-primary)" />}
            <h3 style={{ fontSize: '17px', fontWeight: 600 }}>{editing ? 'Edit Document Details' : 'Upload Document'}</h3>
          </div>
          <button onClick={onClose} style={modalStyles.closeBtn}><X size={18} /></button>
        </div>

        {error && <div style={modalStyles.error}>{error}</div>}

        <form onSubmit={submit} style={modalStyles.form}>
          {!editing && (
            <div style={modalStyles.formGroup}>
              <label style={modalStyles.label}>File (PDF, PNG, JPG or WEBP, max 5 MB)</label>
              <label style={styles.dropZone}>
                <FileUp size={22} color="var(--brand-primary)" />
                <span style={{ fontWeight: 500 }}>{file ? file.name : 'Click to choose a file'}</span>
                {file && <span style={styles.fileMeta}>{(file.size / 1024).toFixed(0)} KB</span>}
                <input type="file" accept={ACCEPT} onChange={pickFile} style={{ display: 'none' }} />
              </label>
            </div>
          )}

          <div style={modalStyles.formGroup}>
            <label style={modalStyles.label}>Title</label>
            <input required maxLength={200} value={form.title} onChange={set('title')}
              placeholder="e.g. Fire Insurance Policy 2026" style={modalStyles.input} />
          </div>

          <div style={styles.twoCol}>
            <div style={modalStyles.formGroup}>
              <label style={modalStyles.label}>Category</label>
              <select required value={form.categoryId} onChange={set('categoryId')} style={modalStyles.input}>
                <option value="">Select a category</option>
                {categories.map((c) => <option key={c.id} value={c.id}>{c.name}</option>)}
              </select>
            </div>
            <div style={modalStyles.formGroup}>
              <label style={modalStyles.label}>Who can see it</label>
              <select value={form.accessLevel} onChange={set('accessLevel')} style={modalStyles.input}>
                <option value="PUBLIC">Public (residents + managers)</option>
                <option value="MANAGER_ONLY">Managers only (confidential)</option>
              </select>
            </div>
          </div>

          <div style={modalStyles.formGroup}>
            <label style={modalStyles.label}>Expiry Date (optional)</label>
            <input type="date" value={form.expiryDate} onChange={set('expiryDate')}
              min={editing ? undefined : toLocalISO(new Date())} style={modalStyles.input} />
          </div>

          <div style={modalStyles.formGroup}>
            <label style={modalStyles.label}>Description (optional)</label>
            <textarea rows={3} maxLength={500} value={form.description} onChange={set('description')}
              placeholder="Short note about this document" style={{ ...modalStyles.input, resize: 'vertical' }} />
          </div>

          <div style={modalStyles.footer}>
            <button type="button" onClick={onClose} style={modalStyles.cancelBtn}>Cancel</button>
            <button type="submit" disabled={saving} style={modalStyles.submitBtn}>
              {saving ? 'Saving...' : editing ? 'Save Changes' : 'Upload'}
            </button>
          </div>
        </form>
      </div>
    </div>
  );
};

const styles = {
  dropZone: {
    display: 'flex', flexDirection: 'column', alignItems: 'center', gap: '6px', padding: '20px', cursor: 'pointer',
    borderRadius: '10px', border: '1px dashed var(--border-strong)', backgroundColor: 'var(--bg-subtle)',
    fontSize: '13.5px', textAlign: 'center',
  },
  fileMeta: { fontSize: '12px', color: 'var(--text-muted)' },
  twoCol: { display: 'grid', gridTemplateColumns: '1fr 1fr', gap: '12px' },
};

export default DocumentUploadModal;
