import axios from 'axios';

// All REST calls go through this single Axios instance.
const api = axios.create({ baseURL: import.meta.env.VITE_API_URL || '/api' });

// Request interceptor: attach the JWT to every request
api.interceptors.request.use((cfg) => {
  const token = localStorage.getItem('wg_token');
  if (token) cfg.headers.Authorization = `Bearer ${token}`;
  return cfg;
});

// Response interceptor: an expired/invalid token (401) logs the user out
api.interceptors.response.use(
  (r) => r,
  (err) => {
    const url = err.config?.url || '';
    if (err.response?.status === 401 && !url.startsWith('/auth/')) {
      localStorage.removeItem('wg_token');
      localStorage.removeItem('wg_user');
      if (window.location.pathname !== '/login') window.location.href = '/login';
    }
    return Promise.reject(err);
  }
);

// Turns any error into a readable message for the user
export function errMsg(e) {
  const d = e?.response?.data;
  if (d?.fieldErrors) return Object.values(d.fieldErrors).join(', ');
  return d?.message || e?.message || 'Something went wrong';
}

// Downloads a protected file (PDF/Excel/document) with the auth header, then triggers the browser "save" dialog
export async function downloadFile(url, params, fallbackName) {
  const res = await api.get(url, { params, responseType: 'blob' });
  const cd = res.headers['content-disposition'] || '';
  const match = /filename="?([^";]+)"?/.exec(cd);
  const link = document.createElement('a');
  link.href = URL.createObjectURL(res.data);
  link.download = match ? match[1] : fallbackName;
  document.body.appendChild(link);
  link.click();
  link.remove();
  URL.revokeObjectURL(link.href);
}

export default api;
