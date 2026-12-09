import { label } from '../utils/constants';

export const Loading = ({ text = 'Loading...' }) => (
  <div className="text-center text-muted py-4"><div className="spinner-border spinner-border-sm me-2" role="status" />{text}</div>
);

export const ErrorAlert = ({ error, onRetry }) =>
  error ? (
    <div className="alert alert-danger d-flex justify-content-between align-items-center" role="alert">
      <span>{error}</span>{onRetry && <button className="btn btn-sm btn-outline-danger" onClick={onRetry}>Retry</button>}
    </div>
  ) : null;

const RISK = { LOW: 'success', MEDIUM: 'warning', HIGH: 'danger', CRITICAL: 'dark' };
export const RiskBadge = ({ category, score }) =>
  category ? <span className={`badge text-bg-${RISK[category]}`}>{score != null ? `${score} · ` : ''}{label(category)}</span> : <span className="text-muted">-</span>;

const STATUS = { SUBMITTED: 'secondary', UNDER_REVIEW: 'info', INVESTIGATION_REQUIRED: 'warning', DOCUMENTS_PENDING: 'secondary', APPROVED: 'success', REJECTED: 'danger', ESCALATED: 'warning', CLOSED: 'dark', OPEN: 'secondary', IN_PROGRESS: 'info', PENDING_APPROVAL: 'warning' };
export const StatusBadge = ({ status }) => <span className={`badge text-bg-${STATUS[status] || 'secondary'}`}>{label(status)}</span>;

// Pagination control for Spring "Page" responses (zero-based pages)
export const Pager = ({ page, totalPages, onChange }) =>
  totalPages > 1 ? (
    <nav className="d-flex justify-content-between align-items-center mt-2">
      <small className="text-muted">Page {page + 1} of {totalPages}</small>
      <div className="btn-group btn-group-sm">
        <button className="btn btn-outline-secondary" disabled={page === 0} onClick={() => onChange(page - 1)}>Previous</button>
        <button className="btn btn-outline-secondary" disabled={page + 1 >= totalPages} onClick={() => onChange(page + 1)}>Next</button>
      </div>
    </nav>
  ) : null;

export const Metric = ({ label: l, value, tone }) => (
  <div className="wg-card metric h-100"><div className="v" style={tone ? { color: tone } : undefined}>{value ?? '-'}</div><div className="l">{l}</div></div>
);

export const RiskBar = ({ score }) => {
  const color = score >= 75 ? '#912018' : score >= 50 ? '#f04438' : score >= 25 ? '#f79009' : '#12b76a';
  return <div className="risk-bar"><div style={{ width: `${score}%`, background: color }} /></div>;
};
