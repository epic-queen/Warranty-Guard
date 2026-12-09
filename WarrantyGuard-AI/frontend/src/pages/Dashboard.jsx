import { useState } from 'react';
import { Bar, BarChart, CartesianGrid, Cell, Legend, Line, LineChart, Pie, PieChart, ResponsiveContainer, Tooltip, XAxis, YAxis } from 'recharts';
import useApi from '../hooks/useApi';
import { ErrorAlert, Loading, Metric } from '../components/Ui';
import { CLAIM_STATUSES, RISK_CATEGORIES, RISK_COLORS, label } from '../utils/constants';

const PALETTE = ['#2f5bea', '#12b76a', '#f79009', '#f04438', '#7a5af8', '#06aed4', '#667085'];

const ChartCard = ({ title, children }) => (
  <div className="col-lg-6"><div className="wg-card h-100"><h6>{title}</h6><div style={{ height: 250 }}>{children}</div></div></div>
);

export default function Dashboard() {
  const [f, setF] = useState({ from: '', to: '', category: '', region: '', status: '', risk: '' });
  const [applied, setApplied] = useState({});
  const filters = useApi('/dashboard/filters');
  const { data, loading, error, reload } = useApi('/dashboard', applied);
  const set = (k) => (e) => setF({ ...f, [k]: e.target.value });
  const apply = () => setApplied(Object.fromEntries(Object.entries(f).filter(([, v]) => v)));   // only send filters that have a value

  const m = data?.metrics;
  const bar = (rows, color = '#2f5bea') => (
    <ResponsiveContainer><BarChart data={rows}><CartesianGrid strokeDasharray="3 3" /><XAxis dataKey="label" fontSize={11} /><YAxis allowDecimals={false} /><Tooltip /><Bar dataKey="value" fill={color} /></BarChart></ResponsiveContainer>
  );
  const pie = (rows, colorOf) => (
    <ResponsiveContainer><PieChart><Pie data={rows} dataKey="value" nameKey="label" outerRadius={85} label>{rows.map((r, i) => <Cell key={r.label} fill={colorOf ? colorOf(r.label) : PALETTE[i % PALETTE.length]} />)}</Pie><Tooltip /><Legend /></PieChart></ResponsiveContainer>
  );

  return (
    <>
      <h4 className="mb-3">Fraud Analytics Dashboard</h4>
      <div className="wg-card mb-3">
        <div className="row g-2 align-items-end">
          <div className="col-6 col-md-2"><label className="form-label small">From</label><input type="date" className="form-control form-control-sm" value={f.from} onChange={set('from')} /></div>
          <div className="col-6 col-md-2"><label className="form-label small">To</label><input type="date" className="form-control form-control-sm" value={f.to} onChange={set('to')} /></div>
          <div className="col-6 col-md-2"><label className="form-label small">Product category</label>
            <select className="form-select form-select-sm" value={f.category} onChange={set('category')}><option value="">All</option>{filters.data?.categories.map((c) => <option key={c}>{c}</option>)}</select></div>
          <div className="col-6 col-md-2"><label className="form-label small">Region</label>
            <select className="form-select form-select-sm" value={f.region} onChange={set('region')}><option value="">All</option>{filters.data?.regions.map((c) => <option key={c}>{c}</option>)}</select></div>
          <div className="col-6 col-md-2"><label className="form-label small">Claim status</label>
            <select className="form-select form-select-sm" value={f.status} onChange={set('status')}><option value="">All</option>{CLAIM_STATUSES.map((s) => <option key={s} value={s}>{label(s)}</option>)}</select></div>
          <div className="col-6 col-md-1"><label className="form-label small">Risk</label>
            <select className="form-select form-select-sm" value={f.risk} onChange={set('risk')}><option value="">All</option>{RISK_CATEGORIES.map((s) => <option key={s} value={s}>{label(s)}</option>)}</select></div>
          <div className="col-12 col-md-1 d-grid"><button className="btn btn-primary btn-sm" onClick={apply}>Apply</button></div>
        </div>
      </div>
      <ErrorAlert error={error} onRetry={reload} />
      {loading && !data ? <Loading /> : data && (
        <>
          <div className="row g-3 mb-3">
            {[['Total Claims', m.totalClaims], ['Claims Under Review', m.claimsUnderReview], ['High-Risk Claims', m.highRiskClaims, '#f04438'], ['Duplicate Claims', m.duplicateClaims, '#f79009'],
              ['Investigations Open', m.investigationsOpen], ['Approved Claims', m.approvedClaims, '#12b76a'], ['Rejected Claims', m.rejectedClaims], ['Avg Investigation (days)', m.avgInvestigationDays]].map(([l, v, t]) => (
              <div className="col-6 col-md-3" key={l}><Metric label={l} value={v} tone={t} /></div>
            ))}
          </div>
          <div className="row g-3">
            <ChartCard title="Claims by month">{bar(data.claimsByMonth)}</ChartCard>
            <ChartCard title="Fraud risk distribution">{pie(data.riskDistribution, (l) => RISK_COLORS[l])}</ChartCard>
            <ChartCard title="Claims by product category">{bar(data.claimsByCategory, '#7a5af8')}</ChartCard>
            <ChartCard title="Claims by region">{bar(data.claimsByRegion, '#06aed4')}</ChartCard>
            <ChartCard title="Duplicate claims trend"><ResponsiveContainer><LineChart data={data.duplicateTrend}><CartesianGrid strokeDasharray="3 3" /><XAxis dataKey="label" fontSize={11} /><YAxis allowDecimals={false} /><Tooltip /><Line type="monotone" dataKey="value" stroke="#f79009" strokeWidth={2} /></LineChart></ResponsiveContainer></ChartCard>
            <ChartCard title="Investigation status distribution">{pie(data.investigationStatus)}</ChartCard>
            <div className="col-lg-6"><div className="wg-card h-100"><h6>High-risk customers</h6>
              <table className="table table-sm"><thead><tr><th>Customer</th><th>Claims</th><th>High-risk</th><th>Avg score</th></tr></thead><tbody>
                {data.highRiskCustomers.map((r) => <tr key={r.name}><td>{r.name}</td><td>{r.claims}</td><td>{r.highRiskClaims}</td><td>{r.avgScore}</td></tr>)}
                {data.highRiskCustomers.length === 0 && <tr><td colSpan="4" className="text-muted">None for the selected filters</td></tr>}
              </tbody></table></div></div>
            <div className="col-lg-6"><div className="wg-card h-100"><h6>High-risk products</h6>
              <table className="table table-sm"><thead><tr><th>Product</th><th>Claims</th><th>High-risk</th><th>Avg score</th></tr></thead><tbody>
                {data.highRiskProducts.map((r) => <tr key={r.name}><td>{r.name}</td><td>{r.claims}</td><td>{r.highRiskClaims}</td><td>{r.avgScore}</td></tr>)}
                {data.highRiskProducts.length === 0 && <tr><td colSpan="4" className="text-muted">None for the selected filters</td></tr>}
              </tbody></table></div></div>
            <div className="col-12"><div className="wg-card"><h6>Investigator performance</h6>
              <table className="table table-sm"><thead><tr><th>Investigator</th><th>Assigned cases</th><th>Closed</th><th>Avg days to close</th></tr></thead><tbody>
                {data.investigatorPerformance.map((r) => <tr key={r.investigator}><td>{r.investigator}</td><td>{r.assigned}</td><td>{r.closed}</td><td>{r.avgDays}</td></tr>)}
                {data.investigatorPerformance.length === 0 && <tr><td colSpan="4" className="text-muted">No assigned cases yet</td></tr>}
              </tbody></table></div></div>
          </div>
        </>
      )}
    </>
  );
}
