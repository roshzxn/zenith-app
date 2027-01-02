import React, { useState } from 'react';
import { Copy, ExternalLink, Link2, RefreshCw, Rocket } from 'lucide-react';
import { useDashboard } from '../store/useDashboardStore';
import { BUNDLED_RELEASES } from '../data/catalogs';
import { QrCodePreview } from '../components/ZuppiLogo';

interface ReleaseItem {
  tagName: string;
  title: string;
  publishedDate: string;
  isPrerelease: boolean;
  htmlUrl: string;
  apkSizeBytes: number;
  summaryBullets: string[];
}

export const ReleasesView: React.FC = () => {
  const { settings, updateSettings, updateRemoteConfig, sendNotification, pushToast } = useDashboard();
  const [releases, setReleases] = useState<ReleaseItem[]>(BUNDLED_RELEASES);
  const [loading, setLoading] = useState(false);

  // Deep link builder
  const [scheme, setScheme] = useState<'zuppi' | 'zenith'>('zuppi');
  const [route, setRoute] = useState<'tab/0' | 'tab/1' | 'tab/2' | 'tab/3' | 'tab/4' | 'join' | 'voice' | 'scan' | 'add'>('join');
  const [paramVal, setParamVal] = useState('FAM-ZUP94K');

  const deepLinkUrl =
    route === 'join'
      ? `${scheme}://join?code=${encodeURIComponent(paramVal || 'FAM-ZUP94K')}`
      : route === 'voice'
      ? `${scheme}://voice?prompt=${encodeURIComponent(paramVal || 'Check my budget')}`
      : `${scheme}://${route}`;

  const fetchLiveReleases = async () => {
    setLoading(true);
    try {
      const resp = await fetch('https://api.github.com/repos/roshzxn/zuppi-app/releases?per_page=10', {
        headers: { Accept: 'application/vnd.github+json' },
      });
      if (!resp.ok) throw new Error(`HTTP ${resp.status}`);
      const data = (await resp.json()) as Array<{
        tag_name: string;
        name: string;
        published_at: string;
        prerelease: boolean;
        html_url: string;
        body: string;
        assets?: Array<{ name: string; size: number }>;
      }>;
      if (data.length > 0) {
        const mapped: ReleaseItem[] = data.map((r) => {
          const apk = r.assets?.find((a) => a.name.endsWith('.apk'));
          return {
            tagName: r.tag_name,
            title: r.name || r.tag_name,
            publishedDate: (r.published_at || '').slice(0, 10),
            isPrerelease: r.prerelease,
            htmlUrl: r.html_url,
            apkSizeBytes: apk?.size ?? 0,
            summaryBullets: (r.body || '')
              .split('\n')
              .map((l) => l.trim().replace(/^[-*•]\s*/, '').replace(/\*\*/g, ''))
              .filter((l) => l && !l.startsWith('#'))
              .slice(0, 5),
          };
        });
        setReleases(mapped);
        pushToast('success', `Fetched ${mapped.length} live release(s) from GitHub`);
      }
    } catch {
      pushToast('warning', 'Using bundled changelog fallback', 'GitHub API unreachable or rate-limited.');
    } finally {
      setLoading(false);
    }
  };

  return (
    <div className="col-lg">
      <div className="page-hero">
        <div>
          <h1>Releases, Update Gate &amp; Deep Links</h1>
          <p className="page-hero-desc">
            Monitor GitHub Releases (roshzxn/zuppi-app), configure version enforcement rules, and generate scannable zuppi:// or legacy zenith:// deep links.
          </p>
        </div>
        <button className="btn btn-primary" onClick={() => void fetchLiveReleases()} disabled={loading}>
          <RefreshCw size={14} className={loading ? 'spin' : ''} /> {loading ? 'Checking...' : 'Check GitHub Releases'}
        </button>
      </div>

      <div className="grid-2">
        <div className="card col-lg">
          <div className="card-title">Update Policy Controls</div>
          <div className="grid-2">
            <label className="field">
              <span className="field-label">Min Supported Version</span>
              <input className="input mono" value={settings.minSupportedVersion} onChange={(e) => updateSettings({ minSupportedVersion: e.target.value })} />
            </label>
            <label className="field">
              <span className="field-label">Snooze Duration (hrs)</span>
              <input className="input tabular" type="number" min={1} max={168} value={settings.updateSnoozeHours} onChange={(e) => updateSettings({ updateSnoozeHours: Number(e.target.value) })} />
            </label>
          </div>
          <div className="setting-row">
            <div className="setting-meta">
              <div className="setting-name">Force Update Gate</div>
              <div className="setting-desc">Block older clients below minSupportedVersion until upgraded</div>
            </div>
            <button className="switch" role="switch" aria-checked={settings.forceUpdateGate} onClick={() => updateSettings({ forceUpdateGate: !settings.forceUpdateGate })} />
          </div>
          <div className="setting-row">
            <div className="setting-meta">
              <div className="setting-name">Include Pre-Releases</div>
              <div className="setting-desc">Surface beta/RC GitHub release builds to testers</div>
            </div>
            <button className="switch" role="switch" aria-checked={settings.includePrereleases} onClick={() => updateSettings({ includePrereleases: !settings.includePrereleases })} />
          </div>
          <button
            className="btn btn-primary"
            onClick={() => {
              void updateRemoteConfig('min_supported_version', settings.minSupportedVersion);
              void updateRemoteConfig('update_snooze_hours', settings.updateSnoozeHours);
            }}
          >
            <Rocket size={14} /> Save Update Gate to Remote Config
          </button>
        </div>

        <div className="card col-lg">
          <div className="row-between">
            <div>
              <div className="card-title">Deep Link &amp; QR Builder</div>
              <div className="card-subtitle">Supports com.zuppi.app primary &amp; legacy schemes</div>
            </div>
            <Link2 size={18} className="text-accent" />
          </div>
          <div className="row" style={{ gap: 18, alignItems: 'flex-start', flexWrap: 'wrap' }}>
            <QrCodePreview value={deepLinkUrl} size={136} />
            <div className="col" style={{ flex: 1, minWidth: 200 }}>
              <div className="row">
                <button className={`pill-btn ${scheme === 'zuppi' ? 'active' : ''}`} onClick={() => setScheme('zuppi')}>zuppi://</button>
                <button className={`pill-btn ${scheme === 'zenith' ? 'active' : ''}`} onClick={() => setScheme('zenith')}>zenith:// (legacy)</button>
              </div>
              <select className="select mono" value={route} onChange={(e) => setRoute(e.target.value as typeof route)}>
                <option value="join">join (Family QR Invite)</option>
                <option value="voice">voice (Open Zuppi Live Voice)</option>
                <option value="scan">scan (Vision Bill Scanner)</option>
                <option value="add">add (Quick Add Expense)</option>
                <option value="tab/0">tab/0 (Home)</option>
                <option value="tab/1">tab/1 (Activity)</option>
                <option value="tab/2">tab/2 (Budgets &amp; Goals)</option>
                <option value="tab/3">tab/3 (Analytics)</option>
                <option value="tab/4">tab/4 (Profile)</option>
              </select>
              {(route === 'join' || route === 'voice') && (
                <input
                  className="input mono"
                  value={paramVal}
                  onChange={(e) => setParamVal(e.target.value)}
                  placeholder={route === 'join' ? 'FAM-XXXXXX' : 'Voice prompt text'}
                />
              )}
              <div className="surface-sub row-between" style={{ padding: 8 }}>
                <span className="mono text-xs truncate">{deepLinkUrl}</span>
                <button
                  className="btn btn-sm"
                  onClick={() => {
                    void navigator.clipboard.writeText(deepLinkUrl);
                    pushToast('success', 'Copied deep link');
                  }}
                >
                  <Copy size={12} />
                </button>
              </div>
            </div>
          </div>
        </div>
      </div>

      {/* Release Timeline */}
      <div className="col">
        {releases.map((rel, i) => (
          <div key={rel.tagName} className="card col" style={{ gap: 10 }}>
            <div className="row-between">
              <div className="row-wrap">
                <span className={`chip ${i === 0 ? 'accent' : ''}`}>{rel.tagName}</span>
                <span className="fw-700" style={{ fontSize: 16 }}>{rel.title}</span>
                {rel.isPrerelease && <span className="chip warning">Pre-release</span>}
              </div>
              <div className="row">
                <span className="text-xs text-muted mono">{rel.publishedDate}</span>
                {rel.apkSizeBytes > 0 && <span className="chip mono">{(rel.apkSizeBytes / 1048576).toFixed(1)} MB</span>}
                <button
                  className="btn btn-sm"
                  onClick={() =>
                    void sendNotification({
                      title: `Zuppi ${rel.tagName} Available`,
                      body: rel.summaryBullets[0] || rel.title,
                      channel: 'HOME_POPUP',
                      priority: 'INFO',
                      target_audience: 'VERSION_BELOW',
                      target_id: null,
                      target_version: rel.tagName.replace(/^v/i, ''),
                      deep_link: 'zuppi://tab/4',
                      voice_context_prompt: `What is new in Zuppi ${rel.tagName}?`,
                      status: 'SENT',
                      scheduled_for: null,
                      expires_at: null,
                      cooldown_hours: settings.updateSnoozeHours,
                    })
                  }
                >
                  Broadcast Update
                </button>
                <a className="btn btn-sm" href={rel.htmlUrl} target="_blank" rel="noreferrer">
                  <ExternalLink size={12} /> GitHub
                </a>
              </div>
            </div>
            <ul style={{ margin: 0, paddingLeft: 18, color: 'var(--text-secondary)', fontSize: 13 }}>
              {rel.summaryBullets.map((b, idx) => (
                <li key={idx} style={{ marginBottom: 3 }}>{b}</li>
              ))}
            </ul>
          </div>
        ))}
      </div>
    </div>
  );
};
