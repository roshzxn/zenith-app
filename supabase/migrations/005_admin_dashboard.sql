-- =============================================================================
-- ZUPPI FINANCE — MIGRATION 005: ADMIN DASHBOARD, NOTIFIERS & REMOTE CONTROLS
-- Targets: PostgreSQL 15+ / Supabase (Idempotent & Strictly Additive)
-- Does NOT alter or break any existing Android app tables or RLS policies.
-- =============================================================================

CREATE EXTENSION IF NOT EXISTS "pgcrypto";

-- 1. Admin Users Allowlist (gates elevated dashboard operations when using Auth)
CREATE TABLE IF NOT EXISTS public.admin_users (
    user_id UUID PRIMARY KEY REFERENCES public.profiles(id) ON DELETE CASCADE,
    role VARCHAR(32) NOT NULL DEFAULT 'ADMIN' CHECK (role IN ('SUPER_ADMIN', 'ADMIN', 'VIEWER')),
    display_name TEXT NOT NULL DEFAULT 'Admin',
    notes TEXT NOT NULL DEFAULT '',
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

-- 2. Non-recursive helper to check admin access
CREATE OR REPLACE FUNCTION public.is_zuppi_admin()
RETURNS BOOLEAN
LANGUAGE sql
STABLE
SECURITY DEFINER
SET search_path = public
AS $$
    SELECT EXISTS (
        SELECT 1
        FROM public.admin_users au
        WHERE au.user_id = auth.uid()
          AND au.role IN ('SUPER_ADMIN', 'ADMIN')
    );
$$;

-- 3. Global Remote Config & App Controls
CREATE TABLE IF NOT EXISTS public.app_remote_config (
    key TEXT PRIMARY KEY,
    value_json JSONB NOT NULL DEFAULT '{}'::jsonb,
    category TEXT NOT NULL DEFAULT 'GENERAL',
    description TEXT NOT NULL DEFAULT '',
    updated_by UUID REFERENCES public.profiles(id) ON DELETE SET NULL,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

-- 4. Feature Flags (kill-switches, rollouts, live voice tool controls)
CREATE TABLE IF NOT EXISTS public.feature_flags (
    flag_key TEXT PRIMARY KEY,
    label TEXT NOT NULL,
    category TEXT NOT NULL DEFAULT 'CORE',
    is_enabled BOOLEAN NOT NULL DEFAULT TRUE,
    rollout_pct INT NOT NULL DEFAULT 100 CHECK (rollout_pct BETWEEN 0 AND 100),
    min_app_version TEXT NOT NULL DEFAULT '2.0.0',
    description TEXT NOT NULL DEFAULT '',
    updated_by UUID REFERENCES public.profiles(id) ON DELETE SET NULL,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

-- 5. Centralized Notifications & Broadcast Notifiers Queue
CREATE TABLE IF NOT EXISTS public.app_notifications (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    title TEXT NOT NULL CHECK (length(trim(title)) BETWEEN 1 AND 160),
    body TEXT NOT NULL CHECK (length(trim(body)) BETWEEN 1 AND 1000),
    channel VARCHAR(32) NOT NULL DEFAULT 'IN_APP_BANNER'
        CHECK (channel IN ('IN_APP_BANNER', 'HOME_POPUP', 'PUSH_ALERT', 'REALTIME_BROADCAST', 'FAMILY_SYSTEM_CHAT')),
    priority VARCHAR(16) NOT NULL DEFAULT 'INFO'
        CHECK (priority IN ('INFO', 'PROMO', 'WARNING', 'CRITICAL')),
    target_audience VARCHAR(32) NOT NULL DEFAULT 'ALL_USERS'
        CHECK (target_audience IN ('ALL_USERS', 'ACTIVE_FAMILIES', 'PERSONAL_ONLY', 'VERSION_BELOW', 'SINGLE_USER', 'SINGLE_FAMILY')),
    target_id TEXT,
    target_version TEXT,
    deep_link TEXT DEFAULT 'zuppi://tab/0',
    voice_context_prompt TEXT DEFAULT '',
    status VARCHAR(24) NOT NULL DEFAULT 'QUEUED'
        CHECK (status IN ('DRAFT', 'SCHEDULED', 'QUEUED', 'SENT', 'CANCELLED', 'FAILED')),
    scheduled_for TIMESTAMPTZ,
    expires_at TIMESTAMPTZ,
    cooldown_hours INT NOT NULL DEFAULT 20,
    delivered_count INT NOT NULL DEFAULT 0,
    opened_count INT NOT NULL DEFAULT 0,
    created_by UUID REFERENCES public.profiles(id) ON DELETE SET NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    sent_at TIMESTAMPTZ
);

CREATE INDEX IF NOT EXISTS idx_app_notifications_status_sched
    ON public.app_notifications (status, scheduled_for DESC);

-- 6. UPI / SMS Notification Policy Overrides (synced to clients optionally)
CREATE TABLE IF NOT EXISTS public.notification_app_policies (
    package_name TEXT PRIMARY KEY,
    display_name TEXT NOT NULL,
    app_group VARCHAR(32) NOT NULL DEFAULT 'UPI_WALLET',
    parser_profile VARCHAR(32) NOT NULL DEFAULT 'PAYMENT_APP',
    is_enabled BOOLEAN NOT NULL DEFAULT TRUE,
    messenger_mode VARCHAR(32) NOT NULL DEFAULT 'OFF',
    updated_by UUID REFERENCES public.profiles(id) ON DELETE SET NULL,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

-- 7. Dashboard Admin Audit Trail
CREATE TABLE IF NOT EXISTS public.admin_audit_logs (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    actor_user_id UUID REFERENCES public.profiles(id) ON DELETE SET NULL,
    actor_label TEXT NOT NULL DEFAULT 'Admin Dashboard',
    action TEXT NOT NULL,
    entity_name TEXT NOT NULL,
    entity_id TEXT,
    metadata JSONB NOT NULL DEFAULT '{}'::jsonb,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_admin_audit_logs_created_at
    ON public.admin_audit_logs (created_at DESC);

-- =============================================================================
-- ROW LEVEL SECURITY (RLS)
-- =============================================================================
ALTER TABLE public.admin_users ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.app_remote_config ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.feature_flags ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.app_notifications ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.notification_app_policies ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.admin_audit_logs ENABLE ROW LEVEL SECURITY;

DROP POLICY IF EXISTS "admin_users_read" ON public.admin_users;
CREATE POLICY "admin_users_read" ON public.admin_users
    FOR SELECT TO authenticated
    USING (user_id = auth.uid() OR public.is_zuppi_admin());

DROP POLICY IF EXISTS "app_remote_config_read" ON public.app_remote_config;
CREATE POLICY "app_remote_config_read" ON public.app_remote_config
    FOR SELECT TO anon, authenticated
    USING (TRUE);

DROP POLICY IF EXISTS "app_remote_config_admin_write" ON public.app_remote_config;
CREATE POLICY "app_remote_config_admin_write" ON public.app_remote_config
    FOR ALL TO authenticated
    USING (public.is_zuppi_admin())
    WITH CHECK (public.is_zuppi_admin());

DROP POLICY IF EXISTS "feature_flags_read" ON public.feature_flags;
CREATE POLICY "feature_flags_read" ON public.feature_flags
    FOR SELECT TO anon, authenticated
    USING (TRUE);

DROP POLICY IF EXISTS "feature_flags_admin_write" ON public.feature_flags;
CREATE POLICY "feature_flags_admin_write" ON public.feature_flags
    FOR ALL TO authenticated
    USING (public.is_zuppi_admin())
    WITH CHECK (public.is_zuppi_admin());

DROP POLICY IF EXISTS "app_notifications_read" ON public.app_notifications;
CREATE POLICY "app_notifications_read" ON public.app_notifications
    FOR SELECT TO authenticated
    USING (
        public.is_zuppi_admin()
        OR (
            status IN ('SENT', 'QUEUED')
            AND (expires_at IS NULL OR expires_at > NOW())
            AND (target_audience IN ('ALL_USERS', 'PERSONAL_ONLY', 'ACTIVE_FAMILIES', 'VERSION_BELOW') OR target_id = auth.uid()::text)
        )
    );

DROP POLICY IF EXISTS "app_notifications_admin_write" ON public.app_notifications;
CREATE POLICY "app_notifications_admin_write" ON public.app_notifications
    FOR ALL TO authenticated
    USING (public.is_zuppi_admin())
    WITH CHECK (public.is_zuppi_admin());

DROP POLICY IF EXISTS "notification_app_policies_read" ON public.notification_app_policies;
CREATE POLICY "notification_app_policies_read" ON public.notification_app_policies
    FOR SELECT TO anon, authenticated
    USING (TRUE);

DROP POLICY IF EXISTS "notification_app_policies_admin_write" ON public.notification_app_policies;
CREATE POLICY "notification_app_policies_admin_write" ON public.notification_app_policies
    FOR ALL TO authenticated
    USING (public.is_zuppi_admin())
    WITH CHECK (public.is_zuppi_admin());

DROP POLICY IF EXISTS "admin_audit_logs_read" ON public.admin_audit_logs;
CREATE POLICY "admin_audit_logs_read" ON public.admin_audit_logs
    FOR SELECT TO authenticated
    USING (public.is_zuppi_admin());

DROP POLICY IF EXISTS "admin_audit_logs_insert" ON public.admin_audit_logs;
CREATE POLICY "admin_audit_logs_insert" ON public.admin_audit_logs
    FOR INSERT TO authenticated
    WITH CHECK (public.is_zuppi_admin());

-- =============================================================================
-- SEED DEFAULT REMOTE CONFIG & FEATURE FLAGS (Idempotent)
-- =============================================================================
INSERT INTO public.app_remote_config (key, value_json, category, description) VALUES
    ('budget_alert_threshold_pct', '85'::jsonb, 'NOTIFICATIONS', 'Default percentage threshold to trigger budget warning alerts'),
    ('alert_cooldown_hours', '20'::jsonb, 'NOTIFICATIONS', 'Minimum hours between duplicate bill or budget alert notifications'),
    ('min_supported_version', '"2.7.0"'::jsonb, 'RELEASES', 'Minimum app version permitted without upgrade prompt'),
    ('latest_release_tag', '"v2.9.0"'::jsonb, 'RELEASES', 'Latest stable release tag on GitHub Releases'),
    ('update_snooze_hours', '24'::jsonb, 'RELEASES', 'Hours to snooze the Home update banner after tapping Later'),
    ('live_voice_model', '"models/gemini-live-1"'::jsonb, 'AI_VOICE', 'Default Gemini Live bidirectional audio model'),
    ('live_voice_default', '"Zephyr"'::jsonb, 'AI_VOICE', 'Default expressive voice preset for Zuppi Live'),
    ('whatsapp_filter_mode', '"OFF"'::jsonb, 'UPI_POLICY', 'Default messenger notification filter policy'),
    ('maintenance_message', '""'::jsonb, 'SYSTEM', 'Optional banner shown when maintenance_mode flag is enabled')
ON CONFLICT (key) DO NOTHING;

INSERT INTO public.feature_flags (flag_key, label, category, is_enabled, rollout_pct, min_app_version, description) VALUES
    ('live_voice_enabled', 'Zuppi Live Voice AI', 'AI_VOICE', TRUE, 100, '2.7.0', 'Real-time Gemini Live speech-to-speech assistant with 35 ledger tools'),
    ('vision_bill_scanner', 'Universal Vision Bill Scanner', 'AI_VOICE', TRUE, 100, '2.8.0', 'Itemized GST, utility, Tamil/English and handwritten receipt scanner'),
    ('family_mode_enabled', 'Family Vault & Realtime Chat', 'FAMILY', TRUE, 100, '2.0.0', 'Shared family ledger, QR invites, role management, and live chat'),
    ('upi_auto_detection', 'Auto-Track UPI Payments', 'UPI_POLICY', TRUE, 100, '2.1.0', 'On-device notification listener for UPI apps, banks, and SMS alerts'),
    ('upi_instant_auto_save', 'UPI Instant Auto-Save', 'UPI_POLICY', FALSE, 50, '2.5.0', 'Automatically save high-confidence UPI debits without confirmation modal'),
    ('monthly_wrapped', 'Monthly Wrapped Recap', 'ANALYTICS', TRUE, 100, '2.8.0', 'Interactive monthly spending story and merchant recap'),
    ('bill_split_sheet', 'Bill Split Sheet', 'ANALYTICS', TRUE, 100, '2.8.0', 'Split restaurant or group bills across members with quick settlement'),
    ('barcode_price_tracker', 'Barcode & Item Price Tracker', 'UTILITY', TRUE, 100, '2.5.0', 'Track recurring product prices via ML Kit barcode scanning'),
    ('github_update_checker', 'GitHub Releases Update Checker', 'RELEASES', TRUE, 100, '2.3.0', 'Check GitHub Releases and prompt users via Home banner & Profile badge'),
    ('maintenance_mode', 'Maintenance Mode Kill-Switch', 'SYSTEM', FALSE, 100, '2.0.0', 'Pause cloud mutations and display maintenance banner across clients'),
    ('read_only_ledger', 'Read-Only Cloud Ledger', 'SYSTEM', FALSE, 100, '2.0.0', 'Allow reads while temporarily blocking inserts/updates during migrations'),
    ('telemetry_debug_banner', 'Debug Sync Telemetry Banner', 'SYSTEM', FALSE, 10, '2.8.0', 'Display sync version and latency indicator inside Profile screen')
ON CONFLICT (flag_key) DO NOTHING;

-- =============================================================================
-- ADMIN ANALYTICS RPC (Requires is_zuppi_admin or service_role)
-- =============================================================================
CREATE OR REPLACE FUNCTION public.get_admin_overview_stats()
RETURNS JSONB
LANGUAGE plpgsql
STABLE
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE
    v_is_service BOOLEAN := coalesce(current_setting('request.jwt.claim.role', true), '') = 'service_role';
BEGIN
    IF NOT v_is_service AND NOT public.is_zuppi_admin() THEN
        RAISE EXCEPTION 'Admin privileges required.';
    END IF;

    RETURN jsonb_build_object(
        'profiles_count', (SELECT count(*) FROM public.profiles),
        'families_active', (SELECT count(*) FROM public.families WHERE NOT is_deleted),
        'family_members_active', (SELECT count(*) FROM public.family_members WHERE status = 'ACTIVE' AND is_active = TRUE),
        'transactions_count', (SELECT count(*) FROM public.transactions WHERE NOT is_deleted),
        'family_transactions_count', (SELECT count(*) FROM public.family_transactions WHERE NOT is_deleted),
        'budgets_count', (SELECT count(*) FROM public.budgets WHERE NOT is_deleted),
        'savings_goals_count', (SELECT count(*) FROM public.savings_goals WHERE NOT is_deleted),
        'auto_pay_reminders_active', (SELECT count(*) FROM public.auto_pay_reminders WHERE NOT is_deleted AND NOT is_paused),
        'family_messages_count', (SELECT count(*) FROM public.family_messages WHERE NOT is_deleted),
        'pending_invitations', (SELECT count(*) FROM public.family_invitations WHERE status = 'PENDING'),
        'total_personal_expense', coalesce((SELECT sum(amount) FROM public.transactions WHERE NOT is_deleted AND upper(coalesce(transaction_type, type, 'EXPENSE')) = 'EXPENSE'), 0),
        'total_personal_income', coalesce((SELECT sum(amount) FROM public.transactions WHERE NOT is_deleted AND upper(coalesce(transaction_type, type, 'EXPENSE')) = 'INCOME'), 0),
        'total_family_expense', coalesce((SELECT sum(amount) FROM public.family_transactions WHERE NOT is_deleted AND transaction_type = 'EXPENSE'), 0),
        'generated_at', NOW()
    );
END;
$$;

REVOKE ALL ON FUNCTION public.is_zuppi_admin() FROM PUBLIC;
REVOKE ALL ON FUNCTION public.get_admin_overview_stats() FROM PUBLIC;
GRANT EXECUTE ON FUNCTION public.is_zuppi_admin() TO authenticated;
GRANT EXECUTE ON FUNCTION public.get_admin_overview_stats() TO authenticated;
