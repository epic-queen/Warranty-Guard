import { useState } from 'react';
import { Link } from 'react-router-dom';
import useApi from '../hooks/useApi';
import { ErrorAlert, Loading, StatusBadge } from '../components/Ui';
import { CASE_STATUSES, label } from '../utils/constants';

export default function Cases() {
  const [mine, setMine] = useState(false);
  const [status, setStatus] = useState('');
  const { data, loading, error, reload } = useApi('/cases', { mine, ...(status ? { status } : {}) });
  return (
    <>
      <h4 className="mb-3">Investigation Cases</h4>
      <div className="wg-card mb-3 d-flex gap-3 align-items-center flex-wrap">
        <div className="form-check"><input id="mine" type="checkbox" className="form-check-input" checked={mine} onChange={(e) => setMine(e.target.checked)} /><label htmlFor="mine" className="form-check-label">Assigned to me</label></div>
        <select className="form-select form-select-sm w-auto" value={status} onChange={(e) => setStatus(e.target.value)}><option value="">All statuses</option>{CASE_STATUSES.map((s) => <option key={s} value={s}>{label(s)}</option>)}</select>
        <span className="text-muted small">To open a case, go to a claim and choose “Open investigation case”.</span>
      </div>
      <ErrorAlert error={error} onRetry={reload} />
      <div className="wg-card table-responsive">
        {loading && !data ? <Loading /> : (
          <table className="table table-hover table-sm mb-0">
            <thead><tr><th>Case</th><th>Claim</th><th>Assigned to</th><th>Priority</th><th>Due</th><th>Status</th></tr></thead>
            <tbody>
              {data?.map((c) => (
                <tr key={c.id}><td><Link to={`/cases/${c.id}`}>{c.caseNumber}</Link></td><td><Link to={`/claims/${c.claim.id}`}>{c.claim.claimNumber}</Link></td>
                  <td>{c.assignedTo?.fullName || <em className="text-muted">Unassigned</em>}</td><td>{c.priority}</td><td>{c.dueDate || '-'}</td><td><StatusBadge status={c.status} /></td></tr>
              ))}
              {data?.length === 0 && <tr><td colSpan="6" className="text-center text-muted py-3">No cases found</td></tr>}
            </tbody>
          </table>
        )}
      </div>
    </>
  );
}
