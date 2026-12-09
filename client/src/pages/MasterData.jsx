import { useState } from 'react';
import api, { errMsg } from '../services/api';
import useApi from '../hooks/useApi';
import { ErrorAlert, Loading, Pager } from '../components/Ui';

// Generic list + create/edit panel used for customers, products and warranties
function Crud({ title, endpoint, columns, fields, toPayload }) {
  const [q, setQ] = useState('');
  const [query, setQuery] = useState('');
  const [page, setPage] = useState(0);
  const { data, loading, error, reload } = useApi(endpoint, { q: query, page, size: 8 });
  const [form, setForm] = useState({});
  const [editing, setEditing] = useState(null);
  const [msg, setMsg] = useState({ type: '', text: '' });
  const [busy, setBusy] = useState(false);

  const save = async () => {
    setBusy(true); setMsg({ type: '', text: '' });
    try {
      const body = toPayload(form);
      if (editing) await api.put(`${endpoint}/${editing}`, body); else await api.post(endpoint, body);
      setMsg({ type: 'success', text: 'Saved.' }); setForm({}); setEditing(null); reload();
    } catch (e) { setMsg({ type: 'danger', text: errMsg(e) }); } finally { setBusy(false); }
  };
  const edit = (row) => { setEditing(row.id); setForm(Object.fromEntries(fields.map((f) => [f.name, f.read ? f.read(row) : row[f.name] ?? '']))); };

  return (
    <div className="row g-3">
      <div className="col-lg-7">
        <div className="wg-card">
          <div className="d-flex justify-content-between mb-2"><h6 className="mb-0">{title}</h6>
            <div className="d-flex gap-1"><input className="form-control form-control-sm" placeholder="Search" value={q} onChange={(e) => setQ(e.target.value)} onKeyDown={(e) => e.key === 'Enter' && (setPage(0), setQuery(q))} /><button className="btn btn-sm btn-outline-secondary" onClick={() => { setPage(0); setQuery(q); }}>Go</button></div></div>
          <ErrorAlert error={error} onRetry={reload} />
          {loading && !data ? <Loading /> : (
            <div className="table-responsive"><table className="table table-sm table-hover"><thead><tr>{columns.map((c) => <th key={c.label}>{c.label}</th>)}<th /></tr></thead>
              <tbody>{data?.content.map((r) => <tr key={r.id}>{columns.map((c) => <td key={c.label}>{c.render(r)}</td>)}<td><button className="btn btn-link btn-sm p-0" onClick={() => edit(r)}>Edit</button></td></tr>)}
                {data?.content.length === 0 && <tr><td colSpan={columns.length + 1} className="text-muted text-center">No records</td></tr>}</tbody></table></div>
          )}
          {data && <Pager page={data.number} totalPages={data.totalPages} onChange={setPage} />}
        </div>
      </div>
      <div className="col-lg-5">
        <div className="wg-card">
          <h6>{editing ? `Edit #${editing}` : `Add new`}</h6>
          {msg.text && <div className={`alert alert-${msg.type} py-2`}>{msg.text}</div>}
          {fields.map((f) => (
            <div className="mb-2" key={f.name}>
              <label className="form-label small mb-0">{f.label}{f.required && ' *'}</label>
              {f.options ? (
                <select className="form-select form-select-sm" value={form[f.name] ?? ''} onChange={(e) => setForm({ ...form, [f.name]: e.target.value })}><option value="">-</option>{f.options.map((o) => <option key={o.value} value={o.value}>{o.label}</option>)}</select>
              ) : <input type={f.type || 'text'} className="form-control form-control-sm" value={form[f.name] ?? ''} onChange={(e) => setForm({ ...form, [f.name]: e.target.value })} />}
            </div>
          ))}
          <div className="d-flex gap-2"><button className="btn btn-sm btn-primary" disabled={busy} onClick={save}>{editing ? 'Update' : 'Create'}</button>{editing && <button className="btn btn-sm btn-outline-secondary" onClick={() => { setEditing(null); setForm({}); }}>Cancel</button>}</div>
        </div>
      </div>
    </div>
  );
}

export default function MasterData() {
  const [tab, setTab] = useState('customers');
  const products = useApi('/products', { size: 200 });
  const customers = useApi('/customers', { size: 200 });
  const blank = (o) => Object.fromEntries(Object.entries(o).map(([k, v]) => [k, v === '' ? null : v]));

  return (
    <>
      <h4 className="mb-3">Customers, Products & Warranties</h4>
      <ul className="nav nav-pills mb-3">{['customers', 'products', 'warranties'].map((t) => <li className="nav-item" key={t}><button className={`nav-link ${tab === t ? 'active' : ''}`} onClick={() => setTab(t)}>{t[0].toUpperCase() + t.slice(1)}</button></li>)}</ul>
      {tab === 'customers' && <Crud key="c" title="Customers" endpoint="/customers" columns={[{ label: 'ID', render: (r) => r.id }, { label: 'Name', render: (r) => r.name }, { label: 'Phone', render: (r) => r.phone }, { label: 'City', render: (r) => r.city }, { label: 'Region', render: (r) => r.region }]}
        fields={[{ name: 'name', label: 'Name', required: true }, { name: 'email', label: 'E-mail' }, { name: 'phone', label: 'Phone' }, { name: 'address', label: 'Address' }, { name: 'city', label: 'City' }, { name: 'region', label: 'Region' }, { name: 'postalCode', label: 'Postal code' }]} toPayload={blank} />}
      {tab === 'products' && <Crud key="p" title="Products" endpoint="/products" columns={[{ label: 'ID', render: (r) => r.id }, { label: 'Name', render: (r) => r.name }, { label: 'Category', render: (r) => r.category }, { label: 'Brand', render: (r) => r.brand }]}
        fields={[{ name: 'name', label: 'Name', required: true }, { name: 'category', label: 'Category', required: true }, { name: 'brand', label: 'Brand' }, { name: 'model', label: 'Model' }]} toPayload={blank} />}
      {tab === 'warranties' && <Crud key="w" title="Warranties" endpoint="/warranties" columns={[{ label: 'Serial', render: (r) => r.serialNumber }, { label: 'Product', render: (r) => r.product?.name }, { label: 'Customer', render: (r) => r.customer?.name }, { label: 'Start', render: (r) => r.startDate }, { label: 'End', render: (r) => r.endDate }]}
        fields={[{ name: 'serialNumber', label: 'Serial number', required: true }, { name: 'productId', label: 'Product', required: true, read: (r) => r.product?.id ?? '', options: products.data?.content.map((p) => ({ value: p.id, label: p.name })) || [] },
          { name: 'customerId', label: 'Customer', read: (r) => r.customer?.id ?? '', options: customers.data?.content.map((c) => ({ value: c.id, label: c.name })) || [] },
          { name: 'purchaseDate', label: 'Purchase date', type: 'date' }, { name: 'startDate', label: 'Start date', type: 'date', required: true }, { name: 'endDate', label: 'End date', type: 'date', required: true }, { name: 'coverageType', label: 'Coverage type' }]}
        toPayload={(f) => ({ ...blank(f), productId: Number(f.productId), customerId: f.customerId ? Number(f.customerId) : null })} />}
    </>
  );
}
