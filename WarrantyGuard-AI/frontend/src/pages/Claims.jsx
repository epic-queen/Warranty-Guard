import { useState } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import useApi from '../hooks/useApi';
import { useAuth } from '../context/AuthContext';
import { downloadFile, errMsg } from '../services/api';
import { ErrorAlert, Loading, Pager, RiskBadge, StatusBadge } from '../components/Ui';
import { CLAIM_STATUSES, RISK_CATEGORIES, STAFF_ROLES, label, money } from '../utils/constants';

export default function Claims() {
  const { hasRole } = useAuth();
  const staff = hasRole(...STAFF_ROLES);
  const nav = useNavigate();
  const [form, setForm] = useState({ q: '', status: '', risk: '', from: '', to: '' });
  const [filters, setFilters] = useState({});
  const [page, setPage] = useState(0);
  const [sort, setSort] = useState({ by: 'claimDate', dir: 'desc' });
  const [exportError, setExportError] = useState('');
  const { data, loading, error, reload } = useApi('/claims', { ...filters, page, size: 10, sort: sort.by, dir: sort.dir });

  const set = (k) => (e) => setForm({ ...form, [k]: e.target.value });
  const search = () => { setPage(0); setFilters(Object.fromEntries(Object.entries(form).filter(([, v]) => v))); };
  const toggleSort = (by) => { setPage(0); setSort((s) => ({ by, dir: s.by === by && s.dir === 'desc' ? 'asc' : 'desc' })); };
  const arrow = (by) => (sort.by === by ? (sort.dir === 'asc' ? ' ▲' : ' ▼') : '');
  const exportXlsx = async () => { setExportError(''); try { await downloadFile('/reports/claims.xlsx', filters, 'claims.xlsx'); } catch (e) { setExportError(errMsg(e)); } };

  return (
    <>
      <div className="d-flex justify-content-between align-items-center mb-3">
        <h4 className="mb-0">{staff ? 'Warranty Claims' : 'My Claims'}</h4>
        <div className="d-flex gap-2">
          {staff && <button className="btn btn-outline-secondary btn-sm" onClick={exportXlsx}>Export Excel</button>}
          <Link to="/claims/new" className="btn btn-primary btn-sm">+ New claim</Link>
        </div>
      </div>
      <div className="wg-card mb-3">
        <div className="row g-2 align-items-end">
          <div className="col-md-3"><label className="form-label small">Search</label><input className="form-control form-control-sm" placeholder="Claim no, serial, customer" value={form.q} onChange={set('q')} onKeyDown={(e) => e.key === 'Enter' && search()} /></div>
          <div className="col-md-2"><label className="form-label small">Status</label><select className="form-select form-select-sm" value={form.status} onChange={set('status')}><option value="">All</option>{CLAIM_STATUSES.map((s) => <option key={s} value={s}>{label(s)}</option>)}</select></div>
          {staff && <div className="col-md-2"><label className="form-label small">Risk</label><select className="form-select form-select-sm" value={form.risk} onChange={set('risk')}><option value="">All</option>{RISK_CATEGORIES.map((s) => <option key={s} value={s}>{label(s)}</option>)}</select></div>}
          <div className="col-md-2"><label className="form-label small">From</label><input type="date" className="form-control form-control-sm" value={form.from} onChange={set('from')} /></div>
          <div className="col-md-2"><label className="form-label small">To</label><input type="date" className="form-control form-control-sm" value={form.to} onChange={set('to')} /></div>
          <div className="col-md-1 d-grid"><button className="btn btn-primary btn-sm" onClick={search}>Filter</button></div>
        </div>
      </div>
      <ErrorAlert error={error || exportError} onRetry={reload} />
      <div className="wg-card table-responsive">
        {loading && !data ? <Loading /> : (
          <table className="table table-hover table-sm mb-0">
            <thead><tr>
              <th className="sortable" onClick={() => toggleSort('claimNumber')}>Claim{arrow('claimNumber')}</th>
              {staff && <th>Customer</th>}<th>Serial</th>
              <th className="sortable" onClick={() => toggleSort('claimDate')}>Date{arrow('claimDate')}</th>
              <th className="sortable" onClick={() => toggleSort('claimAmount')}>Amount{arrow('claimAmount')}</th>
              <th className="sortable" onClick={() => toggleSort('status')}>Status{arrow('status')}</th>
              {staff && <th className="sortable" onClick={() => toggleSort('riskScore')}>Risk{arrow('riskScore')}</th>}
            </tr></thead>
            <tbody>
              {data?.content.map((c) => (
                <tr key={c.id} style={{ cursor: 'pointer' }} onClick={() => nav(`/claims/${c.id}`)}>
                  <td><Link to={`/claims/${c.id}`}>{c.claimNumber}</Link></td>
                  {staff && <td>{c.customer?.name}</td>}
                  <td>{c.serialNumber}</td><td>{c.claimDate}</td><td>{money(c.claimAmount)}</td>
                  <td><StatusBadge status={c.status} /></td>
                  {staff && <td><RiskBadge category={c.riskCategory} score={c.riskScore} /></td>}
                </tr>
              ))}
              {data?.content.length === 0 && <tr><td colSpan="7" className="text-center text-muted py-3">No claims match your filters</td></tr>}
            </tbody>
          </table>
        )}
        {data && <Pager page={data.number} totalPages={data.totalPages} onChange={setPage} />}
      </div>
    </>
  );
}
