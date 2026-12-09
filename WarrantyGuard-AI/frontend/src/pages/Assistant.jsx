import { useEffect, useRef, useState } from 'react';
import { Link, useSearchParams } from 'react-router-dom';
import api, { errMsg } from '../services/api';
import useApi from '../hooks/useApi';
import { ErrorAlert, Loading } from '../components/Ui';

const SUGGESTIONS = [
  'Why was this claim classified as high risk?', 'Show all previous claims associated with this serial number.', 'Are there duplicate invoices?',
  'What documents are missing?', 'Compare this claim with previous claims.', 'What suspicious patterns were detected?', 'What should I investigate next?',
  'Generate an investigation summary.', 'Find claims with similar suspicious patterns.', 'Explain the evidence behind the fraud score.',
];

// Evidence chips: "claim:12" links to the claim; other references are shown as plain tags
const Refs = ({ refs }) => (
  <div className="mt-1">
    {refs?.split(',').filter(Boolean).slice(0, 12).map((r) => {
      const [kind, id] = r.split(':');
      return kind === 'claim' ? <Link key={r} to={`/claims/${id}`} className="badge text-bg-light me-1 text-decoration-none">{r}</Link> : <span key={r} className="badge text-bg-light me-1">{r}</span>;
    })}
  </div>
);

export default function Assistant() {
  const [params] = useSearchParams();
  const claimId = params.get('claimId');
  const claimNumber = params.get('claimNumber');
  const convs = useApi('/agent/conversations');
  const [active, setActive] = useState(null);
  const [messages, setMessages] = useState([]);
  const [text, setText] = useState('');
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');
  const endRef = useRef();

  useEffect(() => { endRef.current?.scrollIntoView({ behavior: 'smooth' }); }, [messages, busy]);

  const open = async (conv) => {
    setActive(conv); setError('');
    try { setMessages((await api.get(`/agent/conversations/${conv.id}/messages`)).data); } catch (e) { setError(errMsg(e)); }
  };

  const start = async (forClaim) => {
    try {
      const { data } = await api.post('/agent/conversations', forClaim ? { claimId: Number(claimId) } : {});
      await convs.reload(); await open(data);
    } catch (e) { setError(errMsg(e)); }
  };

  const send = async (content) => {
    const q = (content ?? text).trim();
    if (!q || !active || busy) return;
    setBusy(true); setError(''); setText('');
    setMessages((m) => [...m, { id: `tmp-${Date.now()}`, role: 'USER', content: q }]);   // optimistic display of the question
    try { const { data } = await api.post(`/agent/conversations/${active.id}/messages`, { content: q }); setMessages((m) => [...m, data]); }
    catch (e) { setError(errMsg(e)); } finally { setBusy(false); }
  };

  return (
    <>
      <h4 className="mb-1">AI Investigation Assistant</h4>
      <p className="text-muted small">Answers are built from live database records (claims, indicators, documents, cases) and always show their evidence references. The assistant never approves or rejects claims.</p>
      <ErrorAlert error={error} />
      <div className="row g-3">
        <div className="col-lg-3">
          <div className="wg-card">
            <h6>Sessions</h6>
            <div className="d-grid gap-2 mb-2">
              {claimId && <button className="btn btn-sm btn-primary" onClick={() => start(true)}>New session for {claimNumber || `claim #${claimId}`}</button>}
              <button className="btn btn-sm btn-outline-primary" onClick={() => start(false)}>New general session</button>
            </div>
            {convs.loading && !convs.data ? <Loading /> : convs.data?.map((c) => (
              <button key={c.id} className={`btn btn-sm w-100 text-start mb-1 ${active?.id === c.id ? 'btn-secondary' : 'btn-outline-secondary'}`} onClick={() => open(c)}>{c.title}</button>
            ))}
            {convs.data?.length === 0 && <p className="text-muted small mb-0">No sessions yet.</p>}
          </div>
        </div>
        <div className="col-lg-9">
          <div className="wg-card">
            {!active ? <p className="text-muted mb-0">Select or start a session. Tip: type a claim number such as CLM-2026-ABC123 in your question to switch claims.</p> : (
              <>
                <h6>{active.title}</h6>
                <div className="chat-box mb-2">
                  {messages.length === 0 && <p className="text-muted small">Ask a question or pick a suggestion below.</p>}
                  {messages.map((m) => (
                    <div key={m.id} className={`msg ${m.role}`}>
                      {m.content}
                      {m.role === 'ASSISTANT' && <><Refs refs={m.evidenceRefs} /><div className="small text-muted mt-1">{m.aiGenerated ? 'Phrased by the AI model from the evidence above' : 'Answered directly from database records'}</div></>}
                    </div>
                  ))}
                  {busy && <div className="msg ASSISTANT text-muted">Looking through the records...</div>}
                  <div ref={endRef} />
                </div>
                <div className="mb-2 d-flex flex-wrap gap-1">
                  {SUGGESTIONS.map((s) => <button key={s} className="btn btn-sm btn-outline-secondary" disabled={busy} onClick={() => send(s)}>{s}</button>)}
                </div>
                <div className="d-flex gap-2">
                  <input className="form-control" placeholder="Ask about this claim..." value={text} maxLength={2000} onChange={(e) => setText(e.target.value)} onKeyDown={(e) => e.key === 'Enter' && send()} />
                  <button className="btn btn-primary" disabled={busy || !text.trim()} onClick={() => send()}>Send</button>
                </div>
              </>
            )}
          </div>
        </div>
      </div>
    </>
  );
}
