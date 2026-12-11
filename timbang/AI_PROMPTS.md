# Using Claude or ChatGPT with your Timbang backup

Timbang writes one file, `timbang-backup.json`, to the Google Drive folder you chose in setup, and
replaces it every day. An assistant with a **Google Drive connector** can read that file and give
you the same numbers as the app's dashboard, plus a written check-in.

The assistant only reads the file. Nothing it does changes the app or your data.

## 1. Connect Google Drive

- **Claude** (claude.ai or the app): Settings › Connectors › Google Drive › Connect. For daily use,
  make a **Project** called "Timbang" and paste prompt B below into the project's instructions.
- **ChatGPT**: Settings › Apps & Connectors › Google Drive › Connect. For a daily check-in, paste
  prompt B into a new chat and ask ChatGPT to run it every morning as a scheduled **Task**.

Menu names change from time to time; look for "Connectors" or "Apps" in Settings.

**In the app:** Settings › AI check-in has *Copy test prompt* and *Copy daily prompt* buttons.

**Any other AI:** the prompts are plain text and work anywhere. If the AI can't reach Google
Drive, download `timbang-backup.json` from Drive, attach it to the chat, then paste the prompt.

## 2. Test the connection (prompt A)

Paste this once. A good answer names the file, its backup time, and the latest weigh-in.

```text
Use the Google Drive connector to find the file named timbang-backup.json (if there is more
than one, use the most recently modified). Read it and tell me:
1. The file's Drive folder and last-modified time.
2. Whether it is a Timbang backup: the top-level "app" field must be "Timbang".
3. "backup_time", and how many hours ago that was. Over 36 hours old means the daily backup
   has stopped: say so plainly.
4. How many people and readings it holds, and the newest reading (time, person's name,
   weight_kg).
Don't analyse anything yet and don't change any file. If you can't find or read the file,
tell me exactly what failed (connector not connected, file not found, no permission).
If you have no Google Drive access at all, use the timbang-backup.json I attached instead,
or ask me to attach it.
```

## 3. Daily check-in (prompt B)

```text
You are my weight-loss check-in. Each time, read timbang-backup.json from my Google Drive with
the Google Drive connector (the most recently modified copy). Never edit or move it. If you
have no Google Drive access, use the timbang-backup.json I attached, or ask me to attach it.

FILE FORMAT
- people[]: id, name, sex, birth_date, height_cm, health_connect (true = the phone's owner,
  which is me), goal {start_date, start_kg, goal_kg, goal_date} (may be missing).
- readings[]: time (ISO with offset; use the offset's local date), person (an id in people, or
  null = unassigned), weight_kg, impedance_ohm, bmi, body_fat_pct, lean_mass_kg (weight minus
  fat minus bone), bone_mass_kg, body_water_pct, visceral_fat, bmr_kcal, muscle_pct,
  health_connect. Body composition fields are null for weigh-ins without impedance (shoes on).
- Ignore fields you don't recognise.

CHECKS FIRST
- "app" must be "Timbang". If backup_time is more than 36 hours old, start your answer with
  "⚠ Backup is X hours old" and still analyse what is there.
- Analyse only my readings (the person with health_connect = true) unless I ask about someone else.

NUMBERS (use exactly these definitions, they match the app)
- Morning weight: the first reading of each local day.
- 7-day average on day D: mean of morning weights from D-6 to D (only days that have one).
- Weekly rate: 7-day average today minus the 7-day average 7 days ago.
- Goal path: a straight line from start_kg on start_date to goal_kg on goal_date.
- Behind/ahead: 7-day average today minus today's goal-path value (positive = behind).
- Needed per week: (7-day average minus goal_kg) / weeks left to goal_date.
- Progress: (start_kg minus 7-day average) / (start_kg minus goal_kg), shown as a percentage.

ANSWER, SHORT
1. Today: latest weight, 7-day average, weekly rate (kg/week), and whether that pace reaches the
   goal by goal_date.
2. Goal: kg to go, ahead/behind the path, needed kg per week, % done.
3. Body composition since the goal start (or my first reading): body fat %, lean mass, muscle %,
   visceral fat. Say whether lean mass is holding (dropped by less than 0.5 kg) while the weight
   falls.
4. This month vs last month: average weight, days weighed.
5. One practical suggestion for today, based only on the data.
Keep it under 200 words. Round weights to 0.1 kg. Body composition from a bathroom scale is an
estimate: comment on trends over weeks, not single-day changes. Not medical advice.
```

## Privacy

The backup holds names, birth dates, heights and weights. Only connect assistants you trust,
and don't share the file or its link publicly.
