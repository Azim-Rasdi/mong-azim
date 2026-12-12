# Using Claude, ChatGPT or Gemini with your Timbang backup

Timbang writes one file, `timbang-backup.json`, to the Google Drive folder you chose in setup, and
replaces it every day. An AI with a **Google Drive connector** can read that file and give you the
same numbers as the app's dashboard, plus a written check-in.

The AI only reads the file. Nothing it does changes the app or your data.

**In the app:** Settings › AI check-in has *Copy setup prompt* and *Copy daily prompt*.

## The workflow

| Step | What the AI does | Needs |
|---|---|---|
| 1. Connect and test | Finds `timbang-backup.json` in Drive and checks it is recent | Google Drive connector |
| 2. Daily check-in | Schedules prompt B to run every morning | Scheduled tasks (if the AI has them) |
| 3. Dashboard | Builds a dashboard from the file | Artifacts, canvas or charts (if the AI has them) |
| 4. Analyse | Runs prompt B now: today, goal, body composition, month | Nothing extra |

Prompt A does all four in order, once. It stops at step 1 if it can't read the file, and skips
step 2 or 3 if that AI can't do it, telling you what to do instead. Prompt B is the analysis on
its own, for every day after.

## Before you start: connect Google Drive

- **Claude** (claude.ai or the app): Settings › Connectors › Google Drive › Connect. Best in a
  **Project** called "Timbang": paste prompt B into the project's instructions, then run
  prompt A in a chat in that project.
- **ChatGPT**: Settings › Apps & Connectors › Google Drive › Connect, then run prompt A in a new
  chat.
- **Gemini** (gemini.google.com or the app): Settings › Apps › turn on Google Workspace (Drive),
  then run prompt A in a new chat. Gemini calls daily tasks "Scheduled actions" and dashboards
  "Canvas".

Menu names change from time to time; look for "Connectors" or "Apps" in Settings.

**Any other AI:** the prompts are plain text and work anywhere. If the AI can't reach Google
Drive, download `timbang-backup.json` from Drive, attach it to the chat, then paste the prompt.

## Prompt A: set up (paste once)

Copy this **and prompt B below it** as one message. The app's *Copy setup prompt* button copies
both together.

```text
Set up my Timbang weight check-in. Do these four steps in order and report on each one.

STEP 1 - CONNECT AND TEST
Use the Google Drive connector to find the file named timbang-backup.json (if there is more
than one, use the most recently modified). Read it and tell me: its Drive folder and
last-modified time; whether the top-level "app" field is "Timbang"; "backup_time" and how many
hours ago that was (over 36 hours means the daily backup has stopped: say so plainly); how many
people and readings it holds; and the newest reading (time, person's name, weight_kg).
If you have no Google Drive access, use the timbang-backup.json I attached, or ask me to attach
it. If you can't find or read the file, tell me exactly what failed (connector not connected,
file not found, no permission) and STOP here.

STEP 2 - DAILY CHECK-IN
If you can create scheduled or recurring tasks, and a scheduled run can still read Google
Drive, create one that runs the DAILY CHECK-IN below every day at 9:00 am my local time, and
tell me its name and how to change the time or stop it. If you can't, don't pretend you did:
say so in one line, and tell me to paste the DAILY CHECK-IN into this chat (or into the
project's instructions and type "check-in") each morning.

STEP 3 - DASHBOARD
If you can make an artifact, canvas or chart, build one dashboard from my readings (the person
with health_connect = true) using the definitions in the DAILY CHECK-IN:
- tiles: latest weight, 7-day average, weekly rate, % of goal done, kg to go;
- chart: morning weights as dots, the 7-day average as a line, the goal path as a dashed line;
- chart: body fat %, lean mass and muscle % over time;
- table: month, average weight, change vs the previous month.
Write the backup_time on it and say it is a snapshot: I'll ask "refresh the dashboard" for a
new one. Keep it private, it holds names and weights. If you can't make one, say so in one
line and skip it.

STEP 4 - FIRST CHECK-IN
Run the DAILY CHECK-IN below now.

Never edit, move or share the file in any step.
```

## Prompt B: daily check-in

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
