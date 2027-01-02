import React, { useEffect, useMemo, useState } from 'react';
import { Bell, Database, Moon, Palette, Search, ShieldCheck, Smartphone, Sparkles, Sun, Users, Zap } from 'lucide-react';
import { useDashboard } from '../store/useDashboardStore';
import type { NavSectionId } from '../types/zuppi';

interface CommandPaletteProps {
  open: boolean;
  onClose: () => void;
}

interface CmdItem {
  id: string;
  label: string;
  hint: string;
  icon: React.ReactNode;
  run: () => void;
}

export const CommandPalette: React.FC<CommandPaletteProps> = ({ open, onClose }) => {
  const { setActiveSection, updateSettings, settings, sendNotification, pushToast, resetSandbox } = useDashboard();
  const [query, setQuery] = useState('');

  useEffect(() => {
    if (!open) setQuery('');
  }, [open]);

  useEffect(() => {
    if (!open) return;
    const onKey = (e: KeyboardEvent) => {
      if (e.key === 'Escape') onClose();
    };
    window.addEventListener('keydown', onKey);
    return () => window.removeEventListener('keydown', onKey);
  }, [open, onClose]);

  const commands: CmdItem[] = useMemo(() => {
    const go = (s: NavSectionId, label: string, hint: string, icon: React.ReactNode): CmdItem => ({
      id: `nav-${s}`,
      label,
      hint,
      icon,
      run: () => {
        setActiveSection(s);
        onClose();
      },
    });
    return [
      go('overview', 'Go to Overview', 'Executive KPIs & Cash Flow', <Zap size={15} />),
      go('database', 'Open Database Studio', 'CRUD tables, SQL & RPC runner', <Database size={15} />),
      go('notifications', 'Open Notifications & Alerts', 'Broadcast composer & Auto-Pay rules', <Bell size={15} />),
      go('upi', 'Open UPI & SMS Policy Engine', '41 apps, WhatsApp mode & parser sandbox', <Smartphone size={15} />),
      go('families', 'Open Family Vaults & Realtime', 'Members, QR invites, chat & broadcasts', <Users size={15} />),
      go('ai', 'Open AI & Live Voice Controls', '35 tools, voice presets & Edge tester', <Sparkles size={15} />),
      go('controls', 'Open Advanced Controls & Flags', 'All app prefs, widgets & kill-switches', <ShieldCheck size={15} />),
      go('releases', 'Open Releases & Deep Links', 'GitHub updates & zuppi:// QR builder', <Palette size={15} />),
      go('insights', 'Open Audit Logs & Tools', 'Safe-to-Spend, Bill Split & exports', <Zap size={15} />),
      go('connection', 'Open Supabase Connection', 'Connect live project & diagnostics', <Database size={15} />),
      {
        id: 'theme-dark',
        label: 'Switch Theme: Carbon Dark',
        hint: 'Zuppi default moss-carbon',
        icon: <Moon size={15} />,
        run: () => {
          updateSettings({ themeMode: 'dark' });
          pushToast('info', 'Theme set to Carbon Dark');
          onClose();
        },
      },
      {
        id: 'theme-oled',
        label: 'Switch Theme: OLED Pure Black',
        hint: 'True #000000 background',
        icon: <Moon size={15} />,
        run: () => {
          updateSettings({ themeMode: 'oled' });
          pushToast('info', 'Theme set to OLED Black');
          onClose();
        },
      },
      {
        id: 'theme-light',
        label: 'Switch Theme: Fresh Porcelain Light',
        hint: 'High-contrast light mode',
        icon: <Sun size={15} />,
        run: () => {
          updateSettings({ themeMode: 'light' });
          pushToast('info', 'Theme set to Fresh Porcelain');
          onClose();
        },
      },
      {
        id: 'test-notif',
        label: 'Send Quick Test Alert',
        hint: 'Fires push notifier & browser notification',
        icon: <Bell size={15} />,
        run: () => {
          void sendNotification(
            {
              title: 'Zuppi Command Center Test',
              body: `Budget threshold (${settings.budgetAlertThresholdPct}%) alert pipeline is healthy.`,
              channel: 'PUSH_ALERT',
              priority: 'INFO',
              target_audience: 'ALL_USERS',
              target_id: null,
              target_version: null,
              deep_link: 'zuppi://tab/0',
              voice_context_prompt: 'Give me a quick spending briefing',
              status: 'SENT',
              scheduled_for: null,
              expires_at: null,
              cooldown_hours: 20,
            },
            true
          );
          onClose();
        },
      },
      {
        id: 'reset-sandbox',
        label: 'Reset Sandbox Seed Data',
        hint: 'Restore clean v2.9.0 demo dataset',
        icon: <Database size={15} />,
        run: () => {
          resetSandbox();
          onClose();
        },
      },
    ];
  }, [setActiveSection, updateSettings, sendNotification, settings.budgetAlertThresholdPct, pushToast, resetSandbox, onClose]);

  const filtered = useMemo(() => {
    const q = query.trim().toLowerCase();
    if (!q) return commands;
    return commands.filter((c) => c.label.toLowerCase().includes(q) || c.hint.toLowerCase().includes(q));
  }, [query, commands]);

  if (!open) return null;

  return (
    <div className="modal-backdrop" onMouseDown={onClose} style={{ alignItems: 'flex-start', paddingTop: '11vh' }}>
      <div className="modal-panel" onMouseDown={(e) => e.stopPropagation()} style={{ maxWidth: 560 }}>
        <div style={{ display: 'flex', alignItems: 'center', gap: 10, padding: '14px 18px', borderBottom: '1px solid var(--border-subtle)' }}>
          <Search size={16} className="text-muted" />
          <input
            autoFocus
            value={query}
            onChange={(e) => setQuery(e.target.value)}
            placeholder="Jump to module, toggle theme, send test alert..."
            style={{
              flex: 1,
              background: 'transparent',
              border: 'none',
              outline: 'none',
              fontSize: 14,
              color: 'var(--text-primary)',
            }}
          />
          <span className="cmd-kbd">ESC</span>
        </div>
        <div style={{ maxHeight: 360, overflowY: 'auto', padding: 8, display: 'flex', flexDirection: 'column', gap: 2 }}>
          {filtered.map((cmd) => (
            <button
              key={cmd.id}
              onClick={cmd.run}
              className="nav-item"
              style={{ padding: '10px 12px', justifyContent: 'space-between' }}
            >
              <span className="row" style={{ gap: 10 }}>
                <span className="text-accent">{cmd.icon}</span>
                <span className="fw-600" style={{ color: 'var(--text-primary)' }}>{cmd.label}</span>
              </span>
              <span className="text-xs text-muted">{cmd.hint}</span>
            </button>
          ))}
          {!filtered.length && <div className="empty-state">No matching commands found.</div>}
        </div>
      </div>
    </div>
  );
};
