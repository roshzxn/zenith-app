import React, { useState } from 'react';
import { Bell, BellRing, Check, Pause, Play, Plus, Send, Sliders, Trash2 } from 'lucide-react';
import { useDashboard } from '../store/useDashboardStore';
import type { AppNotificationRow } from '../types/zuppi';
import { daysUntil, formatMoney, formatRelative } from '../utils/engines';

type NotifTab = 'composer' | 'bills' | 'rules' | 'history';

export const NotificationsView: React.FC = () => {
  const {
    db,
    settings,
    updateSettings,
    sendNotification,
    updateRow,
    deleteRow,
    insertRow,
    markBillPaid,
    updateRemoteConfig,
    pushToast,
  } = useDashboard();

  const [tab, setTab] = useState<NotifTab>('composer');
  const [title, setTitle] = useState('Zuppi Update & Budget Check');
  const [body, setBody] = useState('Review your January dining budget and check upcoming Auto-Pay mandates before Friday.');
  const [channel, setChannel] = useState<AppNotificationRow['channel']>('PUSH_ALERT');
  const [priority, setPriority] = useState<AppNotificationRow['priority']>('INFO');
  const [audience, setAudience] = useState<AppNotificationRow['target_audience']>('ALL_USERS');
  const [targetId, setTargetId] = useState('');
  const [targetVersion, setTargetVersion] = useState('2.9.0');
  const [deepLink, setDeepLink] = useState('zuppi://tab/2');
  const [voicePrompt, setVoicePrompt] = useState('Give me a quick reminder on my upcoming bills and budget status.');
  const [cooldown, setCooldown] = useState(20);
  const [fireDesktop, setFireDesktop] = useState(true);
  const [scheduleMode, setScheduleMode] = useState<'now' | 'later'>('now');
  const [scheduledFor, setScheduledFor] = useState('');

  // Quick new bill reminder state
  const [newBillTitle, setNewBillTitle] = useState('');
  const [newBillAmt, setNewBillAmt] = useState('499');
  const [newBillFreq, setNewBillFreq] = useState<'MONTHLY' | 'WEEKLY' | 'QUARTERLY' | 'YEARLY'>('MONTHLY');

  const handleDispatch = async () => {
    if (!title.trim() || !body.trim()) {
      pushToast('error', 'Title and body are required');
      return;
    }
    await sendNotification(
      {
        title: title.trim(),
        body: body.trim(),
        channel,
        priority,
        target_audience: audience,
        target_id: targetId || null,
        target_version: audience === 'VERSION_BELOW' ? targetVersion : null,
        deep_link: deepLink,
        voice_context_prompt: voicePrompt,
        status: scheduleMode === 'now' ? 'SENT' : 'SCHEDULED',
        scheduled_for: scheduleMode === 'later' && scheduledFor ? new Date(scheduledFor).toISOString() : null,
        expires_at: new Date(Date.now() + 14 * 86400_000).toISOString(),
        cooldown_hours: cooldown,
      },
      fireDesktop && scheduleMode === 'now'
    );
  };

  const handleAddBill = async () => {
    if (!newBillTitle.trim()) return;
    const due = new Date();
    due.setDate(due.getDate() + 2);
    await insertRow('auto_pay_reminders', {
      finance_scope: 'PERSONAL',
      family_id: null,
      user_id: db.profiles[0]?.id ?? null,
      title: newBillTitle.trim(),
      amount: Number(newBillAmt) || 0,
      category: 'Bills & Utilities',
      payment_method: settings.defaultPaymentMethod,
      frequency: newBillFreq,
      due_day_of_month: due.getDate(),
      next_due_date: due.toISOString(),
      is_auto_debit: true,
      reminder_days_before: 2,
      is_paused: false,
      last_paid_date: null,
      notes: 'Created via Command Center',
      is_deleted: false,
    });
    setNewBillTitle('');
  };

  const activeExpenses = db.transactions.filter((t) => !t.is_deleted && t.type === 'EXPENSE');
  const activeBudgets = db.budgets.filter((b) => !b.is_deleted);

  const budgetAlerts = activeBudgets.map((b) => {
    const isOverall = b.category_name.toLowerCase() === 'overall';
    const spent = activeExpenses
      .filter((t) => isOverall || t.category.toLowerCase() === b.category_name.toLowerCase())
      .reduce((s, t) => s + Number(t.amount), 0);
    const pct = b.monthly_limit > 0 ? Math.round((spent / b.monthly_limit) * 100) : 0;
    return { budget: b, spent, pct };
  });

  return (
    <div className="col-lg">
      <div className="page-hero">
        <div>
          <h1>Notifications &amp; Alert Engine</h1>
          <p className="page-hero-desc">
            Dispatch push banners, Home popups, Realtime broadcasts, and manage Auto-Pay reminders &amp; budget threshold alerts with live Android shade preview.
          </p>
        </div>
        <div className="tabs">
          <button className={`tab-btn ${tab === 'composer' ? 'active' : ''}`} onClick={() => setTab('composer')}>
            <Send size={13} /> Composer
          </button>
          <button className={`tab-btn ${tab === 'bills' ? 'active' : ''}`} onClick={() => setTab('bills')}>
            <BellRing size={13} /> Auto-Pay ({db.auto_pay_reminders.filter((r) => !r.is_deleted).length})
          </button>
          <button className={`tab-btn ${tab === 'rules' ? 'active' : ''}`} onClick={() => setTab('rules')}>
            <Sliders size={13} /> Threshold Rules
          </button>
          <button className={`tab-btn ${tab === 'history' ? 'active' : ''}`} onClick={() => setTab('history')}>
            <Bell size={13} /> Delivery Log ({db.app_notifications.length})
          </button>
        </div>
      </div>

      {tab === 'composer' && (
        <div className="grid-asym">
          <div className="card col-lg">
            <div className="card-header" style={{ marginBottom: 0 }}>
              <div>
                <div className="card-title">Broadcast &amp; Notifier Composer</div>
                <div className="card-subtitle">Queue into app_notifications, Family System Chat, or Realtime Broadcast</div>
              </div>
              <span className="chip accent">{channel}</span>
            </div>

            <div className="grid-2">
              <label className="field">
                <span className="field-label">Title</span>
                <input className="input" value={title} onChange={(e) => setTitle(e.target.value)} maxLength={160} />
              </label>
              <label className="field">
                <span className="field-label">Channel</span>
                <select className="select" value={channel} onChange={(e) => setChannel(e.target.value as AppNotificationRow['channel'])}>
                  <option value="PUSH_ALERT">Push Notification Shade</option>
                  <option value="IN_APP_BANNER">In-App Home Banner</option>
                  <option value="HOME_POPUP">Home Modal Popup</option>
                  <option value="REALTIME_BROADCAST">Realtime Broadcast Event</option>
                  <option value="FAMILY_SYSTEM_CHAT">Family System Chat Message</option>
                </select>
              </label>
            </div>

            <label className="field">
              <span className="field-label">Message Body</span>
              <textarea className="textarea" value={body} onChange={(e) => setBody(e.target.value)} maxLength={1000} />
            </label>

            <div className="grid-3">
              <label className="field">
                <span className="field-label">Priority</span>
                <select className="select" value={priority} onChange={(e) => setPriority(e.target.value as AppNotificationRow['priority'])}>
                  <option value="INFO">Info</option>
                  <option value="PROMO">Promo</option>
                  <option value="WARNING">Warning</option>
                  <option value="CRITICAL">Critical</option>
                </select>
              </label>
              <label className="field">
                <span className="field-label">Target Audience</span>
                <select className="select" value={audience} onChange={(e) => setAudience(e.target.value as AppNotificationRow['target_audience'])}>
                  <option value="ALL_USERS">All Users</option>
                  <option value="ACTIVE_FAMILIES">Active Families</option>
                  <option value="PERSONAL_ONLY">Personal Only</option>
                  <option value="VERSION_BELOW">App Version Below</option>
                  <option value="SINGLE_USER">Single User ID</option>
                  <option value="SINGLE_FAMILY">Single Family ID</option>
                </select>
              </label>
              <label className="field">
                <span className="field-label">Cooldown (hrs)</span>
                <input className="input tabular" type="number" min={1} max={168} value={cooldown} onChange={(e) => setCooldown(Number(e.target.value))} />
              </label>
            </div>

            {(audience === 'VERSION_BELOW' || audience === 'SINGLE_USER' || audience === 'SINGLE_FAMILY') && (
              <div className="grid-2">
                {audience === 'VERSION_BELOW' && (
                  <label className="field">
                    <span className="field-label">Target Version (&lt;)</span>
                    <input className="input mono" value={targetVersion} onChange={(e) => setTargetVersion(e.target.value)} />
                  </label>
                )}
                {(audience === 'SINGLE_USER' || audience === 'SINGLE_FAMILY') && (
                  <label className="field">
                    <span className="field-label">{audience === 'SINGLE_USER' ? 'User ID' : 'Family ID'}</span>
                    <select className="select mono" value={targetId} onChange={(e) => setTargetId(e.target.value)}>
                      <option value="">Select target...</option>
                      {audience === 'SINGLE_USER'
                        ? db.profiles.map((p) => <option key={p.id} value={p.id}>{p.full_name} ({p.id})</option>)
                        : db.families.map((f) => <option key={f.id} value={f.id}>{f.avatar_emoji} {f.name} ({f.id})</option>)}
                    </select>
                  </label>
                )}
              </div>
            )}

            <div className="grid-2">
              <label className="field">
                <span className="field-label">Tap Deep Link</span>
                <input className="input mono" value={deepLink} onChange={(e) => setDeepLink(e.target.value)} />
              </label>
              <label className="field">
                <span className="field-label">Dispatch Mode</span>
                <div className="row">
                  <button className={`pill-btn ${scheduleMode === 'now' ? 'active' : ''}`} onClick={() => setScheduleMode('now')}>Send Now</button>
                  <button className={`pill-btn ${scheduleMode === 'later' ? 'active' : ''}`} onClick={() => setScheduleMode('later')}>Schedule</button>
                </div>
              </label>
            </div>

            {scheduleMode === 'later' && (
              <label className="field">
                <span className="field-label">Scheduled Time</span>
                <input className="input" type="datetime-local" value={scheduledFor} onChange={(e) => setScheduledFor(e.target.value)} />
              </label>
            )}

            <label className="field">
              <span className="field-label">&ldquo;Ask Zuppi&rdquo; Voice Context Prompt</span>
              <input className="input" value={voicePrompt} onChange={(e) => setVoicePrompt(e.target.value)} />
              <span className="field-hint">Passed via EXTRA_VOICE_CONTEXT_PROMPT when user taps Ask Zuppi action</span>
            </label>

            <div className="row-between">
              <label className="row text-sm text-sec" style={{ cursor: 'pointer' }}>
                <input type="checkbox" checked={fireDesktop} onChange={(e) => setFireDesktop(e.target.checked)} />
                Also fire live Browser OS Notification preview
              </label>
              <button className="btn btn-primary" onClick={() => void handleDispatch()}>
                <Send size={14} /> {scheduleMode === 'now' ? 'Dispatch Notifier' : 'Schedule Notifier'}
              </button>
            </div>
          </div>

          <div className="card col-lg">
            <div>
              <div className="card-title">Live Android Shade Preview</div>
              <div className="card-subtitle">Channel: <span className="mono">zenith_bill_reminders</span></div>
            </div>
            <div className="android-shade-mock">
              <div className="row-between text-xs" style={{ color: '#9AA79B', paddingBottom: 10 }}>
                <span>09:41</span>
                <span>5G · 92%</span>
              </div>
              <div className="android-notif-card">
                <div className="android-notif-head">
                  <span style={{ width: 16, height: 16, borderRadius: 4, background: '#B6FF3B', display: 'inline-block' }} />
                  <strong style={{ color: '#B6FF3B' }}>Zuppi</strong>
                  <span>• {priority} • now</span>
                </div>
                <div className="android-notif-title">{title || 'Notification Title'}</div>
                <div className="android-notif-body">{body || 'Your message preview renders here.'}</div>
                <div className="android-notif-actions">
                  <span className="android-notif-btn">Open App</span>
                  <span className="android-notif-btn">Ask Zuppi</span>
                </div>
              </div>
              <div className="text-xs mono" style={{ color: '#7C8D7F', marginTop: 12 }}>
                Deep link: {deepLink}
              </div>
            </div>

            <div className="surface-sub col" style={{ gap: 6 }}>
              <div className="text-sm fw-700">Quick Templates</div>
              {[
                { label: 'Release v2.9.0 Notice', t: 'Zuppi v2.9.0 Available', b: 'New com.zuppi.app identity & permanent signing. Back up guest vault before updating.' },
                { label: 'Bill Due Today', t: 'JioFiber Bill • ₹1,178 (Due today)', b: 'Auto-debit via UPI mandate scheduled tonight.' },
                { label: 'Maintenance Alert', t: 'Scheduled Sync Maintenance', b: 'Cloud sync pauses for 10 minutes at 02:00 IST. Offline ledger keeps working.' },
              ].map((tpl) => (
                <button
                  key={tpl.label}
                  className="btn btn-sm"
                  style={{ justifyContent: 'flex-start' }}
                  onClick={() => {
                    setTitle(tpl.t);
                    setBody(tpl.b);
                  }}
                >
                  {tpl.label}
                </button>
              ))}
            </div>
          </div>
        </div>
      )}

      {tab === 'bills' && (
        <div className="col-lg">
          <div className="card">
            <div className="row-wrap" style={{ gap: 10 }}>
              <input className="input" style={{ flex: 2, minWidth: 180 }} placeholder="New bill title (e.g. ACT Broadband)" value={newBillTitle} onChange={(e) => setNewBillTitle(e.target.value)} />
              <input className="input tabular" style={{ flex: 1, minWidth: 110 }} type="number" placeholder="Amount" value={newBillAmt} onChange={(e) => setNewBillAmt(e.target.value)} />
              <select className="select" style={{ flex: 1, minWidth: 130 }} value={newBillFreq} onChange={(e) => setNewBillFreq(e.target.value as 'MONTHLY' | 'WEEKLY' | 'QUARTERLY' | 'YEARLY')}>
                <option value="MONTHLY">Monthly</option>
                <option value="WEEKLY">Weekly</option>
                <option value="QUARTERLY">Quarterly</option>
                <option value="YEARLY">Yearly</option>
              </select>
              <button className="btn btn-primary" onClick={() => void handleAddBill()}>
                <Plus size={14} /> Add Reminder
              </button>
            </div>
          </div>

          <div className="card">
            <div className="table-scroll">
              <table className="data-table">
                <thead>
                  <tr>
                    <th>Bill</th>
                    <th>Amount</th>
                    <th>Frequency</th>
                    <th>Due Window</th>
                    <th>Lead Days</th>
                    <th>Mode</th>
                    <th>Status</th>
                    <th style={{ textAlign: 'right' }}>Actions</th>
                  </tr>
                </thead>
                <tbody>
                  {db.auto_pay_reminders.filter((r) => !r.is_deleted).map((r) => {
                    const d = daysUntil(r.next_due_date);
                    return (
                      <tr key={r.id}>
                        <td className="fw-600">{r.title}</td>
                        <td className="tabular fw-700">{formatMoney(r.amount, settings.currencySymbol, settings.numberFormatStyle)}</td>
                        <td><span className="chip">{r.frequency}</span></td>
                        <td>
                          <span className={`chip ${d < 0 ? 'expense' : d <= r.reminder_days_before ? 'warning' : 'income'}`}>
                            {d < 0 ? `Overdue ${-d}d` : d === 0 ? 'Due Today' : `In ${d}d`}
                          </span>
                        </td>
                        <td className="tabular">{r.reminder_days_before}d before</td>
                        <td>{r.is_auto_debit ? 'Auto-Debit' : 'Manual Pay'}</td>
                        <td><span className={`chip ${r.is_paused ? '' : 'income'}`}>{r.is_paused ? 'Paused' : 'Active'}</span></td>
                        <td style={{ textAlign: 'right', whiteSpace: 'nowrap' }}>
                          <div className="row" style={{ justifyContent: 'flex-end', gap: 5 }}>
                            <button className="btn btn-sm btn-primary" onClick={() => void markBillPaid(r.id)}>
                              <Check size={12} /> Paid
                            </button>
                            <button
                              className="btn btn-sm"
                              onClick={() => void updateRow('auto_pay_reminders', r.id, { is_paused: !r.is_paused })}
                              title={r.is_paused ? 'Resume' : 'Pause'}
                            >
                              {r.is_paused ? <Play size={12} /> : <Pause size={12} />}
                            </button>
                            <button
                              className="btn btn-sm"
                              onClick={() =>
                                void sendNotification(
                                  {
                                    title: `${r.title} • ${formatMoney(r.amount, settings.currencySymbol, settings.numberFormatStyle)}`,
                                    body: `${r.is_auto_debit ? 'Auto-debit' : 'Manual pay'} via ${r.payment_method}`,
                                    channel: 'PUSH_ALERT',
                                    priority: d < 0 ? 'CRITICAL' : 'WARNING',
                                    target_audience: 'SINGLE_USER',
                                    target_id: r.user_id,
                                    target_version: null,
                                    deep_link: 'zuppi://tab/2',
                                    voice_context_prompt: `Check my budget before paying ${r.title}`,
                                    status: 'SENT',
                                    scheduled_for: null,
                                    expires_at: null,
                                    cooldown_hours: settings.alertCooldownHours,
                                  },
                                  true
                                )
                              }
                            >
                              Alert
                            </button>
                            <button className="btn btn-ghost btn-icon sm" onClick={() => void deleteRow('auto_pay_reminders', r.id, false)}>
                              <Trash2 size={13} className="text-expense" />
                            </button>
                          </div>
                        </td>
                      </tr>
                    );
                  })}
                </tbody>
              </table>
            </div>
          </div>
        </div>
      )}

      {tab === 'rules' && (
        <div className="grid-2">
          <div className="card col-lg">
            <div>
              <div className="card-title">Global Alert Engine Controls</div>
              <div className="card-subtitle">Mirrors ReminderAlertEngine.kt &amp; app_remote_config</div>
            </div>
            <div className="setting-row">
              <div className="setting-meta">
                <div className="setting-name">Master Notifications Enabled</div>
                <div className="setting-desc">is_notifications_enabled kill-switch across all bill &amp; budget channels</div>
              </div>
              <button
                className="switch"
                role="switch"
                aria-checked={settings.isNotificationsEnabled}
                onClick={() => updateSettings({ isNotificationsEnabled: !settings.isNotificationsEnabled })}
              />
            </div>
            <div className="field">
              <div className="field-label">
                <span>Budget Alert Threshold (%)</span>
                <span className="chip accent tabular">{settings.budgetAlertThresholdPct}%</span>
              </div>
              <input
                type="range"
                className="range-slider"
                min={50}
                max={100}
                value={settings.budgetAlertThresholdPct}
                onChange={(e) => updateSettings({ budgetAlertThresholdPct: Number(e.target.value) })}
              />
              <div className="row-between text-xs text-muted">
                <span>50% (Early warning)</span>
                <span>85% (Zuppi default)</span>
                <span>100% (Over cap only)</span>
              </div>
            </div>
            <div className="field">
              <div className="field-label">
                <span>Notification Cooldown Window (hours)</span>
                <span className="chip tabular">{settings.alertCooldownHours}h</span>
              </div>
              <input
                type="range"
                className="range-slider"
                min={1}
                max={72}
                value={settings.alertCooldownHours}
                onChange={(e) => updateSettings({ alertCooldownHours: Number(e.target.value) })}
              />
            </div>
            <button
              className="btn btn-primary"
              onClick={() => {
                void updateRemoteConfig('budget_alert_threshold_pct', settings.budgetAlertThresholdPct);
                void updateRemoteConfig('alert_cooldown_hours', settings.alertCooldownHours);
              }}
            >
              Publish Rules to Remote Config
            </button>
          </div>

          <div className="card col-lg">
            <div>
              <div className="card-title">Live Budget Threshold Evaluation</div>
              <div className="card-subtitle">Real-time scan of active budgets at {settings.budgetAlertThresholdPct}%</div>
            </div>
            <div className="col" style={{ gap: 10 }}>
              {budgetAlerts.map(({ budget, spent, pct }) => {
                const triggered = pct >= settings.budgetAlertThresholdPct;
                return (
                  <div key={budget.id} className="surface-sub col" style={{ gap: 6 }}>
                    <div className="row-between">
                      <span className="fw-700 text-sm">{budget.category_name}</span>
                      <span className={`chip ${pct >= 100 ? 'expense' : triggered ? 'warning' : 'income'}`}>{pct}% used</span>
                    </div>
                    <div className="progress-track">
                      <div className={`progress-fill ${pct >= 100 ? 'expense' : triggered ? 'warning' : 'income'}`} style={{ width: `${Math.min(100, pct)}%` }} />
                    </div>
                    <div className="row-between text-xs text-muted">
                      <span>{formatMoney(spent, settings.currencySymbol, settings.numberFormatStyle)} of {formatMoney(budget.monthly_limit, settings.currencySymbol, settings.numberFormatStyle)}</span>
                      {triggered && (
                        <button
                          className="btn btn-sm"
                          onClick={() =>
                            void sendNotification(
                              {
                                title: `${budget.category_name} Budget at ${pct}%`,
                                body: `Spent ${formatMoney(spent, settings.currencySymbol, settings.numberFormatStyle)} of ${formatMoney(budget.monthly_limit, settings.currencySymbol, settings.numberFormatStyle)}.`,
                                channel: 'PUSH_ALERT',
                                priority: pct >= 100 ? 'CRITICAL' : 'WARNING',
                                target_audience: 'SINGLE_USER',
                                target_id: budget.user_id,
                                target_version: null,
                                deep_link: 'zuppi://tab/2',
                                voice_context_prompt: `Give me tips for my ${budget.category_name} budget.`,
                                status: 'SENT',
                                scheduled_for: null,
                                expires_at: null,
                                cooldown_hours: settings.alertCooldownHours,
                              },
                              true
                            )
                          }
                        >
                          Fire Alert Now
                        </button>
                      )}
                    </div>
                  </div>
                );
              })}
            </div>
          </div>
        </div>
      )}

      {tab === 'history' && (
        <div className="card">
          <div className="table-scroll">
            <table className="data-table">
              <thead>
                <tr>
                  <th>Title</th>
                  <th>Channel</th>
                  <th>Priority</th>
                  <th>Audience</th>
                  <th>Status</th>
                  <th>Delivered / Opened</th>
                  <th>Time</th>
                  <th style={{ textAlign: 'right' }}>Actions</th>
                </tr>
              </thead>
              <tbody>
                {db.app_notifications.map((n) => (
                  <tr key={n.id}>
                    <td className="fw-600" title={n.body}>{n.title}</td>
                    <td><span className="chip mono">{n.channel}</span></td>
                    <td><span className={`chip ${n.priority === 'CRITICAL' ? 'expense' : n.priority === 'WARNING' ? 'warning' : 'info'}`}>{n.priority}</span></td>
                    <td className="mono text-xs">{n.target_audience}{n.target_version ? ` <${n.target_version}` : ''}</td>
                    <td><span className={`chip ${n.status === 'SENT' ? 'income' : n.status === 'SCHEDULED' ? 'warning' : ''}`}>{n.status}</span></td>
                    <td className="tabular">{n.delivered_count} / {n.opened_count}</td>
                    <td className="text-xs text-muted">{formatRelative(n.sent_at || n.scheduled_for || n.created_at)}</td>
                    <td style={{ textAlign: 'right' }}>
                      <button className="btn btn-ghost btn-icon sm" onClick={() => void deleteRow('app_notifications', n.id, true)}>
                        <Trash2 size={13} className="text-expense" />
                      </button>
                    </td>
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
