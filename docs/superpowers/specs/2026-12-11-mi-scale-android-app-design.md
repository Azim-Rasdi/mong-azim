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

## Non-goals

- No background capture: the app listens **only while open** (owner's
  decision, 2026-12-11). No boot receivers, no background location, no
  battery-optimisation setup.
- No cloud, no account, no server. No Play Store release.
- No charts/analysis (Claude and other apps do that from Health Connect).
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

1. **Main**: big live weight; status line ("Step on the scale…",
   "Measuring…", "Done"); result card (weight, fat %, muscle, water, BMR,
   person, Health Connect ✅); last 5 readings.
2. **History**: all readings, change person, delete, export CSV.
3. **Settings**: scale (scan & pick), people, Health Connect permission.

First run: Bluetooth/location permission → "Step on the scale" to pick it →
add "Me" → grant Health Connect write permission.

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

## Calls made by Claude (please check)

- Person guessed by weight range, confirmed by a one-tap change; only "Me" goes
  to Health Connect.
- Phone clock (not scale clock) is the reading time.
- Body water written as mass (Health Connect has no body-water-% type).
- Name "Timbang", min Android 9, no charts.

## Left to the builder

- Layout details (plain Material 3).
- Timing values (15 s fallback) tuned on a real device.
- Permission set per Android version (location vs. `BLUETOOTH_SCAN`).

## Risks

- Formula values may differ from Zepp Life by a few %; trend matters.
- Can't test end-to-end here without the scale: parsing and formulas are
  unit-tested with sample packets; the owner verifies capture and Health
  Connect on the phone.
