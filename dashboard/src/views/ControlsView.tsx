import React, { useState } from 'react';
import { Flag, LayoutGrid, Palette, Save, ShieldCheck } from 'lucide-react';
import { useDashboard } from '../store/useDashboardStore';
import { ACCENT_PRESETS, AVAILABLE_WIDGETS, PAYMENT_METHODS } from '../data/catalogs';
import type { AccentPreset, CardDensity, CurrencySymbol, FontPreset, MotionSpec, ThemeMode } from '../types/zuppi';

type CtrlTab = 'flags' | 'app' | 'appearance' | 'config';

export const ControlsView: React.FC = () => {
  const { db, settings, updateSettings, toggleFeatureFlag, updateFeatureFlag, updateRemoteConfig } = useDashboard();
  const [tab, setTab] = useState<CtrlTab>('flags');
  const [configDrafts, setConfigDrafts] = useState<Record<string, string>>({});

  const toggleWidget = (id: string) => {
    const has = settings.enabledWidgets.includes(id);
    const next = has ? settings.enabledWidgets.filter((w) => w !== id) : [...settings.enabledWidgets, id];
    updateSettings({ enabledWidgets: next });
  };

  return (
    <div className="col-lg">
      <div className="page-hero">
        <div>
          <h1>Advanced Controls &amp; Feature Flags</h1>
          <p className="page-hero-desc">
            Every app preference, privacy lock, Home widget, kill-switch flag, remote config key, and live Zuppi theme token.
          </p>
        </div>
        <div className="tabs">
          <button className={`tab-btn ${tab === 'flags' ? 'active' : ''}`} onClick={() => setTab('flags')}>
            <Flag size={13} /> Feature Flags
          </button>
          <button className={`tab-btn ${tab === 'app' ? 'active' : ''}`} onClick={() => setTab('app')}>
            <ShieldCheck size={13} /> Security &amp; Defaults
          </button>
          <button className={`tab-btn ${tab === 'appearance' ? 'active' : ''}`} onClick={() => setTab('appearance')}>
            <Palette size={13} /> Theme &amp; Widgets
          </button>
          <button className={`tab-btn ${tab === 'config' ? 'active' : ''}`} onClick={() => setTab('config')}>
            <LayoutGrid size={13} /> Remote Config
          </button>
        </div>
      </div>

      {tab === 'flags' && (
        <div className="grid-2">
          {db.feature_flags.map((flag) => {
            const isKillSwitch = flag.flag_key === 'maintenance_mode' || flag.flag_key === 'read_only_ledger';
            return (
              <div key={flag.flag_key} className="card col" style={{ gap: 10 }}>
                <div className="row-between">
                  <div style={{ minWidth: 0 }}>
                    <div className="row" style={{ gap: 6 }}>
                      <span className="fw-700">{flag.label}</span>
                      {isKillSwitch && <span className="chip expense">Kill-Switch</span>}
                    </div>
                    <div className="mono text-xs text-muted">{flag.flag_key} · min v{flag.min_app_version}</div>
                  </div>
                  <button
                    className="switch"
                    role="switch"
                    aria-checked={flag.is_enabled}
                    onClick={() => void toggleFeatureFlag(flag.flag_key, !flag.is_enabled)}
                  />
                </div>
                <p className="text-sm text-sec">{flag.description}</p>
                <div className="field">
                  <div className="field-label text-xs">
                    <span>Rollout Percentage</span>
                    <span className="mono fw-700 text-accent">{flag.rollout_pct}%</span>
                  </div>
                  <input
                    type="range"
                    className="range-slider"
                    min={0}
                    max={100}
                    value={flag.rollout_pct}
                    onChange={(e) => void updateFeatureFlag(flag.flag_key, { rollout_pct: Number(e.target.value) })}
                  />
                </div>
              </div>
            );
          })}
        </div>
      )}

      {tab === 'app' && (
        <div className="grid-2">
          <div className="card col-lg">
            <div className="card-title">Privacy, Lock &amp; Security Controls</div>
            <div className="setting-row">
              <div className="setting-meta">
                <div className="setting-name">Biometric / PIN App Lock</div>
                <div className="setting-desc">app_lock_enabled — require authentication on app resume</div>
              </div>
              <button className="switch" role="switch" aria-checked={settings.isAppLockEnabled} onClick={() => updateSettings({ isAppLockEnabled: !settings.isAppLockEnabled })} />
            </div>
            <div className="setting-row">
              <div className="setting-meta">
                <div className="setting-name">Mask Balances on Launch</div>
                <div className="setting-desc">mask_balances_on_launch — start with amounts obscured</div>
              </div>
              <button className="switch" role="switch" aria-checked={settings.maskBalancesOnLaunch} onClick={() => updateSettings({ maskBalancesOnLaunch: !settings.maskBalancesOnLaunch })} />
            </div>
            <div className="setting-row">
              <div className="setting-meta">
                <div className="setting-name">Hide Balances Right Now</div>
                <div className="setting-desc">is_balance_hidden — live preview masks KPI values across dashboard</div>
              </div>
              <button className="switch" role="switch" aria-checked={settings.isBalanceHidden} onClick={() => updateSettings({ isBalanceHidden: !settings.isBalanceHidden })} />
            </div>
            <div className="setting-row">
              <div className="setting-meta">
                <div className="setting-name">Screenshot &amp; Recents Block (FLAG_SECURE)</div>
                <div className="setting-desc">recents_privacy_enabled — blur screen in Android task switcher</div>
              </div>
              <button className="switch" role="switch" aria-checked={settings.recentsPrivacyEnabled} onClick={() => updateSettings({ recentsPrivacyEnabled: !settings.recentsPrivacyEnabled })} />
            </div>
            <div className="setting-row">
              <div className="setting-meta">
                <div className="setting-name">Haptic Feedback</div>
                <div className="setting-desc">is_haptics_enabled — tactile ticks on buttons, orb &amp; swipes</div>
              </div>
              <button className="switch" role="switch" aria-checked={settings.isHapticsEnabled} onClick={() => updateSettings({ isHapticsEnabled: !settings.isHapticsEnabled })} />
            </div>
          </div>

          <div className="card col-lg">
            <div className="card-title">Localization &amp; App Defaults</div>
            <div className="field">
              <span className="field-label">Currency Symbol</span>
              <div className="row-wrap">
                {(['₹', '$', '€', '£', '¥'] as CurrencySymbol[]).map((sym) => (
                  <button
                    key={sym}
                    className={`pill-btn ${settings.currencySymbol === sym ? 'active' : ''}`}
                    onClick={() => updateSettings({ currencySymbol: sym })}
                  >
                    {sym}
                  </button>
                ))}
              </div>
            </div>
            <div className="field">
              <span className="field-label">Number Format Style</span>
              <div className="row-wrap">
                <button className={`pill-btn ${settings.numberFormatStyle === 'INDIAN' ? 'active' : ''}`} onClick={() => updateSettings({ numberFormatStyle: 'INDIAN' })}>
                  Indian (1,25,000)
                </button>
                <button className={`pill-btn ${settings.numberFormatStyle === 'INTERNATIONAL' ? 'active' : ''}`} onClick={() => updateSettings({ numberFormatStyle: 'INTERNATIONAL' })}>
                  International (125,000)
                </button>
              </div>
            </div>
            <div className="grid-2">
              <label className="field">
                <span className="field-label">Default Payment Method</span>
                <select className="select" value={settings.defaultPaymentMethod} onChange={(e) => updateSettings({ defaultPaymentMethod: e.target.value })}>
                  {PAYMENT_METHODS.map((m) => <option key={m} value={m}>{m}</option>)}
                </select>
              </label>
              <label className="field">
                <span className="field-label">Default Start Tab</span>
                <select className="select" value={settings.defaultStartTab} onChange={(e) => updateSettings({ defaultStartTab: Number(e.target.value) })}>
                  <option value={0}>0 — Home</option>
                  <option value={1}>1 — Activity</option>
                  <option value={2}>2 — Budgets &amp; Goals</option>
                  <option value={3}>3 — Analytics</option>
                  <option value={4}>4 — Profile</option>
                </select>
              </label>
            </div>
            <label className="field">
              <span className="field-label">Default UPI App Package</span>
              <input className="input mono" value={settings.defaultUpiAppPackage} onChange={(e) => updateSettings({ defaultUpiAppPackage: e.target.value })} />
            </label>
          </div>
        </div>
      )}

      {tab === 'appearance' && (
        <div className="grid-2">
          <div className="card col-lg">
            <div>
              <div className="card-title">Live Theme &amp; Brand Studio</div>
              <div className="card-subtitle">Changes apply instantly across this dashboard &amp; mirror Theme.kt</div>
            </div>
            <div className="field">
              <span className="field-label">Theme Mode</span>
              <div className="row-wrap">
                {([['dark', 'Carbon Dark'], ['oled', 'OLED Black'], ['light', 'Fresh Porcelain']] as [ThemeMode, string][]).map(([id, lbl]) => (
                  <button key={id} className={`pill-btn ${settings.themeMode === id ? 'active' : ''}`} onClick={() => updateSettings({ themeMode: id })}>
                    {lbl}
                  </button>
                ))}
              </div>
            </div>
            <div className="field">
              <span className="field-label">Accent Preset</span>
              <div className="swatch-row">
                {ACCENT_PRESETS.map((a) => (
                  <button
                    key={a.id}
                    className={`swatch-btn ${settings.accentPreset === a.id ? 'active' : ''}`}
                    onClick={() => updateSettings({ accentPreset: a.id as AccentPreset })}
                  >
                    <span className="swatch-dot" style={{ background: a.color }} />
                    {a.label}
                  </button>
                ))}
              </div>
            </div>
            <div className="field">
              <span className="field-label">Font Preset</span>
              <div className="row-wrap">
                {([['ZENITH_SANS', 'Zuppi Sans'], ['TECHNICAL', 'Technical Mono'], ['EDITORIAL', 'Editorial Serif'], ['SYSTEM', 'System']] as [FontPreset, string][]).map(([id, lbl]) => (
                  <button key={id} className={`pill-btn ${settings.fontPreset === id ? 'active' : ''}`} onClick={() => updateSettings({ fontPreset: id })}>
                    {lbl}
                  </button>
                ))}
              </div>
            </div>
            <div className="grid-2">
              <div className="field">
                <span className="field-label">Motion Spec</span>
                <div className="row-wrap">
                  {(['FLUID', 'CRISP', 'REDUCED'] as MotionSpec[]).map((m) => (
                    <button key={m} className={`pill-btn text-xs ${settings.motionSpec === m ? 'active' : ''}`} onClick={() => updateSettings({ motionSpec: m })}>{m}</button>
                  ))}
                </div>
              </div>
              <div className="field">
                <span className="field-label">Card Density</span>
                <div className="row-wrap">
                  {(['COMFORTABLE', 'COMPACT'] as CardDensity[]).map((d) => (
                    <button key={d} className={`pill-btn text-xs ${settings.cardDensity === d ? 'active' : ''}`} onClick={() => updateSettings({ cardDensity: d })}>{d}</button>
                  ))}
                </div>
              </div>
            </div>
          </div>

          <div className="card col-lg">
            <div>
              <div className="card-title">Home Dashboard Widgets ({settings.enabledWidgets.length}/{AVAILABLE_WIDGETS.length})</div>
              <div className="card-subtitle">Toggle modular cards rendered inside the mobile Home screen</div>
            </div>
            <div className="col" style={{ gap: 8 }}>
              {AVAILABLE_WIDGETS.map((w) => {
                const on = settings.enabledWidgets.includes(w.id);
                return (
                  <div key={w.id} className="surface-sub row-between">
                    <div>
                      <div className="fw-600 text-sm">{w.label}</div>
                      <div className="text-xs text-muted">{w.desc}</div>
                    </div>
                    <button className="switch" role="switch" aria-checked={on} onClick={() => toggleWidget(w.id)} />
                  </div>
                );
              })}
            </div>
          </div>
        </div>
      )}

      {tab === 'config' && (
        <div className="card col-lg">
          <div>
            <div className="card-title">Remote Config Key/Value Store</div>
            <div className="card-subtitle">Mirrors public.app_remote_config (Migration 005)</div>
          </div>
          <div className="table-scroll">
            <table className="data-table">
              <thead>
                <tr>
                  <th>Key</th>
                  <th>Category</th>
                  <th>Description</th>
                  <th>JSON Value</th>
                  <th style={{ textAlign: 'right' }}>Save</th>
                </tr>
              </thead>
              <tbody>
                {db.app_remote_config.map((row) => {
                  const valStr = configDrafts[row.key] ?? JSON.stringify(row.value_json);
                  return (
                    <tr key={row.key}>
                      <td className="mono fw-700 text-xs text-accent">{row.key}</td>
                      <td><span className="chip">{row.category}</span></td>
                      <td className="text-xs text-muted">{row.description}</td>
                      <td>
                        <input
                          className="input mono text-xs"
                          style={{ minWidth: 160, padding: '5px 8px' }}
                          value={valStr}
                          onChange={(e) => setConfigDrafts((prev) => ({ ...prev, [row.key]: e.target.value }))}
                        />
                      </td>
                      <td style={{ textAlign: 'right' }}>
                        <button
                          className="btn btn-sm btn-primary"
                          onClick={() => {
                            try {
                              const parsed = JSON.parse(valStr);
                              void updateRemoteConfig(row.key, parsed);
                            } catch {
                              void updateRemoteConfig(row.key, valStr);
                            }
                          }}
                        >
                          <Save size={12} /> Save
                        </button>
                      </td>
                    </tr>
                  );
                })}
              </tbody>
            </table>
          </div>
        </div>
      )}
    </div>
  );
};
