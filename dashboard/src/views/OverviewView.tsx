import React, { useMemo, useState } from 'react';
import {
  AlertTriangle,
  ArrowRight,
  ArrowUpRight,
  Bell,
  Database,
  RefreshCw,
  ShieldAlert,
  TrendingDown,
  TrendingUp,
  Users,
  Wallet,
} from 'lucide-react';
import { useDashboard } from '../store/useDashboardStore';
import { CashFlowTrendChart, RadialBudgetGauge, Sparkline, SpendHeatmap28 } from '../components/Charts';
import { daysUntil, formatMoney, formatRelative } from '../utils/engines';

export const OverviewView: React.FC = () => {
  const {
    db,
    settings,
    conn,
    pendingUpi,
    setActiveSection,
    markBillPaid,
    refreshFromSupabase,
    isSyncing,
    toggleFeatureFlag,
  } = useDashboard();
  const [rangeDays, setRangeDays] = useState<7 | 14 | 28>(28);

  const activeTx = useMemo(() => db.transactions.filter((t) => !t.is_deleted), [db.transactions]);
  const activeFamTx = useMemo(() => db.family_transactions.filter((t) => !t.is_deleted), [db.family_transactions]);

  const metrics = useMemo(() => {
    const income = activeTx.filter((t) => t.type === 'INCOME').reduce((s, t) => s + Number(t.amount), 0);
    const expense = activeTx.filter((t) => t.type === 'EXPENSE').reduce((s, t) => s + Number(t.amount), 0);
    const famExpense = activeFamTx.filter((t) => t.transaction_type === 'EXPENSE').reduce((s, t) => s + Number(t.amount), 0);
    const net = income - expense;
    const dbRows = Object.values(db).reduce((sum, arr) => sum + (Array.isArray(arr) ? arr.length : 0), 0);
    return { income, expense, famExpense, net, dbRows };
  }, [activeTx, activeFamTx, db]);

  const trendPoints = useMemo(() => {
    const buckets: { label: string; income: number; expense: number }[] = [];
    for (let i = rangeDays - 1; i >= 0; i--) {
      const d = new Date();
      d.setHours(0, 0, 0, 0);
      d.setDate(d.getDate() - i);
      const key = d.toISOString().slice(0, 10);
      const dayIncome = activeTx
        .filter((t) => t.type === 'INCOME' && String(t.transaction_date).slice(0, 10) === key)
        .reduce((s, t) => s + Number(t.amount), 0);
      const dayExpense = activeTx
        .filter((t) => t.type === 'EXPENSE' && String(t.transaction_date).slice(0, 10) === key)
        .reduce((s, t) => s + Number(t.amount), 0);
      buckets.push({
        label: d.toLocaleDateString('en-IN', { day: '2-digit', month: 'short' }),
        income: dayIncome,
        expense: dayExpense,
      });
    }
    return buckets;
  }, [activeTx, rangeDays]);

  const heatmapDays = useMemo(() => {
    const out: { dateLabel: string; dayNum: number; amount: number }[] = [];
    for (let i = 27; i >= 0; i--) {
      const d = new Date();
      d.setHours(0, 0, 0, 0);
      d.setDate(d.getDate() - i);
      const key = d.toISOString().slice(0, 10);
      const amount = activeTx
        .filter((t) => t.type === 'EXPENSE' && String(t.transaction_date).slice(0, 10) === key)
        .reduce((s, t) => s + Number(t.amount), 0);
      out.push({
        dateLabel: d.toLocaleDateString('en-IN', { day: '2-digit', month: 'short' }),
        dayNum: d.getDate(),
        amount,
      });
    }
    return out;
  }, [activeTx]);

  const categoryTotals = useMemo(() => {
    const map = new Map<string, number>();
    activeTx
      .filter((t) => t.type === 'EXPENSE')
      .forEach((t) => map.set(t.category, (map.get(t.category) ?? 0) + Number(t.amount)));
    const arr = Array.from(map.entries())
      .map(([name, total]) => ({ name, total }))
      .sort((a, b) => b.total - a.total);
    return arr.slice(0, 6);
  }, [activeTx]);

  const dueReminders = useMemo(
    () =>
      db.auto_pay_reminders
        .filter((r) => !r.is_deleted && !r.is_paused && daysUntil(r.next_due_date) <= r.reminder_days_before)
        .sort((a, b) => daysUntil(a.next_due_date) - daysUntil(b.next_due_date)),
    [db.auto_pay_reminders]
  );

  const overallBudget = db.budgets.find((b) => !b.is_deleted && b.category_name.toLowerCase() === 'overall');
  const budgetPct = overallBudget && overallBudget.monthly_limit > 0 ? (metrics.expense / overallBudget.monthly_limit) * 100 : 0;

  const topMerchants = useMemo(() => {
    const map = new Map<string, { count: number; total: number; method: string }>();
    activeTx
      .filter((t) => t.type === 'EXPENSE')
      .forEach((t) => {
        const cur = map.get(t.title) ?? { count: 0, total: 0, method: t.payment_method };
        map.set(t.title, { count: cur.count + 1, total: cur.total + Number(t.amount), method: t.payment_method });
      });
    return Array.from(map.entries())
      .map(([name, info]) => ({ name, ...info }))
      .sort((a, b) => b.total - a.total)
      .slice(0, 5);
  }, [activeTx]);

  const maintenanceFlag = db.feature_flags.find((f) => f.flag_key === 'maintenance_mode');

  return (
    <div className="col-lg">
      <div className="page-hero">
        <div>
          <h1>Command Overview</h1>
          <p className="page-hero-desc">
            Live telemetry across personal &amp; family ledgers, alert pipelines, Supabase tables, and Zuppi v2.9.0 remote controls.
          </p>
        </div>
        <div className="page-hero-actions">
          <button
            className="btn"
            onClick={() => void toggleFeatureFlag('maintenance_mode', !maintenanceFlag?.is_enabled)}
          >
            <ShieldAlert size={15} />
            {maintenanceFlag?.is_enabled ? 'Disable Maintenance' : 'Maintenance Mode'}
          </button>
          <button className="btn" onClick={() => setActiveSection('notifications')}>
            <Bell size={15} />
            Send Broadcast
          </button>
          {conn.mode === 'live' ? (
            <button className="btn btn-primary" onClick={() => void refreshFromSupabase()} disabled={isSyncing}>
              <RefreshCw size={15} className={isSyncing ? 'spin' : ''} />
              {isSyncing ? 'Syncing...' : 'Sync Supabase'}
            </button>
          ) : (
            <button className="btn btn-primary" onClick={() => setActiveSection('connection')}>
              <Database size={15} />
              Connect Supabase
            </button>
          )}
        </div>
      </div>

      {/* KPI Strip */}
      <div className="grid-kpi">
        <div className="card kpi-card">
          <div className="kpi-top">
            <span className="kpi-label">Net Cash Flow</span>
            <span className="kpi-icon"><Wallet size={16} /></span>
          </div>
          <div className="kpi-value">
            {settings.isBalanceHidden ? '••••••' : formatMoney(metrics.net, settings.currencySymbol, settings.numberFormatStyle)}
          </div>
          <div className="kpi-bottom">
            <span className="chip income"><TrendingUp size={12} /> {formatMoney(metrics.income, settings.currencySymbol, settings.numberFormatStyle)}</span>
            <Sparkline data={[32, 48, 41, 64, 59, 78, 86]} color="var(--income)" />
          </div>
        </div>

        <div className="card kpi-card">
          <div className="kpi-top">
            <span className="kpi-label">Total Outflows</span>
            <span className="kpi-icon" style={{ color: 'var(--expense)' }}><TrendingDown size={16} /></span>
          </div>
          <div className="kpi-value">
            {settings.isBalanceHidden ? '••••••' : formatMoney(metrics.expense, settings.currencySymbol, settings.numberFormatStyle)}
          </div>
          <div className="kpi-bottom">
            <span className="chip expense">Family: {formatMoney(metrics.famExpense, settings.currencySymbol, settings.numberFormatStyle)}</span>
            <Sparkline data={[22, 34, 19, 44, 28, 39, 31]} color="var(--expense)" />
          </div>
        </div>

        <div className="card kpi-card">
          <div className="kpi-top">
            <span className="kpi-label">Users &amp; Family Vaults</span>
            <span className="kpi-icon" style={{ color: 'var(--info)' }}><Users size={16} /></span>
          </div>
          <div className="kpi-value">{db.profiles.length} <span className="text-muted" style={{ fontSize: 16, fontWeight: 600 }}>/ {db.families.filter((f) => !f.is_deleted).length} vaults</span></div>
          <div className="kpi-bottom" style={{ whiteSpace: 'nowrap' }}>
            <span>{db.family_members.filter((m) => m.is_active).length} active</span>
            <button className="btn btn-ghost btn-sm" onClick={() => setActiveSection('families')}>
              Manage <ArrowRight size={12} />
            </button>
          </div>
        </div>

        <div className="card kpi-card">
          <div className="kpi-top">
            <span className="kpi-label">Actionable Alerts</span>
            <span className="kpi-icon" style={{ color: 'var(--warning)' }}><AlertTriangle size={16} /></span>
          </div>
          <div className="kpi-value">{dueReminders.length + pendingUpi.length}</div>
          <div className="kpi-bottom">
            <span className="chip warning">{dueReminders.length} bills · {pendingUpi.length} UPI</span>
            <span className="mono text-xs">{metrics.dbRows} DB rows</span>
          </div>
        </div>
      </div>

      {/* Main Analytics Grid */}
      <div className="grid-asym">
        <div className="card">
          <div className="card-header">
            <div>
              <div className="card-title">Daily Cash Flow Trend</div>
              <div className="card-subtitle">Hover across points to inspect daily inflows vs outflows</div>
            </div>
            <div className="tabs">
              {([7, 14, 28] as const).map((r) => (
                <button
                  key={r}
                  className={`tab-btn ${rangeDays === r ? 'active' : ''}`}
                  onClick={() => setRangeDays(r)}
                >
                  {r}D
                </button>
              ))}
            </div>
          </div>
          <CashFlowTrendChart
            points={trendPoints}
            currency={settings.currencySymbol}
            formatStyle={settings.numberFormatStyle}
          />
        </div>

        <div className="card col">
          <div className="card-header" style={{ marginBottom: 4 }}>
            <div>
              <div className="card-title">Overall Budget Health</div>
              <div className="card-subtitle">Alert fires at {settings.budgetAlertThresholdPct}% threshold</div>
            </div>
            <button className="btn btn-ghost btn-sm" onClick={() => setActiveSection('notifications')}>
              Rules <ArrowUpRight size={13} />
            </button>
          </div>
          <div className="row" style={{ gap: 18, padding: '8px 0' }}>
            <RadialBudgetGauge percent={budgetPct} size={118} label="monthly" />
            <div className="col" style={{ flex: 1, gap: 6 }}>
              <div className="text-sm text-sec">Spent this period</div>
              <div className="tabular fw-700" style={{ fontSize: 20 }}>
                {formatMoney(metrics.expense, settings.currencySymbol, settings.numberFormatStyle)}
              </div>
              <div className="text-xs text-muted">
                of {formatMoney(overallBudget?.monthly_limit ?? 25000, settings.currencySymbol, settings.numberFormatStyle)} cap
              </div>
              <span className={`chip ${budgetPct >= 100 ? 'expense' : budgetPct >= settings.budgetAlertThresholdPct ? 'warning' : 'income'}`}>
                {budgetPct >= 100 ? 'Over Budget' : budgetPct >= settings.budgetAlertThresholdPct ? 'Alert Armed' : 'Healthy Pace'}
              </span>
            </div>
          </div>

          <div style={{ borderTop: '1px solid var(--border-subtle)', paddingTop: 12 }}>
            <div className="row-between" style={{ marginBottom: 8 }}>
              <span className="text-sm fw-600">28-Day Spend Heatmap</span>
              <span className="text-xs text-muted">Hover cell for total</span>
            </div>
            <SpendHeatmap28 days={heatmapDays} currency={settings.currencySymbol} formatStyle={settings.numberFormatStyle} />
          </div>
        </div>
      </div>

      {/* Bottom Operational Grid */}
      <div className="grid-3">
        <div className="card col">
          <div className="card-header" style={{ marginBottom: 4 }}>
            <div>
              <div className="card-title">Category Breakdown</div>
              <div className="card-subtitle">Top spending categories</div>
            </div>
          </div>
          <div className="col" style={{ gap: 10 }}>
            {categoryTotals.map((c) => {
              const pct = metrics.expense > 0 ? (c.total / metrics.expense) * 100 : 0;
              return (
                <div key={c.name} className="col" style={{ gap: 4 }}>
                  <div className="row-between text-sm">
                    <span className="fw-600">{c.name}</span>
                    <span className="tabular text-sec">{formatMoney(c.total, settings.currencySymbol, settings.numberFormatStyle)} ({Math.round(pct)}%)</span>
                  </div>
                  <div className="progress-track">
                    <div className="progress-fill" style={{ width: `${Math.min(100, pct)}%` }} />
                  </div>
                </div>
              );
            })}
          </div>
        </div>

        <div className="card col">
          <div className="card-header" style={{ marginBottom: 4 }}>
            <div>
              <div className="card-title">Due Bill Notifiers</div>
              <div className="card-subtitle">Reminders inside alert window</div>
            </div>
            <button className="btn btn-ghost btn-sm" onClick={() => setActiveSection('notifications')}>All</button>
          </div>
          <div className="col" style={{ gap: 8 }}>
            {dueReminders.length === 0 ? (
              <div className="empty-state">All Auto-Pay bills are clear.</div>
            ) : (
              dueReminders.map((r) => {
                const d = daysUntil(r.next_due_date);
                return (
                  <div key={r.id} className="surface-sub row-between" style={{ padding: 10 }}>
                    <div style={{ minWidth: 0 }}>
                      <div className="fw-600 truncate text-sm">{r.title}</div>
                      <div className="text-xs text-muted">
                        {formatMoney(r.amount, settings.currencySymbol, settings.numberFormatStyle)} ·{' '}
                        <span className={d < 0 ? 'text-expense fw-600' : 'text-warning fw-600'}>
                          {d < 0 ? `Overdue ${-d}d` : d === 0 ? 'Due today' : `Due in ${d}d`}
                        </span>
                      </div>
                    </div>
                    <button className="btn btn-sm btn-primary" onClick={() => void markBillPaid(r.id)}>
                      Mark Paid
                    </button>
                  </div>
                );
              })
            )}
          </div>
        </div>

        <div className="card col">
          <div className="card-header" style={{ marginBottom: 4 }}>
            <div>
              <div className="card-title">Top Merchants &amp; Activity</div>
              <div className="card-subtitle">Latest synced audit &amp; ledger hits</div>
            </div>
            <button className="btn btn-ghost btn-sm" onClick={() => setActiveSection('insights')}>Logs</button>
          </div>
          <div className="col" style={{ gap: 8 }}>
            {topMerchants.map((m) => (
              <div key={m.name} className="row-between" style={{ padding: '5px 0', borderBottom: '1px solid var(--border-subtle)' }}>
                <div>
                  <div className="fw-600 text-sm">{m.name}</div>
                  <div className="text-xs text-muted">{m.count} tx · {m.method}</div>
                </div>
                <span className="tabular fw-700 text-sm">{formatMoney(m.total, settings.currencySymbol, settings.numberFormatStyle)}</span>
              </div>
            ))}
            <div className="text-xs text-muted" style={{ paddingTop: 4 }}>
              Latest admin event: <span className="mono">{db.admin_audit_logs[0]?.action ?? 'NONE'}</span> ({formatRelative(db.admin_audit_logs[0]?.created_at)})
            </div>
          </div>
        </div>
      </div>
    </div>
  );
};
