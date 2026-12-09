import { useState } from 'react';
import { Link, useNavigate, useSearchParams } from 'react-router-dom';
import { Formik, Form, Field, ErrorMessage } from 'formik';
import * as Yup from 'yup';
import { useAuth } from '../context/AuthContext';
import api, { errMsg } from '../services/api';

// Reusable form field with its validation message
const Input = ({ name, label, type = 'text', ...rest }) => (
  <div className="mb-3">
    <label htmlFor={name} className="form-label">{label}</label>
    <Field id={name} name={name} type={type} className="form-control" {...rest} />
    <ErrorMessage name={name} component="div" className="text-danger small mt-1" />
  </div>
);

const Shell = ({ title, children }) => (
  <div className="auth-wrap"><div className="auth-card"><h4 className="mb-1">🛡 WarrantyGuard AI</h4><p className="text-muted">{title}</p>{children}</div></div>
);

export function Login() {
  const { login } = useAuth();
  const nav = useNavigate();
  const [error, setError] = useState('');
  return (
    <Shell title="Sign in to continue">
      <Formik
        initialValues={{ email: '', password: '' }}
        validationSchema={Yup.object({ email: Yup.string().email('Enter a valid e-mail').required('Required'), password: Yup.string().required('Required') })}
        onSubmit={async (v, { setSubmitting }) => {
          setError('');
          try { await login(v.email, v.password); nav('/'); } catch (e) { setError(errMsg(e)); } finally { setSubmitting(false); }
        }}>
        {({ isSubmitting }) => (
          <Form>
            {error && <div className="alert alert-danger py-2" role="alert">{error}</div>}
            <Input name="email" label="E-mail" type="email" autoComplete="username" />
            <Input name="password" label="Password" type="password" autoComplete="current-password" />
            <button className="btn btn-primary w-100" type="submit" disabled={isSubmitting}>{isSubmitting ? 'Signing in...' : 'Sign in'}</button>
            <div className="d-flex justify-content-between mt-3 small"><Link to="/register">Create customer account</Link><Link to="/forgot-password">Forgot password?</Link></div>
          </Form>
        )}
      </Formik>
    </Shell>
  );
}

export function Register() {
  const { register } = useAuth();
  const nav = useNavigate();
  const [error, setError] = useState('');
  return (
    <Shell title="Create a customer account to submit and track warranty claims">
      <Formik
        initialValues={{ fullName: '', email: '', password: '', phone: '', address: '', city: '', region: '', postalCode: '' }}
        validationSchema={Yup.object({
          fullName: Yup.string().max(120).required('Required'),
          email: Yup.string().email('Enter a valid e-mail').required('Required'),
          password: Yup.string().min(8, 'At least 8 characters').required('Required'),
        })}
        onSubmit={async (v, { setSubmitting }) => {
          setError('');
          try { await register(v); nav('/'); } catch (e) { setError(errMsg(e)); } finally { setSubmitting(false); }
        }}>
        {({ isSubmitting }) => (
          <Form>
            {error && <div className="alert alert-danger py-2" role="alert">{error}</div>}
            <Input name="fullName" label="Full name" />
            <Input name="email" label="E-mail" type="email" />
            <Input name="password" label="Password" type="password" autoComplete="new-password" />
            <div className="row"><div className="col"><Input name="phone" label="Phone" /></div><div className="col"><Input name="postalCode" label="Postal code" /></div></div>
            <Input name="address" label="Address" />
            <div className="row"><div className="col"><Input name="city" label="City" /></div><div className="col"><Input name="region" label="State / region" /></div></div>
            <button className="btn btn-primary w-100" type="submit" disabled={isSubmitting}>{isSubmitting ? 'Creating...' : 'Register'}</button>
            <div className="mt-3 small"><Link to="/login">Already have an account?</Link></div>
          </Form>
        )}
      </Formik>
    </Shell>
  );
}

export function ForgotPassword() {
  const [result, setResult] = useState(null);
  const [error, setError] = useState('');
  return (
    <Shell title="Reset your password">
      <Formik initialValues={{ email: '' }} validationSchema={Yup.object({ email: Yup.string().email('Enter a valid e-mail').required('Required') })}
        onSubmit={async (v, { setSubmitting }) => {
          setError('');
          try { setResult((await api.post('/auth/forgot-password', v)).data); } catch (e) { setError(errMsg(e)); } finally { setSubmitting(false); }
        }}>
        {({ isSubmitting }) => (
          <Form>
            {error && <div className="alert alert-danger py-2">{error}</div>}
            {result && (
              <div className="alert alert-success py-2">
                {result.message}
                {result.devResetToken && <div className="mt-2 small">Dev mode token: <code>{result.devResetToken}</code> — <Link to={`/reset-password?token=${result.devResetToken}`}>open reset page</Link></div>}
              </div>
            )}
            <Input name="email" label="E-mail" type="email" />
            <button className="btn btn-primary w-100" type="submit" disabled={isSubmitting}>Send reset instructions</button>
            <div className="mt-3 small"><Link to="/login">Back to sign in</Link></div>
          </Form>
        )}
      </Formik>
    </Shell>
  );
}

export function ResetPassword() {
  const [params] = useSearchParams();
  const nav = useNavigate();
  const [error, setError] = useState('');
  const [done, setDone] = useState(false);
  return (
    <Shell title="Choose a new password">
      <Formik initialValues={{ token: params.get('token') || '', newPassword: '' }}
        validationSchema={Yup.object({ token: Yup.string().required('Required'), newPassword: Yup.string().min(8, 'At least 8 characters').required('Required') })}
        onSubmit={async (v, { setSubmitting }) => {
          setError('');
          try { await api.post('/auth/reset-password', v); setDone(true); setTimeout(() => nav('/login'), 1500); } catch (e) { setError(errMsg(e)); } finally { setSubmitting(false); }
        }}>
        {({ isSubmitting }) => (
          <Form>
            {error && <div className="alert alert-danger py-2">{error}</div>}
            {done && <div className="alert alert-success py-2">Password updated. Redirecting to sign in...</div>}
            <Input name="token" label="Reset token" />
            <Input name="newPassword" label="New password" type="password" autoComplete="new-password" />
            <button className="btn btn-primary w-100" type="submit" disabled={isSubmitting}>Update password</button>
          </Form>
        )}
      </Formik>
    </Shell>
  );
}
