import React, { useEffect, useState } from 'react';
import {
  Activity,
  Bell,
  Database,
  LayoutDashboard,
  Menu,
  Moon,
  PlugZap,
  Rocket,
  Search,
  ShieldAlert,
  SlidersHorizontal,
  Smartphone,
  Sparkles,
  Sun,
  Users,
  X,
} from 'lucide-react';
import { DashboardProvider, useDashboard } from './store/useDashboardStore';
import type { NavSectionId } from './types/zuppi';
import { ZuppiLogo } from './components/ZuppiLogo';
import { CommandPalette } from './components/CommandPalette';
import { OverviewView } from './views/OverviewView';
import { DatabaseView } from './views/DatabaseView';
import { NotificationsView } from './views/NotificationsView';
import { UpiPolicyView } from './views/UpiPolicyView';
import { FamiliesView } from './views/FamiliesView';
import { AiVoiceView } from './views/AiVoiceView';
import { ControlsView } from './views/ControlsView';
import { ReleasesView } from './views/ReleasesView';
import { InsightsView } from './views/InsightsView';
import { ConnectionView } from './views/ConnectionView';

const NAV_GROUPS: {
  label: string;
  items: { id: NavSectionId; label: string; icon: React.ReactNode }[];
}[] = [
  {
    label: 'Command',
    items: [
      { id: 'overview', label: 'Overview', icon: <LayoutDashboard size={16} /> },
      { id: 'database', label: 'Database Studio', icon: <Database size={16} /> },
      { id: 'notifications', label: 'Notifications & Alerts', icon: <Bell size={16} /> },
    ],
  },
  {
    label: 'App Engines',
    items: [
      { id: 'upi', label: 'UPI & SMS Policy', icon: <Smartphone size={16} /> },
      { id: 'families', label: 'Family Vaults & Chat', icon: <Users size={16} /> },
      { id: 'ai', label: 'AI & Live Voice', icon: <Sparkles size={16} /> },
    ],
  },
  {
    label: 'Operations',
    items: [
      { id: 'controls', label: 'Controls & Flags', icon: <SlidersHorizontal size={16} /> },
      { id: 'releases', label: 'Releases & Links', icon: <Rocket size={16} /> },
      { id: 'insights', label: 'Audit & Tools', icon: <Activity size={16} /> },
      { id: 'connection', label: 'Supabase Setup', icon: <PlugZap size={16} /> },
    ],
  },
];

const SECTION_META: Record<NavSectionId, { title: string; sub: string }> = {
  overview: { title: 'Overview', sub: 'com.zuppi.app · v2.9.0 Command Center' },
  database: { title: 'Database Studio', sub: '21 Supabase tables · CRUD, SQL & RPC' },
  notifications: { title: 'Notifications & Alert Engine', sub: 'Push broadcasts, Auto-Pay & thresholds' },
  upi: { title: 'UPI & SMS Policy Engine', sub: '41 curated apps · WhatsApp guard & parser' },
  families: { title: 'Family Vaults & Realtime', sub: 'Roles, QR invites, chat & broadcast bus' },
  ai: { title: 'AI, Live Voice & Edge Controls', sub: '35 Gemini Live tools · BYOK & Vision OCR' },
  controls: { title: 'Advanced Controls & Flags', sub: 'App prefs, kill-switches & Theme Studio' },
  releases: { title: 'Releases & Deep Links', sub: 'GitHub Releases · zuppi:// QR builder' },
  insights: { title: 'Audit Logs, Tools & Reports', sub: 'Safe-to-Spend, Bill Split & exports' },
  connection: { title: 'Supabase Connection', sub: 'Live project sync & diagnostics' },
};

const DashboardShell: React.FC = () => {
  const {
    activeSection,
    setActiveSection,
    db,
    conn,
    settings,
    updateSettings,
    pendingUpi,
    toasts,
    dismissToast,
    toggleFeatureFlag,
  } = useDashboard();

  const [mobileOpen, setMobileOpen] = useState(false);
  const [cmdOpen, setCmdOpen] = useState(false);

  useEffect(() => {
    const onKey = (e: KeyboardEvent) => {
      if ((e.metaKey || e.ctrlKey) && e.key.toLowerCase() === 'k') {
        e.preventDefault();
        setCmdOpen((prev) => !prev);
      }
    };
    window.addEventListener('keydown', onKey);
    return () => window.removeEventListener('keydown', onKey);
  }, []);

  const maintenanceOn = db.feature_flags.find((f) => f.flag_key === 'maintenance_mode')?.is_enabled;
  const readOnlyOn = db.feature_flags.find((f) => f.flag_key === 'read_only_ledger')?.is_enabled;

  const badgeFor = (id: NavSectionId): { val: number; tone: string } | null => {
    if (id === 'notifications') {
      const n = db.app_notifications.filter((x) => x.status === 'SCHEDULED').length;
      return n ? { val: n, tone: 'warn' } : null;
    }
    if (id === 'upi') return pendingUpi.length ? { val: pendingUpi.length, tone: 'accent' } : null;
    if (id === 'families') return { val: db.families.filter((f) => !f.is_deleted).length, tone: '' };
    return null;
  };

  const cycleTheme = () => {
    const next = settings.themeMode === 'dark' ? 'oled' : settings.themeMode === 'oled' ? 'light' : 'dark';
    updateSettings({ themeMode: next });
  };

  const renderView = () => {
    switch (activeSection) {
      case 'overview': return <OverviewView />;
      case 'database': return <DatabaseView />;
      case 'notifications': return <NotificationsView />;
      case 'upi': return <UpiPolicyView />;
      case 'families': return <FamiliesView />;
      case 'ai': return <AiVoiceView />;
      case 'controls': return <ControlsView />;
      case 'releases': return <ReleasesView />;
      case 'insights': return <InsightsView />;
      case 'connection': return <ConnectionView />;
    }
  };

  const meta = SECTION_META[activeSection];

  return (
    <div className="app-shell">
      <div className={`sidebar-scrim ${mobileOpen ? 'open' : ''}`} onClick={() => setMobileOpen(false)} />
      <aside className={`sidebar ${mobileOpen ? 'open' : ''}`}>
        <div className="sidebar-brand">
          <ZuppiLogo size={38} rounded={11} />
          <div className="sidebar-brand-text">
            <span className="sidebar-brand-title">Zuppi</span>
            <span className="sidebar-brand-sub">Command Center v2.9</span>
          </div>
          <button
            className="btn btn-ghost btn-icon sm mobile-menu-btn"
            style={{ marginLeft: 'auto' }}
            onClick={() => setMobileOpen(false)}
            aria-label="Close sidebar"
          >
            <X size={16} />
          </button>
        </div>

        <nav className="sidebar-nav" aria-label="Dashboard modules">
          {NAV_GROUPS.map((group) => (
            <React.Fragment key={group.label}>
              <div className="nav-group-label">{group.label}</div>
              {group.items.map((item) => {
                const badge = badgeFor(item.id);
                return (
                  <button
                    key={item.id}
                    id={`nav-${item.id}`}
                    className={`nav-item ${activeSection === item.id ? 'active' : ''}`}
                    onClick={() => {
                      setActiveSection(item.id);
                      setMobileOpen(false);
                    }}
                  >
                    {item.icon}
                    <span className="nav-item-label">{item.label}</span>
                    {badge && <span className={`nav-badge ${badge.tone}`}>{badge.val}</span>}
                  </button>
                );
              })}
            </React.Fragment>
          ))}
        </nav>

        <div className="sidebar-footer">
          <button className="conn-status-btn" onClick={() => setActiveSection('connection')}>
            <span className={`status-dot ${conn.mode === 'live' ? 'live' : 'sandbox'}`} />
            <div style={{ minWidth: 0, flex: 1 }}>
              <div className="text-xs fw-700 truncate">
                {conn.mode === 'live' ? 'Live Supabase' : 'Sandbox Mode'}
              </div>
              <div className="text-xs text-muted truncate">
                {conn.mode === 'live' ? conn.url.replace('https://', '') : 'Local persisted demo DB'}
              </div>
            </div>
          </button>
        </div>
      </aside>

      <div className="main-area">
        <header className="topbar">
          <div className="topbar-left">
            <button className="mobile-menu-btn" onClick={() => setMobileOpen(true)} aria-label="Open menu">
              <Menu size={18} />
            </button>
            <div className="topbar-title-wrap">
              <div className="topbar-title">{meta.title}</div>
              <div className="topbar-sub">{meta.sub}</div>
            </div>
          </div>

          <div className="topbar-actions">
            <button id="cmd-palette-trigger" className="cmd-trigger" onClick={() => setCmdOpen(true)}>
              <Search size={14} />
              <span className="cmd-label">Search or run command...</span>
              <span className="cmd-kbd">⌘K</span>
            </button>
            <button
              className="btn btn-icon"
              onClick={cycleTheme}
              title={`Theme: ${settings.themeMode} (click to cycle Dark / OLED / Light)`}
              aria-label="Cycle theme mode"
            >
              {settings.themeMode === 'light' ? <Sun size={16} /> : <Moon size={16} />}
            </button>
            <button
              className="btn btn-icon"
              onClick={() => setActiveSection('notifications')}
              title="Notifications & Alerts"
              aria-label="Open notifications"
            >
              <Bell size={16} />
            </button>
          </div>
        </header>

        <main className="page-content">
          {maintenanceOn && (
            <div className="system-banner danger">
              <div className="row">
                <ShieldAlert size={16} />
                <span><strong>Maintenance Mode Active:</strong> Cloud mutations kill-switch is turned ON across clients.</span>
              </div>
              <button className="btn btn-sm" onClick={() => void toggleFeatureFlag('maintenance_mode', false)}>Turn Off</button>
            </div>
          )}
          {readOnlyOn && !maintenanceOn && (
            <div className="system-banner">
              <div className="row">
                <ShieldAlert size={16} />
                <span><strong>Read-Only Ledger Active:</strong> Clients can inspect records while writes are paused.</span>
              </div>
              <button className="btn btn-sm" onClick={() => void toggleFeatureFlag('read_only_ledger', false)}>Turn Off</button>
            </div>
          )}

          {renderView()}
        </main>
      </div>

      <CommandPalette open={cmdOpen} onClose={() => setCmdOpen(false)} />

      {/* Toast Stack */}
      <div className="toast-stack" aria-live="polite">
        {toasts.map((t) => (
          <div key={t.id} className={`toast-item ${t.kind}`}>
            <div style={{ flex: 1, minWidth: 0 }}>
              <div className="fw-700">{t.title}</div>
              {t.detail && <div className="text-xs text-muted" style={{ marginTop: 2 }}>{t.detail}</div>}
            </div>
            <button className="btn btn-ghost btn-icon sm" onClick={() => dismissToast(t.id)} aria-label="Dismiss toast">
              <X size={13} />
            </button>
          </div>
        ))}
      </div>
    </div>
  );
};

export function App() {
  return (
    <DashboardProvider>
      <DashboardShell />
    </DashboardProvider>
  );
}

export default App;
