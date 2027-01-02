import React, { createContext, useCallback, useContext, useEffect, useMemo, useRef, useState } from 'react';
import { createClient, SupabaseClient } from '@supabase/supabase-js';
import type {
  AppNotificationRow,
  AppSettingsState,
  DatabaseState,
  DbRow,
  NavSectionId,
  ParserDiagnostic,
  PendingUpiDetection,
  RealtimeEventItem,
  SupabaseConnectionConfig,
  TableName,
  ToastMessage,
} from '../types/zuppi';
import { TABLE_CATALOG } from '../data/catalogs';
import {
  createSeedDatabase,
  DEFAULT_APP_SETTINGS,
  INITIAL_PENDING_UPI,
  INITIAL_REALTIME_EVENTS,
} from '../data/seedData';
import { generateId } from '../utils/engines';

const STORAGE_DB = 'zuppi_cmd_db_v1';
const STORAGE_SETTINGS = 'zuppi_cmd_settings_v1';
const STORAGE_CONN = 'zuppi_cmd_conn_v1';

export interface NewNotificationPayload {
  title: string;
  body: string;
  channel: AppNotificationRow['channel'];
  priority: AppNotificationRow['priority'];
  target_audience: AppNotificationRow['target_audience'];
  target_id: string | null;
  target_version: string | null;
  deep_link: string;
  voice_context_prompt: string;
  status: AppNotificationRow['status'];
  scheduled_for: string | null;
  expires_at: string | null;
  cooldown_hours: number;
}

interface DashboardContextValue {
  activeSection: NavSectionId;
  setActiveSection: (s: NavSectionId) => void;
  db: DatabaseState;
  settings: AppSettingsState;
  updateSettings: (patch: Partial<AppSettingsState>) => void;
  conn: SupabaseConnectionConfig;
  supabaseClient: SupabaseClient | null;
  isSyncing: boolean;
  lastSyncedAt: string | null;
  tableAccess: Record<string, 'ok' | 'denied' | 'missing' | 'unknown'>;
  pendingUpi: PendingUpiDetection[];
  realtimeEvents: RealtimeEventItem[];
  diagnostics: ParserDiagnostic[];
  toasts: ToastMessage[];
  pushToast: (kind: ToastMessage['kind'], title: string, detail?: string) => void;
  dismissToast: (id: string) => void;
  insertRow: (table: TableName, row: DbRow) => Promise<boolean>;
  updateRow: (table: TableName, pkValue: string, patch: DbRow) => Promise<boolean>;
  deleteRow: (table: TableName, pkValue: string, hard?: boolean) => Promise<boolean>;
  restoreRow: (table: TableName, pkValue: string) => Promise<boolean>;
  bulkDeleteRows: (table: TableName, pkValues: string[], hard?: boolean) => Promise<void>;
  sendNotification: (payload: NewNotificationPayload, fireBrowserAlert?: boolean) => Promise<void>;
  broadcastRealtime: (topic: string, event: string, entityId?: string | null) => Promise<void>;
  invokeRpc: (name: string, args: Record<string, unknown>) => Promise<{ ok: boolean; data: unknown; error?: string; durationMs: number }>;
  approvePendingUpi: (id: string) => Promise<void>;
  dismissPendingUpi: (id: string) => void;
  addDiagnostic: (item: Omit<ParserDiagnostic, 'id' | 'timestamp'>) => void;
  markBillPaid: (reminderId: string) => Promise<void>;
  toggleFeatureFlag: (flagKey: string, next: boolean) => Promise<void>;
  updateFeatureFlag: (flagKey: string, patch: Partial<{ is_enabled: boolean; rollout_pct: number; min_app_version: string }>) => Promise<void>;
  updateRemoteConfig: (key: string, value: unknown) => Promise<void>;
  logAdminAction: (action: string, entityName: string, entityId: string | null, metadata?: Record<string, unknown>) => void;
  connectSupabase: (cfg: { url: string; key: string; keyType: 'anon' | 'service_role'; remember: boolean }) => Promise<{ ok: boolean; message: string }>;
  disconnectSupabase: () => void;
  refreshFromSupabase: () => Promise<void>;
  resetSandbox: () => void;
  seedStressTransactions: (count: number) => void;
  importSnapshot: (data: Partial<DatabaseState>) => void;
}

const DashboardContext = createContext<DashboardContextValue | null>(null);

function safeLoad<T>(key: string, fallback: T): T {
  try {
    const raw = localStorage.getItem(key);
    return raw ? { ...fallback, ...JSON.parse(raw) } : fallback;
  } catch {
    return fallback;
  }
}

export const DashboardProvider: React.FC<{ children: React.ReactNode }> = ({ children }) => {
  const [activeSection, setActiveSection] = useState<NavSectionId>('overview');
  const [db, setDb] = useState<DatabaseState>(() => safeLoad<DatabaseState>(STORAGE_DB, createSeedDatabase()));
  const [settings, setSettings] = useState<AppSettingsState>(() => safeLoad<AppSettingsState>(STORAGE_SETTINGS, DEFAULT_APP_SETTINGS));
  const [conn, setConn] = useState<SupabaseConnectionConfig>(() => {
    const envUrl = (import.meta.env.VITE_SUPABASE_URL as string | undefined) || '';
    const envKey = (import.meta.env.VITE_SUPABASE_ANON_KEY as string | undefined) || '';
    const fallback: SupabaseConnectionConfig = {
      url: envUrl,
      key: envKey,
      keyType: 'anon',
      rememberInLocalStorage: false,
      mode: 'sandbox',
    };
    try {
      const raw = localStorage.getItem(STORAGE_CONN);
      if (raw) {
        const parsed = JSON.parse(raw) as SupabaseConnectionConfig;
        if (parsed.url && parsed.key) return parsed;
      }
    } catch {
      // ignore storage errors
    }
    return fallback;
  });

  const [isSyncing, setIsSyncing] = useState(false);
  const [lastSyncedAt, setLastSyncedAt] = useState<string | null>(null);
  const [tableAccess, setTableAccess] = useState<Record<string, 'ok' | 'denied' | 'missing' | 'unknown'>>({});
  const [pendingUpi, setPendingUpi] = useState<PendingUpiDetection[]>(INITIAL_PENDING_UPI);
  const [realtimeEvents, setRealtimeEvents] = useState<RealtimeEventItem[]>(INITIAL_REALTIME_EVENTS);
  const [diagnostics, setDiagnostics] = useState<ParserDiagnostic[]>([
    { id: 'dg-1', appName: 'Google Pay', packageName: 'com.google.android.apps.nbu.paisa.user', decision: 'Accepted UPI debit ₹420.00 (UTR 700319284710)', accepted: true, timestamp: new Date(Date.now() - 3600_000).toISOString() },
    { id: 'dg-2', appName: 'WhatsApp', packageName: 'com.whatsapp', decision: 'Blocked: Messenger filter mode is OFF', accepted: false, timestamp: new Date(Date.now() - 5400_000).toISOString() },
    { id: 'dg-3', appName: 'Google Messages', packageName: 'com.google.android.apps.messaging', decision: 'Blocked: OTP / verification code ignored', accepted: false, timestamp: new Date(Date.now() - 7200_000).toISOString() },
  ]);
  const [toasts, setToasts] = useState<ToastMessage[]>([]);
  const clientRef = useRef<SupabaseClient | null>(null);

  const supabaseClient = useMemo(() => {
    if (conn.mode === 'live' && conn.url.startsWith('https://') && conn.key.trim().length > 10) {
      const c = createClient(conn.url.trim(), conn.key.trim(), {
        auth: { persistSession: true, autoRefreshToken: true },
      });
      clientRef.current = c;
      return c;
    }
    clientRef.current = null;
    return null;
  }, [conn.mode, conn.url, conn.key]);

  // Apply Zuppi design attributes live to <html>
  useEffect(() => {
    const html = document.documentElement;
    html.setAttribute('data-theme', settings.themeMode);
    html.setAttribute('data-accent', settings.accentPreset);
    html.setAttribute('data-density', settings.cardDensity);
    html.setAttribute('data-font', settings.fontPreset);
    html.setAttribute('data-motion', settings.motionSpec);
    try {
      localStorage.setItem(STORAGE_SETTINGS, JSON.stringify(settings));
    } catch {
      // ignore quota errors
    }
  }, [settings]);

  // Persist sandbox DB cleanly
  useEffect(() => {
    if (conn.mode === 'sandbox') {
      try {
        localStorage.setItem(STORAGE_DB, JSON.stringify(db));
      } catch {
        // ignore quota errors
      }
    }
  }, [db, conn.mode]);

  const pushToast = useCallback((kind: ToastMessage['kind'], title: string, detail?: string) => {
    const id = generateId('toast');
    setToasts((prev) => [...prev.slice(-3), { id, kind, title, detail }]);
    window.setTimeout(() => {
      setToasts((prev) => prev.filter((t) => t.id !== id));
    }, 4200);
  }, []);

  const dismissToast = useCallback((id: string) => {
    setToasts((prev) => prev.filter((t) => t.id !== id));
  }, []);

  const pkFor = useCallback((table: TableName): string => {
    return TABLE_CATALOG.find((t) => t.name === table)?.primaryKey ?? 'id';
  }, []);

  const logAdminAction = useCallback(
    (action: string, entityName: string, entityId: string | null, metadata: Record<string, unknown> = {}) => {
      const entry = {
        id: generateId('aal'),
        actor_user_id: null,
        actor_label: conn.mode === 'live' ? conn.connectedEmail || 'Live Admin' : 'Sandbox Admin',
        action,
        entity_name: entityName,
        entity_id: entityId,
        metadata,
        created_at: new Date().toISOString(),
      };
      setDb((prev) => ({
        ...prev,
        admin_audit_logs: [entry, ...prev.admin_audit_logs].slice(0, 200),
      }));
    },
    [conn.mode, conn.connectedEmail]
  );

  const updateSettings = useCallback((patch: Partial<AppSettingsState>) => {
    setSettings((prev) => ({ ...prev, ...patch }));
  }, []);

  const refreshFromSupabase = useCallback(async () => {
    const client = clientRef.current;
    if (!client) return;
    setIsSyncing(true);
    const access: Record<string, 'ok' | 'denied' | 'missing' | 'unknown'> = {};
    const updates: Partial<DatabaseState> = {};

    await Promise.all(
      TABLE_CATALOG.map(async (meta) => {
        try {
          const { data, error } = await client.from(meta.name).select('*').limit(500);
          if (error) {
            if (error.code === '42P01' || error.message.toLowerCase().includes('does not exist')) {
              access[meta.name] = 'missing';
            } else {
              access[meta.name] = 'denied';
            }
          } else {
            access[meta.name] = 'ok';
            (updates as Record<string, unknown>)[meta.name] = data ?? [];
          }
        } catch {
          access[meta.name] = 'denied';
        }
      })
    );

    setTableAccess(access);
    if (Object.keys(updates).length > 0) {
      setDb((prev) => ({ ...prev, ...updates }));
    }
    setLastSyncedAt(new Date().toISOString());
    setIsSyncing(false);
  }, []);

  const connectSupabase = useCallback(
    async (cfg: { url: string; key: string; keyType: 'anon' | 'service_role'; remember: boolean }) => {
      const cleanUrl = cfg.url.trim().replace(/\/$/, '');
      const cleanKey = cfg.key.trim();
      if (!cleanUrl.startsWith('https://') || cleanKey.length < 15) {
        return { ok: false, message: 'Enter a valid https:// Supabase URL and API key.' };
      }
      try {
        const testClient = createClient(cleanUrl, cleanKey);
        const { error } = await testClient.from('profiles').select('id').limit(1);
        if (error && !['42501', 'PGRST301'].includes(error.code ?? '')) {
          // Even RLS denial proves endpoint responded; only fail on network/invalid key
          if (error.message.toLowerCase().includes('invalid api key') || error.message.toLowerCase().includes('fetch')) {
            return { ok: false, message: error.message };
          }
        }
        const nextConn: SupabaseConnectionConfig = {
          url: cleanUrl,
          key: cleanKey,
          keyType: cfg.keyType,
          rememberInLocalStorage: cfg.remember,
          mode: 'live',
        };
        setConn(nextConn);
        clientRef.current = testClient;
        if (cfg.remember) {
          localStorage.setItem(STORAGE_CONN, JSON.stringify(nextConn));
        } else {
          localStorage.removeItem(STORAGE_CONN);
        }
        pushToast('success', 'Connected to Live Supabase', cleanUrl);
        setTimeout(() => void refreshFromSupabase(), 120);
        return { ok: true, message: 'Connected successfully. Syncing schema tables...' };
      } catch (e) {
        return { ok: false, message: e instanceof Error ? e.message : 'Unable to reach Supabase host.' };
      }
    },
    [pushToast, refreshFromSupabase]
  );

  const disconnectSupabase = useCallback(() => {
    localStorage.removeItem(STORAGE_CONN);
    setConn({ url: '', key: '', keyType: 'anon', rememberInLocalStorage: false, mode: 'sandbox' });
    setDb(safeLoad<DatabaseState>(STORAGE_DB, createSeedDatabase()));
    setTableAccess({});
    setLastSyncedAt(null);
    pushToast('info', 'Switched to Sandbox Mode', 'All edits remain safe in local browser storage.');
  }, [pushToast]);

  const insertRow = useCallback(
    async (table: TableName, row: DbRow): Promise<boolean> => {
      const pk = pkFor(table);
      const nextRow: DbRow = {
        ...row,
        [pk]: row[pk] ?? generateId(table.slice(0, 3)),
        created_at: row.created_at ?? new Date().toISOString(),
        updated_at: new Date().toISOString(),
      };
      if (conn.mode === 'live' && clientRef.current) {
        const { data, error } = await clientRef.current.from(table).insert(nextRow).select().single();
        if (error) {
          pushToast('error', `Insert failed on ${table}`, error.message);
          return false;
        }
        setDb((prev) => ({ ...prev, [table]: [data, ...(prev[table] as DbRow[])] }));
      } else {
        setDb((prev) => ({ ...prev, [table]: [nextRow, ...(prev[table] as DbRow[])] }));
      }
      logAdminAction('ROW_INSERTED', table, String(nextRow[pk]));
      pushToast('success', `Row added to ${table}`);
      return true;
    },
    [conn.mode, pkFor, logAdminAction, pushToast]
  );

  const updateRow = useCallback(
    async (table: TableName, pkValue: string, patch: DbRow): Promise<boolean> => {
      const pk = pkFor(table);
      const nextPatch = { ...patch, updated_at: new Date().toISOString() };
      if (conn.mode === 'live' && clientRef.current) {
        const { error } = await clientRef.current.from(table).update(nextPatch).eq(pk, pkValue);
        if (error) {
          pushToast('error', `Update failed on ${table}`, error.message);
          return false;
        }
      }
      setDb((prev) => ({
        ...prev,
        [table]: (prev[table] as DbRow[]).map((r) => (String(r[pk]) === pkValue ? { ...r, ...nextPatch } : r)),
      }));
      logAdminAction('ROW_UPDATED', table, pkValue, { fields: Object.keys(patch) });
      return true;
    },
    [conn.mode, pkFor, logAdminAction, pushToast]
  );

  const deleteRow = useCallback(
    async (table: TableName, pkValue: string, hard = false): Promise<boolean> => {
      const pk = pkFor(table);
      const meta = TABLE_CATALOG.find((t) => t.name === table);
      if (!hard && meta?.softDelete) {
        const ok = await updateRow(table, pkValue, { is_deleted: true });
        if (ok) pushToast('warning', `Soft-deleted row in ${table}`, 'You can restore it anytime.');
        return ok;
      }
      if (conn.mode === 'live' && clientRef.current) {
        const { error } = await clientRef.current.from(table).delete().eq(pk, pkValue);
        if (error) {
          pushToast('error', `Delete failed on ${table}`, error.message);
          return false;
        }
      }
      setDb((prev) => ({
        ...prev,
        [table]: (prev[table] as DbRow[]).filter((r) => String(r[pk]) !== pkValue),
      }));
      logAdminAction('ROW_DELETED', table, pkValue, { hard: true });
      pushToast('warning', `Deleted row from ${table}`);
      return true;
    },
    [conn.mode, pkFor, updateRow, logAdminAction, pushToast]
  );

  const restoreRow = useCallback(
    async (table: TableName, pkValue: string): Promise<boolean> => {
      const ok = await updateRow(table, pkValue, { is_deleted: false });
      if (ok) pushToast('success', `Restored row in ${table}`);
      return ok;
    },
    [updateRow, pushToast]
  );

  const bulkDeleteRows = useCallback(
    async (table: TableName, pkValues: string[], hard = false) => {
      for (const id of pkValues) {
        await deleteRow(table, id, hard);
      }
    },
    [deleteRow]
  );

  const broadcastRealtime = useCallback(
    async (topic: string, event: string, entityId: string | null = null) => {
      const item: RealtimeEventItem = {
        id: generateId('rt'),
        topic,
        event,
        actorUserId: conn.mode === 'live' ? 'admin-session' : 'usr-rosh-001',
        entityId,
        sentAt: new Date().toISOString(),
        direction: 'OUT',
      };

      if (conn.mode === 'live' && clientRef.current) {
        try {
          const ch = clientRef.current.channel(topic);
          await ch.send({
            type: 'broadcast',
            event,
            payload: {
              event,
              family_id: topic.replace('family:', ''),
              actor_user_id: item.actorUserId,
              entity_id: entityId,
              sent_at: Date.now(),
            },
          });
        } catch (err) {
          pushToast('warning', 'Realtime broadcast fallback', err instanceof Error ? err.message : 'Logged locally.');
        }
      }
      setRealtimeEvents((prev) => [item, ...prev].slice(0, 60));
      logAdminAction('REALTIME_BROADCAST', topic, entityId, { event });
      pushToast('info', `Broadcast sent: ${event}`, topic);
    },
    [conn.mode, logAdminAction, pushToast]
  );

  const sendNotification = useCallback(
    async (
      payload: NewNotificationPayload,
      fireBrowserAlert = false
    ) => {
      const nowIso = new Date().toISOString();
      const targetReach =
        payload.target_audience === 'ALL_USERS'
          ? Math.max(db.profiles.length * 240, 1200)
          : payload.target_audience === 'ACTIVE_FAMILIES'
          ? Math.max(db.families.length * 3, 2)
          : payload.target_audience === 'SINGLE_USER' || payload.target_audience === 'SINGLE_FAMILY'
          ? 1
          : 420;

      const row: AppNotificationRow = {
        ...payload,
        id: generateId('ntf'),
        delivered_count: payload.status === 'SENT' ? targetReach : 0,
        opened_count: 0,
        created_at: nowIso,
        sent_at: payload.status === 'SENT' ? nowIso : null,
      };
      await insertRow('app_notifications', row);

      if (payload.channel === 'FAMILY_SYSTEM_CHAT' && payload.status === 'SENT') {
        const famId = payload.target_id || db.families[0]?.id;
        if (famId) {
          await insertRow('family_messages', {
            id: generateId('msg'),
            family_id: famId,
            sender_user_id: null,
            sender_name: 'Zuppi System',
            sender_avatar: '⚡',
            message_type: 'SYSTEM',
            body: `${payload.title}: ${payload.body}`,
            related_transaction_id: null,
            client_msg_id: generateId('cmsg'),
            is_deleted: false,
          });
        }
      }

      if (payload.channel === 'REALTIME_BROADCAST' && payload.status === 'SENT') {
        const topic = payload.target_id ? `family:${payload.target_id}` : `family:${db.families[0]?.id ?? 'global'}`;
        await broadcastRealtime(topic, 'message.created', row.id);
      }

      if (fireBrowserAlert && typeof window !== 'undefined' && 'Notification' in window) {
        if (Notification.permission === 'granted') {
          new Notification(payload.title, { body: payload.body });
        } else if (Notification.permission !== 'denied') {
          const perm = await Notification.requestPermission();
          if (perm === 'granted') new Notification(payload.title, { body: payload.body });
        }
      }

      logAdminAction('NOTIFICATION_DISPATCHED', 'app_notifications', row.id, {
        channel: row.channel,
        audience: row.target_audience,
        status: row.status,
      });
    },
    [db.profiles.length, db.families, insertRow, broadcastRealtime, logAdminAction]
  );

  const invokeRpc = useCallback(
    async (name: string, args: Record<string, unknown>) => {
      const t0 = performance.now();
      if (conn.mode === 'live' && clientRef.current) {
        const { data, error } = await clientRef.current.rpc(name, args);
        const durationMs = Math.round(performance.now() - t0);
        logAdminAction('RPC_EXECUTED', name, null, { live: true, ok: !error });
        if (error) return { ok: false, data: null, error: error.message, durationMs };
        return { ok: true, data, durationMs };
      }

      // Realistic sandbox simulation for Zuppi RPCs
      let data: unknown = { ok: true, rpc: name, args };
      if (name === 'get_admin_overview_stats') {
        data = {
          profiles_count: db.profiles.length,
          families_active: db.families.filter((f) => !f.is_deleted).length,
          family_members_active: db.family_members.filter((m) => m.is_active).length,
          transactions_count: db.transactions.filter((t) => !t.is_deleted).length,
          family_transactions_count: db.family_transactions.filter((t) => !t.is_deleted).length,
          auto_pay_reminders_active: db.auto_pay_reminders.filter((r) => !r.is_deleted && !r.is_paused).length,
          total_personal_expense: db.transactions.filter((t) => !t.is_deleted && t.type === 'EXPENSE').reduce((s, t) => s + Number(t.amount), 0),
          total_personal_income: db.transactions.filter((t) => !t.is_deleted && t.type === 'INCOME').reduce((s, t) => s + Number(t.amount), 0),
          mode: 'SANDBOX_SIMULATION',
          generated_at: new Date().toISOString(),
        };
      } else if (name === 'get_my_active_family') {
        data = {
          family: db.families[0] ?? null,
          members: db.family_members.filter((m) => m.family_id === db.families[0]?.id),
        };
      } else if (name === 'create_family_invitation') {
        data = {
          invite_code: `FAM-${Math.random().toString(36).slice(2, 8).toUpperCase()}`,
          role: String(args.p_role || 'MEMBER'),
          max_uses: Number(args.p_max_uses || 5),
          status: 'PENDING',
        };
      }
      logAdminAction('RPC_SIMULATED', name, null, { sandbox: true, args });
      return { ok: true, data, durationMs: Math.max(12, Math.round(performance.now() - t0)) };
    },
    [conn.mode, db, logAdminAction]
  );

  const approvePendingUpi = useCallback(
    async (id: string) => {
      const item = pendingUpi.find((p) => p.id === id);
      if (!item) return;
      await insertRow('transactions', {
        id: generateId('tx'),
        finance_scope: 'PERSONAL',
        family_id: null,
        user_id: db.profiles[0]?.id ?? null,
        paid_by_name: db.profiles[0]?.full_name ?? 'Rosh',
        title: item.merchant,
        description: `Auto-detected from ${item.sourceApp}`,
        custom_label: 'UPI Auto',
        amount: item.amount,
        type: item.type,
        transaction_type: item.type,
        category: item.category,
        payment_method: 'UPI',
        upi_id: item.upiId,
        upi_transaction_id: item.utr,
        transaction_date: new Date().toISOString(),
        sync_version: 1,
        is_deleted: false,
      });
      setPendingUpi((prev) => prev.filter((p) => p.id !== id));
      setDiagnostics((prev) => [
        { id: generateId('dg'), appName: item.sourceApp, packageName: item.packageName, decision: `Approved & saved ${item.merchant} (${item.utr})`, accepted: true, timestamp: new Date().toISOString() },
        ...prev.slice(0, 24),
      ]);
    },
    [pendingUpi, insertRow, db.profiles]
  );

  const dismissPendingUpi = useCallback((id: string) => {
    setPendingUpi((prev) => prev.filter((p) => p.id !== id));
    pushToast('info', 'Dismissed pending UPI detection');
  }, [pushToast]);

  const addDiagnostic = useCallback((item: Omit<ParserDiagnostic, 'id' | 'timestamp'>) => {
    setDiagnostics((prev) => [
      { ...item, id: generateId('dg'), timestamp: new Date().toISOString() },
      ...prev.slice(0, 29),
    ]);
  }, []);

  const markBillPaid = useCallback(
    async (reminderId: string) => {
      const rem = db.auto_pay_reminders.find((r) => r.id === reminderId);
      if (!rem) return;
      const nextDate = new Date(rem.next_due_date);
      if (rem.frequency === 'WEEKLY') nextDate.setDate(nextDate.getDate() + 7);
      else if (rem.frequency === 'QUARTERLY') nextDate.setMonth(nextDate.getMonth() + 3);
      else if (rem.frequency === 'YEARLY') nextDate.setFullYear(nextDate.getFullYear() + 1);
      else nextDate.setMonth(nextDate.getMonth() + 1);

      await updateRow('auto_pay_reminders', rem.id, {
        last_paid_date: new Date().toISOString(),
        next_due_date: nextDate.toISOString(),
      });
      await insertRow('transactions', {
        id: generateId('tx'),
        finance_scope: rem.finance_scope,
        family_id: rem.family_id,
        user_id: rem.user_id,
        paid_by_name: db.profiles[0]?.full_name ?? 'Rosh',
        title: rem.title,
        description: `Auto-Pay bill marked paid (${rem.frequency})`,
        custom_label: 'Bill Paid',
        amount: rem.amount,
        type: 'EXPENSE',
        transaction_type: 'EXPENSE',
        category: rem.category,
        payment_method: rem.payment_method,
        upi_id: null,
        upi_transaction_id: `BILL${Date.now().toString().slice(-8)}`,
        transaction_date: new Date().toISOString(),
        sync_version: 1,
        is_deleted: false,
      });
      pushToast('success', `Marked "${rem.title}" paid`, 'Logged expense & advanced next due date.');
    },
    [db.auto_pay_reminders, db.profiles, updateRow, insertRow, pushToast]
  );

  const toggleFeatureFlag = useCallback(
    async (flagKey: string, next: boolean) => {
      await updateRow('feature_flags', flagKey, { is_enabled: next });
      pushToast(next ? 'success' : 'warning', `Flag "${flagKey}" ${next ? 'enabled' : 'disabled'}`);
    },
    [updateRow, pushToast]
  );

  const updateFeatureFlag = useCallback(
    async (flagKey: string, patch: Partial<{ is_enabled: boolean; rollout_pct: number; min_app_version: string }>) => {
      await updateRow('feature_flags', flagKey, patch);
    },
    [updateRow]
  );

  const updateRemoteConfig = useCallback(
    async (key: string, value: unknown) => {
      await updateRow('app_remote_config', key, { value_json: value });
      pushToast('success', `Config "${key}" updated`);
    },
    [updateRow, pushToast]
  );

  const resetSandbox = useCallback(() => {
    const fresh = createSeedDatabase();
    setDb(fresh);
    setPendingUpi(INITIAL_PENDING_UPI);
    setRealtimeEvents(INITIAL_REALTIME_EVENTS);
    localStorage.removeItem(STORAGE_DB);
    pushToast('info', 'Sandbox reset to clean Zuppi v2.9.0 seed data');
  }, [pushToast]);

  const seedStressTransactions = useCallback(
    (count: number) => {
      const merchants = ['Swiggy', 'Zomato', 'Blinkit', 'Shell Fuel', 'Zepto', 'DMart', 'Amazon India', 'Uber Ride', 'Third Wave Coffee', 'Apollo Pharmacy'];
      const cats = ['Food & Dining', 'Food & Dining', 'Groceries', 'Transportation', 'Groceries', 'Groceries', 'Shopping', 'Transportation', 'Food & Dining', 'Health & Fitness'];
      const generated = Array.from({ length: count }, (_, i) => {
        const pick = i % merchants.length;
        const dAgo = Math.floor(Math.random() * 28);
        return {
          id: generateId('txs'),
          finance_scope: 'PERSONAL' as const,
          family_id: null,
          user_id: db.profiles[0]?.id ?? 'usr-rosh-001',
          paid_by_name: 'Rosh',
          title: merchants[pick],
          description: 'Generated sandbox stress entry',
          custom_label: 'Stress Seed',
          amount: Math.round(120 + Math.random() * 3400),
          type: 'EXPENSE' as const,
          transaction_type: 'EXPENSE' as const,
          category: cats[pick],
          payment_method: i % 4 === 0 ? 'Credit Card' : 'UPI',
          upi_id: `${merchants[pick].toLowerCase().replace(/\s+/g, '')}@okhdfcbank`,
          upi_transaction_id: `${700400000000 + i + Math.floor(Math.random() * 9999)}`,
          transaction_date: new Date(Date.now() - dAgo * 86400_000).toISOString(),
          sync_version: 1,
          is_deleted: false,
          created_at: new Date().toISOString(),
          updated_at: new Date().toISOString(),
        };
      });
      setDb((prev) => ({ ...prev, transactions: [...generated, ...prev.transactions] }));
      logAdminAction('SANDBOX_SEEDED', 'transactions', null, { added: count });
      pushToast('success', `Seeded ${count} transactions`);
    },
    [db.profiles, logAdminAction, pushToast]
  );

  const importSnapshot = useCallback(
    (data: Partial<DatabaseState>) => {
      setDb((prev) => ({ ...prev, ...data }));
      pushToast('success', 'Imported database snapshot', `${Object.keys(data).length} table(s) merged.`);
    },
    [pushToast]
  );

  const value: DashboardContextValue = {
    activeSection,
    setActiveSection,
    db,
    settings,
    updateSettings,
    conn,
    supabaseClient,
    isSyncing,
    lastSyncedAt,
    tableAccess,
    pendingUpi,
    realtimeEvents,
    diagnostics,
    toasts,
    pushToast,
    dismissToast,
    insertRow,
    updateRow,
    deleteRow,
    restoreRow,
    bulkDeleteRows,
    sendNotification,
    broadcastRealtime,
    invokeRpc,
    approvePendingUpi,
    dismissPendingUpi,
    addDiagnostic,
    markBillPaid,
    toggleFeatureFlag,
    updateFeatureFlag,
    updateRemoteConfig,
    logAdminAction,
    connectSupabase,
    disconnectSupabase,
    refreshFromSupabase,
    resetSandbox,
    seedStressTransactions,
    importSnapshot,
  };

  return <DashboardContext.Provider value={value}>{children}</DashboardContext.Provider>;
};

export function useDashboard() {
  const ctx = useContext(DashboardContext);
  if (!ctx) throw new Error('useDashboard must be used within DashboardProvider');
  return ctx;
}
