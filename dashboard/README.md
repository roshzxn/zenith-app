# Zuppi Command Center (Web Dashboard)

Admin control center for **Zuppi (`com.zuppi.app` v2.9.0)** built with React, TypeScript, Vite, Vanilla CSS, and `@supabase/supabase-js`.

## Included Modules

1. **Overview** — Cash flow KPIs, scrubbable Daily Cash Flow Trend curve, Radial Budget Gauge, 28-day Spend Heatmap, Category Breakdown, Due Bill Notifiers, and Top Merchants.
2. **Database Studio** — CRUD table browser for all 16 core Supabase tables + 5 admin control tables, search/sort/soft-delete/restore/bulk actions, JSON row editor, Sandbox SQL runner, Stored Procedure (RPC) launcher, Schema & RLS inspector, JSON/CSV backup & restore, and migration scripts.
3. **Notifications & Alert Engine** — Broadcast & Push Composer with live Android notification shade preview, browser OS notification test, Auto-Pay reminders manager, budget threshold slider (`50%–100%`), cooldown window, and delivery log.
4. **UPI & SMS Policy Engine** — All 41 curated apps (`NotificationAppPolicyStore.kt`), presets, WhatsApp filter mode (`OFF`, `STRICT_BANK_ALERTS_ONLY`, `ALL_FINANCIAL`), live notification parser sandbox, pending UPI queue, and diagnostics.
5. **Family Vaults & Realtime** — Vault budgets, member role manager, scannable `zuppi://join` QR invite creator, group chat moderator, and Realtime broadcast bus monitor/tester.
6. **AI, Live Voice & Edge Controls** — Voice presets, model/BYOK/TTL settings, Vision Bill Scanner controls, `gemini-live-token` Edge Function tester, and all 35 Live Voice tool toggles.
7. **Advanced Controls & Feature Flags** — All app preferences, privacy/security locks (`FLAG_SECURE`, App Lock, Masked Balances), live Theme/Accent/Font/Motion/Density studio, Home widgets, feature flags with rollout sliders, and remote config editor.
8. **Releases & Deep Links** — Live GitHub Releases checker with bundled `v2.5.0–v2.9.0` changelog fallback, update gate policy, and `zuppi://` / `zenith://` deep link & QR builder.
9. **Audit Logs, Tools & Reports** — Unified audit trail, Safe-to-Spend daily allowance, Subscriptions burn rate, Bill Split calculator, and CSV / Markdown / JSON exports.
10. **Supabase Connection** — Seamless switch between `localStorage` **Sandbox Mode** and **Live Supabase** with table accessibility matrix and stress-seed tools.

## Quick Start

```bash
cd dashboard
npm install
npm run dev
```

## Connecting Live Supabase

1. Run [`../supabase/migrations/005_admin_dashboard.sql`](../supabase/migrations/005_admin_dashboard.sql) in the Supabase SQL Editor (strictly additive — does not modify existing Android tables).
2. Grant yourself admin access:
   ```sql
   INSERT INTO public.admin_users (user_id, role, display_name)
   VALUES ('<YOUR_AUTH_USER_UUID>', 'SUPER_ADMIN', 'Owner');
   ```
3. Open **Supabase Setup** in the dashboard and enter your Project URL and API key (or copy `.env.example` keys into `dashboard/.env` as `VITE_SUPABASE_URL` and `VITE_SUPABASE_ANON_KEY`). Never deploy a Service Role key publicly.
