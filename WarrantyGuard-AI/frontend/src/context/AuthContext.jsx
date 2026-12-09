import { createContext, useContext, useState, useCallback } from 'react';
import api from '../services/api';

const AuthContext = createContext(null);

// Holds the logged-in user + helpers. State is restored from localStorage so a page refresh keeps the session.
export function AuthProvider({ children }) {
  const [user, setUser] = useState(() => {
    try { return JSON.parse(localStorage.getItem('wg_user')); } catch { return null; }
  });

  const store = (data) => {
    localStorage.setItem('wg_token', data.token);
    localStorage.setItem('wg_user', JSON.stringify(data.user));
    setUser(data.user);
  };

  const login = useCallback(async (email, password) => store((await api.post('/auth/login', { email, password })).data), []);
  const register = useCallback(async (payload) => store((await api.post('/auth/register', payload)).data), []);
  const logout = useCallback(() => {
    localStorage.removeItem('wg_token');
    localStorage.removeItem('wg_user');
    setUser(null);
  }, []);
  const hasRole = (...roles) => !!user && roles.includes(user.role);

  return <AuthContext.Provider value={{ user, login, register, logout, hasRole }}>{children}</AuthContext.Provider>;
}

export const useAuth = () => useContext(AuthContext);
