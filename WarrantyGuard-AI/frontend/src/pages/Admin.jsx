import { useState } from 'react';
import api, { errMsg } from '../services/api';
import useApi from '../hooks/useApi';
import { ErrorAlert, Loading, Pager } from '../components/Ui';
import { ROLES, dt, label } from '../utils/constants';

export default function Admin() {
  const users = useApi('/admin/users');
  const [page, setPage] = useState(0);
  const logs = useApi('/admin/audit-logs', { page, size: 15 });
  const [nu, setNu] = useState({ fullName: '', email: '', password: '', role: 'INVESTIGATOR' });
  const [msg, setMsg] = useState({ type: '', text: '' });

  const act = async (fn, ok) => {
    setMsg({ type: '', text: '' });
    try { await fn(); setMsg({ type: 'success', text: ok }); users.reload(); logs.reload(); } catch (e) { setMsg({ type: 'danger', text: errMsg(e) }); }
  };

  return (
    <>
      <h4 className="mb-3">Administration</h4>
      {msg.text && <div className={`alert alert-${msg.type}`} role="alert">{msg.text}</div>}
      <div className="row g-3 mb-3">
        <div className="col-lg-8"><div className="wg-card">
          <h6>Users and roles</h6><ErrorAlert error={users.error} />
          {users.loading && !users.data ? <Loading /> : (
            <div className="table-responsive"><table className="table table-sm"><thead><tr><th>Name</th><th>E-mail</th><th>Role</th><th>Active</th><th>Last login</th></tr></thead><tbody>
              {users.data?.map((u) => (
                <tr key={u.id}><td>{u.fullName}</td><td>{u.email}</td>
                  <td><select className="form-select form-select-sm" value={u.role} onChange={(e) => act(() => api.put(`/admin/users/${u.id}`, { role: e.target.value }), 'Role updated.')}>{ROLES.map((r) => <option key={r} value={r}>{label(r)}</option>)}</select></td>
                  <td><div className="form-check form-switch"><input type="checkbox" className="form-check-input" checked={u.enabled} onChange={(e) => act(() => api.put(`/admin/users/${u.id}`, { enabled: e.target.checked }), 'Account updated.')} /></div></td>
                  <td className="small">{dt(u.lastLoginAt)}</td></tr>
              ))}
            </tbody></table></div>
          )}
        </div></div>
        <div className="col-lg-4"><div className="wg-card">
          <h6>Create staff user</h6>
          {[['fullName', 'Full name'], ['email', 'E-mail'], ['password', 'Temporary password (8+ chars)']].map(([k, l]) => (
            <div className="mb-2" key={k}><label className="form-label small mb-0">{l}</label><input type={k === 'password' ? 'password' : 'text'} className="form-control form-control-sm" value={nu[k]} onChange={(e) => setNu({ ...nu, [k]: e.target.value })} /></div>
          ))}
          <label className="form-label small mb-0">Role</label>
          <select className="form-select form-select-sm mb-3" value={nu.role} onChange={(e) => setNu({ ...nu, role: e.target.value })}>{ROLES.map((r) => <option key={r} value={r}>{label(r)}</option>)}</select>
          <button className="btn btn-sm btn-primary" onClick={() => act(async () => { await api.post('/admin/users', nu); setNu({ fullName: '', email: '', password: '', role: 'INVESTIGATOR' }); }, 'User created.')}>Create user</button>
        </div></div>
      </div>
      <div className="wg-card">
        <h6>Audit log (system activity records)</h6><ErrorAlert error={logs.error} />
        {logs.loading && !logs.data ? <Loading /> : (
          <div className="table-responsive"><table className="table table-sm"><thead><tr><th>When</th><th>User</th><th>Action</th><th>Entity</th><th>Detail</th><th>IP</th></tr></thead><tbody>
            {logs.data?.content.map((l) => <tr key={l.id}><td className="small">{dt(l.createdAt)}</td><td className="small">{l.username}</td><td><span className="badge text-bg-light">{l.action}</span></td><td className="small">{l.entityType} {l.entityId}</td><td className="small">{l.detail}</td><td className="small">{l.ipAddress}</td></tr>)}
          </tbody></table></div>
        )}
        {logs.data && <Pager page={logs.data.number} totalPages={logs.data.totalPages} onChange={setPage} />}
      </div>
    </>
  );
}
