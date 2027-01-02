import type { TableName } from '../types/zuppi';

export interface TableMeta {
  name: TableName;
  group: 'PERSONAL' | 'FAMILY' | 'SYSTEM' | 'ADMIN';
  primaryKey: string;
  description: string;
  realtime: boolean;
  softDelete: boolean;
  columns: { name: string; type: string; nullable?: boolean; defaultVal?: string }[];
  rlsPolicies: { op: string; name: string; rule: string }[];
}

export const TABLE_CATALOG: TableMeta[] = [
  {
    name: 'profiles',
    group: 'PERSONAL',
    primaryKey: 'id',
    description: 'User account profiles synced from auth.users trigger',
    realtime: false,
    softDelete: false,
    columns: [
      { name: 'id', type: 'UUID PK' },
      { name: 'email', type: 'TEXT' },
      { name: 'full_name', type: 'TEXT', defaultVal: "''" },
      { name: 'avatar_url', type: 'TEXT', nullable: true },
      { name: 'created_at', type: 'TIMESTAMPTZ' },
      { name: 'updated_at', type: 'TIMESTAMPTZ' },
    ],
    rlsPolicies: [
      { op: 'SELECT', name: 'profiles_select', rule: 'id = auth.uid() OR shares_active_family_with(id)' },
      { op: 'INSERT', name: 'profiles_insert', rule: 'id = auth.uid()' },
      { op: 'UPDATE', name: 'profiles_update', rule: 'id = auth.uid()' },
      { op: 'DELETE', name: 'profiles_delete', rule: 'id = auth.uid()' },
    ],
  },
  {
    name: 'transactions',
    group: 'PERSONAL',
    primaryKey: 'id',
    description: 'Personal income & expense ledger with UPI UTR tracking',
    realtime: true,
    softDelete: true,
    columns: [
      { name: 'id', type: 'UUID PK' },
      { name: 'user_id', type: 'UUID FK', nullable: true },
      { name: 'title', type: 'TEXT' },
      { name: 'amount', type: 'NUMERIC(15,2)' },
      { name: 'type', type: 'VARCHAR(32)' },
      { name: 'category', type: 'TEXT' },
      { name: 'payment_method', type: 'TEXT', defaultVal: "'UPI'" },
      { name: 'custom_label', type: 'TEXT', defaultVal: "''" },
      { name: 'upi_id', type: 'TEXT', nullable: true },
      { name: 'upi_transaction_id', type: 'TEXT', nullable: true },
      { name: 'transaction_date', type: 'TIMESTAMPTZ' },
      { name: 'sync_version', type: 'BIGINT', defaultVal: '1' },
      { name: 'is_deleted', type: 'BOOLEAN', defaultVal: 'false' },
    ],
    rlsPolicies: [
      { op: 'SELECT', name: 'transactions_select', rule: 'user_id = auth.uid() AND NOT is_deleted' },
      { op: 'INSERT', name: 'transactions_insert', rule: 'user_id = auth.uid()' },
      { op: 'UPDATE', name: 'transactions_update', rule: 'user_id = auth.uid()' },
      { op: 'DELETE', name: 'transactions_delete', rule: 'user_id = auth.uid()' },
    ],
  },
  {
    name: 'categories',
    group: 'PERSONAL',
    primaryKey: 'id',
    description: 'Global default & user-defined expense/income categories',
    realtime: false,
    softDelete: false,
    columns: [
      { name: 'id', type: 'UUID PK' },
      { name: 'user_id', type: 'UUID FK', nullable: true },
      { name: 'name', type: 'TEXT' },
      { name: 'icon_name', type: 'TEXT' },
      { name: 'color_hex', type: 'TEXT' },
      { name: 'type', type: 'VARCHAR(32)' },
      { name: 'is_default', type: 'BOOLEAN', defaultVal: 'false' },
    ],
    rlsPolicies: [
      { op: 'SELECT', name: 'categories_select', rule: 'is_default OR user_id = auth.uid()' },
      { op: 'INSERT', name: 'categories_insert', rule: 'user_id = auth.uid()' },
      { op: 'UPDATE', name: 'categories_update', rule: 'user_id = auth.uid()' },
      { op: 'DELETE', name: 'categories_delete', rule: 'user_id = auth.uid()' },
    ],
  },
  {
    name: 'budgets',
    group: 'PERSONAL',
    primaryKey: 'id',
    description: 'Monthly, weekly, yearly & custom personal spending limits',
    realtime: false,
    softDelete: true,
    columns: [
      { name: 'id', type: 'UUID PK' },
      { name: 'user_id', type: 'UUID FK', nullable: true },
      { name: 'category_name', type: 'TEXT' },
      { name: 'monthly_limit', type: 'NUMERIC(15,2)' },
      { name: 'month_year', type: 'VARCHAR(7)' },
      { name: 'period_type', type: 'VARCHAR(32)', defaultVal: "'MONTHLY'" },
      { name: 'custom_period_name', type: 'TEXT', defaultVal: "''" },
      { name: 'is_deleted', type: 'BOOLEAN', defaultVal: 'false' },
    ],
    rlsPolicies: [
      { op: 'SELECT', name: 'budgets_select', rule: 'user_id = auth.uid() AND NOT is_deleted' },
      { op: 'INSERT', name: 'budgets_insert', rule: 'user_id = auth.uid()' },
      { op: 'UPDATE', name: 'budgets_update', rule: 'user_id = auth.uid()' },
      { op: 'DELETE', name: 'budgets_delete', rule: 'user_id = auth.uid()' },
    ],
  },
  {
    name: 'savings_goals',
    group: 'PERSONAL',
    primaryKey: 'id',
    description: 'Personal & family target savings buckets',
    realtime: false,
    softDelete: true,
    columns: [
      { name: 'id', type: 'UUID PK' },
      { name: 'title', type: 'TEXT' },
      { name: 'target_amount', type: 'NUMERIC(15,2)' },
      { name: 'current_amount', type: 'NUMERIC(15,2)' },
      { name: 'target_date', type: 'TIMESTAMPTZ', nullable: true },
      { name: 'color_hex', type: 'TEXT' },
      { name: 'is_deleted', type: 'BOOLEAN', defaultVal: 'false' },
    ],
    rlsPolicies: [
      { op: 'SELECT', name: 'savings_goals_select', rule: 'user_id = auth.uid() AND NOT is_deleted' },
      { op: 'DELETE', name: 'savings_goals_delete', rule: 'user_id = auth.uid()' },
    ],
  },
  {
    name: 'savings_contributions',
    group: 'PERSONAL',
    primaryKey: 'id',
    description: 'Individual contributions linked to savings_goals (locked RLS)',
    realtime: false,
    softDelete: false,
    columns: [
      { name: 'id', type: 'UUID PK' },
      { name: 'goal_id', type: 'UUID FK' },
      { name: 'user_id', type: 'UUID FK', nullable: true },
      { name: 'amount', type: 'NUMERIC(15,2)' },
      { name: 'note', type: 'TEXT' },
      { name: 'created_at', type: 'TIMESTAMPTZ' },
    ],
    rlsPolicies: [
      { op: 'ALL', name: 'savings_contributions_locked', rule: 'false (service/RPC only)' },
    ],
  },
  {
    name: 'auto_pay_reminders',
    group: 'PERSONAL',
    primaryKey: 'id',
    description: 'Recurring bill & auto-debit alert schedules',
    realtime: false,
    softDelete: true,
    columns: [
      { name: 'id', type: 'UUID PK' },
      { name: 'title', type: 'TEXT' },
      { name: 'amount', type: 'NUMERIC(15,2)' },
      { name: 'category', type: 'TEXT' },
      { name: 'payment_method', type: 'TEXT' },
      { name: 'frequency', type: 'VARCHAR(32)' },
      { name: 'next_due_date', type: 'TIMESTAMPTZ' },
      { name: 'is_auto_debit', type: 'BOOLEAN' },
      { name: 'reminder_days_before', type: 'INT', defaultVal: '2' },
      { name: 'is_paused', type: 'BOOLEAN', defaultVal: 'false' },
      { name: 'is_deleted', type: 'BOOLEAN', defaultVal: 'false' },
    ],
    rlsPolicies: [
      { op: 'SELECT', name: 'auto_pay_reminders_select', rule: 'user_id = auth.uid() AND NOT is_deleted' },
      { op: 'DELETE', name: 'auto_pay_reminders_delete', rule: 'user_id = auth.uid()' },
    ],
  },
  {
    name: 'families',
    group: 'FAMILY',
    primaryKey: 'id',
    description: 'Shared Family Vault groups (1 active family per user)',
    realtime: true,
    softDelete: true,
    columns: [
      { name: 'id', type: 'UUID PK' },
      { name: 'name', type: 'TEXT' },
      { name: 'avatar_emoji', type: 'VARCHAR(32)' },
      { name: 'family_label', type: 'TEXT' },
      { name: 'owner_id', type: 'UUID FK' },
      { name: 'monthly_budget_limit', type: 'NUMERIC(15,2)' },
      { name: 'is_deleted', type: 'BOOLEAN', defaultVal: 'false' },
    ],
    rlsPolicies: [
      { op: 'SELECT', name: 'families_select', rule: 'is_family_member(id)' },
      { op: 'INSERT', name: 'families_insert_denied', rule: 'false (use create_family_atomic RPC)' },
      { op: 'UPDATE', name: 'families_update', rule: 'is_family_admin(id)' },
      { op: 'DELETE', name: 'families_delete', rule: 'is_family_owner(id)' },
    ],
  },
  {
    name: 'family_members',
    group: 'FAMILY',
    primaryKey: 'id',
    description: 'Family memberships with OWNER / ADMIN / MEMBER roles',
    realtime: true,
    softDelete: false,
    columns: [
      { name: 'id', type: 'UUID PK' },
      { name: 'family_id', type: 'UUID FK' },
      { name: 'user_id', type: 'UUID FK' },
      { name: 'display_name', type: 'TEXT' },
      { name: 'member_label', type: 'TEXT' },
      { name: 'avatar_emoji', type: 'VARCHAR(32)' },
      { name: 'role', type: 'VARCHAR(32)' },
      { name: 'status', type: 'VARCHAR(32)' },
      { name: 'is_active', type: 'BOOLEAN' },
    ],
    rlsPolicies: [
      { op: 'SELECT', name: 'family_members_select', rule: 'is_family_member(family_id)' },
      { op: 'INSERT', name: 'family_members_insert_denied', rule: 'false (use accept_family_invitation RPC)' },
      { op: 'UPDATE', name: 'family_members_update_admin', rule: 'is_family_admin(family_id)' },
    ],
  },
  {
    name: 'family_invitations',
    group: 'FAMILY',
    primaryKey: 'id',
    description: 'Multi-use QR & invite codes (max_uses / uses_count)',
    realtime: false,
    softDelete: false,
    columns: [
      { name: 'id', type: 'UUID PK' },
      { name: 'family_id', type: 'UUID FK' },
      { name: 'invite_code', type: 'VARCHAR(32)' },
      { name: 'invite_token', type: 'UUID' },
      { name: 'role', type: 'VARCHAR(32)' },
      { name: 'status', type: 'VARCHAR(32)' },
      { name: 'max_uses', type: 'INT', defaultVal: '5' },
      { name: 'uses_count', type: 'INT', defaultVal: '0' },
      { name: 'expires_at', type: 'TIMESTAMPTZ' },
    ],
    rlsPolicies: [
      { op: 'SELECT', name: 'family_invitations_select', rule: 'is_family_admin(family_id)' },
      { op: 'UPDATE', name: 'family_invitations_update', rule: 'is_family_admin(family_id)' },
    ],
  },
  {
    name: 'family_categories',
    group: 'FAMILY',
    primaryKey: 'id',
    description: 'Categories scoped per Family Vault',
    realtime: false,
    softDelete: true,
    columns: [
      { name: 'id', type: 'UUID PK' },
      { name: 'family_id', type: 'UUID FK' },
      { name: 'name', type: 'TEXT' },
      { name: 'color_hex', type: 'VARCHAR(16)' },
      { name: 'type', type: 'VARCHAR(32)' },
      { name: 'is_deleted', type: 'BOOLEAN' },
    ],
    rlsPolicies: [
      { op: 'SELECT', name: 'family_categories_select', rule: 'is_family_member(family_id)' },
    ],
  },
  {
    name: 'family_transactions',
    group: 'FAMILY',
    primaryKey: 'id',
    description: 'Shared ledger entries with payer attribution & UTR dedup',
    realtime: true,
    softDelete: true,
    columns: [
      { name: 'id', type: 'UUID PK' },
      { name: 'family_id', type: 'UUID FK' },
      { name: 'paid_by_name', type: 'TEXT' },
      { name: 'title', type: 'TEXT' },
      { name: 'amount', type: 'NUMERIC(15,2)' },
      { name: 'transaction_type', type: 'VARCHAR(32)' },
      { name: 'category_name', type: 'TEXT' },
      { name: 'payment_method', type: 'TEXT' },
      { name: 'upi_transaction_id', type: 'TEXT', nullable: true },
      { name: 'sync_version', type: 'BIGINT' },
      { name: 'is_deleted', type: 'BOOLEAN' },
    ],
    rlsPolicies: [
      { op: 'SELECT', name: 'family_transactions_select', rule: 'is_family_member(family_id)' },
      { op: 'INSERT', name: 'family_transactions_insert', rule: 'is_family_member(family_id)' },
      { op: 'UPDATE', name: 'family_transactions_update', rule: 'created_by = auth.uid() OR is_family_admin(family_id)' },
      { op: 'DELETE', name: 'family_transactions_delete', rule: 'created_by = auth.uid() OR is_family_admin(family_id)' },
    ],
  },
  {
    name: 'family_budgets',
    group: 'FAMILY',
    primaryKey: 'id',
    description: 'Shared monthly and category limits per family',
    realtime: true,
    softDelete: true,
    columns: [
      { name: 'id', type: 'UUID PK' },
      { name: 'family_id', type: 'UUID FK' },
      { name: 'category_name', type: 'TEXT' },
      { name: 'monthly_limit', type: 'NUMERIC(15,2)' },
      { name: 'month_year', type: 'VARCHAR(7)' },
      { name: 'period_type', type: 'VARCHAR(32)' },
      { name: 'is_deleted', type: 'BOOLEAN' },
    ],
    rlsPolicies: [
      { op: 'SELECT', name: 'family_budgets_select', rule: 'is_family_member(family_id)' },
      { op: 'UPDATE', name: 'family_budgets_update', rule: 'is_family_admin(family_id)' },
    ],
  },
  {
    name: 'family_messages',
    group: 'FAMILY',
    primaryKey: 'id',
    description: 'Realtime Family Group Chat messages & expense shares',
    realtime: true,
    softDelete: true,
    columns: [
      { name: 'id', type: 'UUID PK' },
      { name: 'family_id', type: 'UUID FK' },
      { name: 'sender_name', type: 'TEXT' },
      { name: 'sender_avatar', type: 'VARCHAR(32)' },
      { name: 'message_type', type: 'VARCHAR(32)' },
      { name: 'body', type: 'TEXT' },
      { name: 'related_transaction_id', type: 'UUID', nullable: true },
      { name: 'is_deleted', type: 'BOOLEAN' },
    ],
    rlsPolicies: [
      { op: 'SELECT', name: 'family_messages_select', rule: 'is_family_member(family_id)' },
      { op: 'INSERT', name: 'family_messages_insert', rule: 'is_family_member(family_id)' },
      { op: 'DELETE', name: 'family_messages_delete', rule: 'sender_user_id = auth.uid() OR is_family_admin(family_id)' },
    ],
  },
  {
    name: 'family_audit_logs',
    group: 'FAMILY',
    primaryKey: 'id',
    description: 'Immutable family membership, role & ledger clear events',
    realtime: false,
    softDelete: false,
    columns: [
      { name: 'id', type: 'UUID PK' },
      { name: 'family_id', type: 'UUID FK' },
      { name: 'actor_user_id', type: 'UUID FK', nullable: true },
      { name: 'action', type: 'TEXT' },
      { name: 'entity_name', type: 'TEXT' },
      { name: 'metadata', type: 'JSONB' },
      { name: 'created_at', type: 'TIMESTAMPTZ' },
    ],
    rlsPolicies: [
      { op: 'SELECT', name: 'family_audit_logs_select', rule: 'is_family_admin(family_id)' },
      { op: 'INSERT', name: 'family_audit_logs_insert_denied', rule: 'false (SECURITY DEFINER RPC only)' },
    ],
  },
  {
    name: 'audit_logs',
    group: 'SYSTEM',
    primaryKey: 'id',
    description: 'Legacy global audit table (locked RLS)',
    realtime: false,
    softDelete: false,
    columns: [
      { name: 'id', type: 'UUID PK' },
      { name: 'action', type: 'TEXT' },
      { name: 'entity_name', type: 'TEXT' },
      { name: 'metadata', type: 'JSONB' },
      { name: 'created_at', type: 'TIMESTAMPTZ' },
    ],
    rlsPolicies: [
      { op: 'ALL', name: 'audit_logs_locked', rule: 'false (service/RPC only)' },
    ],
  },
  {
    name: 'app_remote_config',
    group: 'ADMIN',
    primaryKey: 'key',
    description: 'Key/value remote config from Migration 005',
    realtime: false,
    softDelete: false,
    columns: [
      { name: 'key', type: 'TEXT PK' },
      { name: 'value_json', type: 'JSONB' },
      { name: 'category', type: 'TEXT' },
      { name: 'description', type: 'TEXT' },
      { name: 'updated_at', type: 'TIMESTAMPTZ' },
    ],
    rlsPolicies: [
      { op: 'SELECT', name: 'app_remote_config_read', rule: 'true' },
      { op: 'ALL', name: 'app_remote_config_admin_write', rule: 'is_zuppi_admin()' },
    ],
  },
  {
    name: 'feature_flags',
    group: 'ADMIN',
    primaryKey: 'flag_key',
    description: 'Kill-switches & percentage rollouts from Migration 005',
    realtime: false,
    softDelete: false,
    columns: [
      { name: 'flag_key', type: 'TEXT PK' },
      { name: 'label', type: 'TEXT' },
      { name: 'category', type: 'TEXT' },
      { name: 'is_enabled', type: 'BOOLEAN' },
      { name: 'rollout_pct', type: 'INT' },
      { name: 'min_app_version', type: 'TEXT' },
    ],
    rlsPolicies: [
      { op: 'SELECT', name: 'feature_flags_read', rule: 'true' },
      { op: 'ALL', name: 'feature_flags_admin_write', rule: 'is_zuppi_admin()' },
    ],
  },
  {
    name: 'app_notifications',
    group: 'ADMIN',
    primaryKey: 'id',
    description: 'Broadcast banners, push notifiers & scheduled announcements',
    realtime: true,
    softDelete: false,
    columns: [
      { name: 'id', type: 'UUID PK' },
      { name: 'title', type: 'TEXT' },
      { name: 'body', type: 'TEXT' },
      { name: 'channel', type: 'VARCHAR(32)' },
      { name: 'priority', type: 'VARCHAR(16)' },
      { name: 'target_audience', type: 'VARCHAR(32)' },
      { name: 'status', type: 'VARCHAR(24)' },
      { name: 'delivered_count', type: 'INT' },
      { name: 'opened_count', type: 'INT' },
    ],
    rlsPolicies: [
      { op: 'SELECT', name: 'app_notifications_read', rule: 'is_zuppi_admin() OR active broadcast' },
      { op: 'ALL', name: 'app_notifications_admin_write', rule: 'is_zuppi_admin()' },
    ],
  },
  {
    name: 'notification_app_policies',
    group: 'ADMIN',
    primaryKey: 'package_name',
    description: 'Remote UPI / Bank / SMS notification allowlist overrides',
    realtime: false,
    softDelete: false,
    columns: [
      { name: 'package_name', type: 'TEXT PK' },
      { name: 'display_name', type: 'TEXT' },
      { name: 'app_group', type: 'VARCHAR(32)' },
      { name: 'parser_profile', type: 'VARCHAR(32)' },
      { name: 'is_enabled', type: 'BOOLEAN' },
      { name: 'messenger_mode', type: 'VARCHAR(32)' },
    ],
    rlsPolicies: [
      { op: 'SELECT', name: 'notification_app_policies_read', rule: 'true' },
      { op: 'ALL', name: 'notification_app_policies_admin_write', rule: 'is_zuppi_admin()' },
    ],
  },
  {
    name: 'admin_audit_logs',
    group: 'ADMIN',
    primaryKey: 'id',
    description: 'Every control toggle, DB mutation & broadcast sent from Dashboard',
    realtime: false,
    softDelete: false,
    columns: [
      { name: 'id', type: 'UUID PK' },
      { name: 'actor_label', type: 'TEXT' },
      { name: 'action', type: 'TEXT' },
      { name: 'entity_name', type: 'TEXT' },
      { name: 'entity_id', type: 'TEXT', nullable: true },
      { name: 'metadata', type: 'JSONB' },
      { name: 'created_at', type: 'TIMESTAMPTZ' },
    ],
    rlsPolicies: [
      { op: 'SELECT', name: 'admin_audit_logs_read', rule: 'is_zuppi_admin()' },
      { op: 'INSERT', name: 'admin_audit_logs_insert', rule: 'is_zuppi_admin()' },
    ],
  },
];

export interface CuratedAppSpec {
  packageName: string;
  displayName: string;
  group: 'UPI_WALLET' | 'BANK_CARD' | 'SMS' | 'MESSAGING';
  parserProfile: 'PAYMENT_APP' | 'BANK_OR_SMS' | 'MESSENGER_STRICT';
  defaultEnabled: boolean;
}

// All 41 curated packages mirrored directly from NotificationAppPolicyStore.kt
export const CURATED_NOTIFICATION_APPS: CuratedAppSpec[] = [
  // UPI & Wallets (18)
  { packageName: 'com.google.android.apps.nbu.paisa.user', displayName: 'Google Pay', group: 'UPI_WALLET', parserProfile: 'PAYMENT_APP', defaultEnabled: true },
  { packageName: 'com.google.android.apps.nbu.paisa.merchant', displayName: 'Google Pay Business', group: 'UPI_WALLET', parserProfile: 'PAYMENT_APP', defaultEnabled: true },
  { packageName: 'com.phonepe.app', displayName: 'PhonePe', group: 'UPI_WALLET', parserProfile: 'PAYMENT_APP', defaultEnabled: true },
  { packageName: 'com.phonepe.app.business', displayName: 'PhonePe Business', group: 'UPI_WALLET', parserProfile: 'PAYMENT_APP', defaultEnabled: true },
  { packageName: 'net.one97.paytm', displayName: 'Paytm', group: 'UPI_WALLET', parserProfile: 'PAYMENT_APP', defaultEnabled: true },
  { packageName: 'com.paytm.business', displayName: 'Paytm Business', group: 'UPI_WALLET', parserProfile: 'PAYMENT_APP', defaultEnabled: true },
  { packageName: 'com.dreamplug.androidapp', displayName: 'CRED', group: 'UPI_WALLET', parserProfile: 'PAYMENT_APP', defaultEnabled: true },
  { packageName: 'in.org.npci.upiapp', displayName: 'BHIM', group: 'UPI_WALLET', parserProfile: 'PAYMENT_APP', defaultEnabled: true },
  { packageName: 'in.amazon.mShop.android.shopping', displayName: 'Amazon Pay (IN)', group: 'UPI_WALLET', parserProfile: 'PAYMENT_APP', defaultEnabled: true },
  { packageName: 'com.amazon.mShop.android.shopping', displayName: 'Amazon Pay', group: 'UPI_WALLET', parserProfile: 'PAYMENT_APP', defaultEnabled: true },
  { packageName: 'com.naviapp', displayName: 'Navi UPI', group: 'UPI_WALLET', parserProfile: 'PAYMENT_APP', defaultEnabled: true },
  { packageName: 'com.mobikwik_new', displayName: 'MobiKwik', group: 'UPI_WALLET', parserProfile: 'PAYMENT_APP', defaultEnabled: true },
  { packageName: 'com.freecharge.android', displayName: 'Freecharge', group: 'UPI_WALLET', parserProfile: 'PAYMENT_APP', defaultEnabled: true },
  { packageName: 'money.super.upi', displayName: 'super.money', group: 'UPI_WALLET', parserProfile: 'PAYMENT_APP', defaultEnabled: true },
  { packageName: 'money.jupiter', displayName: 'Jupiter', group: 'UPI_WALLET', parserProfile: 'PAYMENT_APP', defaultEnabled: true },
  { packageName: 'com.epi.fi', displayName: 'Fi Money', group: 'UPI_WALLET', parserProfile: 'PAYMENT_APP', defaultEnabled: true },
  { packageName: 'indwin.c3.shareapp', displayName: 'slice', group: 'UPI_WALLET', parserProfile: 'PAYMENT_APP', defaultEnabled: true },
  { packageName: 'in.indwealth', displayName: 'INDmoney', group: 'UPI_WALLET', parserProfile: 'PAYMENT_APP', defaultEnabled: true },
  // Banks & Cards (15)
  { packageName: 'com.snapwork.hdfc', displayName: 'HDFC Bank', group: 'BANK_CARD', parserProfile: 'BANK_OR_SMS', defaultEnabled: true },
  { packageName: 'com.hdfcbank.hdfcbankapp', displayName: 'HDFC Bank (New)', group: 'BANK_CARD', parserProfile: 'BANK_OR_SMS', defaultEnabled: true },
  { packageName: 'com.enstage.wibmo.hdfc', displayName: 'PayZapp', group: 'BANK_CARD', parserProfile: 'PAYMENT_APP', defaultEnabled: true },
  { packageName: 'com.sbi.lotusintouch', displayName: 'SBI YONO', group: 'BANK_CARD', parserProfile: 'BANK_OR_SMS', defaultEnabled: true },
  { packageName: 'com.sbi.SBIFreedomPlus', displayName: 'SBI YONO Lite', group: 'BANK_CARD', parserProfile: 'BANK_OR_SMS', defaultEnabled: true },
  { packageName: 'com.csam.icici.bank.imobile', displayName: 'iMobile Pay', group: 'BANK_CARD', parserProfile: 'BANK_OR_SMS', defaultEnabled: true },
  { packageName: 'com.axis.mobile', displayName: 'Axis Mobile', group: 'BANK_CARD', parserProfile: 'BANK_OR_SMS', defaultEnabled: true },
  { packageName: 'com.msf.kbank.mobile', displayName: 'Kotak Bank', group: 'BANK_CARD', parserProfile: 'BANK_OR_SMS', defaultEnabled: true },
  { packageName: 'com.kotak.bank.mobile', displayName: 'Kotak811', group: 'BANK_CARD', parserProfile: 'BANK_OR_SMS', defaultEnabled: true },
  { packageName: 'com.bankofbaroda.mconnect', displayName: 'BOB World', group: 'BANK_CARD', parserProfile: 'BANK_OR_SMS', defaultEnabled: true },
  { packageName: 'com.pnb.pnbone', displayName: 'PNB One', group: 'BANK_CARD', parserProfile: 'BANK_OR_SMS', defaultEnabled: true },
  { packageName: 'com.canarabank.ai1', displayName: 'Canara ai1', group: 'BANK_CARD', parserProfile: 'BANK_OR_SMS', defaultEnabled: true },
  { packageName: 'com.fedmobile', displayName: 'FedMobile', group: 'BANK_CARD', parserProfile: 'BANK_OR_SMS', defaultEnabled: true },
  { packageName: 'com.idfcfirstbank.optimus', displayName: 'IDFC FIRST Bank', group: 'BANK_CARD', parserProfile: 'BANK_OR_SMS', defaultEnabled: true },
  { packageName: 'com.fss.indus', displayName: 'IndusMobile', group: 'BANK_CARD', parserProfile: 'BANK_OR_SMS', defaultEnabled: true },
  // SMS Alerts (5)
  { packageName: 'com.google.android.apps.messaging', displayName: 'Google Messages', group: 'SMS', parserProfile: 'BANK_OR_SMS', defaultEnabled: true },
  { packageName: 'com.android.mms', displayName: 'Android Messages', group: 'SMS', parserProfile: 'BANK_OR_SMS', defaultEnabled: true },
  { packageName: 'com.samsung.android.messaging', displayName: 'Samsung Messages', group: 'SMS', parserProfile: 'BANK_OR_SMS', defaultEnabled: true },
  { packageName: 'com.oneplus.mms', displayName: 'OnePlus Messages', group: 'SMS', parserProfile: 'BANK_OR_SMS', defaultEnabled: true },
  { packageName: 'com.coloros.mms', displayName: 'ColorOS Messages', group: 'SMS', parserProfile: 'BANK_OR_SMS', defaultEnabled: true },
  // Messaging (3 - OFF by default)
  { packageName: 'com.whatsapp', displayName: 'WhatsApp', group: 'MESSAGING', parserProfile: 'MESSENGER_STRICT', defaultEnabled: false },
  { packageName: 'com.whatsapp.w4b', displayName: 'WhatsApp Business', group: 'MESSAGING', parserProfile: 'MESSENGER_STRICT', defaultEnabled: false },
  { packageName: 'org.telegram.messenger', displayName: 'Telegram', group: 'MESSAGING', parserProfile: 'MESSENGER_STRICT', defaultEnabled: false },
];

export interface LiveToolSpec {
  name: string;
  category: 'QUERY' | 'LEDGER' | 'PLANNING' | 'APP_CONTROL' | 'FAMILY';
  description: string;
}

// All 35 Live Voice tools from ZenithLiveToolRegistry.kt
export const LIVE_VOICE_TOOLS: LiveToolSpec[] = [
  { name: 'get_financial_summary', category: 'QUERY', description: 'Compute total income, expenses, and net balance for any date range' },
  { name: 'get_category_breakdown', category: 'QUERY', description: 'Summarize spending grouped by category with percentages' },
  { name: 'search_transactions', category: 'QUERY', description: 'Find transactions by merchant, amount, category, or date (YYYY-MM-DD)' },
  { name: 'get_budgets_status', category: 'QUERY', description: 'Check utilization percentage across all active budgets' },
  { name: 'get_savings_goals', category: 'QUERY', description: 'Read current progress and target dates for savings goals' },
  { name: 'get_upcoming_bills', category: 'QUERY', description: 'List due, overdue, and upcoming Auto-Pay reminders' },
  { name: 'get_smart_briefing', category: 'QUERY', description: 'Generate spoken daily cash flow & safe-to-spend summary' },
  { name: 'log_transaction', category: 'LEDGER', description: 'Record a new expense or income entry from natural English/Tanglish' },
  { name: 'edit_transaction', category: 'LEDGER', description: 'Modify amount, category, title, or payment method of an existing entry' },
  { name: 'delete_transaction', category: 'LEDGER', description: 'Soft-delete a transaction with voice confirmation guard' },
  { name: 'undo_last_transaction', category: 'LEDGER', description: 'Quickly revert the most recently logged transaction' },
  { name: 'duplicate_transaction', category: 'LEDGER', description: 'Clone a past transaction with today timestamp' },
  { name: 'manage_category', category: 'LEDGER', description: 'Create, rename, or update custom spending categories' },
  { name: 'set_budget', category: 'PLANNING', description: 'Create or update monthly/weekly/yearly category budgets' },
  { name: 'manage_savings_goal', category: 'PLANNING', description: 'Add savings goals or deposit contributions' },
  { name: 'add_bill_reminder', category: 'PLANNING', description: 'Schedule a recurring Auto-Pay bill reminder' },
  { name: 'update_bill_reminder', category: 'PLANNING', description: 'Pause, resume, or update due dates and amounts' },
  { name: 'mark_bill_paid', category: 'PLANNING', description: 'Mark reminder paid, advance schedule, and log expense' },
  { name: 'manage_recurring_suggestions', category: 'PLANNING', description: 'Review or dismiss auto-detected recurring subscription patterns' },
  { name: 'get_app_settings', category: 'APP_CONTROL', description: 'Inspect current theme, currency, privacy, and alert preferences' },
  { name: 'update_app_setting', category: 'APP_CONTROL', description: 'Change theme, accent, threshold %, haptics, or defaults by voice' },
  { name: 'manage_home_widgets', category: 'APP_CONTROL', description: 'Show, hide, or reorder Home dashboard widgets' },
  { name: 'navigate_app', category: 'APP_CONTROL', description: 'Jump between Home, Activity, Budgets, Analytics, and Profile' },
  { name: 'run_app_action', category: 'APP_CONTROL', description: 'Trigger exports, cloud sync, UPI scan, or receipt scanner' },
  { name: 'set_balance_privacy', category: 'APP_CONTROL', description: 'Hide or reveal balances across the app' },
  { name: 'switch_ledger_mode', category: 'APP_CONTROL', description: 'Toggle cleanly between Personal and Family ledgers' },
  { name: 'confirm_pending_action', category: 'APP_CONTROL', description: 'Confirm or cancel destructive actions by voice' },
  { name: 'clear_conversation', category: 'APP_CONTROL', description: 'Reset the active voice transcript thread' },
  { name: 'filter_transactions', category: 'APP_CONTROL', description: 'Apply live type/category/date filters on Activity tab' },
  { name: 'set_analytics_range', category: 'APP_CONTROL', description: 'Switch Analytics window (week, month, year, custom)' },
  { name: 'open_app_feature', category: 'APP_CONTROL', description: 'Open Monthly Wrapped, Bill Split, Price Tracker, or UPI sheet' },
  { name: 'manage_pending_upi', category: 'APP_CONTROL', description: 'Approve or dismiss unconfirmed UPI detections' },
  { name: 'end_voice_session', category: 'APP_CONTROL', description: 'Close the live duplex audio session gracefully' },
  { name: 'get_family_breakdown', category: 'FAMILY', description: 'Read shared Family Vault totals and per-member spending' },
  { name: 'send_family_message', category: 'FAMILY', description: 'Post a quick update or budget request into Family Chat' },
];

export const REALTIME_EVENTS = [
  'transaction.created',
  'transaction.updated',
  'transaction.deleted',
  'budget.updated',
  'member.joined',
  'member.removed',
  'message.created',
  'message.deleted',
] as const;

export const AVAILABLE_WIDGETS = [
  { id: 'monthly_cash_flow', label: 'Monthly Cash Flow', desc: 'Net balance, income vs expense delta & sparkline' },
  { id: 'weekly_spend', label: 'Weekly Spend Bar', desc: 'Last 7 days spending velocity comparison' },
  { id: 'budget_progress', label: 'Budget Progress Ring', desc: 'Radial tracker against overall monthly budget' },
  { id: 'safe_to_spend', label: 'Safe-to-Spend', desc: 'Daily remaining allowance after upcoming bills' },
  { id: 'subscriptions_hub', label: 'Subscriptions Hub', desc: 'Monthly recurring burn rate & renewal alerts' },
  { id: 'spend_heatmap', label: '28-Day Spend Heatmap', desc: 'Visual calendar intensity of daily outflows' },
];

export const RPC_CATALOG = [
  {
    name: 'get_admin_overview_stats',
    description: 'Returns global counts and financial aggregates across personal & family ledgers (Migration 005).',
    params: [],
    dangerous: false,
  },
  {
    name: 'get_my_active_family',
    description: 'Loads the active family vault, membership record, and all active members for the authenticated session.',
    params: [],
    dangerous: false,
  },
  {
    name: 'create_family_invitation',
    description: 'Generates a multi-use FAM-XXXXXX QR invite code with expiry and role restriction.',
    params: [
      { key: 'p_family_id', type: 'text', placeholder: 'UUID of target family' },
      { key: 'p_role', type: 'text', placeholder: 'MEMBER or ADMIN' },
      { key: 'p_expires_hours', type: 'number', placeholder: '168' },
      { key: 'p_max_uses', type: 'number', placeholder: '5' },
    ],
    dangerous: false,
  },
  {
    name: 'update_family_member_role',
    description: 'Promotes or demotes an active member between ADMIN and MEMBER.',
    params: [
      { key: 'p_family_id', type: 'text', placeholder: 'Family UUID' },
      { key: 'p_target_user_id', type: 'text', placeholder: 'User UUID' },
      { key: 'p_new_role', type: 'text', placeholder: 'ADMIN or MEMBER' },
    ],
    dangerous: false,
  },
  {
    name: 'remove_family_member',
    description: 'Marks an active member as REMOVED and posts a SYSTEM chat event.',
    params: [
      { key: 'p_family_id', type: 'text', placeholder: 'Family UUID' },
      { key: 'p_target_user_id', type: 'text', placeholder: 'User UUID' },
    ],
    dangerous: true,
  },
  {
    name: 'clear_family_transactions_atomic',
    description: 'Deletes family transactions atomically and logs FAMILY_TRANSACTIONS_CLEARED.',
    params: [{ key: 'p_family_id', type: 'text', placeholder: 'Family UUID' }],
    dangerous: true,
  },
  {
    name: 'close_family',
    description: 'Soft-deletes a family vault, marks all members LEFT, and revokes pending invites.',
    params: [{ key: 'p_family_id', type: 'text', placeholder: 'Family UUID' }],
    dangerous: true,
  },
  {
    name: 'clear_my_personal_ledger',
    description: 'Clears personal transactions, budgets, goals, and reminders for auth.uid().',
    params: [],
    dangerous: true,
  },
];

export const BUNDLED_RELEASES = [
  {
    tagName: 'v2.9.0',
    title: 'com.zuppi.app Identity, Real Release Signing & Browser Updates',
    publishedDate: '2027-01-01',
    isPrerelease: false,
    htmlUrl: 'https://github.com/roshzxn/zuppi-app/releases/tag/v2.9.0',
    apkSizeBytes: 24810240,
    summaryBullets: [
      'Switched Android package ID to com.zuppi.app with zuppi:// deep links (zenith:// legacy alias kept)',
      'Signed with permanent Zuppi release keystore for Play Protect trust',
      'Removed REQUEST_INSTALL_PACKAGES; updates open GitHub Releases safely in browser',
      'Retained opt-in UPI Notification Listener auto-detection and internal broadcasts',
    ],
  },
  {
    tagName: 'v2.8.0',
    title: 'Zuppi Rebrand, Mascot, Tamil/Tanglish Live Voice & Vision Bill Scanner',
    publishedDate: '2026-12-22',
    isPrerelease: false,
    htmlUrl: 'https://github.com/roshzxn/zuppi-app/releases/tag/v2.8.0',
    apkSizeBytes: 24118784,
    summaryBullets: [
      'Electric Lime Zuppi rebrand, adaptive icon, Sora + Inter typography, specular glass cards',
      'Draggable Floating Zuppi with swipe-down minimize and 35 full-app Live Voice tools',
      'Universal Vision AI Bill Scanner saving GST, utility & handwritten bills as 1 itemized entry',
      'Scrubbable Cash Flow curve, 28-day Spend Heatmap, Safe-to-Spend, Wrapped & Bill Split',
    ],
  },
  {
    tagName: 'v2.7.0',
    title: 'Gemini Live Voice, BYOK Security, Widgets & Receipt Modal',
    publishedDate: '2026-12-14',
    isPrerelease: false,
    htmlUrl: 'https://github.com/roshzxn/zuppi-app/releases/tag/v2.7.0',
    apkSizeBytes: 22937600,
    summaryBullets: [
      'Real-time bidirectional Gemini Live Voice AI with barge-in and live captions',
      'Android Keystore AES-256-GCM BYOK key storage (zero bundled API keys)',
      'Proactive Ask Zuppi actions on bill reminders and budget threshold alerts',
      '4x1 Live Voice launcher pill widget and Total Budget radial ring widget',
    ],
  },
  {
    tagName: 'v2.6.0',
    title: 'Google Sign-In, Onboarding Tour & Multilingual Voice Entry',
    publishedDate: '2026-12-08',
    isPrerelease: false,
    htmlUrl: 'https://github.com/roshzxn/zuppi-app/releases/tag/v2.6.0',
    apkSizeBytes: 21504000,
    summaryBullets: [
      'One-tap Google Credential Manager sign-in with OAuth fallback',
      '4-slide onboarding tour leading into Get Started screen',
      'Improved Tanglish & English voice entry parsed cleanly into English',
    ],
  },
  {
    tagName: 'v2.5.0',
    title: 'Liquid Glass Splash, Barcode Price Tracker & Dynamic Categories',
    publishedDate: '2026-12-02',
    isPrerelease: false,
    htmlUrl: 'https://github.com/roshzxn/zuppi-app/releases/tag/v2.5.0',
    apkSizeBytes: 20480000,
    summaryBullets: [
      'Barcode & Item Price Tracker sheet wired to Receipt Scanner and Profile tools',
      'Enforced Default Payment Method, Budget Alert Threshold %, and JSON export',
      'Interactive Date & Time picker with custom categories',
    ],
  },
];

export const ACCENT_PRESETS = [
  { id: 'ZUPPI_LIME', label: 'Zuppi Lime', color: '#B6FF3B' },
  { id: 'INDIGO', label: 'Indigo', color: '#6366F1' },
  { id: 'EMERALD', label: 'Emerald', color: '#10B981' },
  { id: 'ROSHZEN', label: 'RoshZen', color: '#9333EA' },
  { id: 'CYAN', label: 'Cyan', color: '#06B6D4' },
  { id: 'AMBER', label: 'Gold', color: '#F59E0B' },
] as const;

export const PAYMENT_METHODS = ['UPI', 'Cash', 'Credit Card', 'Debit Card', 'Bank Transfer'];

export const MIGRATION_005_SQL = `-- Zuppi Migration 005: Admin Dashboard, Notifiers & Remote Controls
-- File: supabase/migrations/005_admin_dashboard.sql
-- Run this additive script in Supabase Dashboard -> SQL Editor.
-- Tables added:
--   1. public.admin_users (SUPER_ADMIN / ADMIN / VIEWER allowlist)
--   2. public.app_remote_config (key/value remote configuration)
--   3. public.feature_flags (kill-switches & rollout % flags)
--   4. public.app_notifications (push/banner/popup/broadcast queue)
--   5. public.notification_app_policies (remote UPI allowlist overrides)
--   6. public.admin_audit_logs (complete admin activity trail)
-- RPC added:
--   public.get_admin_overview_stats()
--
-- After running 005_admin_dashboard.sql, grant yourself admin access:
-- INSERT INTO public.admin_users (user_id, role, display_name)
-- VALUES ('<YOUR_AUTH_USER_UUID>', 'SUPER_ADMIN', 'Owner');`;

export const SCHEMA_MIGRATIONS = [
  { file: 'supabase/schema.sql', label: 'Master Schema (2,129 lines)', desc: 'All 16 core tables, non-recursive RLS, Realtime publication & atomic RPCs' },
  { file: 'supabase/migrations/002_family_mode.sql', label: '002 — Family Mode', desc: 'Dedicated family ledger, WhatsApp-style chat, member roles & strict RLS' },
  { file: 'supabase/migrations/003_delete_and_clear_fix.sql', label: '003 — Delete & Clear Fix', desc: 'Hardened DELETE RLS + delete_my_personal_transaction & clear_my_personal_ledger RPCs' },
  { file: 'supabase/migrations/004_publish_readiness.sql', label: '004 — Publish Readiness', desc: 'Multi-use QR invites (max_uses), custom_label parity & delete_my_account RPC' },
  { file: 'supabase/migrations/005_admin_dashboard.sql', label: '005 — Admin Dashboard (New)', desc: 'Admin roles, remote config, feature flags, broadcast notifiers & audit trail' },
];
