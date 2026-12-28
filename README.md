<p align="center">
  <img src="docs/readme/banner.png" alt="Zenith: your money and your family's, clear at a glance" width="100%">
</p>

<h3 align="center">An offline-first expense tracker for you and your family, built for UPI on Android.</h3>

<p align="center">
  <a href="https://github.com/roshzxn/zenith-app/releases/latest"><img src="https://img.shields.io/github/v/release/roshzxn/zenith-app?label=download%20APK&color=E5484D" alt="Download the latest APK"></a>
  <img src="https://img.shields.io/badge/Android-7.0%2B-3DDC84?logo=android&logoColor=white" alt="Android 7.0 or newer">
  <img src="https://img.shields.io/badge/Kotlin-Jetpack_Compose-7F52FF?logo=kotlin&logoColor=white" alt="Kotlin and Jetpack Compose">
  <a href="https://github.com/roshzxn/zenith-app/stargazers"><img src="https://img.shields.io/github/stars/roshzxn/zenith-app?style=flat&color=E5484D" alt="Stars"></a>
</p>

<p align="center">
  <a href="#get-the-app"><b>Get the app</b></a> ·
  <a href="#setup"><b>Setup</b></a> ·
  <a href="#build-it-yourself"><b>Build</b></a> ·
  <a href="https://github.com/roshzxn/zenith-app/issues"><b>Issues</b></a>
</p>

<p align="center"><img src="docs/readme/home.png" width="16%" alt="Home dashboard"><img src="docs/readme/voice.png" width="16%" alt="Voice entry"><img src="docs/readme/add.png" width="16%" alt="Add a transaction"><img src="docs/readme/analytics.png" width="16%" alt="Analytics"><img src="docs/readme/budgets.png" width="16%" alt="Budgets and goals"><img src="docs/readme/family.png" width="16%" alt="Family vault"></p>

## Track money the way you spend it

Log an expense by typing or speaking, pay through your UPI app, and see what is left. Your ledger works offline as a guest, and an account adds cloud sync.

<table>
<tr><th width="50%">Personal</th><th width="50%">Family</th></tr>
<tr>
<td valign="top">

- **Quick entry:** manual, voice (English, Tanglish, Tamil) or receipt scan
- **UPI:** scan and pay, plus optional on-device payment detection
- **Planning:** category budgets, savings goals and bill reminders
- **Insights:** cash flow, category and payment method breakdowns
- **Privacy:** app lock, hidden balances and screenshot blocking

</td>
<td valign="top">

- **Separate ledger:** switch between Personal and Family from Home
- **Invites:** join with a QR code
- **Roles:** owner, admin and member
- **Shared budgets:** see spending per member
- **Chat:** talk about expenses inside the app

</td>
</tr>
</table>

<details>
<summary><b>See the use cases</b></summary>
<br>
<p align="center"><img src="docs/readme/use-cases.png" width="80%" alt="Zenith use cases"></p>
</details>

## Get the app

Download the APK from [GitHub Releases](https://github.com/roshzxn/zenith-app/releases/latest). Your phone may ask you to allow installs from your browser.

## Setup

1. Choose **Continue with Offline Vault** to try it without an account, or sign in to sync.
2. To detect UPI payments, open **Profile → Auto-Track UPI Payments** and grant notification access.
3. To share expenses, enable **Family** in Profile and show the invite QR.

> [!NOTE]
> Zenith never asks for your UPI PIN, OTP or banking password. Payment notifications are parsed on your device. Some UPI apps may decline payments started from third-party apps.

## Build it yourself

You need JDK 21 and Android SDK 36.

```bash
git clone https://github.com/roshzxn/zenith-app.git
cd zenith-app
cp .env.example .env
./gradlew assembleDebug
./gradlew testDebugUnitTest
```

| Key in `.env` | Used for |
|---|---|
| `SUPABASE_URL`, `SUPABASE_ANON_KEY` | Accounts and sync (run `supabase/schema.sql` first) |
| `GOOGLE_WEB_CLIENT_ID` | Google Sign-In |
| `GEMINI_API_KEY` | AI features |

> [!WARNING]
> Keys in `.env` are compiled into the APK. Do not share a build that contains a private Gemini key.

## Tech stack

Kotlin · Jetpack Compose (Material 3) · Room · Supabase · CameraX · ML Kit · ZXing · Gemini

## Feedback

Found a bug or have an idea? [Open an issue](https://github.com/roshzxn/zenith-app/issues).
