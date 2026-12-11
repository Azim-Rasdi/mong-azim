# Timbang — Mi scale → Health Connect app (design)

Status: draft for owner approval · 2026-12-11

## Intent

The owner weighs themselves on a **Xiaomi Mi Body Composition Scale 2**
(XMTZC05HM). Existing paths are unreliable (Zepp Life → Google Fit drops
readings) or take several steps (openScale + its sync add-on).

They want a small personal Android app: **open it, step on the scale**, and
the app catches the reading, works out body composition, keeps a copy on the
phone and writes it to **Health Connect**. From there the Claude app (already
connected to Health Connect on the phone) and other health apps can use it.

Success = open app → step on → step off → the reading is saved and in Health
Connect within seconds, every time, with no extra taps for the owner.

## Goals

- Capture while the app is open on screen: no pairing, no "connect" button.
- Full reading: weight + impedance → BMI, body fat %, lean mass, bone mass,
  body water, BMR (calculated on the phone).
- Local history on the phone, exportable as CSV.
- Write **the owner's** readings to Health Connect, once each (no duplicates).
- Family members share the scale: their readings are kept in the app but
  **never** written to Health Connect.
- A **dashboard** on the main screen for the scale side of the owner's
  fitness tracking (see §8).
- A **daily backup** file, overwritten each day, in a Google Drive folder, so
  Claude can read it and update the owner's fitness tracker sheet (see §9).

## Non-goals

- No background capture: the app listens **only while open** (owner's
  decision, 2026-12-11). No boot receivers, no background location, no
  battery-optimisation setup.
- No cloud, no account, no server. No Play Store release.
- No nutrition or training views: those stay in the owner's existing
  fitness dashboard (fed from the tracker sheet).
- No other scale models. No iPhone. No reading of the scale's stored history.

## Anti-goals (a failure even if it "works")

- Family weights appearing in the owner's Health Connect data.
- Duplicate Health Connect entries for one weigh-in.
- Losing the history when the app is updated (see signing).
- Extra steps compared with today's openScale routine.

## Constraints

- Android only; Health Connect needs Android 9+ (min SDK 28).
- Installed as an APK from GitHub (sideloaded). The repo is **public**: no
  personal data, no keystore, no scale MAC address in the code.
- Built by GitHub Actions (free); the owner has no Android dev setup.

## Approaches considered

| | Approach | Trade-off | Verdict |
|---|---|---|---|
| **A** | New small app that listens for the scale's broadcast | Small, purpose-built; sideloaded APK | **Chosen** |
| B | Keep openScale, modify or extend it | Big codebase to keep merging; heavy for one feature | Rejected |
| C | Raspberry Pi / ESP32 next to the scale | Can't write to Health Connect (phone-only) | Rejected |

Within A, background capture was considered and dropped by the owner in
favour of opening the app first: far simpler and more reliable on phones that
kill background apps.

## How it works

```
App open (screen on, Bluetooth scan running)
        │  scale advertisements (service data 0x181B)
        ▼
 parse ▶ live weight on screen ▶ final stable reading
        ▼
 guess person (weight ranges) ▶ compute body composition
        ▼
 Room DB (everyone)  +  Health Connect (owner only)
```

### 1. Capture — no connection, no pairing

While the main screen is visible, the app runs a BLE scan
(`SCAN_MODE_LOW_LATENCY`) filtered to the chosen scale's address and the
service-data UUID `0000181b-0000-1000-8000-00805f9b34fb`. Scanning stops when
the app leaves the screen. The screen is kept on while open.

### 2. Parse (13-byte service data, little-endian)

| Bytes | Meaning |
|---|---|
| 0 | control byte 0 (unit flags: lbs / jin) |
| 1 | control byte 1: bit 1 = has impedance, bit 5 = stabilized, bit 7 = weight removed |
| 2–8 | scale clock: year (2 bytes), month, day, hour, min, sec |
| 9–10 | impedance (Ω) |
| 11–12 | weight raw: kg = raw / 200; lbs = raw / 100 |

The screen shows the weight live as packets arrive. A weigh-in is final at the
first stabilized packet **with impedance**, or — if none arrives (shoes on) —
the last stabilized packet when "weight removed" is seen or 15 s pass. Dedupe
key: `(scale clock, weight)`, so repeated packets never create two readings.
The reading time is the **phone's** clock.

### 3. Who is weighing

People are set up in Settings: name, sex, birth date, height, weight range.
One person is **"Me — send to Health Connect"**. The result card shows the
guessed person (the one whose range fits) with a one-tap **"Not you? Change"**.
If no range or several fit, the card asks who it is before saving. Changing
the person later is possible from the history list; moving a reading to or
from "Me" adds or removes its Health Connect records.

### 4. Body composition

From weight, impedance, height, age and sex, using the published
reverse-engineered Mi Body Composition Scale formulas (the family Zepp Life /
openScale use): BMI, body fat %, lean body mass, bone mass, body water %,
BMR. Written fresh in Kotlin, with unit tests against known example values.
No impedance → weight + BMI only.

### 5. Store locally

Room database, one row per weigh-in: time, person, weight, impedance,
computed values, Health Connect status (`pending / written / not sent /
failed`). History screen: newest first. **Export CSV** via the share sheet.

### 6. Write to Health Connect

For "Me" readings only, one `insertRecords` call with `WeightRecord`,
`BodyFatRecord`, `LeanBodyMassRecord`, `BoneMassRecord`,
`BasalMetabolicRateRecord` and `BodyWaterMassRecord` (kg = water % × weight).
Each record has `clientRecordId = "timbang-<reading id>-<type>"`, so a retry
replaces instead of duplicating. A failed write stays `pending` and is retried
on the next app open; the card shows ✅ or ⚠️. Deleting a reading deletes its
Health Connect records.

### 7. Screens

1. **Main**: weighing area on top — big live weight, status line ("Step on
   the scale…", "Measuring…", "Done"), result card (weight, fat %, muscle,
   water, visceral fat, BMR, person, Health Connect ✅) — and the dashboard
   below it.
2. **History**: all readings, change person, delete, export CSV.
3. **Settings**: scale (scan & pick), people, goal, backup folder + restore,
   Health Connect permission.

First run: Bluetooth/location permission → "Step on the scale": the first scale seen is registered by its MAC address (no Bluetooth pairing; a choice only if two are seen) →
add "Me" → grant Health Connect write permission.

### 8. Dashboard (per person; the owner's by default)

Uses the same definitions as the owner's existing fitness dashboard, so the
two never disagree. One reading per day counts for trends: the **first
reading of the day** (morning).

| Card | Content |
|---|---|
| Headline | 7-day average weight; latest reading; weekly rate = 7-day average vs. the 7-day average a week earlier |
| Goal | kg to goal; kg/week needed to reach it by the goal date; on track ✅ / behind ⚠️ |
| Chart | morning weight dots, 7-day average line, straight goal path from start (date, kg) to goal (date, kg); range 1M / 3M / All |
| Body | body fat %, visceral fat, lean mass and its change since the goal start date ("should hold steady while weight drops") |
| Monthly | one row per calendar month, newest first: average morning weight; change = month-end 7-day average vs. previous month-end 7-day average; target = goal-path value at month end, ✅ if month-end 7-day average ≤ target else ⚠️; average body fat %; average lean mass; days weighed / days in month. Current month shows "so far". Tap a row → chart for that month |

Goal settings per person: start date + start kg, goal kg, goal date
(no defaults in code; entered on the phone). People without a goal see the
headline, chart and body cards only.

Visceral fat is computed with the same formula family and stored locally and
in the backup; Health Connect has no visceral-fat type.

### 9. Daily backup (overwrite mode)

- In Settings the owner picks a folder once with the Android folder picker
  (Storage Access Framework, persisted permission). Google Drive appears there
  as a location, so the file goes straight into a Drive folder.
- Once a day (WorkManager periodic job, runs without the app open) and after
  every new reading, the app writes **one file, `timbang-backup.json`**,
  replacing the previous one. No dated copies.
- JSON, UTF-8: `{app, backup_time, scale:{address}, people:[{name, sex,
  birth_date, height_cm, weight_range_kg, health_connect, goal:{start_date,
  start_kg, goal_kg, goal_date}}], readings:[{time (local, with offset),
  person, weight_kg, impedance_ohm, bmi, body_fat_pct, lean_mass_kg,
  bone_mass_kg, body_water_pct, visceral_fat, bmr_kcal, health_connect}]}`.
  Readings oldest first. The file stays on the owner's Drive, never in the
  repo.
- **Restore** in Settings reads the file back (new phone / reinstall);
  readings already present are skipped.
- Android Auto Backup (Google account) is also enabled for the app's database
  as a second safety net.
- Settings shows "Last backup: <time> ✅" or ⚠️ with the reason (folder
  permission lost, Drive offline).
- Claude reads `timbang-backup.json` from Drive to update the fitness tracker
  sheet, as it does today with openScale's backup.

## Build & delivery

- Kotlin, Jetpack Compose (Material 3), Room, Health Connect client
  (`androidx.health.connect:connect-client`). Package `app.timbang`.
- GitHub Actions: unit tests → signed release APK → GitHub Release.
- **Signing:** one fixed keystore, kept only in GitHub Actions secrets, so
  updates install over the old app and keep the history.
- Install: download the APK on the phone (optionally Obtainium for updates).

## Coexistence with openScale

Turn **off** openScale's Health Connect sync once Timbang works, or each
weigh-in lands twice. openScale can stay installed.

## Decided by the owner

- Route A: own small Android app.
- Listen only while the app is open; the owner opens it before weighing.
- Keep a local copy; write to Health Connect.
- Family uses the scale.
- Dashboard in the app, matching the existing fitness dashboard's measures.
- Monthly tracking in the dashboard.
- Daily backup in overwrite mode; the backup file (not Health Connect) is how
  readings reach the tracker sheet via Claude.

## Calls made by Claude (please check)

- Person guessed by weight range, confirmed by a one-tap change; only "Me" goes
  to Health Connect.
- Phone clock (not scale clock) is the reading time.
- Body water written as mass (Health Connect has no body-water-% type).
- Name "Timbang", min Android 9.
- First reading of the day is the "morning" reading for trends.
- Monthly figures are computed from readings, not stored (backup unchanged).
- Backup is one JSON file with settings and readings (owner asked for a
  single file), also written after each new reading, not only daily.

## Left to the builder

- Layout details (plain Material 3).
- Timing values (15 s fallback) tuned on a real device.
- Permission set per Android version (location vs. `BLUETOOTH_SCAN`).

## Risks

- Formula values may differ from Zepp Life by a few %; trend matters.
- Can't test end-to-end here without the scale: parsing and formulas are
  unit-tested with sample packets; the owner verifies capture and Health
  Connect on the phone.
