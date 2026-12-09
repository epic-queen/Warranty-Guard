import { useEffect, useState } from 'react';
import { NavLink, Outlet, useNavigate } from 'react-router-dom';
import { useAuth } from '../context/AuthContext';
import api from '../services/api';
import { STAFF_ROLES, label } from '../utils/constants';

// Application shell: role-aware sidebar, top bar with live notification bell and logout.
export default function Layout() {
  const { user, logout, hasRole } = useAuth();
  const nav = useNavigate();
  const [unread, setUnread] = useState(0);
  const [toast, setToast] = useState(null);
  const staff = hasRole(...STAFF_ROLES);

  useEffect(() => {
    let alive = true;
    const refresh = () => api.get('/notifications/unread-count').then((r) => alive && setUnread(r.data.count)).catch(() => {});
    refresh();
    // Real-time channel: the JWT is passed as a query parameter because browsers cannot set WebSocket headers
    const proto = window.location.protocol === 'https:' ? 'wss' : 'ws';
    const ws = new WebSocket(`${proto}://${window.location.host}/ws/notifications?token=${localStorage.getItem('wg_token')}`);
    ws.onmessage = (ev) => { try { setToast(JSON.parse(ev.data)); } catch { /* ignore malformed */ } refresh(); setTimeout(() => setToast(null), 6000); };
    const poll = setInterval(refresh, 60000);   // fallback if the socket drops
    return () => { alive = false; clearInterval(poll); ws.close(); };
  }, []);

  const link = (to, text) => <NavLink to={to} end={to === '/'} className={({ isActive }) => (isActive ? 'active' : '')}>{text}</NavLink>;

  return (
    <div className="wg-shell">
      <aside className="wg-sidebar">
        <div className="brand">🛡 WarrantyGuard AI</div>
        {staff && link('/', 'Dashboard')}
        {link('/claims', 'Claims')}
        {link('/claims/new', 'New Claim')}
        {staff && link('/cases', 'Investigations')}
        {staff && link('/assistant', 'AI Assistant')}
        {hasRole('ADMIN', 'CLAIMS_OFFICER') && link('/master-data', 'Customers & Products')}
        {hasRole('ADMIN') && link('/admin', 'Admin')}
        {link('/notifications', `Notifications${unread ? ` (${unread})` : ''}`)}
      </aside>
      <div className="wg-main">
        <div className="wg-topbar">
          <span className="text-muted small">Signed in as <strong>{user.fullName}</strong> · {label(user.role)}</span>
          <div className="d-flex gap-2 align-items-center">
            <button className="btn btn-sm btn-outline-secondary position-relative" onClick={() => nav('/notifications')} aria-label="Notifications">
              🔔{unread > 0 && <span className="badge text-bg-danger ms-1">{unread}</span>}
            </button>
            <button className="btn btn-sm btn-outline-danger" onClick={() => { logout(); nav('/login'); }}>Logout</button>
          </div>
        </div>
        {toast && <div className="alert alert-info m-3 mb-0 py-2" role="status">🔔 {toast.message}</div>}
        <div className="wg-content"><Outlet /></div>
      </div>
    </div>
  );
}
