import { useState } from 'react';
import { Link } from 'react-router-dom';
import api, { errMsg } from '../services/api';
import useApi from '../hooks/useApi';
import { ErrorAlert, Loading, Pager } from '../components/Ui';
import { dt, label } from '../utils/constants';

export default function Notifications() {
  const [page, setPage] = useState(0);
  const { data, loading, error, reload } = useApi('/notifications', { page, size: 15 });
  const [err, setErr] = useState('');
  const mark = async (fn) => { try { await fn(); reload(); } catch (e) { setErr(errMsg(e)); } };
  return (
    <>
      <div className="d-flex justify-content-between mb-3"><h4 className="mb-0">Notifications</h4><button className="btn btn-sm btn-outline-secondary" onClick={() => mark(() => api.post('/notifications/read-all'))}>Mark all as read</button></div>
      <ErrorAlert error={error || err} onRetry={reload} />
      <div className="wg-card">
        {loading && !data ? <Loading /> : data?.content.map((n) => (
          <div key={n.id} className={`d-flex justify-content-between border-bottom py-2 ${n.readFlag ? 'text-muted' : 'fw-semibold'}`}>
            <div><span className="badge text-bg-light me-2">{label(n.type)}</span>{n.link && !n.link.startsWith('/reset') ? <Link to={n.link} onClick={() => !n.readFlag && api.post(`/notifications/${n.id}/read`)}>{n.message}</Link> : n.message}<div className="small text-muted fw-normal">{dt(n.createdAt)}</div></div>
            {!n.readFlag && <button className="btn btn-link btn-sm" onClick={() => mark(() => api.post(`/notifications/${n.id}/read`))}>Mark read</button>}
          </div>
        ))}
        {data?.content.length === 0 && <p className="text-muted mb-0">You have no notifications.</p>}
        {data && <Pager page={data.number} totalPages={data.totalPages} onChange={setPage} />}
      </div>
    </>
  );
}
