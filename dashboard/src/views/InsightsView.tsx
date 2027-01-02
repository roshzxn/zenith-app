import React, { useMemo, useState } from 'react';
import { Calculator, Download, FileSpreadsheet, FileText, History } from 'lucide-react';
import { useDashboard } from '../store/useDashboardStore';
import { downloadFile, formatMoney, formatRelative, rowsToCsv } from '../utils/engines';

export const InsightsView: React.FC = () => {
  const { db, settings, pushToast } = useDashboard();
  const [auditFilter, setAuditFilter] = useState<'ALL' | 'ADMIN' | 'FAMILY' | 'SYSTEM'>('ALL');

  // Bill split calculator
  const [splitTotal, setSplitTotal] = useState('2650');
  const [splitPeople, setSplitPeople] = useState('4');
  const [splitTipPct, setSplitTipPct] = useState('5');

  const activeTx = db.transactions.filter((t) => !t.is_deleted);
  const income = activeTx.filter((t) => t.type === 'INCOME').reduce((s, t) => s + Number(t.amount), 0);
  const expense = activeTx.filter((t) => t.type === 'EXPENSE').reduce((s, t) => s + Number(t.amount), 0);
  const upcomingBills = db.auto_pay_reminders
    .filter((r) => !r.is_deleted && !r.is_paused)
    .reduce((s, r) => s + Number(r.amount), 0);

  const subBurn = db.auto_pay_reminders
    .filter((r) => !r.is_deleted && !r.is_paused && r.category.toLowerCase().includes('sub'))
    .reduce((s, r) => s + Number(r.amount), 0);

  const daysLeft = Math.max(1, 31 - new Date().getDate());
  const safeToSpendDaily = Math.max(0, (income - expense - upcomingBills) / daysLeft);

  const splitGrand = (Number(splitTotal) || 0) * (1 + (Number(splitTipPct) || 0) / 100);
  const splitEach = splitGrand / Math.max(1, Number(splitPeople) || 1);

  const combinedAudit = useMemo(() => {
    const admin = db.admin_audit_logs.map((a) => ({ ...a, source: 'ADMIN' as const }));
    const fam = db.family_audit_logs.map((a) => ({ ...a, source: 'FAMILY' as const, actor_label: a.actor_user_id || 'Family RPC' }));
    const sys = db.audit_logs.map((a) => ({ ...a, source: 'SYSTEM' as const, actor_label: a.actor_user_id || 'System' }));
    return [...admin, ...fam, ...sys]
      .filter((item) => auditFilter === 'ALL' || item.source === auditFilter)
      .sort((a, b) => new Date(b.created_at).getTime() - new Date(a.created_at).getTime());
  }, [db.admin_audit_logs, db.family_audit_logs, db.audit_logs, auditFilter]);

  const exportMarkdownReport = () => {
    const md = `# Zuppi Executive Report (${new Date().toISOString().slice(0, 10)})\n\n- **Total Income:** ${formatMoney(income, settings.currencySymbol, settings.numberFormatStyle)}\n- **Total Expense:** ${formatMoney(expense, settings.currencySymbol, settings.numberFormatStyle)}\n- **Upcoming Auto-Pay:** ${formatMoney(upcomingBills, settings.currencySymbol, settings.numberFormatStyle)}\n- **Safe-to-Spend Daily:** ${formatMoney(safeToSpendDaily, settings.currencySymbol, settings.numberFormatStyle)}\n- **Active Profiles:** ${db.profiles.length}\n- **Active Family Vaults:** ${db.families.filter((f) => !f.is_deleted).length}\n- **Pending Invites:** ${db.family_invitations.filter((i) => i.status === 'PENDING').length}\n- **Enabled Feature Flags:** ${db.feature_flags.filter((f) => f.is_enabled).length}/${db.feature_flags.length}\n`;
    downloadFile(`zuppi-report-${new Date().toISOString().slice(0, 10)}.md`, md, 'text/markdown');
    pushToast('success', 'Downloaded Markdown report');
  };

  return (
    <div className="col-lg">
      <div className="page-hero">
        <div>
          <h1>Audit Logs, Tools &amp; Reports</h1>
          <p className="page-hero-desc">
            Unified admin/family/system audit trail, Safe-to-Spend &amp; Subscriptions burn rate, Bill Split calculator, and one-click executive exports.
          </p>
        </div>
        <div className="row-wrap">
          <button className="btn" onClick={() => downloadFile('zuppi-transactions.csv', rowsToCsv(activeTx), 'text/csv')}>
            <FileSpreadsheet size={14} /> Export CSV
          </button>
          <button className="btn" onClick={exportMarkdownReport}>
            <FileText size={14} /> Report (.md)
          </button>
          <button className="btn btn-primary" onClick={() => downloadFile('zuppi-full-backup.json', JSON.stringify(db, null, 2))}>
            <Download size={14} /> JSON Backup
          </button>
        </div>
      </div>

      {/* Extra Flagship Tools Row */}
      <div className="grid-3">
        <div className="card col">
          <div className="card-title">Safe-to-Spend Allowance</div>
          <div className="card-subtitle">Remaining net cash divided by {daysLeft} days left in month</div>
          <div className="kpi-value text-accent" style={{ marginTop: 6 }}>
            {formatMoney(safeToSpendDaily, settings.currencySymbol, settings.numberFormatStyle)}
            <span className="text-sm text-muted fw-600"> / day</span>
          </div>
          <div className="text-xs text-muted">
            Income {formatMoney(income, settings.currencySymbol, settings.numberFormatStyle)} − Expense {formatMoney(expense, settings.currencySymbol, settings.numberFormatStyle)} − Bills {formatMoney(upcomingBills, settings.currencySymbol, settings.numberFormatStyle)}
          </div>
        </div>

        <div className="card col">
          <div className="card-title">Subscriptions Burn Rate</div>
          <div className="card-subtitle">Active recurring plans (Monthly &amp; Annualized)</div>
          <div className="kpi-value" style={{ marginTop: 6 }}>
            {formatMoney(subBurn, settings.currencySymbol, settings.numberFormatStyle)}
            <span className="text-sm text-muted fw-600"> / mo</span>
          </div>
          <div className="text-xs text-warning fw-600">
            Yearly projection: {formatMoney(subBurn * 12, settings.currencySymbol, settings.numberFormatStyle)}
          </div>
        </div>

        <div className="card col">
          <div className="row-between">
            <div className="card-title">Quick Bill Split</div>
            <Calculator size={16} className="text-accent" />
          </div>
          <div className="grid-3" style={{ gap: 8 }}>
            <label className="field">
              <span className="field-label text-xs">Total</span>
              <input className="input tabular" style={{ padding: '6px 8px' }} type="number" value={splitTotal} onChange={(e) => setSplitTotal(e.target.value)} />
            </label>
            <label className="field">
              <span className="field-label text-xs">People</span>
              <input className="input tabular" style={{ padding: '6px 8px' }} type="number" min={1} value={splitPeople} onChange={(e) => setSplitPeople(e.target.value)} />
            </label>
            <label className="field">
              <span className="field-label text-xs">Tip %</span>
              <input className="input tabular" style={{ padding: '6px 8px' }} type="number" min={0} value={splitTipPct} onChange={(e) => setSplitTipPct(e.target.value)} />
            </label>
          </div>
          <div className="row-between surface-sub" style={{ padding: 10 }}>
            <span className="text-xs text-muted">Per person</span>
            <span className="tabular fw-700 text-accent" style={{ fontSize: 18 }}>
              {formatMoney(splitEach, settings.currencySymbol, settings.numberFormatStyle, 2)}
            </span>
          </div>
        </div>
      </div>

      {/* Unified Audit Trail */}
      <div className="card col-lg">
        <div className="row-between">
          <div className="row">
            <History size={16} className="text-accent" />
            <div>
              <div className="card-title">Unified Audit Trail</div>
              <div className="card-subtitle">Every dashboard mutation, family RPC, and schema migration</div>
            </div>
          </div>
          <div className="tabs">
            {(['ALL', 'ADMIN', 'FAMILY', 'SYSTEM'] as const).map((f) => (
              <button key={f} className={`tab-btn ${auditFilter === f ? 'active' : ''}`} onClick={() => setAuditFilter(f)}>
                {f}
              </button>
            ))}
          </div>
        </div>
        <div className="table-scroll" style={{ maxHeight: 420 }}>
          <table className="data-table">
            <thead>
              <tr>
                <th>Source</th>
                <th>Action</th>
                <th>Entity</th>
                <th>Actor</th>
                <th>Metadata</th>
                <th>When</th>
              </tr>
            </thead>
            <tbody>
              {combinedAudit.map((a) => (
                <tr key={a.id}>
                  <td><span className={`chip ${a.source === 'ADMIN' ? 'accent' : a.source === 'FAMILY' ? 'info' : ''}`}>{a.source}</span></td>
                  <td className="mono fw-700 text-xs">{a.action}</td>
                  <td className="mono text-xs">{a.entity_name}{a.entity_id ? `:${a.entity_id}` : ''}</td>
                  <td className="text-xs">{a.actor_label}</td>
                  <td className="mono text-xs text-muted">{JSON.stringify(a.metadata)}</td>
                  <td className="text-xs text-muted">{formatRelative(a.created_at)}</td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      </div>
    </div>
  );
};
