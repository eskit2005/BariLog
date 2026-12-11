import React, { useCallback, useContext, useEffect, useState } from 'react';
import { useOutletContext } from 'react-router-dom';
import {
  FileText,
  FileImage,
  Upload,
  Search,
  Eye,
  Download,
  Pencil,
  Archive,
  ArchiveRestore,
  AlertTriangle,
  Lock,
  Globe,
  Clock,
  Building2,
} from 'lucide-react';
import { AuthContext } from '../../context/AuthContext';
import {
  getDocumentCategories,
  getDocuments,
  getExpiringDocuments,
  archiveDocument,
  restoreDocument,
  fetchDocumentFile,
} from '../../services/api';
import DocumentUploadModal from '../../components/modals/DocumentUploadModal';

/* =============================================================================
   Feature 03: DocumentRepositoryView (View layer)
   - Manager/Admin: upload, edit, archive/restore, see confidential docs, expiry reminders
   - Resident:      browse, preview and download Public documents of their building
   ============================================================================= */

const formatDate = (value) => {
  if (!value) return '—';
  const d = value.length === 10 ? new Date(`${value}T00:00:00`) : new Date(value);
  return d.toLocaleDateString('en-GB', { day: '2-digit', month: 'short', year: 'numeric' });
};

const formatSize = (bytes) => {
  if (!bytes && bytes !== 0) return '';
  if (bytes < 1024) return `${bytes} B`;
  if (bytes < 1024 * 1024) return `${Math.round(bytes / 1024)} KB`;
  return `${(bytes / (1024 * 1024)).toFixed(1)} MB`;
};

const Pill = ({ tone = 'neutral', children }) => {
  const tones = {
    green: { color: 'var(--status-occupied-text)', bg: 'var(--status-occupied-bg)', border: 'var(--status-occupied-border)' },
    blue: { color: 'var(--status-rented-text)', bg: 'var(--status-rented-bg)', border: 'var(--status-rented-border)' },
    amber: { color: 'var(--status-pending-text)', bg: 'var(--status-pending-bg)', border: 'var(--status-pending-border)' },
    red: { color: 'var(--status-vacant-text)', bg: 'var(--status-vacant-bg)', border: 'var(--status-vacant-border)' },
    neutral: { color: 'var(--text-secondary)', bg: 'var(--bg-subtle)', border: 'var(--border-hairline)' },
  };
  const t = tones[tone] || tones.neutral;
  return <span style={{ ...styles.pill, color: t.color, backgroundColor: t.bg, borderColor: t.border }}>{children}</span>;
};

const ExpiryBadge = ({ doc }) => {
  if (doc.daysUntilExpiry === null || doc.daysUntilExpiry === undefined) return <span style={styles.muted}>No expiry</span>;
  const d = doc.daysUntilExpiry;
  if (d < 0) return <Pill tone="red">Expired {Math.abs(d)}d ago</Pill>;
  if (d === 0) return <Pill tone="red">Expires today</Pill>;
  if (d <= 30) return <Pill tone="amber">In {d}d · {formatDate(doc.expiryDate)}</Pill>;
  return <Pill tone="green">{formatDate(doc.expiryDate)}</Pill>;
};

export const DocumentRepositoryView = () => {
  const { user } = useContext(AuthContext);
  const { selectedBuildingId } = useOutletContext();
  const isManager = user?.role === 'MANAGER' || user?.role === 'ADMIN';

  const [categories, setCategories] = useState([]);
  const [documents, setDocuments] = useState([]);
  const [expiring, setExpiring] = useState([]);
  const [categoryId, setCategoryId] = useState('');
  const [search, setSearch] = useState('');
  const [showArchived, setShowArchived] = useState(false);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [modal, setModal] = useState(null); // { document } or {} for upload
  const [busyId, setBusyId] = useState(null);

  useEffect(() => {
    getDocumentCategories()
      .then((list) => setCategories(list || []))
      .catch(() => setCategories([]));
  }, []);

  const load = useCallback(async () => {
    if (!selectedBuildingId) {
      setDocuments([]);
      setExpiring([]);
      setLoading(false);
      return;
    }
    setLoading(true);
    setError('');
    try {
      const [docs, exp] = await Promise.all([
        getDocuments(selectedBuildingId, { categoryId, search: search.trim(), includeArchived: isManager && showArchived }),
        isManager ? getExpiringDocuments(selectedBuildingId, 30) : Promise.resolve([]),
      ]);
      setDocuments(docs || []);
      setExpiring(exp || []);
    } catch (err) {
      setError(err.message || 'Failed to load documents');
    } finally {
      setLoading(false);
    }
  }, [selectedBuildingId, categoryId, search, showArchived, isManager]);

  // Small delay so typing in the search box does not send a request per key
  useEffect(() => {
    const t = setTimeout(load, 250);
    return () => clearTimeout(t);
  }, [load]);

  const preview = async (doc) => {
    // Open the tab first (inside the click) so pop-up blockers allow it
    const tab = window.open('', '_blank');
    setBusyId(doc.id);
    try {
      const { blob } = await fetchDocumentFile(doc.id, true, doc.fileName);
      const url = URL.createObjectURL(blob);
      if (tab) tab.location.href = url;
      else window.open(url, '_blank');
      setTimeout(() => URL.revokeObjectURL(url), 60000);
    } catch (err) {
      if (tab) tab.close();
      alert(err.message || 'Could not open the document');
    } finally {
      setBusyId(null);
    }
  };

  const download = async (doc) => {
    setBusyId(doc.id);
    try {
      const { blob } = await fetchDocumentFile(doc.id, false, doc.fileName);
      const url = URL.createObjectURL(blob);
      const a = window.document.createElement('a');
      a.href = url;
      a.download = doc.fileName;
      window.document.body.appendChild(a);
      a.click();
      a.remove();
      setTimeout(() => URL.revokeObjectURL(url), 10000);
    } catch (err) {
      alert(err.message || 'Could not download the document');
    } finally {
      setBusyId(null);
    }
  };

  const toggleArchive = async (doc) => {
    if (!doc.archived && !window.confirm(`Archive "${doc.title}"? Residents will no longer see it.`)) return;
    setBusyId(doc.id);
    try {
      if (doc.archived) await restoreDocument(doc.id);
      else await archiveDocument(doc.id);
      await load();
    } catch (err) {
      alert(err.message || 'Could not update the document');
    } finally {
      setBusyId(null);
    }
  };

  if (!selectedBuildingId) {
    return (
      <div style={styles.empty}>
        <Building2 size={28} color="var(--text-muted)" />
        <p>{isManager ? 'Create or select a building to manage its documents.' : 'You need to be assigned to a flat to see building documents.'}</p>
      </div>
    );
  }

  return (
    <div style={styles.container}>
      <div style={styles.pageHeader}>
        <div>
          <h1 style={styles.pageTitle}>Document Repository</h1>
          <p style={styles.pageSubtitle}>
            {isManager
              ? 'Official building documents. Mark each file Public for residents or Managers only.'
              : 'Official building documents shared by your building management.'}
          </p>
        </div>
        {isManager && (
          <button onClick={() => setModal({})} style={styles.primaryBtn}>
            <Upload size={16} /> Upload Document
          </button>
        )}
      </div>

      {isManager && expiring.length > 0 && (
        <div style={styles.banner}>
          <AlertTriangle size={18} />
          <div style={{ flex: 1 }}>
            <strong>{expiring.length} document{expiring.length > 1 ? 's' : ''} need renewal</strong> (expired or expiring within 30 days)
            <ul style={styles.bannerList}>
              {expiring.map((d) => (
                <li key={d.id}>
                  <Clock size={12} /> {d.title} · {d.daysUntilExpiry < 0 ? `expired ${formatDate(d.expiryDate)}` : `expires ${formatDate(d.expiryDate)}`}
                </li>
              ))}
            </ul>
          </div>
        </div>
      )}

      <div style={styles.toolbar}>
        <div style={styles.searchBox}>
          <Search size={15} color="var(--text-muted)" />
          <input value={search} onChange={(e) => setSearch(e.target.value)} placeholder="Search documents..." style={styles.searchInput} />
        </div>
        <select value={categoryId} onChange={(e) => setCategoryId(e.target.value)} style={styles.select}>
          <option value="">All categories</option>
          {categories.map((c) => <option key={c.id} value={c.id}>{c.name}</option>)}
        </select>
        {isManager && (
          <label style={styles.checkbox}>
            <input type="checkbox" checked={showArchived} onChange={(e) => setShowArchived(e.target.checked)} />
            Show archived
          </label>
        )}
      </div>

      {error && <div style={styles.error}>{error}</div>}

      {loading ? (
        <div style={styles.loading}>Loading documents...</div>
      ) : documents.length === 0 ? (
        <div style={styles.empty}>
          <FileText size={28} color="var(--text-muted)" />
          <p>{search || categoryId ? 'No documents match your filters.' : isManager ? 'No documents uploaded yet.' : 'No documents have been shared yet.'}</p>
          {isManager && !search && !categoryId && (
            <button onClick={() => setModal({})} style={styles.primaryBtn}><Upload size={16} /> Upload Document</button>
          )}
        </div>
      ) : (
        <div style={styles.tableWrap}>
          <table style={styles.table}>
            <thead>
              <tr>
                <th style={styles.th}>Document</th>
                <th style={styles.th}>Category</th>
                {isManager && <th style={styles.th}>Access</th>}
                <th style={styles.th}>Expiry</th>
                <th style={styles.th}>Uploaded</th>
                <th style={{ ...styles.th, textAlign: 'right' }}>Actions</th>
              </tr>
            </thead>
            <tbody>
              {documents.map((doc) => {
                const Icon = doc.contentType?.startsWith('image/') ? FileImage : FileText;
                return (
                  <tr key={doc.id} style={{ opacity: doc.archived ? 0.6 : 1 }}>
                    <td style={styles.td}>
                      <div style={styles.docCell}>
                        <Icon size={18} color="var(--brand-primary)" style={{ flexShrink: 0, marginTop: '2px' }} />
                        <div>
                          <div style={{ fontWeight: 600 }}>
                            {doc.title} {doc.archived && <Pill>Archived</Pill>}
                          </div>
                          {doc.description && <div style={styles.subText}>{doc.description}</div>}
                          <div style={styles.muted}>{doc.fileName} · {formatSize(doc.fileSize)}</div>
                        </div>
                      </div>
                    </td>
                    <td style={styles.td}>{doc.categoryName}</td>
                    {isManager && (
                      <td style={styles.td}>
                        {doc.accessLevel === 'PUBLIC'
                          ? <Pill tone="blue"><Globe size={11} /> Public</Pill>
                          : <Pill tone="neutral"><Lock size={11} /> Managers only</Pill>}
                      </td>
                    )}
                    <td style={styles.td}><ExpiryBadge doc={doc} /></td>
                    <td style={styles.td}>
                      <div>{formatDate(doc.createdAt)}</div>
                      {doc.uploadedByName && <div style={styles.muted}>by {doc.uploadedByName}</div>}
                    </td>
                    <td style={{ ...styles.td, textAlign: 'right' }}>
                      <div style={styles.actions}>
                        <button title="Preview" disabled={busyId === doc.id} onClick={() => preview(doc)} style={styles.iconBtn}><Eye size={15} /></button>
                        <button title="Download" disabled={busyId === doc.id} onClick={() => download(doc)} style={styles.iconBtn}><Download size={15} /></button>
                        {isManager && (
                          <>
                            <button title="Edit details" onClick={() => setModal({ document: doc })} style={styles.iconBtn}><Pencil size={15} /></button>
                            <button title={doc.archived ? 'Restore' : 'Archive'} disabled={busyId === doc.id} onClick={() => toggleArchive(doc)} style={styles.iconBtn}>
                              {doc.archived ? <ArchiveRestore size={15} /> : <Archive size={15} />}
                            </button>
                          </>
                        )}
                      </div>
                    </td>
                  </tr>
                );
              })}
            </tbody>
          </table>
        </div>
      )}

      {modal && (
        <DocumentUploadModal
          buildingId={selectedBuildingId}
          categories={categories}
          document={modal.document}
          onClose={() => setModal(null)}
          onSaved={load}
        />
      )}
    </div>
  );
};

const styles = {
  container: { display: 'flex', flexDirection: 'column', gap: '20px' },
  pageHeader: { display: 'flex', alignItems: 'center', justifyContent: 'space-between', flexWrap: 'wrap', gap: '12px' },
  pageTitle: { fontSize: '22px', fontWeight: 700, letterSpacing: '-0.02em' },
  pageSubtitle: { fontSize: '13px', color: 'var(--text-secondary)', marginTop: '4px' },
  primaryBtn: {
    display: 'inline-flex', alignItems: 'center', gap: '6px', padding: '9px 16px', backgroundColor: 'var(--brand-primary)',
    color: '#FFFFFF', borderRadius: '8px', fontWeight: 600, fontSize: '13px',
  },
  banner: {
    display: 'flex', gap: '12px', alignItems: 'flex-start', padding: '14px 16px', borderRadius: '10px', fontSize: '13px',
    backgroundColor: 'var(--status-pending-bg)', border: '1px solid var(--status-pending-border)', color: 'var(--status-pending-text)',
  },
  bannerList: { listStyle: 'none', marginTop: '6px', display: 'flex', flexDirection: 'column', gap: '3px', fontSize: '12.5px' },
  toolbar: { display: 'flex', gap: '10px', alignItems: 'center', flexWrap: 'wrap' },
  searchBox: {
    display: 'flex', alignItems: 'center', gap: '8px', flex: '1 1 240px', padding: '8px 12px', borderRadius: '8px',
    border: '1px solid var(--border-hairline)', backgroundColor: 'var(--bg-surface)',
  },
  searchInput: { flex: 1, border: 'none', outline: 'none', fontSize: '13.5px', background: 'transparent' },
  select: {
    padding: '8px 12px', borderRadius: '8px', border: '1px solid var(--border-hairline)', fontSize: '13.5px',
    backgroundColor: 'var(--bg-surface)',
  },
  checkbox: { display: 'inline-flex', alignItems: 'center', gap: '6px', fontSize: '13px', color: 'var(--text-secondary)' },
  tableWrap: {
    backgroundColor: 'var(--bg-surface)', border: '1px solid var(--border-hairline)', borderRadius: '10px', overflowX: 'auto',
  },
  table: { width: '100%', borderCollapse: 'collapse', fontSize: '13.5px' },
  th: {
    textAlign: 'left', padding: '12px 16px', backgroundColor: 'var(--bg-subtle)', fontSize: '11.5px', fontWeight: 600,
    letterSpacing: '0.04em', textTransform: 'uppercase', color: 'var(--text-secondary)', borderBottom: '1px solid var(--border-hairline)',
  },
  td: { padding: '12px 16px', borderBottom: '1px solid var(--border-hairline)', verticalAlign: 'top' },
  docCell: { display: 'flex', gap: '10px', alignItems: 'flex-start' },
  subText: { fontSize: '12.5px', color: 'var(--text-secondary)', marginTop: '2px' },
  muted: { fontSize: '12px', color: 'var(--text-muted)', marginTop: '2px' },
  actions: { display: 'inline-flex', gap: '6px' },
  iconBtn: {
    padding: '6px', borderRadius: '6px', border: '1px solid var(--border-hairline)', color: 'var(--text-secondary)',
    backgroundColor: 'var(--bg-surface)', display: 'inline-flex',
  },
  pill: {
    display: 'inline-flex', alignItems: 'center', gap: '4px', padding: '2px 8px', borderRadius: '999px', border: '1px solid',
    fontSize: '11px', fontWeight: 600, letterSpacing: '0.03em', whiteSpace: 'nowrap', verticalAlign: 'middle',
  },
  error: {
    padding: '10px 14px', borderRadius: '8px', fontSize: '13px', color: 'var(--status-vacant-text)',
    backgroundColor: 'var(--status-vacant-bg)', border: '1px solid var(--status-vacant-border)',
  },
  empty: {
    display: 'flex', flexDirection: 'column', alignItems: 'center', gap: '12px', padding: '48px 20px', fontSize: '14px',
    color: 'var(--text-secondary)', backgroundColor: 'var(--bg-surface)', border: '1px dashed var(--border-strong)', borderRadius: '10px',
  },
  loading: { padding: '40px', textAlign: 'center', color: 'var(--text-muted)', fontSize: '14px' },
};

export default DocumentRepositoryView;
