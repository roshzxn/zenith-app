export type ThemeMode = 'dark' | 'oled' | 'light';
export type AccentPreset = 'ZUPPI_LIME' | 'INDIGO' | 'EMERALD' | 'ROSHZEN' | 'CYAN' | 'AMBER';
export type FontPreset = 'ZENITH_SANS' | 'TECHNICAL' | 'EDITORIAL' | 'SYSTEM';
export type MotionSpec = 'FLUID' | 'CRISP' | 'REDUCED';
export type CardDensity = 'COMFORTABLE' | 'COMPACT';
export type NumberFormatStyle = 'INTERNATIONAL' | 'INDIAN';
export type CurrencySymbol = '₹' | '$' | '€' | '£' | '¥';

export type NavSectionId =
  | 'overview'
  | 'database'
  | 'notifications'
  | 'upi'
  | 'families'
  | 'ai'
  | 'controls'
  | 'releases'
  | 'insights'
  | 'connection';

export type TableName =
  | 'profiles'
  | 'transactions'
  | 'categories'
  | 'budgets'
  | 'savings_goals'
  | 'savings_contributions'
  | 'auto_pay_reminders'
  | 'families'
  | 'family_members'
  | 'family_invitations'
  | 'family_categories'
  | 'family_transactions'
  | 'family_budgets'
  | 'family_messages'
  | 'family_audit_logs'
  | 'audit_logs'
  | 'app_remote_config'
  | 'feature_flags'
  | 'app_notifications'
  | 'notification_app_policies'
  | 'admin_audit_logs';

export type DbRow = Record<string, unknown>;

export interface ProfileRow extends DbRow {
  id: string;
  email: string;
  full_name: string;
  avatar_url: string | null;
  created_at: string;
  updated_at: string;
}

export interface FamilyRow extends DbRow {
  id: string;
  name: string;
  avatar_emoji: string;
  family_label: string;
  description: string;
  owner_id: string | null;
  created_by: string | null;
  monthly_budget_limit: number;
  is_deleted: boolean;
  created_at: string;
  updated_at: string;
}

export interface FamilyMemberRow extends DbRow {
  id: string;
  family_id: string;
  user_id: string;
  name: string;
  display_name: string;
  member_label: string;
  avatar_emoji: string;
  avatar_color: string;
  role: 'OWNER' | 'ADMIN' | 'MEMBER';
  status: 'ACTIVE' | 'REMOVED' | 'LEFT';
  is_active: boolean;
  joined_at: string;
  updated_at: string;
}

export interface FamilyInvitationRow extends DbRow {
  id: string;
  family_id: string;
  invited_email: string;
  invite_code: string;
  invite_token: string;
  role: 'ADMIN' | 'MEMBER';
  status: 'PENDING' | 'ACCEPTED' | 'REVOKED' | 'EXPIRED';
  max_uses: number;
  uses_count: number;
  invited_by: string | null;
  accepted_by: string | null;
  expires_at: string;
  created_at: string;
}

export interface CategoryRow extends DbRow {
  id: string;
  family_id: string | null;
  user_id: string | null;
  name: string;
  icon: string;
  icon_name: string;
  color: string;
  color_hex: string;
  type: 'EXPENSE' | 'INCOME';
  is_default: boolean;
  created_at: string;
}

export interface TransactionRow extends DbRow {
  id: string;
  finance_scope: 'PERSONAL' | 'FAMILY';
  family_id: string | null;
  user_id: string | null;
  paid_by_name: string;
  title: string;
  description: string;
  custom_label: string;
  amount: number;
  type: 'EXPENSE' | 'INCOME';
  transaction_type: 'EXPENSE' | 'INCOME';
  category: string;
  payment_method: string;
  upi_id: string | null;
  upi_transaction_id: string | null;
  transaction_date: string;
  sync_version: number;
  is_deleted: boolean;
  created_at: string;
  updated_at: string;
}

export interface FamilyTransactionRow extends DbRow {
  id: string;
  family_id: string;
  created_by: string | null;
  paid_by: string | null;
  created_by_name: string;
  paid_by_name: string;
  transaction_type: 'EXPENSE' | 'INCOME';
  amount: number;
  category_name: string;
  title: string;
  description: string;
  custom_label: string;
  payment_method: string;
  upi_id: string | null;
  upi_transaction_id: string | null;
  transaction_date: string;
  client_tx_id: string;
  sync_version: number;
  is_deleted: boolean;
  created_at: string;
  updated_at: string;
}

export interface BudgetRow extends DbRow {
  id: string;
  finance_scope: 'PERSONAL' | 'FAMILY';
  family_id: string | null;
  user_id: string | null;
  name: string;
  category_name: string;
  monthly_limit: number;
  amount: number;
  month_year: string;
  period_type: 'MONTHLY' | 'WEEKLY' | 'YEARLY' | 'CUSTOM';
  custom_period_name: string;
  is_deleted: boolean;
  created_at: string;
  updated_at: string;
}

export interface FamilyBudgetRow extends DbRow {
  id: string;
  family_id: string;
  category_name: string;
  monthly_limit: number;
  month_year: string;
  period_type: string;
  custom_period_name: string;
  is_deleted: boolean;
  updated_at: string;
}

export interface SavingsGoalRow extends DbRow {
  id: string;
  finance_scope: 'PERSONAL' | 'FAMILY';
  user_id: string | null;
  name: string;
  title: string;
  target_amount: number;
  current_amount: number;
  target_date: string;
  icon_name: string;
  color_hex: string;
  is_deleted: boolean;
  created_at: string;
  updated_at: string;
}

export interface AutoPayReminderRow extends DbRow {
  id: string;
  finance_scope: 'PERSONAL' | 'FAMILY';
  family_id: string | null;
  user_id: string | null;
  title: string;
  amount: number;
  category: string;
  payment_method: string;
  frequency: 'MONTHLY' | 'WEEKLY' | 'QUARTERLY' | 'YEARLY' | 'ONE_TIME';
  due_day_of_month: number;
  next_due_date: string;
  is_auto_debit: boolean;
  reminder_days_before: number;
  is_paused: boolean;
  last_paid_date: string | null;
  notes: string;
  is_deleted: boolean;
  created_at: string;
  updated_at: string;
}

export interface FamilyMessageRow extends DbRow {
  id: string;
  family_id: string;
  sender_user_id: string | null;
  sender_name: string;
  sender_avatar: string;
  message_type: 'TEXT' | 'EXPENSE_SHARE' | 'SYSTEM';
  body: string;
  related_transaction_id: string | null;
  client_msg_id: string;
  is_deleted: boolean;
  created_at: string;
}

export interface AuditLogRow extends DbRow {
  id: string;
  family_id?: string | null;
  actor_user_id: string | null;
  actor_label?: string;
  action: string;
  entity_name: string;
  entity_id: string | null;
  metadata: Record<string, unknown>;
  created_at: string;
}

export interface FeatureFlagRow extends DbRow {
  flag_key: string;
  label: string;
  category: string;
  is_enabled: boolean;
  rollout_pct: number;
  min_app_version: string;
  description: string;
  updated_at: string;
}

export interface RemoteConfigRow extends DbRow {
  key: string;
  value_json: unknown;
  category: string;
  description: string;
  updated_at: string;
}

export interface AppNotificationRow extends DbRow {
  id: string;
  title: string;
  body: string;
  channel: 'IN_APP_BANNER' | 'HOME_POPUP' | 'PUSH_ALERT' | 'REALTIME_BROADCAST' | 'FAMILY_SYSTEM_CHAT';
  priority: 'INFO' | 'PROMO' | 'WARNING' | 'CRITICAL';
  target_audience: 'ALL_USERS' | 'ACTIVE_FAMILIES' | 'PERSONAL_ONLY' | 'VERSION_BELOW' | 'SINGLE_USER' | 'SINGLE_FAMILY';
  target_id: string | null;
  target_version: string | null;
  deep_link: string;
  voice_context_prompt: string;
  status: 'DRAFT' | 'SCHEDULED' | 'QUEUED' | 'SENT' | 'CANCELLED' | 'FAILED';
  scheduled_for: string | null;
  expires_at: string | null;
  cooldown_hours: number;
  delivered_count: number;
  opened_count: number;
  created_at: string;
  sent_at: string | null;
}

export interface NotificationAppPolicyRow extends DbRow {
  package_name: string;
  display_name: string;
  app_group: 'UPI_WALLET' | 'BANK_CARD' | 'SMS' | 'MESSAGING' | 'OTHER';
  parser_profile: 'PAYMENT_APP' | 'BANK_OR_SMS' | 'MESSENGER_STRICT';
  is_enabled: boolean;
  messenger_mode: 'OFF' | 'STRICT_BANK_ALERTS_ONLY' | 'ALL_FINANCIAL';
  updated_at: string;
}

export interface PendingUpiDetection {
  id: string;
  sourceApp: string;
  packageName: string;
  merchant: string;
  amount: number;
  type: 'EXPENSE' | 'INCOME';
  category: string;
  upiId: string;
  utr: string;
  rawText: string;
  confidence: number;
  detectedAt: string;
}

export interface RealtimeEventItem {
  id: string;
  topic: string;
  event: string;
  actorUserId: string;
  entityId: string | null;
  sentAt: string;
  direction: 'IN' | 'OUT';
}

export interface ParserDiagnostic {
  id: string;
  appName: string;
  packageName: string;
  decision: string;
  accepted: boolean;
  timestamp: string;
}

export interface AppSettingsState {
  themeMode: ThemeMode;
  accentPreset: AccentPreset;
  fontPreset: FontPreset;
  motionSpec: MotionSpec;
  cardDensity: CardDensity;
  currencySymbol: CurrencySymbol;
  numberFormatStyle: NumberFormatStyle;
  defaultPaymentMethod: string;
  defaultStartTab: number;
  defaultUpiAppPackage: string;
  isNotificationsEnabled: boolean;
  isHapticsEnabled: boolean;
  isAppLockEnabled: boolean;
  maskBalancesOnLaunch: boolean;
  isBalanceHidden: boolean;
  recentsPrivacyEnabled: boolean;
  isUpiAutoDetectionEnabled: boolean;
  isUpiInstantAutoSaveEnabled: boolean;
  budgetAlertThresholdPct: number;
  alertCooldownHours: number;
  messengerFilterMode: 'OFF' | 'STRICT_BANK_ALERTS_ONLY' | 'ALL_FINANCIAL';
  liveVoiceName: 'Zephyr' | 'Kore' | 'Puck' | 'Aoede' | 'Charon';
  liveVoiceModel: string;
  liveShowCaptions: boolean;
  liveTokenTtlMinutes: number;
  liveByokEnabled: boolean;
  visionItemizedSingleEntry: boolean;
  visionTamilEnglishOcr: boolean;
  barcodePriceSync: boolean;
  minSupportedVersion: string;
  updateSnoozeHours: number;
  includePrereleases: boolean;
  forceUpdateGate: boolean;
  enabledWidgets: string[];
  enabledLiveTools: string[];
}

export interface SupabaseConnectionConfig {
  url: string;
  key: string;
  keyType: 'anon' | 'service_role';
  rememberInLocalStorage: boolean;
  mode: 'sandbox' | 'live';
  connectedEmail?: string;
}

export interface ToastMessage {
  id: string;
  kind: 'success' | 'error' | 'warning' | 'info';
  title: string;
  detail?: string;
}

export interface DatabaseState {
  profiles: ProfileRow[];
  families: FamilyRow[];
  family_members: FamilyMemberRow[];
  family_invitations: FamilyInvitationRow[];
  categories: CategoryRow[];
  family_categories: DbRow[];
  transactions: TransactionRow[];
  family_transactions: FamilyTransactionRow[];
  budgets: BudgetRow[];
  family_budgets: FamilyBudgetRow[];
  savings_goals: SavingsGoalRow[];
  savings_contributions: DbRow[];
  auto_pay_reminders: AutoPayReminderRow[];
  family_messages: FamilyMessageRow[];
  family_audit_logs: AuditLogRow[];
  audit_logs: AuditLogRow[];
  app_remote_config: RemoteConfigRow[];
  feature_flags: FeatureFlagRow[];
  app_notifications: AppNotificationRow[];
  notification_app_policies: NotificationAppPolicyRow[];
  admin_audit_logs: AuditLogRow[];
}
