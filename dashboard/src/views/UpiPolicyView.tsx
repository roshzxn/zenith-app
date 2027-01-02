import React, { useMemo, useState } from 'react';
import { Check, FlaskConical, ShieldCheck, Smartphone, X } from 'lucide-react';
import { useDashboard } from '../store/useDashboardStore';
import type { NotificationAppPolicyRow } from '../types/zuppi';
import { formatMoney, formatRelative, parseUpiNotification } from '../utils/engines';

type UpiTab = 'apps' | 'parser' | 'queue' | 'diagnostics';

const SAMPLES = [
  { label: 'GPay Debit', pkg: 'com.google.android.apps.nbu.paisa.user', messenger: false, text: 'Paid ₹645.00 to Swiggy (swiggy@icici) on 02-Jan-27. UPI Ref: 700294812034' },
  { label: 'HDFC SMS', pkg: 'com.snapwork.hdfc', messenger: false, text: 'Alert: Rs.1,840.00 debited from A/c XX4821 to VPA blinkit@paytm. UPI Ref 700399887766' },
  { label: 'Credit Salary', pkg: 'com.google.android.apps.messaging', messenger: false, text: 'INR 28,500.00 credited to A/c XX4821 from ACME Consulting. Ref 699112233445' },
  { label: 'OTP Trap', pkg: 'com.google.android.apps.messaging', messenger: false, text: 'Your OTP for HDFC Bank login is 884210. Do not share Rs.0 debit alert.' },
  { label: 'Promo Spam', pkg: 'com.phonepe.app', messenger: false, text: 'Get flat 50% off cashback up to ₹200 on your next recharge! Apply now.' },
  { label: 'WhatsApp Chat', pkg: 'com.whatsapp', messenger: true, text: 'Bro send me ₹500 tomorrow for movie ticket' },
  { label: 'WhatsApp Bank', pkg: 'com.whatsapp', messenger: true, text: 'HDFC Bank Alert: Rs.920.00 debited from A/c XX4821 to Zomato. UPI Ref 700887766554' },
];

export const UpiPolicyView: React.FC = () => {
  const {
    db,
    settings,
    updateSettings,
    updateRow,
    pendingUpi,
    approvePendingUpi,
    dismissPendingUpi,
    diagnostics,
    addDiagnostic,
    updateRemoteConfig,
    pushToast,
  } = useDashboard();

  const [tab, setTab] = useState<UpiTab>('apps');
  const [groupFilter, setGroupFilter] = useState<string>('ALL');
  const [search, setSearch] = useState('');

  // Parser sandbox
  const [sampleText, setSampleText] = useState(SAMPLES[0].text);
  const [sampleApp, setSampleApp] = useState(SAMPLES[0].pkg);
  const [isMessenger, setIsMessenger] = useState(false);

  const parsed = useMemo(
    () => parseUpiNotification(sampleText, settings.messengerFilterMode, isMessenger),
    [sampleText, settings.messengerFilterMode, isMessenger]
  );

  const apps = useMemo(() => {
    return db.notification_app_policies.filter((a) => {
      if (groupFilter !== 'ALL' && a.app_group !== groupFilter) return false;
      const q = search.trim().toLowerCase();
      if (!q) return true;
      return a.display_name.toLowerCase().includes(q) || a.package_name.toLowerCase().includes(q);
    });
  }, [db.notification_app_policies, groupFilter, search]);

  const enabledCount = db.notification_app_policies.filter((a) => a.is_enabled).length;

  const applyPreset = async (preset: 'ALL_UPI' | 'BANKS_SMS' | 'BLOCK_MESSENGERS' | 'RESET_DEFAULTS') => {
    for (const app of db.notification_app_policies) {
      let next = app.is_enabled;
      if (preset === 'ALL_UPI' && app.app_group === 'UPI_WALLET') next = true;
      if (preset === 'BANKS_SMS' && (app.app_group === 'BANK_CARD' || app.app_group === 'SMS')) next = true;
      if (preset === 'BLOCK_MESSENGERS' && app.app_group === 'MESSAGING') next = false;
      if (preset === 'RESET_DEFAULTS') next = app.app_group !== 'MESSAGING';
      if (next !== app.is_enabled) {
        await updateRow('notification_app_policies', app.package_name, { is_enabled: next });
      }
    }
    if (preset === 'BLOCK_MESSENGERS' || preset === 'RESET_DEFAULTS') {
      updateSettings({ messengerFilterMode: 'OFF' });
      void updateRemoteConfig('whatsapp_filter_mode', 'OFF');
    }
    pushToast('success', `Applied preset: ${preset}`);
  };

  const setMessengerMode = async (mode: 'OFF' | 'STRICT_BANK_ALERTS_ONLY' | 'ALL_FINANCIAL') => {
    updateSettings({ messengerFilterMode: mode });
    await updateRemoteConfig('whatsapp_filter_mode', mode);
    for (const pkg of ['com.whatsapp', 'com.whatsapp.w4b']) {
      await updateRow('notification_app_policies', pkg, {
        is_enabled: mode !== 'OFF',
        messenger_mode: mode,
      });
    }
  };

  const recordParseTest = () => {
    addDiagnostic({
      appName: db.notification_app_policies.find((a) => a.package_name === sampleApp)?.display_name ?? sampleApp,
      packageName: sampleApp,
      decision: parsed.accepted
        ? `Accepted ${parsed.type} ₹${parsed.amount} → ${parsed.merchant} (${parsed.category})`
        : parsed.reason,
      accepted: parsed.accepted,
    });
    pushToast(parsed.accepted ? 'success' : 'warning', parsed.accepted ? 'Parser Accepted Transaction' : 'Parser Blocked Notification', parsed.reason);
  };

  return (
    <div className="col-lg">
      <div className="page-hero">
        <div>
          <h1>UPI &amp; SMS Policy Engine</h1>
          <p className="page-hero-desc">
            Control all 41 curated UPI, Bank, SMS, and Messaging apps from NotificationAppPolicyStore.kt, test regex extraction live, and approve queued detections.
          </p>
        </div>
        <div className="tabs">
          <button className={`tab-btn ${tab === 'apps' ? 'active' : ''}`} onClick={() => setTab('apps')}>
            <Smartphone size={13} /> Apps ({enabledCount}/41)
          </button>
          <button className={`tab-btn ${tab === 'parser' ? 'active' : ''}`} onClick={() => setTab('parser')}>
            <FlaskConical size={13} /> Parser Sandbox
          </button>
          <button className={`tab-btn ${tab === 'queue' ? 'active' : ''}`} onClick={() => setTab('queue')}>
            <Check size={13} /> Pending Queue ({pendingUpi.length})
          </button>
          <button className={`tab-btn ${tab === 'diagnostics' ? 'active' : ''}`} onClick={() => setTab('diagnostics')}>
            <ShieldCheck size={13} /> Diagnostics ({diagnostics.length})
          </button>
        </div>
      </div>

      {/* Global UPI Control Bar */}
      <div className="card row-between" style={{ gap: 16 }}>
        <div className="row-wrap" style={{ gap: 18 }}>
          <label className="row text-sm fw-600" style={{ cursor: 'pointer' }}>
            <button
              className="switch"
              role="switch"
              aria-checked={settings.isUpiAutoDetectionEnabled}
              onClick={() => updateSettings({ isUpiAutoDetectionEnabled: !settings.isUpiAutoDetectionEnabled })}
            />
            Auto-Track UPI
          </label>
          <label className="row text-sm fw-600" style={{ cursor: 'pointer' }}>
            <button
              className="switch"
              role="switch"
              aria-checked={settings.isUpiInstantAutoSaveEnabled}
              onClick={() => updateSettings({ isUpiInstantAutoSaveEnabled: !settings.isUpiInstantAutoSaveEnabled })}
            />
            Instant Auto-Save
          </label>
        </div>
        <div className="row-wrap">
          <span className="text-xs text-muted fw-700">WhatsApp Mode:</span>
          {(['OFF', 'STRICT_BANK_ALERTS_ONLY', 'ALL_FINANCIAL'] as const).map((m) => (
            <button
              key={m}
              className={`pill-btn text-xs ${settings.messengerFilterMode === m ? 'active' : ''}`}
              onClick={() => void setMessengerMode(m)}
            >
              {m === 'OFF' ? 'Off' : m === 'STRICT_BANK_ALERTS_ONLY' ? 'Bank Alerts Only' : 'All Financial'}
            </button>
          ))}
        </div>
      </div>

      {tab === 'apps' && (
        <div className="card col-lg">
          <div className="row-between">
            <div className="row-wrap">
              {['ALL', 'UPI_WALLET', 'BANK_CARD', 'SMS', 'MESSAGING'].map((g) => (
                <button key={g} className={`pill-btn ${groupFilter === g ? 'active' : ''}`} onClick={() => setGroupFilter(g)}>
                  {g === 'ALL' ? 'All (41)' : g.replace('_', ' & ')}
                </button>
              ))}
            </div>
            <div className="row-wrap">
              <input className="input" style={{ width: 200 }} placeholder="Search app or package..." value={search} onChange={(e) => setSearch(e.target.value)} />
              <button className="btn btn-sm" onClick={() => void applyPreset('ALL_UPI')}>Enable All UPI</button>
              <button className="btn btn-sm" onClick={() => void applyPreset('BANKS_SMS')}>Banks &amp; SMS</button>
              <button className="btn btn-sm" onClick={() => void applyPreset('BLOCK_MESSENGERS')}>Block Messengers</button>
              <button className="btn btn-sm" onClick={() => void applyPreset('RESET_DEFAULTS')}>Reset</button>
            </div>
          </div>

          <div className="table-scroll" style={{ maxHeight: 540 }}>
            <table className="data-table">
              <thead>
                <tr>
                  <th>App</th>
                  <th>Package Name</th>
                  <th>Group</th>
                  <th>Parser Profile</th>
                  <th style={{ textAlign: 'right' }}>Allowed</th>
                </tr>
              </thead>
              <tbody>
                {apps.map((app) => (
                  <tr key={app.package_name}>
                    <td className="fw-600">{app.display_name}</td>
                    <td className="mono text-xs text-muted">{app.package_name}</td>
                    <td><span className="chip">{app.app_group}</span></td>
                    <td>
                      <select
                        className="select"
                        style={{ padding: '4px 8px', fontSize: 12, maxWidth: 190 }}
                        value={app.parser_profile}
                        onChange={(e) =>
                          void updateRow('notification_app_policies', app.package_name, {
                            parser_profile: e.target.value as NotificationAppPolicyRow['parser_profile'],
                          })
                        }
                      >
                        <option value="PAYMENT_APP">UPI / Payment App</option>
                        <option value="BANK_OR_SMS">Bank / SMS Alert</option>
                        <option value="MESSENGER_STRICT">Strict Bank Alert</option>
                      </select>
                    </td>
                    <td style={{ textAlign: 'right' }}>
                      <button
                        className="switch"
                        role="switch"
                        aria-checked={app.is_enabled}
                        onClick={() =>
                          void updateRow('notification_app_policies', app.package_name, { is_enabled: !app.is_enabled })
                        }
                      />
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        </div>
      )}

      {tab === 'parser' && (
        <div className="grid-2">
          <div className="card col-lg">
            <div>
              <div className="card-title">Live Notification Parser Sandbox</div>
              <div className="card-subtitle">Test OTP filtering, WhatsApp guard, UTR/VPA detection, and merchant cleanup</div>
            </div>
            <div className="row-wrap">
              {SAMPLES.map((s) => (
                <button
                  key={s.label}
                  className="pill-btn"
                  onClick={() => {
                    setSampleText(s.text);
                    setSampleApp(s.pkg);
                    setIsMessenger(s.messenger);
                  }}
                >
                  {s.label}
                </button>
              ))}
            </div>
            <label className="field">
              <span className="field-label">Raw Notification Payload</span>
              <textarea className="textarea mono" value={sampleText} onChange={(e) => setSampleText(e.target.value)} />
            </label>
            <div className="row-between">
              <label className="row text-sm" style={{ cursor: 'pointer' }}>
                <input type="checkbox" checked={isMessenger} onChange={(e) => setIsMessenger(e.target.checked)} />
                Treat source as Messenger (WhatsApp / Telegram)
              </label>
              <button className="btn btn-primary" onClick={recordParseTest}>
                Run &amp; Log Diagnostic
              </button>
            </div>
          </div>

          <div className="card col-lg">
            <div className="row-between">
              <div className="card-title">Extraction Result</div>
              <span className={`chip ${parsed.accepted ? 'income' : 'expense'}`}>
                {parsed.accepted ? `ACCEPTED · ${Math.round(parsed.confidence * 100)}% conf` : 'BLOCKED'}
              </span>
            </div>
            <div className="surface-sub text-sm">{parsed.reason}</div>
            <div className="grid-2">
              <div className="surface-sub">
                <div className="text-xs text-muted">Amount</div>
                <div className="tabular fw-700" style={{ fontSize: 18 }}>
                  {parsed.amount ? formatMoney(parsed.amount, settings.currencySymbol, settings.numberFormatStyle, 2) : '—'}
                </div>
              </div>
              <div className="surface-sub">
                <div className="text-xs text-muted">Type</div>
                <div className={`fw-700 ${parsed.type === 'INCOME' ? 'text-income' : 'text-expense'}`}>{parsed.type}</div>
              </div>
              <div className="surface-sub">
                <div className="text-xs text-muted">Cleaned Merchant</div>
                <div className="fw-600">{parsed.merchant || '—'}</div>
              </div>
              <div className="surface-sub">
                <div className="text-xs text-muted">Auto Category</div>
                <div className="fw-600">{parsed.category}</div>
              </div>
              <div className="surface-sub">
                <div className="text-xs text-muted">UPI VPA</div>
                <div className="mono text-xs">{parsed.upiId || '—'}</div>
              </div>
              <div className="surface-sub">
                <div className="text-xs text-muted">UTR / Ref ID</div>
                <div className="mono text-xs">{parsed.utr || '—'}</div>
              </div>
            </div>
          </div>
        </div>
      )}

      {tab === 'queue' && (
        <div className="card col-lg">
          <div>
            <div className="card-title">Pending UPI Approval Queue</div>
            <div className="card-subtitle">Mirrors PendingUpiDetectionStore.kt awaiting user confirmation</div>
          </div>
          {pendingUpi.length === 0 ? (
            <div className="empty-state">Queue is clear — no pending UPI detections.</div>
          ) : (
            <div className="col" style={{ gap: 10 }}>
              {pendingUpi.map((p) => (
                <div key={p.id} className="surface-sub row-between" style={{ gap: 14 }}>
                  <div style={{ minWidth: 0, flex: 1 }}>
                    <div className="row" style={{ gap: 8 }}>
                      <span className="fw-700">{p.merchant}</span>
                      <span className="chip accent">{p.sourceApp}</span>
                      <span className="chip">{p.category}</span>
                      <span className="chip income">{Math.round(p.confidence * 100)}%</span>
                    </div>
                    <div className="text-xs mono text-muted" style={{ marginTop: 4 }}>{p.rawText}</div>
                    <div className="text-xs text-muted" style={{ marginTop: 2 }}>UTR: {p.utr} · VPA: {p.upiId} · {formatRelative(p.detectedAt)}</div>
                  </div>
                  <div className="row" style={{ gap: 6 }}>
                    <span className="tabular fw-700" style={{ fontSize: 16 }}>
                      {formatMoney(p.amount, settings.currencySymbol, settings.numberFormatStyle)}
                    </span>
                    <button className="btn btn-sm btn-primary" onClick={() => void approvePendingUpi(p.id)}>
                      <Check size={13} /> Save
                    </button>
                    <button className="btn btn-sm" onClick={() => dismissPendingUpi(p.id)}>
                      <X size={13} /> Dismiss
                    </button>
                  </div>
                </div>
              ))}
            </div>
          )}
        </div>
      )}

      {tab === 'diagnostics' && (
        <div className="card">
          <div className="table-scroll">
            <table className="data-table">
              <thead>
                <tr>
                  <th>Time</th>
                  <th>App</th>
                  <th>Decision</th>
                  <th>Status</th>
                </tr>
              </thead>
              <tbody>
                {diagnostics.map((d) => (
                  <tr key={d.id}>
                    <td className="text-xs text-muted">{formatRelative(d.timestamp)}</td>
                    <td className="fw-600">{d.appName}</td>
                    <td className="text-sm">{d.decision}</td>
                    <td><span className={`chip ${d.accepted ? 'income' : 'expense'}`}>{d.accepted ? 'ACCEPTED' : 'BLOCKED'}</span></td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        </div>
      )}
    </div>
  );
};
