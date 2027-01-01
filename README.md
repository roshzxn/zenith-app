<p align="center">
  <img src="docs/readme/banner.png" alt="Zenith: your money and your family's, clear at a glance" width="100%">
</p>

<h3 align="center">An offline-first personal & family expense tracker for Android, built for UPI.</h3>

<p align="center">
  <a href="https://github.com/roshzxn/zuppi-app/releases/latest"><img src="https://img.shields.io/github/v/release/roshzxn/zuppi-app?label=download%20APK&color=E5484D" alt="Download the latest APK"></a>
  <img src="https://img.shields.io/badge/Android-7.0%2B%20(minSdk%2024)-3DDC84?logo=android&logoColor=white" alt="Android 7.0 or newer">
  <img src="https://img.shields.io/badge/Kotlin-Jetpack_Compose-7F52FF?logo=kotlin&logoColor=white" alt="Kotlin and Jetpack Compose">
  <a href="https://github.com/roshzxn/zuppi-app/stargazers"><img src="https://img.shields.io/github/stars/roshzxn/zuppi-app?style=flat&color=E5484D" alt="Stars"></a>
</p>

<p align="center">
  <a href="#features"><b>Features</b></a> ·
  <a href="#whats-new-in-v270"><b>What's New</b></a> ·
  <a href="#get-the-app"><b>Get the app</b></a> ·
  <a href="#setup"><b>Setup</b></a> ·
  <a href="#build-it-yourself"><b>Build</b></a> ·
  <a href="#privacy-and-payment-safety"><b>Privacy</b></a> ·
  <a href="https://github.com/roshzxn/zuppi-app/issues"><b>Issues</b></a>
</p>

<table>
  <tr>
    <td align="center" width="33%"><img src="docs/readme/home.png" width="230" alt="Home dashboard"><br><sub><b>Home Dashboard</b></sub></td>
    <td align="center" width="33%"><img src="docs/readme/voice.png" width="230" alt="Voice transaction entry"><br><sub><b>Voice AI Entry</b></sub></td>
    <td align="center" width="33%"><img src="docs/readme/add.png" width="230" alt="Add a transaction"><br><sub><b>Quick Add Entry</b></sub></td>
  </tr>
  <tr>
    <td align="center" width="33%"><img src="docs/readme/analytics.png" width="230" alt="Spending analytics"><br><sub><b>Analytics & Insights</b></sub></td>
    <td align="center" width="33%"><img src="docs/readme/budgets.png" width="230" alt="Budgets and goals"><br><sub><b>Budgets & Goals</b></sub></td>
    <td align="center" width="33%"><img src="docs/readme/family.png" width="230" alt="Family vault"><br><sub><b>Family Vault</b></sub></td>
  </tr>
</table>

## Features

Log an expense by typing, speaking, or scanning a receipt, pay through your UPI app, and see what is left. Your ledger works offline as a guest, and signing in adds cloud sync across devices.

<table>
<tr><th width="50%">Personal</th><th width="50%">Family</th></tr>
<tr>
<td valign="top">

- **Quick entry:** Manual add, Voice AI (speak English, Tanglish, or Tamil — saved in clean English), and Receipt OCR
- **UPI & price tracking:** Scan & Pay, UPI Pay, optional on-device payment detection, and **Barcode & Price Tracker**
- **Planning:** Category budgets, savings goals, Auto-Pay bill reminders, and Home Screen summary widget
- **Insights & exports:** Cash flow, category and payment breakdowns, AI Financial Coach, and **PDF, Excel (`.xlsx`), CSV, and JSON** import/export
- **Design & privacy:** Liquid Glass navigation, Dark / Light / OLED themes, Biometric / PIN App Lock, hidden balances, and screenshot blocking (`FLAG_SECURE`)

</td>
<td valign="top">

- **Separate ledger:** Switch cleanly between Personal and Family right from Home
- **QR invites:** Create or join a family with a `zenith://join` QR code (camera or gallery scan)
- **Role controls:** Manage `OWNER`, `ADMIN`, and `MEMBER` permissions, member tags, and avatars
- **Shared budgets:** Track monthly family spending with per-member breakdowns
- **Built-in chat:** Real-time family chat with attached transactions and quick budget requests

</td>
</tr>
</table>

<details>
<summary><b>See the use cases</b></summary>
<br>
<p align="center"><img src="docs/readme/use-cases.png" width="720" alt="Zenith use cases"></p>
</details>

## What's New in v2.9.0

- **New Package ID (`com.zuppi.app`):** Full Zuppi app identity with `zuppi://` deep links (`zenith://` kept as legacy alias). Installs alongside old `com.zenith.app` — cloud-synced users just sign back in, and offline guest users should export a JSON backup first.
- **Permanent Release Signing:** Signed with the official Zuppi release certificate (replaces `Android Debug` cert to improve Play Protect trust).
- **Play-Store-Ready Updates:** Removed `REQUEST_INSTALL_PACKAGES`; updates now open GitHub Releases safely in your browser. Opt-in UPI Notification Listener auto-detection remains intact.

## What's New in v2.8.0

- **Zuppi Rebrand & Mascot:** New adaptive safe-zone Zuppi icon, Electric Lime default palette, animated Floating Zuppi, and iOS swipe-down minimize with seamless conversation resume
- **Tamil/Tanglish/English Live Voice (35 Tools):** Full app control, confirm-by-voice, clear chat, and exact date / date-range lookup for older records (`YYYY-MM-DD`, `dd-MM-yyyy`, `YYYY-MM`, `yesterday`)
- **Universal Vision Bill Scanner:** Reads Tamil, English, GST, utility, pharmacy, and handwritten bills into **1 ledger entry** with full itemized details and zoomable photo preview
- **Flagship Analytics & Polish:** `Sora` + `Inter ExtraBold` typography, specular glass cards, cleaned bank-SMS titles, swipe-to-delete warning dialog, Home balance sparkline, scrubbable Cash Flow Trend curve, 28-day Spend Heatmap, Top Merchants, **Safe-to-Spend**, **Subscriptions Burn Rate**, **Monthly Wrapped**, and **Bill Split**

## What's New in v2.7.0

- **Real-Time Gemini Live Voice Assistant:** Full-duplex speech-to-speech conversations with expressive voices (`Zephyr`, `Kore`, `Puck`, `Aoede`, `Charon`), hardware echo cancellation, instant barge-in interruption, and word-by-word live captions
- **Live Tool Calling:** Ask about balances, spending, budgets, goals, bills, or Family Vault breakdowns — and log entries, set budgets, add reminders, filter Activity, or navigate tabs directly by voice
- **Bring-Your-Own-Key (BYOK) Security:** Public release builds ship with **no** bundled Gemini API key. Paste your own free Google AI Studio key in **Profile → Zenith Live Voice & AI** (encrypted locally with Android Keystore AES-256-GCM) to unlock Live Voice, OCR, UPI categorization, and AI Coach
- **Flagship Liquid Glass UI Polish:** Organic dual-harmonic audio-reactive orb, tappable starter prompts, specular action cards with tabular numerals, haptics, and Quick Settings Tile (`Zenith Voice`)

## What's New in v2.6.0

- **Google Sign-In:** One-tap Credential Manager sign-in with OAuth fallback and reliable session persistence
- **Onboarding Tour:** New 4-slide introduction flow leading into a dedicated Get Started screen (Email, Google, Sign In, or Offline Vault)
- **Improved Voice AI:** Upgraded Tamil and Tanglish recognition that parses numbers, categories, and titles into clean English entries via Gemini (`gemini-3.5-flash-lite`) with offline fallback
- **Liquid Glass Performance:** Smoother frosted-glass floating navigation bar and faster R8-optimized release builds
- **In-App Update Prompts:** Automatic signed update checks with a Home popup/banner (`Later` 24h snooze, per-version `Skip`) and Profile update badge

## Get the app

Download the latest signed APK from [GitHub Releases](https://github.com/roshzxn/zuppi-app/releases/latest). Your phone may ask you to allow installs from your browser or file manager.

To verify the download against the attached checksum:

```bash
sha256sum -c zuppi-v2.9.0-release.apk.sha256
```

## Setup

1. On the Get Started screen, tap **Continue with Offline Vault (Guest)** to start locally without an account (or **Open Offline Vault (Guest Mode)** from the Sign-In screen), or sign in with Email / Google to sync.
2. To enable **Zenith Live Voice & AI**, open **Profile → Zenith Live Voice & AI → Add Key**, tap **Get a free key from Google AI Studio**, paste it, and tap **Test & Save Key**. (Your key stays encrypted on your phone and is never sent to Zenith servers.)
3. To auto-detect UPI payments, open **Profile → Auto-Track UPI Payments** and grant Notification Access.
4. To share expenses with family, open **Profile → Family Tracker → Enable Family**, create or join a family (or scan a QR), and share the **Invite QR**.

## Privacy and Payment Safety

> [!NOTE]
> Zenith never asks for your UPI PIN, OTP, or banking password. All UPI notification parsing runs 100% on your device, and non-transactional alerts (OTPs, logins, promos) are ignored. Some UPI apps may decline unsigned third-party `upi://pay` intents; Zenith handles this with direct UPI app redirection and clipboard payee copy.

## Build it yourself

Requirements: **JDK 21**, **Android SDK 36** (`minSdk 24`, `targetSdk 36`), **AGP 9.1.1**, and **Kotlin 2.2.10**.

```bash
git clone https://github.com/roshzxn/zuppi-app.git
cd zuppi-app
cp .env.example .env
./gradlew testDebugUnitTest   # 220+ unit & Compose tests
./gradlew assembleDebug
```

For a release build, configure `KEYSTORE_PATH`, `STORE_PASSWORD`, `KEY_ALIAS`, and `KEY_PASSWORD` (or pass `-Pzenith.allowDebugReleaseSigning=true` for local verification only).

| Key in `.env` | Used for |
|---|---|
| `SUPABASE_URL`, `SUPABASE_ANON_KEY` | Accounts and cloud sync (run [`supabase/schema.sql`](supabase/schema.sql) for fresh projects, or apply [`supabase/migrations/`](supabase/migrations/) to upgrade) |
| `GOOGLE_WEB_CLIENT_ID` | Google Sign-In |
| `GEMINI_API_KEY` | Optional local debug builds only (public release APKs omit it; users enter their own key in-app) |

> [!WARNING]
> Keys in `.env` are compiled into the APK. Do not distribute a build that contains a private Gemini key. Zenith also runs cleanly in Offline Vault mode without cloud or AI keys.

## Tech stack

Kotlin · Jetpack Compose (Material 3) · Room · Supabase · CameraX · ML Kit · ZXing · Gemini

## Feedback

Found a bug or have an idea? [Open an issue](https://github.com/roshzxn/zuppi-app/issues).
