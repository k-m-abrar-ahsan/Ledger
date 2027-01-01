# Ledger

A private Android app that turns bank SMS messages into income and spending totals. All data stays on the device. It is built for sideloading, not Google Play (see spec section 11).

## Download

Latest debug APK, rebuilt on every push to `main`:
https://github.com/k-m-abrar-ahsan/Ledger/releases/download/latest/Ledger-debug.apk

CI signs it with the same debug key as local builds (repo secret `DEBUG_KEYSTORE_BASE64`, the base64 of `~/.android/debug.keystore`), so it installs over an existing debug build without losing data.

The app can update itself: Settings > App updates compares its version with the latest release. Raise `versionCode` and `versionName` in `app/build.gradle.kts` for every release, or installed apps won't see it as new.

## Status

| Milestone | State |
|---|---|
| M1 Foundation: Room schema, navigation, theme, onboarding, sender selection | Done |
| M2 Parsing: EBL (card, QR, cash, account in/out) and TallyPay (incoming); full-history backfill, live receiver, review list | Done |
| M3 Categories: merchant cleaning, built-in BD merchant table, user rules, editor, dashboard (donut, luxury split, 6-month trend) | Done (no add/rename/delete of categories yet) |
| M4 Transfers: "own accounts / person / other" answers remembered per destination; own-account moves leave totals | Partial (no automatic cross-bank matching or refund linking yet) |
| M5–M7 | Not started |

When parsers or built-in categories change, bump `ImportScheduler.IMPORT_VERSION`: on next launch the app rebuilds SMS data from the full inbox (rules and transfer answers are kept).

`./gradlew testDebugUnitTest -Prender.out=<file.png>` also renders the dashboard with sample data for a quick visual check.

v1 decisions: Bangladesh / BDT. Online lookup (M5) will use Google Places Text Search.

## Build and test

Needs JDK 17 and an Android SDK with platform 36. `local.properties` is git-ignored and holds:

```
sdk.dir=C\:/Android
# Only needed when the Windows user folder has spaces (Robolectric bug):
robolectric.mavenRepoLocal=C\:/Users/<8.3-short-name>/.m2/repository
```

```
./gradlew testDebugUnitTest   # unit, Room (Robolectric) and Compose UI tests
./gradlew lintDebug
./gradlew assembleDebug       # app/build/outputs/apk/debug/app-debug.apk
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

Dependency versions are pinned to ones that compile against SDK 36. Navigation 2.10 and Lifecycle 2.11 need compileSdk 37.

## Layout

```
app/src/main/java/com/smsledger/app/
  data/db       Room entities (all v1 tables), DAOs, default category seed
  data/prefs    DataStore settings
  data/sms      Inbox sender scan (reads only; nothing stored)
  data/repo     Bank and transaction repositories
  domain        Enums, Money (minor units, South Asian grouping), models
  ui/           Compose screens: onboarding, overview, banks, settings
app/schemas/    Exported Room schema (keep for migrations)
```

## Needed for M2

5 to 10 anonymised sample SMS per bank or wallet, covering: debit/purchase, credit/deposit, ATM withdrawal, transfer out and in, refund or reversal, and a failed or declined transaction. Also include one OTP and one promo message, so the parser can learn to ignore them. Replace real account digits and names with `X`s, but keep the exact layout, punctuation, currency text (Tk, BDT, ৳) and date format.
