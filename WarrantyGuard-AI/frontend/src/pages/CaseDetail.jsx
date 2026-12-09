import { useState } from 'react';
import { Link, useParams } from 'react-router-dom';
import api, { downloadFile, errMsg } from '../services/api';
import useApi from '../hooks/useApi';
import { useAuth } from '../context/AuthContext';
import { ErrorAlert, Loading, RiskBadge, StatusBadge } from '../components/Ui';
import { dt, label } from '../utils/constants';

export default function CaseDetail() {
  const { id } = useParams();
  const { user, hasRole } = useAuth();
  const { data, loading, error, reload } = useApi(`/cases/${id}`);
  const investigators = useApi('/users/investigators');
  const [msg, setMsg] = useState({ type: '', text: '' });
  const [busy, setBusy] = useState(false);
  const [note, setNote] = useState('');
  const [ev, setEv] = useState({ description: '', documentId: '' });
  const [findings, setFindings] = useState(null);
  const [conclusion, setConclusion] = useState('');
  const [approval, setApproval] = useState({ decision: 'APPROVE_CLAIM', comments: '' });
  const [assignee, setAssignee] = useState('');

  const run = async (fn, ok) => {
    setBusy(true); setMsg({ type: '', text: '' });
    try { await fn(); setMsg({ type: 'success', text: ok }); reload(); } catch (e) { setMsg({ type: 'danger', text: errMsg(e) }); } finally { setBusy(false); }
  };

  if (loading && !data) return <Loading />;
  if (error) return <ErrorAlert error={error} onRetry={reload} />;
  const { case: c, notes, evidence, approvals, indicators, analysis, documents } = data;
  const closed = c.status === 'CLOSED';
  const isManager = hasRole('MANAGER', 'ADMIN');
  const canWork = !closed && (isManager || (hasRole('INVESTIGATOR') && c.assignedTo?.id === user.id));
  const canApprove = isManager && ['PENDING_APPROVAL', 'ESCALATED'].includes(c.status);
  const findingsText = findings ?? c.findings ?? '';

  return (
    <>
      <div className="d-flex justify-content-between align-items-start flex-wrap gap-2 mb-3">
        <div><h4 className="mb-1">Case {c.caseNumber}</h4><StatusBadge status={c.status} /> <span className="ms-2 small">Claim <Link to={`/claims/${c.claim.id}`}>{c.claim.claimNumber}</Link> <RiskBadge category={c.claim.riskCategory} score={c.claim.riskScore} /></span></div>
        <button className="btn btn-outline-secondary btn-sm" onClick={() => downloadFile(`/reports/cases/${id}/pdf`, null, 'case-report.pdf').catch((e) => setMsg({ type: 'danger', text: errMsg(e) }))}>Download PDF report</button>
      </div>
      {msg.text && <div className={`alert alert-${msg.type}`} role="alert">{msg.text}</div>}

      <div className="row g-3">
        <div className="col-lg-5">
          <div className="wg-card mb-3">
            <h6>Case information</h6>
            <div className="small">Assigned to: <strong>{c.assignedTo?.fullName || 'Unassigned'}</strong><br />Priority: {c.priority} · Due: {c.dueDate || '-'}<br />Created: {dt(c.createdAt)} {c.closedAt && <>· Closed: {dt(c.closedAt)}</>}</div>
            {!closed && (
              <div className="d-flex gap-2 mt-2">
                <select className="form-select form-select-sm" value={assignee} onChange={(e) => setAssignee(e.target.value)}><option value="">Assign investigator...</option>{investigators.data?.map((u) => <option key={u.id} value={u.id}>{u.fullName}</option>)}</select>
                <button className="btn btn-sm btn-outline-primary" disabled={!assignee || busy} onClick={() => run(() => api.post(`/cases/${id}/assign`, { investigatorId: Number(assignee) }), 'Investigator assigned.')}>Assign</button>
              </div>
            )}
          </div>

          <div className="wg-card mb-3">
            <h6>Suspicious indicators ({indicators.length})</h6>
            {analysis && <div className="small text-muted mb-2">AI score {analysis.riskScore}/100 · confidence {analysis.confidence}%</div>}
            {indicators.map((i) => <div key={i.id} className={`indicator ${i.severity}`}><strong>{i.title}</strong><div className="small text-muted">{i.evidence}</div></div>)}
            {indicators.length === 0 && <p className="text-muted small mb-0">None recorded.</p>}
          </div>

          <div className="wg-card">
            <h6>Manager approval</h6>
            {approvals.map((a) => <div key={a.id} className="small border-bottom py-1"><strong>{label(a.decision)}</strong> by {a.manager.fullName} · {dt(a.createdAt)}<br />{a.comments}</div>)}
            {approvals.length === 0 && <p className="text-muted small">No decision yet.</p>}
            {canApprove && (
              <div className="mt-2">
                <select className="form-select form-select-sm mb-2" value={approval.decision} onChange={(e) => setApproval({ ...approval, decision: e.target.value })}>
                  <option value="APPROVE_CLAIM">Approve claim</option><option value="REJECT_CLAIM">Reject claim (justification required)</option><option value="RETURN_FOR_REVIEW">Return for further review</option>
                </select>
                <textarea className="form-control form-control-sm mb-2" rows={2} placeholder="Comments" value={approval.comments} onChange={(e) => setApproval({ ...approval, comments: e.target.value })} />
                <button className="btn btn-sm btn-success" disabled={busy} onClick={() => run(() => api.post(`/cases/${id}/approval`, approval), 'Decision recorded.')}>Record decision</button>
              </div>
            )}
          </div>
        </div>

        <div className="col-lg-7">
          <div className="wg-card mb-3">
            <h6>Investigation notes</h6>
            {notes.map((n) => <div key={n.id} className="border-bottom py-1 small"><strong>{n.author.fullName}</strong> <span className="text-muted">{dt(n.createdAt)}</span><div style={{ whiteSpace: 'pre-wrap' }}>{n.content}</div></div>)}
            {notes.length === 0 && <p className="text-muted small">No notes yet.</p>}
            {canWork && <div className="d-flex gap-2 mt-2"><textarea className="form-control form-control-sm" rows={2} placeholder="Add an investigation note" value={note} onChange={(e) => setNote(e.target.value)} /><button className="btn btn-sm btn-primary" disabled={!note.trim() || busy} onClick={() => run(async () => { await api.post(`/cases/${id}/notes`, { content: note }); setNote(''); }, 'Note added.')}>Add</button></div>}
          </div>

          <div className="wg-card mb-3">
            <h6>Supporting evidence</h6>
            {evidence.map((e) => <div key={e.id} className="small border-bottom py-1">{e.description}{e.document && <span className="text-muted"> · linked: {e.document.originalFilename}</span>}</div>)}
            {evidence.length === 0 && <p className="text-muted small">No evidence attached.</p>}
            {canWork && (
              <div className="row g-2 mt-1">
                <div className="col-6"><input className="form-control form-control-sm" placeholder="Describe the evidence" value={ev.description} onChange={(e) => setEv({ ...ev, description: e.target.value })} /></div>
                <div className="col-4"><select className="form-select form-select-sm" value={ev.documentId} onChange={(e) => setEv({ ...ev, documentId: e.target.value })}><option value="">No document</option>{documents.map((d) => <option key={d.id} value={d.id}>{d.originalFilename}</option>)}</select></div>
                <div className="col-2 d-grid"><button className="btn btn-sm btn-primary" disabled={!ev.description.trim() || busy} onClick={() => run(async () => { await api.post(`/cases/${id}/evidence`, { description: ev.description, documentId: ev.documentId ? Number(ev.documentId) : null }); setEv({ description: '', documentId: '' }); }, 'Evidence attached.')}>Attach</button></div>
              </div>
            )}
          </div>

          <div className="wg-card">
            <h6>Findings and conclusion</h6>
            <label className="form-label small">Investigator findings</label>
            <textarea className="form-control form-control-sm mb-2" rows={3} value={findingsText} disabled={!canWork} onChange={(e) => setFindings(e.target.value)} />
            {canWork && <button className="btn btn-sm btn-outline-primary me-2 mb-3" disabled={!findingsText.trim() || busy} onClick={() => run(() => api.put(`/cases/${id}/findings`, { findings: findingsText }).then(() => setFindings(null)), 'Findings saved.')}>Save findings</button>}
            {c.conclusion && <div className="alert alert-light small"><strong>Conclusion:</strong> {c.conclusion}</div>}
            {canWork && (
              <>
                <label className="form-label small">Final conclusion (sends the case to a manager for approval)</label>
                <textarea className="form-control form-control-sm mb-2" rows={2} value={conclusion} onChange={(e) => setConclusion(e.target.value)} />
                <div className="d-flex gap-2">
                  <button className="btn btn-sm btn-primary" disabled={!conclusion.trim() || busy} onClick={() => run(() => api.post(`/cases/${id}/conclude`, { conclusion }), 'Submitted for manager approval.')}>Submit for approval</button>
                  <button className="btn btn-sm btn-warning" disabled={busy} onClick={() => run(() => api.post(`/cases/${id}/escalate`), 'Escalated to managers.')}>Escalate to manager</button>
                </div>
              </>
            )}
            {closed && <div className="text-muted small mt-2">This case is closed and read-only.</div>}
          </div>
        </div>
      </div>
    </>
  );
}
