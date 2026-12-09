import { Navigate, Route, Routes } from 'react-router-dom';
import ProtectedRoute from './components/ProtectedRoute';
import Layout from './layouts/Layout';
import { useAuth } from './context/AuthContext';
import { STAFF_ROLES } from './utils/constants';
import { Login, Register, ForgotPassword, ResetPassword } from './pages/AuthPages';
import Dashboard from './pages/Dashboard';
import Claims from './pages/Claims';
import ClaimNew from './pages/ClaimNew';
import ClaimDetail from './pages/ClaimDetail';
import Cases from './pages/Cases';
import CaseDetail from './pages/CaseDetail';
import Assistant from './pages/Assistant';
import MasterData from './pages/MasterData';
import Admin from './pages/Admin';
import Notifications from './pages/Notifications';

// Customers land on their claims list; staff land on the analytics dashboard.
function Home() {
  const { user } = useAuth();
  return STAFF_ROLES.includes(user.role) ? <Dashboard /> : <Navigate to="/claims" replace />;
}

export default function App() {
  return (
    <Routes>
      <Route path="/login" element={<Login />} />
      <Route path="/register" element={<Register />} />
      <Route path="/forgot-password" element={<ForgotPassword />} />
      <Route path="/reset-password" element={<ResetPassword />} />
      <Route element={<ProtectedRoute><Layout /></ProtectedRoute>}>
        <Route path="/" element={<Home />} />
        <Route path="/claims" element={<Claims />} />
        <Route path="/claims/new" element={<ClaimNew />} />
        <Route path="/claims/:id" element={<ClaimDetail />} />
        <Route path="/cases" element={<ProtectedRoute roles={STAFF_ROLES}><Cases /></ProtectedRoute>} />
        <Route path="/cases/:id" element={<ProtectedRoute roles={STAFF_ROLES}><CaseDetail /></ProtectedRoute>} />
        <Route path="/assistant" element={<ProtectedRoute roles={STAFF_ROLES}><Assistant /></ProtectedRoute>} />
        <Route path="/master-data" element={<ProtectedRoute roles={['ADMIN', 'CLAIMS_OFFICER']}><MasterData /></ProtectedRoute>} />
        <Route path="/admin" element={<ProtectedRoute roles={['ADMIN']}><Admin /></ProtectedRoute>} />
        <Route path="/notifications" element={<Notifications />} />
      </Route>
      <Route path="*" element={<Navigate to="/" replace />} />
    </Routes>
  );
}
