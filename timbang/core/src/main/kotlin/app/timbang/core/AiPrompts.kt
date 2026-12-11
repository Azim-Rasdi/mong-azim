package app.timbang.core

/**
 * The prompts for Claude, ChatGPT or any AI, as in AI_PROMPTS.md (a test keeps the two the same).
 * Settings copies them to the clipboard.
 */
object AiPrompts {
    /** Prompt B: the daily check-in (step 4), also what step 2 schedules. */
    val DAILY_CHECK_IN = """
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
""".trimIndent()

    /** Prompt A's four steps: connect and test, schedule, dashboard, first check-in. */
    private val SETUP_STEPS = """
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
""".trimIndent()

    /** Prompt A as copied: the four steps followed by the daily check-in they refer to. */
    val SETUP = SETUP_STEPS + "\n\n" + DAILY_CHECK_IN
}
