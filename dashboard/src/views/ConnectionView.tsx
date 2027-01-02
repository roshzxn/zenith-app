import React, { useState } from 'react';
import { Database, LogOut, RefreshCw, RotateCcw, ShieldAlert, Zap } from 'lucide-react';
import { useDashboard } from '../store/useDashboardStore';
import { TABLE_CATALOG } from '../data/catalogs';

export const ConnectionView: React.FC = () => {
  const {
    conn,
    tableAccess,
    lastSyncedAt,
    isSyncing,
    connectSupabase,
    disconnectSupabase,
    refreshFromSupabase,
    resetSandbox,
    seedStressTransactions,
  } = useDashboard();

  const [url, setUrl] = useState(conn.url);
  const [key, setKey] = useState(conn.key);
  const [keyType, setKeyType] = useState<'anon' | 'service_role'>(conn.keyType);
  const [remember, setRemember] = useState(conn.rememberInLocalStorage);
  const [statusMsg, setStatusMsg] = useState<string | null>(null);
  const [connecting, setConnecting] = useState(false);

  const handleConnect = async () => {
    setConnecting(true);
    setStatusMsg(null);
    const res = await connectSupabase({ url, key, keyType, remember });
    setStatusMsg(res.message);
    setConnecting(false);
  };

  return (
    <div className="col-lg">
      <div className="page-hero">
        <div>
          <h1>Supabase Connection &amp; Diagnostics</h1>
          <p className="page-hero-desc">
            Switch seamlessly between local Sandbox Mode and your live Supabase PostgreSQL project. Check table RLS access and run migration diagnostics.
          </p>
        </div>
        <span className={`chip ${conn.mode === 'live' ? 'income' : 'warning'}`} style={{ padding: '6px 12px', fontSize: 12 }}>
          <span className={`status-dot ${conn.mode === 'live' ? 'live' : 'sandbox'}`} />
          {conn.mode === 'live' ? 'LIVE SUPABASE' : 'SANDBOX MODE'}
        </span>
      </div>

      <div className="grid-2">
        <div className="card col-lg">
          <div className="row-between">
            <div>
              <div className="card-title">Live Project Credentials</div>
              <div className="card-subtitle">Never commit keys into Git. Optional .env: VITE_SUPABASE_URL &amp; VITE_SUPABASE_ANON_KEY.</div>
            </div>
            <Database size={18} className="text-accent" />
          </div>

          <label className="field">
            <span className="field-label">Supabase Project URL</span>
            <input className="input mono" placeholder="https://your-project-id.supabase.co" value={url} onChange={(e) => setUrl(e.target.value)} />
          </label>
          <label className="field">
            <span className="field-label">API Key</span>
            <input className="input mono" type="password" placeholder="eyJhbGciOiJIUzI1NiIs..." value={key} onChange={(e) => setKey(e.target.value)} />
          </label>

          <div className="row-wrap">
            <button className={`pill-btn ${keyType === 'anon' ? 'active' : ''}`} onClick={() => setKeyType('anon')}>
              Anon Key (RLS gated)
            </button>
            <button className={`pill-btn ${keyType === 'service_role' ? 'active' : ''}`} onClick={() => setKeyType('service_role')}>
              Service Role Key (Local admin only)
            </button>
          </div>

          {keyType === 'service_role' && (
            <div className="system-banner danger text-xs">
              <ShieldAlert size={15} />
              <span>Use Service Role keys strictly on your own trusted local machine. Never deploy a service key publicly.</span>
            </div>
          )}

          <label className="row text-sm text-sec" style={{ cursor: 'pointer' }}>
            <input type="checkbox" checked={remember} onChange={(e) => setRemember(e.target.checked)} />
            Remember credentials in browser localStorage
          </label>

          {statusMsg && <div className="surface-sub text-sm">{statusMsg}</div>}

          <div className="row-wrap">
            <button className="btn btn-primary" onClick={() => void handleConnect()} disabled={connecting}>
              <Zap size={14} /> {connecting ? 'Connecting...' : 'Connect & Sync'}
            </button>
            {conn.mode === 'live' && (
              <>
                <button className="btn" onClick={() => void refreshFromSupabase()} disabled={isSyncing}>
                  <RefreshCw size={14} /> {isSyncing ? 'Syncing...' : 'Refresh All Tables'}
                </button>
                <button className="btn btn-danger" onClick={disconnectSupabase}>
                  <LogOut size={14} /> Disconnect
                </button>
              </>
            )}
          </div>
          {lastSyncedAt && <div className="text-xs text-muted mono">Last synced: {lastSyncedAt}</div>}
        </div>

        <div className="card col-lg">
          <div className="card-title">Sandbox &amp; Stress Testing Tools</div>
          <p className="text-sm text-sec">
            Experiment safely with notifications, bulk deletes, parser rules, and Realtime events before connecting your live database.
          </p>
          <div className="row-wrap">
            <button className="btn" onClick={() => seedStressTransactions(50)}>
              + Seed 50 Transactions
            </button>
            <button className="btn btn-danger" onClick={resetSandbox}>
              <RotateCcw size={14} /> Reset Sandbox Seed
            </button>
          </div>

          <div style={{ borderTop: '1px solid var(--border-subtle)', paddingTop: 12 }}>
            <div className="text-sm fw-700" style={{ marginBottom: 8 }}>Table Accessibility Matrix (21 tables)</div>
            <div className="row-wrap" style={{ gap: 6 }}>
              {TABLE_CATALOG.map((t) => {
                const st = conn.mode === 'sandbox' ? 'ok' : tableAccess[t.name] ?? 'unknown';
                return (
                  <span
                    key={t.name}
                    className={`chip mono ${st === 'ok' ? 'income' : st === 'missing' ? 'expense' : st === 'denied' ? 'warning' : ''}`}
                    title={`${t.name}: ${st}`}
                  >
                    {t.name}
                  </span>
                );
              })}
            </div>
            <div className="text-xs text-muted" style={{ marginTop: 8 }}>
              Green = readable · Amber = RLS denied (sign in or apply admin role) · Red = missing table (run <span className="mono">005_admin_dashboard.sql</span>).
            </div>
          </div>
        </div>
      </div>
    </div>
  );
};
