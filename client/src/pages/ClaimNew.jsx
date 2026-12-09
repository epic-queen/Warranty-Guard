import { useState } from 'react';
import { useNavigate } from 'react-router-dom';
import { Formik, Form, Field, ErrorMessage } from 'formik';
import * as Yup from 'yup';
import api, { errMsg } from '../services/api';
import useApi from '../hooks/useApi';
import { useAuth } from '../context/AuthContext';
import { STAFF_ROLES } from '../utils/constants';

const F = ({ name, label, type = 'text', as, children, ...rest }) => (
  <div className="mb-3">
    <label htmlFor={name} className="form-label">{label}</label>
    <Field id={name} name={name} type={type} as={as} className={as === 'select' ? 'form-select' : 'form-control'} {...rest}>{children}</Field>
    <ErrorMessage name={name} component="div" className="text-danger small mt-1" />
  </div>
);

export default function ClaimNew() {
  const { hasRole } = useAuth();
  const staff = hasRole(...STAFF_ROLES);
  const nav = useNavigate();
  const [error, setError] = useState('');
  const customers = useApi(staff ? '/customers' : '/products', staff ? { size: 200 } : { size: 1 });
  const products = useApi('/products', { size: 200 });
  const today = new Date().toISOString().slice(0, 10);

  const schema = Yup.object({
    customerId: staff ? Yup.string().required('Select the customer') : Yup.string(),
    serialNumber: Yup.string().trim().required('Serial number is required'),
    failureDescription: Yup.string().trim().max(2000).required('Describe the failure'),
    claimAmount: Yup.number().typeError('Enter a number').min(0, 'Cannot be negative').required('Required'),
    purchaseDate: Yup.date().nullable().max(today, 'Cannot be in the future'),
    damageDate: Yup.date().nullable().max(today, 'Cannot be in the future'),
  });

  return (
    <div className="wg-card" style={{ maxWidth: 780 }}>
      <h4 className="mb-1">Register a warranty claim</h4>
      <p className="text-muted small">The system validates warranty coverage against the serial number, then runs the fraud analysis automatically. Upload your invoice and photos on the next screen.</p>
      <Formik
        initialValues={{ customerId: '', serialNumber: '', productId: '', purchaseDate: '', damageDate: '', failureDescription: '', damageDetails: '', claimAmount: '', serviceCenter: '', claimDate: '' }}
        validationSchema={schema}
        onSubmit={async (v, { setSubmitting }) => {
          setError('');
          // Empty strings become null so the backend treats them as "not provided"
          const body = Object.fromEntries(Object.entries(v).map(([k, val]) => [k, val === '' ? null : val]));
          if (body.customerId) body.customerId = Number(body.customerId);
          if (body.productId) body.productId = Number(body.productId);
          body.claimAmount = Number(body.claimAmount);
          try { const { data } = await api.post('/claims', body); nav(`/claims/${data.id}`); } catch (e) { setError(errMsg(e)); } finally { setSubmitting(false); }
        }}>
        {({ isSubmitting }) => (
          <Form>
            {error && <div className="alert alert-danger" role="alert">{error}</div>}
            <div className="row">
              {staff && <div className="col-md-6"><F name="customerId" label="Customer" as="select"><option value="">Select customer</option>{customers.data?.content?.map((c) => <option key={c.id} value={c.id}>{c.name} (#{c.id})</option>)}</F></div>}
              <div className="col-md-6"><F name="serialNumber" label="Product serial number" /></div>
              <div className="col-md-6"><F name="productId" label="Product (only needed if the serial is unregistered)" as="select"><option value="">Auto-detect from serial</option>{products.data?.content?.map((p) => <option key={p.id} value={p.id}>{p.name}</option>)}</F></div>
              <div className="col-md-6"><F name="claimAmount" label="Claim amount" type="number" step="0.01" /></div>
              <div className="col-md-6"><F name="purchaseDate" label="Purchase date" type="date" /></div>
              <div className="col-md-6"><F name="damageDate" label="Date the damage/failure occurred" type="date" /></div>
              <div className="col-md-6"><F name="serviceCenter" label="Service center" /></div>
              {staff && <div className="col-md-6"><F name="claimDate" label="Claim date (leave empty for today)" type="date" /></div>}
            </div>
            <F name="failureDescription" label="Failure description" as="textarea" rows={3} />
            <F name="damageDetails" label="Damage details (optional)" as="textarea" rows={2} />
            <button className="btn btn-primary" type="submit" disabled={isSubmitting}>{isSubmitting ? 'Submitting & analysing...' : 'Submit claim'}</button>
          </Form>
        )}
      </Formik>
    </div>
  );
}
