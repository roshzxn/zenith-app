import React, { useMemo, useState } from 'react';
import { Copy, MessageSquare, QrCode, Radio, Send, Trash2, Users } from 'lucide-react';
import { useDashboard } from '../store/useDashboardStore';
import { REALTIME_EVENTS } from '../data/catalogs';
import { QrCodePreview } from '../components/ZuppiLogo';
import { RadialBudgetGauge } from '../components/Charts';
import { formatMoney, formatRelative, generateId, generateInviteCode } from '../utils/engines';

type FamTab = 'vaults' | 'invites' | 'chat' | 'realtime';

export const FamiliesView: React.FC = () => {
  const {
    db,
    settings,
    insertRow,
    updateRow,
    deleteRow,
    realtimeEvents,
    broadcastRealtime,
    pushToast,
  } = useDashboard();

  const [tab, setTab] = useState<FamTab>('vaults');
  const activeFamilies = db.families.filter((f) => !f.is_deleted);
  const [selectedFamilyId, setSelectedFamilyId] = useState<string>(activeFamilies[0]?.id ?? '');

  // Invite creator
  const [invRole, setInvRole] = useState<'MEMBER' | 'ADMIN'>('MEMBER');
  const [invMaxUses, setInvMaxUses] = useState(5);
  const [invHours, setInvHours] = useState(168);

  // Chat composer
  const [chatMsg, setChatMsg] = useState('');
  const [chatType, setChatType] = useState<'SYSTEM' | 'TEXT'>('SYSTEM');

  const selectedFamily = activeFamilies.find((f) => f.id === selectedFamilyId) ?? activeFamilies[0];
  const members = useMemo(
    () => db.family_members.filter((m) => m.family_id === selectedFamily?.id),
    [db.family_members, selectedFamily?.id]
  );
  const famTx = useMemo(
    () => db.family_transactions.filter((t) => t.family_id === selectedFamily?.id && !t.is_deleted),
    [db.family_transactions, selectedFamily?.id]
  );
  const famInvites = useMemo(
    () => db.family_invitations.filter((i) => i.family_id === selectedFamily?.id),
    [db.family_invitations, selectedFamily?.id]
  );
  const famMsgs = useMemo(
    () => db.family_messages.filter((m) => m.family_id === selectedFamily?.id && !m.is_deleted),
    [db.family_messages, selectedFamily?.id]
  );

  const famSpent = famTx.filter((t) => t.transaction_type === 'EXPENSE').reduce((s, t) => s + Number(t.amount), 0);
  const famPct = selectedFamily && selectedFamily.monthly_budget_limit > 0
    ? (famSpent / selectedFamily.monthly_budget_limit) * 100
    : 0;

  const createInvite = async () => {
    if (!selectedFamily) return;
    const code = generateInviteCode();
    const token = `${generateId('tok')}`;
    await insertRow('family_invitations', {
      family_id: selectedFamily.id,
      invited_email: '',
      invite_code: code,
      invite_token: token,
      role: invRole,
      status: 'PENDING',
      max_uses: invMaxUses,
      uses_count: 0,
      invited_by: selectedFamily.owner_id,
      accepted_by: null,
      expires_at: new Date(Date.now() + invHours * 3600_000).toISOString(),
    });
    pushToast('success', `Generated invite ${code}`, `Max ${invMaxUses} uses · ${invHours}h expiry`);
  };

  const sendChat = async () => {
    if (!selectedFamily || !chatMsg.trim()) return;
    const id = generateId('msg');
    await insertRow('family_messages', {
      id,
      family_id: selectedFamily.id,
      sender_user_id: null,
      sender_name: chatType === 'SYSTEM' ? 'Zuppi Admin' : 'Rosh',
      sender_avatar: chatType === 'SYSTEM' ? '⚡' : '👑',
      message_type: chatType,
      body: chatMsg.trim(),
      related_transaction_id: null,
      client_msg_id: generateId('cmsg'),
      is_deleted: false,
    });
    await broadcastRealtime(`family:${selectedFamily.id}`, 'message.created', id);
    setChatMsg('');
  };

  return (
    <div className="col-lg">
      <div className="page-hero">
        <div>
          <h1>Family Vaults &amp; Realtime</h1>
          <p className="page-hero-desc">
            Manage shared vaults, member role permissions, multi-use zuppi://join QR invites, family group chat moderation, and private Realtime broadcast channels.
          </p>
        </div>
        <div className="tabs">
          <button className={`tab-btn ${tab === 'vaults' ? 'active' : ''}`} onClick={() => setTab('vaults')}>
            <Users size={13} /> Vaults &amp; Roles
          </button>
          <button className={`tab-btn ${tab === 'invites' ? 'active' : ''}`} onClick={() => setTab('invites')}>
            <QrCode size={13} /> QR Invites
          </button>
          <button className={`tab-btn ${tab === 'chat' ? 'active' : ''}`} onClick={() => setTab('chat')}>
            <MessageSquare size={13} /> Chat ({famMsgs.length})
          </button>
          <button className={`tab-btn ${tab === 'realtime' ? 'active' : ''}`} onClick={() => setTab('realtime')}>
            <Radio size={13} /> Realtime ({realtimeEvents.length})
          </button>
        </div>
      </div>

      {/* Vault Selector Strip */}
      <div className="row-wrap">
        {activeFamilies.map((f) => (
          <button
            key={f.id}
            className={`pill-btn ${selectedFamily?.id === f.id ? 'active' : ''}`}
            onClick={() => setSelectedFamilyId(f.id)}
            style={{ padding: '8px 14px' }}
          >
            <span>{f.avatar_emoji}</span>
            <span>{f.name}</span>
            <span className="nav-badge">{db.family_members.filter((m) => m.family_id === f.id && m.is_active).length}</span>
          </button>
        ))}
      </div>

      {selectedFamily && tab === 'vaults' && (
        <div className="grid-asym">
          <div className="card col-lg">
            <div className="row-between">
              <div>
                <h2 style={{ fontSize: 20 }}>{selectedFamily.avatar_emoji} {selectedFamily.name}</h2>
                <p className="text-sm text-muted">{selectedFamily.family_label} · {selectedFamily.description}</p>
              </div>
              <span className="chip mono">{selectedFamily.id}</span>
            </div>

            <div className="table-scroll">
              <table className="data-table">
                <thead>
                  <tr>
                    <th>Member</th>
                    <th>Label</th>
                    <th>Role</th>
                    <th>Status</th>
                    <th style={{ textAlign: 'right' }}>Actions</th>
                  </tr>
                </thead>
                <tbody>
                  {members.map((m) => (
                    <tr key={m.id}>
                      <td className="fw-600">{m.avatar_emoji} {m.display_name}</td>
                      <td className="text-muted text-xs">{m.member_label || '—'}</td>
                      <td>
                        {m.role === 'OWNER' ? (
                          <span className="chip accent">OWNER</span>
                        ) : (
                          <select
                            className="select"
                            style={{ padding: '4px 8px', fontSize: 12, width: 110 }}
                            value={m.role}
                            onChange={(e) => {
                              void updateRow('family_members', m.id, { role: e.target.value });
                              void broadcastRealtime(`family:${selectedFamily.id}`, 'member.joined', m.id);
                            }}
                          >
                            <option value="ADMIN">ADMIN</option>
                            <option value="MEMBER">MEMBER</option>
                          </select>
                        )}
                      </td>
                      <td><span className={`chip ${m.is_active ? 'income' : 'expense'}`}>{m.status}</span></td>
                      <td style={{ textAlign: 'right' }}>
                        {m.role !== 'OWNER' && m.is_active && (
                          <button
                            className="btn btn-sm btn-danger"
                            onClick={() => {
                              void updateRow('family_members', m.id, { status: 'REMOVED', is_active: false });
                              void broadcastRealtime(`family:${selectedFamily.id}`, 'member.removed', m.id);
                            }}
                          >
                            Remove
                          </button>
                        )}
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          </div>

          <div className="card col-lg">
            <div className="card-title">Monthly Vault Budget</div>
            <div className="row" style={{ gap: 16 }}>
              <RadialBudgetGauge percent={famPct} size={112} label="spent" />
              <div className="col" style={{ gap: 5 }}>
                <div className="tabular fw-700" style={{ fontSize: 20 }}>
                  {formatMoney(famSpent, settings.currencySymbol, settings.numberFormatStyle)}
                </div>
                <div className="text-xs text-muted">
                  of {formatMoney(selectedFamily.monthly_budget_limit, settings.currencySymbol, settings.numberFormatStyle)} monthly cap
                </div>
                <div className="text-xs text-muted">{famTx.length} active family entries</div>
              </div>
            </div>
            <label className="field">
              <span className="field-label">Update Monthly Limit ({settings.currencySymbol})</span>
              <div className="row">
                <input
                  className="input tabular"
                  type="number"
                  value={selectedFamily.monthly_budget_limit}
                  onChange={(e) => void updateRow('families', selectedFamily.id, { monthly_budget_limit: Number(e.target.value) })}
                />
              </div>
            </label>
          </div>
        </div>
      )}

      {selectedFamily && tab === 'invites' && (
        <div className="grid-2">
          <div className="card col-lg">
            <div>
              <div className="card-title">Generate Multi-Use QR Invite</div>
              <div className="card-subtitle">Creates a real zuppi://join deep link compatible with Android scanner</div>
            </div>
            <div className="grid-3">
              <label className="field">
                <span className="field-label">Role</span>
                <select className="select" value={invRole} onChange={(e) => setInvRole(e.target.value as 'MEMBER' | 'ADMIN')}>
                  <option value="MEMBER">MEMBER</option>
                  <option value="ADMIN">ADMIN</option>
                </select>
              </label>
              <label className="field">
                <span className="field-label">Max Uses</span>
                <input className="input tabular" type="number" min={1} max={25} value={invMaxUses} onChange={(e) => setInvMaxUses(Number(e.target.value))} />
              </label>
              <label className="field">
                <span className="field-label">Expires (hrs)</span>
                <input className="input tabular" type="number" min={1} max={720} value={invHours} onChange={(e) => setInvHours(Number(e.target.value))} />
              </label>
            </div>
            <button className="btn btn-primary" onClick={() => void createInvite()}>
              <QrCode size={14} /> Create Family Invitation
            </button>
            <div className="col" style={{ gap: 8 }}>
              {famInvites.map((inv) => (
                <div key={inv.id} className="surface-sub row-between">
                  <div>
                    <div className="mono fw-700 text-accent">{inv.invite_code}</div>
                    <div className="text-xs text-muted">
                      {inv.role} · Uses {inv.uses_count}/{inv.max_uses} · <span className={`chip ${inv.status === 'PENDING' ? 'income' : 'expense'}`}>{inv.status}</span>
                    </div>
                  </div>
                  <div className="row">
                    <button
                      className="btn btn-sm"
                      onClick={() => {
                        void navigator.clipboard.writeText(`zuppi://join?code=${inv.invite_code}`);
                        pushToast('success', 'Copied zuppi://join link');
                      }}
                    >
                      <Copy size={12} /> Copy
                    </button>
                    {inv.status === 'PENDING' && (
                      <button className="btn btn-sm btn-danger" onClick={() => void updateRow('family_invitations', inv.id, { status: 'REVOKED' })}>
                        Revoke
                      </button>
                    )}
                  </div>
                </div>
              ))}
            </div>
          </div>

          <div className="card col-lg" style={{ alignItems: 'center', textAlign: 'center' }}>
            <div>
              <div className="card-title">Active QR Preview</div>
              <div className="card-subtitle">Scan with Zuppi v2.9.0+ camera or gallery reader</div>
            </div>
            {famInvites[0] ? (
              <>
                <QrCodePreview value={`zuppi://join?code=${famInvites[0].invite_code}`} size={190} />
                <div className="mono text-sm fw-700 text-accent">{famInvites[0].invite_code}</div>
                <div className="text-xs mono text-muted">zuppi://join?code={famInvites[0].invite_code}</div>
                <div className="text-xs mono text-muted">Legacy alias: zenith://join?code={famInvites[0].invite_code}</div>
              </>
            ) : (
              <div className="empty-state">Create an invitation to preview its QR code.</div>
            )}
          </div>
        </div>
      )}

      {selectedFamily && tab === 'chat' && (
        <div className="card col-lg">
          <div className="row-between">
            <div>
              <div className="card-title">Group Chat Moderator — {selectedFamily.name}</div>
              <div className="card-subtitle">Post system announcements or remove messages in realtime</div>
            </div>
          </div>
          <div className="chat-stream">
            {famMsgs.map((m) => (
              <div key={m.id} className={`chat-bubble ${m.message_type === 'SYSTEM' ? 'system' : m.message_type === 'EXPENSE_SHARE' ? 'expense' : ''}`}>
                <div className="row-between text-xs">
                  <span className="fw-700">{m.sender_avatar} {m.sender_name} <span className="chip" style={{ marginLeft: 4 }}>{m.message_type}</span></span>
                  <div className="row">
                    <span className="text-muted">{formatRelative(m.created_at)}</span>
                    <button className="btn btn-ghost btn-icon sm" onClick={() => void deleteRow('family_messages', m.id, false)} title="Delete message">
                      <Trash2 size={12} className="text-expense" />
                    </button>
                  </div>
                </div>
                <div className="text-sm">{m.body}</div>
              </div>
            ))}
          </div>
          <div className="row-wrap">
            <select className="select" style={{ width: 140 }} value={chatType} onChange={(e) => setChatType(e.target.value as 'SYSTEM' | 'TEXT')}>
              <option value="SYSTEM">SYSTEM Alert</option>
              <option value="TEXT">Admin Text</option>
            </select>
            <input
              className="input"
              style={{ flex: 1, minWidth: 200 }}
              placeholder="Write a message or announcement to family chat..."
              value={chatMsg}
              onChange={(e) => setChatMsg(e.target.value)}
              onKeyDown={(e) => e.key === 'Enter' && void sendChat()}
            />
            <button className="btn btn-primary" onClick={() => void sendChat()}>
              <Send size={14} /> Send &amp; Broadcast
            </button>
          </div>
        </div>
      )}

      {tab === 'realtime' && (
        <div className="grid-asym-rev">
          <div className="card col-lg">
            <div>
              <div className="card-title">Dispatch Realtime Broadcast</div>
              <div className="card-subtitle">Topic: <span className="mono text-accent">family:{selectedFamily?.id ?? 'global'}</span></div>
            </div>
            <div className="col" style={{ gap: 6 }}>
              {REALTIME_EVENTS.map((ev) => (
                <button
                  key={ev}
                  className="btn"
                  style={{ justifyContent: 'space-between' }}
                  onClick={() => void broadcastRealtime(`family:${selectedFamily?.id ?? 'global'}`, ev, generateId('ent'))}
                >
                  <span className="mono text-xs">{ev}</span>
                  <Radio size={13} className="text-accent" />
                </button>
              ))}
            </div>
          </div>

          <div className="card col-lg">
            <div className="row-between">
              <div className="card-title">Live Broadcast Stream</div>
              <span className="chip income">{realtimeEvents.length} events</span>
            </div>
            <div className="table-scroll" style={{ maxHeight: 420 }}>
              <table className="data-table">
                <thead>
                  <tr>
                    <th>Dir</th>
                    <th>Event</th>
                    <th>Topic</th>
                    <th>Actor</th>
                    <th>Time</th>
                  </tr>
                </thead>
                <tbody>
                  {realtimeEvents.map((e) => (
                    <tr key={e.id}>
                      <td><span className={`chip ${e.direction === 'OUT' ? 'accent' : 'info'}`}>{e.direction}</span></td>
                      <td className="mono text-xs fw-700">{e.event}</td>
                      <td className="mono text-xs text-muted">{e.topic}</td>
                      <td className="mono text-xs">{e.actorUserId}</td>
                      <td className="text-xs text-muted">{formatRelative(e.sentAt)}</td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          </div>
        </div>
      )}
    </div>
  );
};
