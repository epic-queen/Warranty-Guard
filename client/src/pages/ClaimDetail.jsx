import { useRef, useState } from 'react';
import { Link, useNavigate, useParams } from 'react-router-dom';
import api, { downloadFile, errMsg } from '../services/api';
import useApi from '../hooks/useApi';
import { useAuth } from '../context/AuthContext';
import { ErrorAlert, Loading, RiskBadge, RiskBar, StatusBadge } from '../components/Ui';
import { CLAIM_STATUSES, DOC_TYPES, STAFF_ROLES, dt, label, money } from '../utils/constants';

// One inline row to confirm/correct what OCR extracted from an invoice-like document
function VerifyRow({ doc, onSaved, onError }) {
  const [v, setV] = useState({ invoiceNumber: doc.extractedInvoiceNumber || '', invoiceDate: doc.extractedInvoiceDate || '', amount: doc.extractedAmount ?? '' });
  const [busy, setBusy] = useState(false);
  const save = async () => {
    setBusy(true);
    try { await api.put(`/documents/${doc.id}/verify`, { invoiceNumber: v.invoiceNumber || null, invoiceDate: v.invoiceDate || null, amount: v.amount === '' ? null : Number(v.amount) }); onSaved(); }
    catch (e) { onError(errMsg(e)); } finally { setBusy(false); }
  };
  return (
    <div className="row g-1 mt-1">
      <div className="col-4"><input className="form-control form-control-sm" placeholder="Invoice no" value={v.invoiceNumber} onChange={(e) => setV({ ...v, invoiceNumber: e.target.value })} /></div>
      <div className="col-3"><input type="date" className="form-control form-control-sm" value={v.invoiceDate} onChange={(e) => setV({ ...v, invoiceDate: e.target.value })} /></div>
      <div className="col-3"><input type="number" step="0.01" className="form-control form-control-sm" placeholder="Amount" value={v.amount} onChange={(e) => setV({ ...v, amount: e.target.value })} /></div>
      <div className="col-2 d-grid"><button className="btn btn-sm btn-outline-primary" disabled={busy} onClick={save}>{doc.verified ? 'Re-verify' : 'Verify'}</button></div>
    </div>
  );
}

export default function ClaimDetail() {
  const { id } = useParams();
  const nav = useNavigate();
  const { hasRole } = useAuth();
  const staff = hasRole(...STAFF_ROLES);
  const { data, loading, error, reload } = useApi(`/claims/${id}/overview`);
  const [msg, setMsg] = useState({ type: '', text: '' });
  const [busy, setBusy] = useState(false);
  const [docType, setDocType] = useState('INVOICE');
  const [status, setStatus] = useState({ status: '', comment: '' });
  const fileRef = useRef();
  const flash = (type, text) => setMsg({ type, text });

  const run = async (fn, okText) => {
    setBusy(true); flash('', '');
    try { await fn(); if (okText) flash('success', okText); reload(); } catch (e) { flash('danger', errMsg(e)); } finally { setBusy(false); }
  };

  const upload = () => {
    const file = fileRef.current?.files?.[0];
    if (!file) return flash('danger', 'Choose a file first');
    const fd = new FormData();
    fd.append('docType', docType); fd.append('file', file);
    run(async () => { await api.post(`/claims/${id}/documents`, fd); fileRef.current.value = ''; }, 'Document uploaded and analysed.');
  };

  const createCase = () => run(async () => { const { data: c } = await api.post('/cases', { claimId: Number(id), priority: 'MEDIUM' }); nav(`/cases/${c.id}`); });

  if (loading && !data) return <Loading />;
  if (error) return <ErrorAlert error={error} onRetry={reload} />;
  const { claim, analysis, indicators = [], documents = [], history = [] } = data;

  return (
    <>
      <div className="d-flex justify-content-between align-items-start mb-3 flex-wrap gap-2">
        <div><h4 className="mb-1">Claim {claim.claimNumber}</h4><StatusBadge status={claim.status} /> {staff && <RiskBadge category={claim.riskCategory} score={claim.riskScore} />}</div>
        {staff && (
          <div className="d-flex gap-2 flex-wrap">
            <button className="btn btn-outline-secondary btn-sm" disabled={busy} onClick={() => run(() => api.post(`/claims/${id}/analyze`), 'Analysis re-run.')}>Re-run analysis</button>
            <Link className="btn btn-outline-primary btn-sm" to={`/assistant?claimId=${id}&claimNumber=${claim.claimNumber}`}>Ask the AI assistant</Link>
            <button className="btn btn-outline-secondary btn-sm" onClick={() => downloadFile(`/reports/claims/${id}/pdf`, null, 'report.pdf').catch((e) => flash('danger', errMsg(e)))}>Download PDF report</button>
            <button className="btn btn-primary btn-sm" disabled={busy} onClick={createCase}>Open investigation case</button>
          </div>
        )}
      </div>
      {msg.text && <div className={`alert alert-${msg.type || 'info'}`} role="alert">{msg.text}</div>}

      <div className="row g-3">
        <div className="col-lg-5">
          <div className="wg-card mb-3">
            <h6>Claim details</h6>
            <dl className="row mb-0 small">
              {staff && <><dt className="col-5">Customer</dt><dd className="col-7">{claim.customer?.name} (#{claim.customer?.id})</dd></>}
              <dt className="col-5">Product</dt><dd className="col-7">{(claim.product?.name || claim.productName) ?? 'Unknown'}</dd>
              <dt className="col-5">Serial</dt><dd className="col-7">{claim.serialNumber}</dd>
              {staff && <><dt className="col-5">Purchase date</dt><dd className="col-7">{claim.purchaseDate || '-'}</dd><dt className="col-5">Damage date</dt><dd className="col-7">{claim.damageDate || '-'}</dd></>}
              <dt className="col-5">Warranty</dt><dd className="col-7">{staff ? (claim.warranty ? `${claim.warranty.startDate} → ${claim.warranty.endDate}` : 'No register record') : (claim.warrantyEnd ? `until ${claim.warrantyEnd}` : 'Not verified')}</dd>
              <dt className="col-5">Claim date</dt><dd className="col-7">{claim.claimDate}</dd>
              <dt className="col-5">Amount</dt><dd className="col-7">{money(claim.claimAmount)}</dd>
              {staff && <><dt className="col-5">Service center</dt><dd className="col-7">{claim.serviceCenter || '-'}</dd></>}
              <dt className="col-5">Failure</dt><dd className="col-7">{claim.failureDescription}</dd>
            </dl>
          </div>
          {staff && (
            <div className="wg-card">
              <h6>Update status</h6>
              <select className="form-select form-select-sm mb-2" value={status.status} onChange={(e) => setStatus({ ...status, status: e.target.value })}>
                <option value="">Select new status</option>{CLAIM_STATUSES.map((s) => <option key={s} value={s}>{label(s)}</option>)}
              </select>
              <input className="form-control form-control-sm mb-2" placeholder="Comment (optional)" value={status.comment} onChange={(e) => setStatus({ ...status, comment: e.target.value })} />
              <button className="btn btn-sm btn-primary" disabled={busy || !status.status} onClick={() => run(() => api.put(`/claims/${id}/status`, status), 'Status updated.')}>Save status</button>
              <div className="form-text">Approving or rejecting a claim is restricted to Managers.</div>
            </div>
          )}
        </div>

        <div className="col-lg-7">
          {staff && (
            <div className="wg-card mb-3">
              <h6>AI fraud analysis</h6>
              {!analysis ? <p className="text-muted mb-0">Not analysed yet.</p> : (
                <>
                  <div className="d-flex justify-content-between"><strong style={{ fontSize: '1.6rem' }}>{analysis.riskScore}/100</strong><RiskBadge category={analysis.riskCategory} /></div>
                  <RiskBar score={analysis.riskScore} />
                  <div className="small text-muted mt-1">Confidence {analysis.confidence}% · analysed {dt(analysis.createdAt)}</div>
                  <h6 className="mt-3">Detected indicators ({indicators.length})</h6>
                  {indicators.length === 0 && <p className="text-muted small">No indicators detected.</p>}
                  {indicators.map((i) => (
                    <div key={i.id} className={`indicator ${i.severity}`}>
                      <strong>{i.title}</strong> <span className="badge text-bg-light">+{i.weight}</span>
                      <div className="small text-muted">{i.evidence}</div>
                    </div>
                  ))}
                  <h6 className="mt-3">Recommended investigation steps</h6>
                  <ul className="small">{analysis.recommendations?.split('\n').map((s, k) => <li key={k}>{s}</li>)}</ul>
                  <h6>Limitations of this analysis</h6>
                  <ul className="small text-muted">{analysis.limitations?.split('\n').map((s, k) => <li key={k}>{s}</li>)}</ul>
                  <div className="alert alert-secondary py-2 small mb-0">Risk indicators require evidence verification and do not establish fraud. Final decisions rest with authorised humans.</div>
                </>
              )}
            </div>
          )}

          <div className="wg-card mb-3">
            <h6>Documents ({documents.length})</h6>
            <div className="d-flex gap-2 mb-3 flex-wrap">
              <select className="form-select form-select-sm w-auto" value={docType} onChange={(e) => setDocType(e.target.value)}>{DOC_TYPES.map((t) => <option key={t} value={t}>{label(t)}</option>)}</select>
              <input ref={fileRef} type="file" accept=".pdf,.png,.jpg,.jpeg" className="form-control form-control-sm w-auto" />
              <button className="btn btn-sm btn-primary" disabled={busy} onClick={upload}>{busy ? 'Working...' : 'Upload'}</button>
            </div>
            {documents.length === 0 && <p className="text-muted small">No documents uploaded yet (PDF, PNG or JPG up to 10 MB).</p>}
            {documents.map((d) => (
              <div key={d.id} className="border rounded p-2 mb-2 small">
                <div className="d-flex justify-content-between">
                  <span><strong>{label(d.docType)}</strong> · {d.originalFilename}</span>
                  <button className="btn btn-link btn-sm p-0" onClick={() => downloadFile(`/documents/${d.id}/download`, null, d.originalFilename).catch((e) => flash('danger', errMsg(e)))}>Download</button>
                </div>
                {staff && (
                  <>
                    <div className="text-muted">OCR: {d.ocrStatus} {d.verified && <span className="badge text-bg-success">Verified</span>} · extracted: no. {d.extractedInvoiceNumber || '-'}, date {d.extractedInvoiceDate || '-'}, amount {d.extractedAmount ?? '-'}</div>
                    {d.tamperNote && <div className="text-warning-emphasis">⚠ {d.tamperNote}</div>}
                    {['INVOICE', 'RECEIPT', 'REPAIR_BILL'].includes(d.docType) && <VerifyRow key={`${d.id}-${d.verified}-${d.extractedInvoiceNumber}`} doc={d} onSaved={() => { flash('success', 'Extracted fields saved and analysis refreshed.'); reload(); }} onError={(t) => flash('danger', t)} />}
                    {d.extractedText && <details className="mt-1"><summary>Extracted text</summary><pre className="small mb-0" style={{ whiteSpace: 'pre-wrap', maxHeight: 160, overflow: 'auto' }}>{d.extractedText}</pre></details>}
                  </>
                )}
              </div>
            ))}
          </div>

          {staff && (
            <div className="wg-card">
              <h6>Claim timeline</h6>
              {history.map((h) => <div key={h.id} className="small border-bottom py-1"><strong>{label(h.action)}</strong> — {h.detail} <span className="text-muted">· {h.actor} · {dt(h.createdAt)}</span></div>)}
            </div>
          )}
        </div>
      </div>
    </>
  );
}
