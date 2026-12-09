import { render, screen } from '@testing-library/react';
import { MemoryRouter, Route, Routes } from 'react-router-dom';
import { AuthProvider } from '../context/AuthContext';
import ProtectedRoute from '../components/ProtectedRoute';
import { Login } from '../pages/AuthPages';
import { RiskBadge, Pager } from '../components/Ui';
import { label } from '../utils/constants';

const wrap = (ui, path = '/') => render(<MemoryRouter initialEntries={[path]}><AuthProvider>{ui}</AuthProvider></MemoryRouter>);

describe('authentication UI', () => {
  beforeEach(() => localStorage.clear());

  it('redirects anonymous visitors from a protected page to the login form', () => {
    wrap(<Routes><Route path="/login" element={<Login />} /><Route path="/secret" element={<ProtectedRoute><div>secret</div></ProtectedRoute>} /></Routes>, '/secret');
    expect(screen.getByText('Sign in to continue')).toBeInTheDocument();
    expect(screen.queryByText('secret')).not.toBeInTheDocument();
  });

  it('blocks a logged-in user whose role is not allowed', () => {
    localStorage.setItem('wg_user', JSON.stringify({ id: 1, fullName: 'C', role: 'CUSTOMER' }));
    wrap(<Routes><Route path="/" element={<div>home</div>} /><Route path="/admin" element={<ProtectedRoute roles={['ADMIN']}><div>admin</div></ProtectedRoute>} /></Routes>, '/admin');
    expect(screen.getByText('home')).toBeInTheDocument();
  });

  it('renders the login form fields', () => {
    wrap(<Login />);
    expect(screen.getByLabelText('E-mail')).toBeInTheDocument();
    expect(screen.getByLabelText('Password')).toBeInTheDocument();
  });
});

describe('shared components', () => {
  it('formats enum labels', () => expect(label('INVESTIGATION_REQUIRED')).toBe('Investigation Required'));
  it('shows the risk score and category', () => { render(<RiskBadge category="HIGH" score={87} />); expect(screen.getByText(/87/)).toBeInTheDocument(); });
  it('hides the pager when there is only one page', () => { const { container } = render(<Pager page={0} totalPages={1} onChange={() => {}} />); expect(container).toBeEmptyDOMElement(); });
});
