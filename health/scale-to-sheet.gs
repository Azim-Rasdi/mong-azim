/**
 * Receives Health Connect data from the "HC Webhook" Android app
 * and keeps one row per weigh-in in the "Weight" sheet.
 *
 * Flow: Mi scale -> openScale -> Health Connect -> HC Webhook -> this script -> Google Sheet
 *
 * Setup (see health/README.md):
 *   1. Paste this into Extensions > Apps Script of your Google Sheet.
 *   2. Change SECRET below to your own random text.
 *   3. Deploy > New deployment > Web app: Execute as "Me", Who has access "Anyone".
 *   4. In HC Webhook, add the URL:  <web app URL>?key=<SECRET>
 */

const SECRET = 'CHANGE-ME-to-a-long-random-text';
const SHEET_NAME = 'Weight';

// Health Connect type -> [column header, value field, converter]
const METRICS = {
  weight:               ['Weight (kg)',    'kilograms',  v => round(v, 2)],
  body_fat:             ['Body fat (%)',   'percentage', v => round(v, 1)],
  lean_body_mass:       ['Lean mass (kg)', 'kilograms',  v => round(v, 2)],
  bone_mass:            ['Bone mass (kg)', 'kilograms',  v => round(v, 2)],
  basal_metabolic_rate: ['BMR (kcal/day)', 'watts',      v => Math.round(v * 20.6497)], // 1 W = 20.65 kcal/day
};
const TYPES = Object.keys(METRICS);
// Columns: Time | <metric values...> | Source | <record ids...>
const HEADERS = ['Time']
  .concat(TYPES.map(t => METRICS[t][0]))
  .concat(['Source'])
  .concat(TYPES.map(t => 'id_' + t));

function doPost(e) {
  if (!e || !e.parameter || e.parameter.key !== SECRET) {
    return reply({ ok: false, error: 'bad key' });
  }
  const lock = LockService.getScriptLock();
  lock.waitLock(30000);
  try {
    const payload = JSON.parse(e.postData.contents);
    const sheet = getSheet();
    let changed = 0;
    TYPES.forEach(type => {
      (payload[type] || []).forEach(rec => {
        if (upsert(sheet, type, rec)) changed++;
      });
    });
    (payload.deleted || []).forEach(d => { if (removeId(sheet, d)) changed++; });
    if (changed) sortByTime(sheet);
    return reply({ ok: true, changed: changed });
  } finally {
    lock.releaseLock();
  }
}

// Lets you open the web app URL in a browser to check it is alive.
function doGet() {
  return reply({ ok: true, message: 'scale-to-sheet is running' });
}

function upsert(sheet, type, rec) {
  const [, field, convert] = METRICS[type];
  if (rec[field] == null || !rec.time) return false;
  const value = convert(rec[field]);
  const time = new Date(rec.time);
  const id = (rec.metadata && rec.metadata.id) || '';
  const source = (rec.metadata && rec.metadata.data_origin) || '';
  const valueCol = 2 + TYPES.indexOf(type);
  const sourceCol = 2 + TYPES.length;
  const idCol = sourceCol + 1 + TYPES.indexOf(type);

  const data = sheet.getDataRange().getValues();
  let row = -1;
  // 1) same Health Connect record (an edit) -> same row
  if (id) row = data.findIndex((r, i) => i > 0 && r[idCol - 1] === id);
  // 2) otherwise the row of the same weigh-in (within 2 minutes)
  if (row < 0) {
    row = data.findIndex((r, i) => i > 0 && r[0] instanceof Date &&
      Math.abs(r[0].getTime() - time.getTime()) <= 2 * 60 * 1000);
  }
  if (row < 0) {
    const newRow = new Array(HEADERS.length).fill('');
    newRow[0] = time;
    newRow[valueCol - 1] = value;
    newRow[sourceCol - 1] = source;
    newRow[idCol - 1] = id;
    sheet.appendRow(newRow);
    return true;
  }
  const r = row + 1; // sheet rows are 1-based
  sheet.getRange(r, valueCol).setValue(value);
  if (source) sheet.getRange(r, sourceCol).setValue(source);
  if (id) sheet.getRange(r, idCol).setValue(id);
  return true;
}

function removeId(sheet, d) {
  const id = d && (d.id || (d.metadata && d.metadata.id));
  if (!id) return false;
  const firstIdCol = 3 + TYPES.length;
  const data = sheet.getDataRange().getValues();
  for (let i = data.length - 1; i > 0; i--) {
    for (let k = 0; k < TYPES.length; k++) {
      if (data[i][firstIdCol - 1 + k] === id) {
        sheet.getRange(i + 1, 2 + k).clearContent();
        sheet.getRange(i + 1, firstIdCol + k).clearContent();
        const left = sheet.getRange(i + 1, 2, 1, TYPES.length).getValues()[0];
        if (left.every(v => v === '')) sheet.deleteRow(i + 1);
        return true;
      }
    }
  }
  return false;
}

function getSheet() {
  const ss = SpreadsheetApp.getActiveSpreadsheet();
  let sheet = ss.getSheetByName(SHEET_NAME);
  if (!sheet) sheet = ss.insertSheet(SHEET_NAME);
  if (sheet.getLastRow() === 0) {
    sheet.appendRow(HEADERS);
    sheet.setFrozenRows(1);
    sheet.getRange('A:A').setNumberFormat('yyyy-mm-dd hh:mm');
    // Hide the bookkeeping id columns.
    sheet.hideColumns(3 + TYPES.length, TYPES.length);
  }
  return sheet;
}

function sortByTime(sheet) {
  const n = sheet.getLastRow();
  if (n > 2) sheet.getRange(2, 1, n - 1, HEADERS.length).sort({ column: 1, ascending: true });
}

function round(v, d) { const f = Math.pow(10, d); return Math.round(v * f) / f; }

function reply(obj) {
  return ContentService.createTextOutput(JSON.stringify(obj))
    .setMimeType(ContentService.MimeType.JSON);
}

/** Run this once from the Apps Script editor to test without the phone. */
function testInsert() {
  const now = new Date().toISOString();
  const fake = { parameter: { key: SECRET }, postData: { contents: JSON.stringify({
    weight: [{ kilograms: 92.35, time: now, metadata: { id: 'test-w', data_origin: 'test' } }],
    body_fat: [{ percentage: 27.4, time: now, metadata: { id: 'test-f', data_origin: 'test' } }],
  }) } };
  Logger.log(doPost(fake).getContent());
}
