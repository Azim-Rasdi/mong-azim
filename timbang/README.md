# Timbang

A small Android app for the **Xiaomi Mi Body Composition Scale 2**. Open the app,
step on the scale, and Timbang:

- reads the weight and impedance the scale broadcasts over Bluetooth (only while the app is open),
- works out body composition (body fat, lean mass, muscle %, bone, water, visceral fat, BMR),
- keeps every reading on the phone,
- writes **the owner's** readings to **Health Connect** (family members' readings stay on the phone),
- imports the weigh-ins other apps (openScale, Zepp Life, Samsung Health…) already saved in Health Connect, skipping ones it already has,
- shows a dashboard: 7-day average, weekly rate, goal progress, trend chart, body composition, monthly table,
- predicts when you'll reach your goal at the current pace, splits the goal into 10 milestones (with a small celebration at each), and says whether the month's loss was fat or lean,
- can remind you each morning if you haven't weighed in yet,
- backs everything up once a day to **one file**, `timbang-backup.json`, in a folder you choose (Google Drive works).

No account, no server, no ads. The only thing it fetches from the internet is the public list of Timbang releases on GitHub, to say at the bottom of the screen when a newer version is out. It sends none of your data.

## Install

1. On the phone, open the repository's **Releases** page and download the latest `timbang-<version>.apk`.
2. Open it. Android asks to allow installs from your browser or Files app: allow it for that app.
3. Optional: add the repository to [Obtainium](https://github.com/ImranR98/Obtainium) to get updates automatically.

Updates install over the old version and keep your data, because every release is signed with the same key.

## First run

1. **Allow Bluetooth.** Timbang only listens to the scale; it doesn't use your location.
2. **Backup:** tap *Choose Google Drive*, open Drive › My Drive and tap *Use this folder*. Timbang makes a
   `Timbang` folder there, writes `timbang-backup.json` and reads it back to confirm. It is replaced every day.
   If the folder already has a Timbang backup (say, after reinstalling), you're asked to **Restore it** or
   **Start new**; nothing is overwritten before you choose. Restoring brings back your scale and people, so
   the scale and "add yourself" steps are skipped.
3. **Step on the scale** barefoot until the number stops flashing. Timbang registers that scale's address
   and from then on listens only to it. If two scales are nearby, it asks which one is yours.
   (The scale doesn't pair with the phone. It only broadcasts, so "registering" means remembering its address.)
4. **Add yourself:** name, sex, birth date and height. On your first weigh-in the app asks whose it is;
   after that, weigh-ins within 10 kg of your latest weight are guessed to be yours. Turn on "Send to Health Connect" for yourself, and add a goal if you want one.
5. **Health Connect:** allow Timbang to write weight and body composition.

To have Claude, ChatGPT or Gemini read the backup, schedule a daily check-in, build a dashboard and analyse your progress, see [AI_PROMPTS.md](AI_PROMPTS.md).

Add family members in **Settings › People**. When a weight is within 10 kg of nobody's latest weigh-in,
or of more than one person's, the app asks "Whose reading is X kg?". "Not you? Change" fixes a wrong guess.

## Every day

Open Timbang, wait for **Listening**, then step on the scale. The screen stays on while the dashboard is open.
The reading is saved, sent to Health Connect if it's yours, and backed up.

Step on barefoot: with socks or shoes the scale can't measure impedance, and only the weight is saved.

## If you also use openScale or Zepp Life

Turn off **openScale's** (or Zepp Life's) Health Connect sync, so the same weigh-in isn't written twice.

## Backup and restore

- One file, `timbang-backup.json`, is written to the chosen folder once a day and after every reading.
  It **replaces** the previous file; no dated copies pile up.
- It holds the settings, people and every reading (JSON, UTF-8, readings oldest first).
- **Settings › Restore from backup…** reads it back on a new phone or after reinstalling.
  Readings already on the phone are skipped.
- Android's own Google backup also covers the app's data.

Claude can read `timbang-backup.json` from Google Drive to update a fitness tracker sheet.

## Building

```bash
cd timbang
./gradlew :core:test                 # body composition, parsing, dashboard maths (plain JVM)
./gradlew :app:testDebugUnitTest     # storage, backup, Health Connect mapping (Robolectric)
./gradlew :app:assembleDebug
```

`:app` needs an Android SDK (`ANDROID_HOME`). Releases are built by GitHub Actions when a
`timbang-v*` tag is pushed, signed with a key kept in the repository's Actions secrets.

Body composition formulas: see [THIRD_PARTY.md](THIRD_PARTY.md). Lean mass in the app, backup and CSV is weight minus fat minus bone (as openScale shows it); the lean body mass sent to Health Connect is weight minus fat, which is how Health Connect defines it.
