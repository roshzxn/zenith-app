import React, { useMemo, useState } from 'react';
import { Mic, Play, ScanLine, Sparkles } from 'lucide-react';
import { useDashboard } from '../store/useDashboardStore';
import { LIVE_VOICE_TOOLS } from '../data/catalogs';

const VOICES = ['Zephyr', 'Kore', 'Puck', 'Aoede', 'Charon'] as const;

export const AiVoiceView: React.FC = () => {
  const { settings, updateSettings, updateRemoteConfig, conn, pushToast } = useDashboard();
  const [toolFilter, setToolFilter] = useState<string>('ALL');
  const [edgeStatus, setEdgeStatus] = useState<{ ok: boolean; status: string; latencyMs: number; body: string } | null>(null);

  const visibleTools = useMemo(
    () => LIVE_VOICE_TOOLS.filter((t) => toolFilter === 'ALL' || t.category === toolFilter),
    [toolFilter]
  );

  const toggleTool = (name: string) => {
    const has = settings.enabledLiveTools.includes(name);
    const next = has ? settings.enabledLiveTools.filter((t) => t !== name) : [...settings.enabledLiveTools, name];
    updateSettings({ enabledLiveTools: next });
  };

  const testEdgeFunction = async () => {
    const t0 = performance.now();
    if (conn.mode === 'live' && conn.url) {
      try {
        const res = await fetch(`${conn.url}/functions/v1/gemini-live-token`, {
          method: 'POST',
          headers: { Authorization: `Bearer ${conn.key}`, 'Content-Type': 'application/json' },
        });
        const txt = await res.text();
        setEdgeStatus({
          ok: res.ok,
          status: `HTTP ${res.status}`,
          latencyMs: Math.round(performance.now() - t0),
          body: txt.slice(0, 600),
        });
        pushToast(res.ok ? 'success' : 'warning', `Edge Function responded HTTP ${res.status}`);
        return;
      } catch (err) {
        setEdgeStatus({
          ok: false,
          status: 'NETWORK ERROR',
          latencyMs: Math.round(performance.now() - t0),
          body: err instanceof Error ? err.message : 'CORS or unreachable host',
        });
        return;
      }
    }

    setEdgeStatus({
      ok: true,
      status: '200 OK (SANDBOX)',
      latencyMs: 42,
      body: JSON.stringify(
        {
          token: 'auth_tokens/demo_ephemeral_single_use',
          model: settings.liveVoiceModel,
          voice: settings.liveVoiceName,
          uses: 1,
          expiresAt: new Date(Date.now() + settings.liveTokenTtlMinutes * 60_000).toISOString(),
          languagePolicy: 'English & Tanglish input -> English display/spoken output',
        },
        null,
        2
      ),
    });
    pushToast('success', 'Edge Function test simulated');
  };

  return (
    <div className="col-lg">
      <div className="page-hero">
        <div>
          <h1>AI, Live Voice &amp; Edge Controls</h1>
          <p className="page-hero-desc">
            Configure Zuppi Live Voice presets, all 35 ZenithLiveToolRegistry tools, Vision Bill Scanner rules, and test the gemini-live-token Edge Function.
          </p>
        </div>
        <button
          className="btn btn-primary"
          onClick={() => {
            void updateRemoteConfig('live_voice_default', settings.liveVoiceName);
            void updateRemoteConfig('live_voice_model', settings.liveVoiceModel);
          }}
        >
          <Sparkles size={14} /> Sync AI Config
        </button>
      </div>

      <div className="grid-2">
        <div className="card col-lg">
          <div className="row-between">
            <div>
              <div className="card-title">Gemini Live Voice Configuration</div>
              <div className="card-subtitle">English default with Tanglish input understanding (no Tamil script output)</div>
            </div>
            <Mic size={18} className="text-accent" />
          </div>

          <div className="field">
            <span className="field-label">Expressive Voice Preset</span>
            <div className="row-wrap">
              {VOICES.map((v) => (
                <button
                  key={v}
                  className={`pill-btn ${settings.liveVoiceName === v ? 'active' : ''}`}
                  onClick={() => updateSettings({ liveVoiceName: v })}
                >
                  {v}
                </button>
              ))}
            </div>
          </div>

          <div className="grid-2">
            <label className="field">
              <span className="field-label">Live Model</span>
              <select className="select mono" value={settings.liveVoiceModel} onChange={(e) => updateSettings({ liveVoiceModel: e.target.value })}>
                <option value="models/gemini-live-1">models/gemini-live-1</option>
                <option value="models/gemini-3.5-flash-lite">gemini-3.5-flash-lite (parser)</option>
              </select>
            </label>
            <label className="field">
              <span className="field-label">Ephemeral Token TTL (min)</span>
              <input className="input tabular" type="number" min={1} max={30} value={settings.liveTokenTtlMinutes} onChange={(e) => updateSettings({ liveTokenTtlMinutes: Number(e.target.value) })} />
            </label>
          </div>

          <div className="setting-row">
            <div className="setting-meta">
              <div className="setting-name">Word-by-Word Live Captions</div>
              <div className="setting-desc">Display streaming captions while Zuppi speaks</div>
            </div>
            <button className="switch" role="switch" aria-checked={settings.liveShowCaptions} onClick={() => updateSettings({ liveShowCaptions: !settings.liveShowCaptions })} />
          </div>
          <div className="setting-row">
            <div className="setting-meta">
              <div className="setting-name">BYOK Keystore Mode (Zero Bundled Keys)</div>
              <div className="setting-desc">Users supply their own Google AI Studio key encrypted via AES-256-GCM</div>
            </div>
            <button className="switch" role="switch" aria-checked={settings.liveByokEnabled} onClick={() => updateSettings({ liveByokEnabled: !settings.liveByokEnabled })} />
          </div>
        </div>

        <div className="card col-lg">
          <div className="row-between">
            <div>
              <div className="card-title">Edge Function &amp; Vision Scanner</div>
              <div className="card-subtitle mono">supabase/functions/gemini-live-token</div>
            </div>
            <button className="btn btn-sm btn-primary" onClick={() => void testEdgeFunction()}>
              <Play size={12} /> Test Endpoint
            </button>
          </div>
          {edgeStatus && (
            <div className="col">
              <div className="row-between">
                <span className={`chip ${edgeStatus.ok ? 'income' : 'expense'}`}>{edgeStatus.status}</span>
                <span className="mono text-xs text-muted">{edgeStatus.latencyMs} ms</span>
              </div>
              <pre className="code-box" style={{ maxHeight: 150 }}>{edgeStatus.body}</pre>
            </div>
          )}

          <div style={{ borderTop: '1px solid var(--border-subtle)', paddingTop: 10 }}>
            <div className="row" style={{ marginBottom: 6 }}>
              <ScanLine size={15} className="text-accent" />
              <span className="fw-700 text-sm">Vision Bill Scanner &amp; Barcode Controls</span>
            </div>
            <div className="setting-row">
              <div className="setting-meta">
                <div className="setting-name">Single-Entry Itemized Bill Mode</div>
                <div className="setting-desc">Save GST/utility/handwritten bills as 1 ledger row + receipt_items</div>
              </div>
              <button className="switch" role="switch" aria-checked={settings.visionItemizedSingleEntry} onClick={() => updateSettings({ visionItemizedSingleEntry: !settings.visionItemizedSingleEntry })} />
            </div>
            <div className="setting-row">
              <div className="setting-meta">
                <div className="setting-name">Multilingual Receipt Parsing</div>
                <div className="setting-desc">Understand English &amp; Tanglish bills, normalize stored output to English</div>
              </div>
              <button className="switch" role="switch" aria-checked={settings.visionTamilEnglishOcr} onClick={() => updateSettings({ visionTamilEnglishOcr: !settings.visionTamilEnglishOcr })} />
            </div>
            <div className="setting-row">
              <div className="setting-meta">
                <div className="setting-name">Barcode &amp; Price Tracker Sync</div>
                <div className="setting-desc">Link ML Kit scanned items to local Room price tracker sheet</div>
              </div>
              <button className="switch" role="switch" aria-checked={settings.barcodePriceSync} onClick={() => updateSettings({ barcodePriceSync: !settings.barcodePriceSync })} />
            </div>
          </div>
        </div>
      </div>

      {/* All 35 Live Voice Tools Registry */}
      <div className="card col-lg">
        <div className="row-between">
          <div>
            <div className="card-title">Live Voice Tool Registry ({settings.enabledLiveTools.length}/35 enabled)</div>
            <div className="card-subtitle">Every tool from ZenithLiveToolRegistry.kt</div>
          </div>
          <div className="row-wrap">
            {['ALL', 'QUERY', 'LEDGER', 'PLANNING', 'APP_CONTROL', 'FAMILY'].map((c) => (
              <button key={c} className={`pill-btn text-xs ${toolFilter === c ? 'active' : ''}`} onClick={() => setToolFilter(c)}>
                {c}
              </button>
            ))}
            <button className="btn btn-sm" onClick={() => updateSettings({ enabledLiveTools: LIVE_VOICE_TOOLS.map((t) => t.name) })}>Enable All</button>
            <button className="btn btn-sm" onClick={() => updateSettings({ enabledLiveTools: LIVE_VOICE_TOOLS.filter((t) => t.category === 'QUERY').map((t) => t.name) })}>Read-Only</button>
          </div>
        </div>

        <div className="grid-3">
          {visibleTools.map((tool) => {
            const on = settings.enabledLiveTools.includes(tool.name);
            return (
              <div key={tool.name} className="surface-sub row-between" style={{ gap: 10 }}>
                <div style={{ minWidth: 0 }}>
                  <div className="mono fw-700 text-xs truncate text-accent">{tool.name}</div>
                  <div className="text-xs text-muted" style={{ marginTop: 3 }}>{tool.description}</div>
                  <span className="chip" style={{ marginTop: 6 }}>{tool.category}</span>
                </div>
                <button className="switch" role="switch" aria-checked={on} onClick={() => toggleTool(tool.name)} />
              </div>
            );
          })}
        </div>
      </div>
    </div>
  );
};
