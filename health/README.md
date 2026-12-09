# Scale → Google Sheet (automatic, free)

```
Mi Body Composition Scale 2 ──▶ openScale ──▶ Health Connect ──▶ HC Webhook ──▶ Google Apps Script ──▶ Google Sheet
     (Bluetooth)                (phone)          (phone)        (phone, every 30–60 min)   (Google, free)    (Claude can read it)
```

Every weigh-in ends up as one row in the **Weight** tab: time, weight, body fat %,
lean mass, bone mass, BMR, and the app that wrote it.

## 1. Google Sheet + script (one time, ~10 min)

1. Create a new Google Sheet, e.g. **"Azim – Weight log"**.
   File → Settings → Time zone: **(GMT+08:00) Kuala Lumpur**.
2. Extensions → **Apps Script**. Delete what's there and paste
   [`scale-to-sheet.gs`](scale-to-sheet.gs).
3. On the line `const SECRET = '...'`, replace the text with your own long random
   text (like a password). Save.
4. Choose the function **testInsert** at the top and press **Run**. Allow the
   permissions it asks for (it's your own script). A **Weight** tab appears
   with one test row. Delete that row afterwards.
5. **Deploy → New deployment** → gear icon → **Web app**
   - Execute as: **Me**
   - Who has access: **Anyone** (the phone app can't log in to Google; the
     secret key protects it)
   - Deploy, copy the **Web app URL** (ends in `/exec`).
6. Your webhook URL is that URL plus your secret:
   `https://script.google.com/macros/s/XXXX/exec?key=YOUR-SECRET`
   Opening it in a browser shows `"ok":true` (with or without the key).

> If you later edit the script, use **Deploy → Manage deployments → Edit →
> Version: New version** so the URL stays the same.

## 2. HC Webhook on the phone

1. Install **HC Webhook** (open source:
   github.com/mcnaveen/health-connect-webhook) — from Google Play, or the free
   APK from its GitHub Releases via Obtainium.
2. Grant Health Connect read access for: **Weight, Body fat, Lean body mass,
   Bone mass, Basal metabolic rate**. Nothing else is needed.
3. Webhook URLs → add the URL from step 1.6. Format: **JSON**.
4. Sync mode: **Interval, 60 min** (minimum is 15).
5. Battery: Settings → Apps → HC Webhook → Battery → **Unrestricted**
   (same for openScale).
6. Press **Sync now** once and check its **Logs** screen shows a 2xx success.

## 3. Check openScale → Health Connect

- In the openScale sync add-on, make sure only **your** openScale user is
  synced, so your wife's and children's weights don't land in your data.

## 4. Share with Claude

Give Claude the Google Sheet link. Claude reads it through the Google Sheets
connector to chart progress toward the 85 kg goal.

## Troubleshooting

| Symptom | Where it broke |
|---|---|
| Reading in openScale, not in Health Connect | openScale sync add-on / its permissions |
| In Health Connect, HC Webhook log shows error | URL or `?key=` wrong, or script not deployed as "Anyone" |
| HC Webhook log OK, no row | Open Apps Script → Executions to see the error |
| Rows stop arriving after days | Battery optimisation killed HC Webhook → set Unrestricted |

Readings already in Health Connect from the last 48 hours are sent on the first
sync; older history can be added by hand or from an openScale CSV export.
