# RE Ride & Earn — Master App Blueprint

**Version:** 1.0 (Single-Build Scope)  
**Platform:** Native Android (Kotlin + Jetpack Compose + Material 3)  
**Audience:** Single-user, offline-first personal tracker  
**Goal:** Convert daily Rapido shift earnings into visible, motivated progress toward purchasing a Royal Enfield bike.

---

## 1. App Identity & Design Direction

* **App Name:** RE Ride & Earn
* **Core Promise:** Zero-friction daily shift logging, crystal-clear bike countdown, and habit-building local motivation.
* **Theme:** Clean, minimal **Dark Mode** designed for late-night shifts and OLED battery efficiency:
  * **Background:** Matte charcoal/black
  * **Primary Text:** Crisp white
  * **Accent Color:** Single Royal Enfield brass/amber tone (used strictly for progress bars, daily goal hits, and active controls)
* **Architecture Philosophy:** 100% offline-first. No accounts, no login, no cloud backend, no ads, and no clutter. All data lives locally on the device.

---

## 2. Core Screens & Navigation (3 Screens)

### Screen 1: Home (Log & Goal)
The everyday command center built for tired post-shift logging.
* **RE Goal Hero Card:**
  * Target Royal Enfield model name & target amount (on-road price or down payment)
  * Total net saved so far & exact amount remaining
  * Visual progress bar & percentage complete
  * Estimated **"Days to Go"** countdown calculated dynamically from your recent daily average
* **Quick Entry Module:**
  * Large numeric input for daily earnings
  * Optional **Fuel / Expense Deduction** field so analytics reflect true net bike savings
  * **Quick-Add Chips** (`+₹100`, `+₹200`, `+₹500`) for one-tap adjustments or tips
  * **Add vs. Replace Toggle** so mid-shift cash logs can safely add to the day's total instead of overwriting it
  * **Smart Shift-Date Default:** Logs entered between 12:00 AM and 6:00 AM automatically default to *yesterday's* shift date so a single night shift never splits across two calendar days
* **Momentum Bar:**
  * Current riding **streak** (consecutive days logged)
  * Today's target status indicator
  * One-tap **Rest Day** marker so planned breaks never break your streak visually or emotionally

### Screen 2: Analytics (Calendar & Periods)
A clean, glanceable breakdown of your consistency and income.
* **Segmented Period Toggle:** `[ Week | Month | Year ]`
* **Summary Metric Cards:**
  * Total Earned (Net)
  * Daily Average (per active riding day)
  * Best Day Amount
  * Active Days Worked
* **Interactive Calendar Heatmap (Month View):**
  * Monthly grid color-coded by daily target intensity (unlogged = dark neutral, rest day = muted distinct shade, below target = light accent, target hit = solid accent)
  * Tap any date to reveal exact **Gross**, **Fuel/Expense**, and **Net** figures for that shift
* **Minimal Bar Chart:**
  * **Week:** 7 bars (Mon–Sun) with a dashed horizontal line showing your daily target
  * **Month:** Weekly roll-up or daily trend view
  * **Year:** 12 bars (Jan–Dec) showing long-term momentum toward the showroom

### Screen 3: Goal & Settings
Full control over your targets, reminders, and data safety.
* **Goal Configuration:** Edit RE bike model, target price, daily earning target, late-night shift cutoff hour, and **Savings Rule** (100% of net earnings vs. fixed % allocation for the bike).
* **Notification Controls:** Customize exact times and personalized motivational messages for each reminder type.
* **Data Safety & Backup:** One-tap local **JSON / CSV Export & Import** via Android's Storage Access Framework (SAF) to back up to Documents/Downloads for effortless phone transfers.
* **Reliability Helper:** Quick checklist/shortcut to whitelist the app from aggressive Android battery optimization so alarms never get killed.

---

## 3. Motivation & Local Notification Engine

All notifications are scheduled locally on the device (zero server cost, works completely offline) using `AlarmManager` with `BOOT_COMPLETED` recovery so schedules survive phone restarts.

| Notification Type | Trigger | Example Message / Behavior |
| :--- | :--- | :--- |
| **Pre-Shift Spark** | Daily (e.g., 30 mins before shift) | *"You're ₹X away from the RE. Let's knock out ₹[DailyTarget] tonight."* |
| **Post-Shift Log Reminder** | Daily after shift end | *"Shift wrapped? Log tonight's ride to keep your [X]-day streak alive."* (Automatically skipped if today's shift is already logged. Includes a **Log Now** action button straight to the keypad.) |
| **Instant Milestone Pings** | Immediately on saving an entry | Triggered when hitting streak rungs (7/14/30 days), savings chunks (every ₹5k/₹10k), or target marks (25% / 50% / 75% / 100%). |
| **Weekly Recap** | Sunday afternoon | *"This week: ₹[Total] added toward the bike. That's [X]% closer to the showroom."* |

---

## 4. Effortless Companion Features (Included in Single Build)

* **Dark Home Screen Widget (Glance API):** Compact widget displaying your RE progress bar, total saved, and a direct `+ Log` tap target without even opening the app.
* **Single-Record-Per-Day Integrity:** Each shift date (`YYYY-MM-DD`) consolidates into one clean entry, keeping calendar lookups and Week/Month/Year summaries instantaneous.
* **Net vs. Gross Clarity:** Optional fuel deduction ensures your projected bike purchase date reflects real money saved, not just gross payouts.

---

## 5. Personal Numbers to Fill In Before Starting

Use this checklist to finalize your exact app defaults:

* **Target RE Bike Model:** ___________________________
* **Target Amount (On-Road or Down Payment):** ₹ ____________
* **Daily Earning Target:** ₹ ____________
* **Savings Allocation:** `[ ] 100% Net`  or  `[ ] ___% Bike / ___% Living`
* **Pre-Shift Notification Time:** ____ : ____ AM/PM
* **Post-Shift Reminder Time:** ____ : ____ AM/PM
* **Late-Night Shift Cutoff Hour:** Default `06:00 AM` (adjust if needed)
* **Weekly Recap Time:** Sunday ____ : ____ AM/PM

---

## 6. Recommended Tech Stack (Reference)

* **Language & UI:** Kotlin + Jetpack Compose + Material 3 (Custom Dark Theme)
* **Local Database:** Room (SQLite) for shift entries + Preferences DataStore for settings & goals
* **Charts & Heatmap:** Lightweight custom Compose `Canvas` & `LazyVerticalGrid`
* **Reminders & Widget:** `AlarmManager` + `BroadcastReceiver` (`BOOT_COMPLETED`) + Jetpack Glance Widget