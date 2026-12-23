const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const test = require('node:test');
const vm = require('node:vm');

const html = fs.readFileSync(path.join(__dirname, '..', 'index.html'), 'utf8');
const start = html.indexOf('function statsDailyComparison(');
const end = html.indexOf('\nfunction renderStatsCenter()', start);
assert.ok(start >= 0 && end > start, 'Statistics comparison helpers must exist before the renderer');
const sandbox = {};
vm.runInNewContext(html.slice(start, end) + '\nglobalThis.compare = statsDailyComparison; globalThis.summary = statsDailyComparisonSummary;', sandbox);
const asPlain = value => JSON.parse(JSON.stringify(value));

test('known counts use percentage points and relative-percent wording correctly', () => {
  const current = { completed: 3, eligible: 4 };
  const yesterday = { completed: 1, eligible: 4 };
  const result = asPlain(sandbox.compare(current, yesterday));
  assert.equal(result.available, true);
  assert.equal(result.currentRate, 75);
  assert.equal(result.yesterdayRate, 25);
  assert.equal(result.percentagePointChange, 50);
  assert.equal(result.relativePercentChange, 200);
  assert.equal(sandbox.summary(current, yesterday), 'Selected day vs yesterday: 3/4 (75.0%) vs 1/4 (25.0%); +50.0 percentage points; relative +200.0%.');
});

test('a zero baseline reports points but never divides by zero for relative change', () => {
  const current = { completed: 1, eligible: 2 };
  const yesterday = { completed: 0, eligible: 3 };
  const result = asPlain(sandbox.compare(current, yesterday));
  assert.equal(result.percentagePointChange, 50);
  assert.equal(result.relativePercentChange, null);
  assert.match(sandbox.summary(current, yesterday), /\+50\.0 percentage points; relative change unavailable because yesterday was 0%\./);
});

test('missing eligible schedule data suppresses the comparison instead of inventing zero percent', () => {
  const current = { completed: 0, eligible: 0 };
  const yesterday = { completed: 1, eligible: 2 };
  const result = asPlain(sandbox.compare(current, yesterday));
  assert.equal(result.available, false);
  assert.equal(result.reason, 'selected');
  assert.equal(result.percentagePointChange, null);
  assert.equal(result.relativePercentChange, null);
  assert.equal(sandbox.summary(current, yesterday), 'Selected day vs yesterday comparison unavailable: the selected date has eligible scheduled activities.');
});
