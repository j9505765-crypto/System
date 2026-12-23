const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const test = require('node:test');
const vm = require('node:vm');

const html = fs.readFileSync(path.join(__dirname, '..', 'index.html'), 'utf8');
const start = html.indexOf('const SAVE_FAIL_MSG=');
const saveEnd = html.indexOf('\nfunction load()', start);
const toastStart = html.indexOf('function showToast(msg){', start);
const toastEnd = html.indexOf('\nfunction toastDelta', toastStart);
assert.ok(start >= 0 && saveEnd > start && toastEnd > toastStart, 'save/showToast helpers must exist');
const snippet = html.slice(start, saveEnd) + '\n' + html.slice(toastStart, toastEnd);

function makeSandbox(storageFails) {
  const el = {
    textContent: '',
    classList: { add() {}, remove() {} },
  };
  let fail = storageFails;
  const sandbox = {
    state: { version: 1, habits: [] },
    LS_KEY: 'levelup-web-v1',
    localStorage: {
      getItem: () => null,
      setItem() { if (fail) throw new Error('QuotaExceededError'); },
    },
    freshState: () => ({ version: 1, habits: [], settings: {} }),
    loadSampleDataInternal: () => {},
    document: { getElementById: () => el },
    setTimeout,
    clearTimeout,
  };
  sandbox.setStorageFails = (v) => { fail = v; };
  sandbox.el = el;
  vm.runInNewContext(
    snippet +
      '\nglobalThis.__save = save; globalThis.__showToast = showToast; globalThis.__failMsg = SAVE_FAIL_MSG;',
    sandbox
  );
  return sandbox;
}

test('a failed save reports failure instead of success and returns false', () => {
  const s = makeSandbox(true);
  assert.equal(s.__save(), false);
  assert.equal(s.el.textContent, s.__failMsg);
  // A caller that saves then toasts success must still see the failure.
  s.__showToast('Habit saved');
  assert.equal(s.el.textContent, s.__failMsg);
});

test('a successful save returns true and lets the next success toast through', () => {
  const s = makeSandbox(true);
  assert.equal(s.__save(), false);
  s.setStorageFails(false);
  assert.equal(s.__save(), true);
  s.__showToast('Habit saved');
  assert.equal(s.el.textContent, 'Habit saved');
});
