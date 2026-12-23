const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const test = require('node:test');
const vm = require('node:vm');

const html = fs.readFileSync(path.join(__dirname, '..', 'index.html'), 'utf8');
const start = html.indexOf('/*FINANCE_LOGIC_START*/');
const end = html.indexOf('/*FINANCE_LOGIC_END*/');
assert.ok(start >= 0 && end > start, 'finance logic block must exist');
const snippet = html.slice(start, end);
const sandbox = {};
vm.runInNewContext(snippet + '\nglobalThis.__fin = {finDefaultAccounts,finParseAmountPaise,finParseOpeningPaise,finFormatINR,finFormatSignedINR,finBalanceFor,finTotalBalance,finAccountStats,finCombinedStats,finRangeSummary,finTodaySummary,finMonthSummary,finCategoryTotals,finAccountExpenseTotals,finBalanceHistory,finRecentForAccount,finFilterTransactions,finValidTransfer,finSanitizedCategory};', sandbox);
const F = sandbox.__fin;
const norm = (x) => JSON.parse(JSON.stringify(x));

function epochOf(y,m,d){return Math.floor(Date.UTC(y,m-1,d)/86400000);}
const D9=epochOf(2026,12,9), D10=epochOf(2026,12,10), D11=epochOf(2026,12,11), D12=epochOf(2026,12,12);

function scenario(){
  const accounts = F.finDefaultAccounts({bank1:5000000,bank2:3000000,fampay:1000000,cash:500000}, 1);
  const txs = [
    {id:'inc1',type:'INCOME',accountId:'bank1',counterpartyAccountId:null,amountPaise:2500000,category:'Salary',epochDay:D10,description:'Salary credited',createdAt:10},
    {id:'exp1',type:'EXPENSE',accountId:'cash',counterpartyAccountId:null,amountPaise:50000,category:'Food',epochDay:D11,description:'Lunch',createdAt:11},
    {id:'tr1',type:'TRANSFER',accountId:'bank1',counterpartyAccountId:'fampay',amountPaise:100000,category:'Transfer',epochDay:D12,description:'Top up FamPay',createdAt:12},
  ];
  return {accounts, txs};
}

test('openings set each account and total is their sum', () => {
  const {accounts, txs} = scenario();
  assert.equal(F.finBalanceFor('bank1', accounts, []), 5000000);
  assert.equal(F.finBalanceFor('cash', accounts, []), 500000);
  assert.equal(F.finTotalBalance(accounts, []), 9500000);
  assert.equal(F.finTotalBalance(accounts, txs), 11950000);
  const sum = accounts.reduce((a, x) => a + F.finBalanceFor(x.id, accounts, txs), 0);
  assert.equal(sum, F.finTotalBalance(accounts, txs));
});

test('income and expense move only the selected account', () => {
  const {accounts, txs} = scenario();
  assert.equal(F.finBalanceFor('bank1', accounts, txs), 7400000);
  assert.equal(F.finBalanceFor('bank2', accounts, txs), 3000000);
  assert.equal(F.finBalanceFor('cash', accounts, txs), 450000);
});

test('transfer moves both sides, keeps total, and is never income or expense', () => {
  const {accounts, txs} = scenario();
  assert.equal(F.finBalanceFor('fampay', accounts, txs), 1100000);
  const before = F.finTotalBalance(accounts, txs.filter(t => t.id !== 'tr1'));
  assert.equal(F.finTotalBalance(accounts, txs), before);
  const range = F.finRangeSummary(txs, D10, D12);
  assert.equal(range.incomePaise, 2500000);
  assert.equal(range.expensePaise, 50000);
  assert.equal(range.netPaise, 2450000);
  const s = F.finAccountStats(accounts[0], txs);
  assert.equal(s.incomePaise, 2500000); assert.equal(s.transferOutPaise, 100000);
  assert.equal(s.transferInPaise, 0); assert.equal(s.transactionCount, 2);
  assert.equal(s.netChangePaise, 2400000);
  const c = F.finCombinedStats(accounts, txs);
  assert.equal(c.incomePaise, 2500000); assert.equal(c.expensePaise, 50000);
  assert.equal(c.transferInPaise, 100000); assert.equal(c.transferOutPaise, 100000);
  assert.equal(c.transactionCount, 3);
});

test('transfer guards reject same account, zero and insufficient funds', () => {
  const {accounts, txs} = scenario();
  assert.equal(F.finValidTransfer('bank1', 'cash', 100000, accounts, txs), true);
  assert.equal(F.finValidTransfer('bank1', 'bank1', 1000, accounts, txs), false);
  assert.equal(F.finValidTransfer('bank1', 'cash', 0, accounts, txs), false);
  assert.equal(F.finValidTransfer('cash', 'bank1', 99999999, accounts, txs), false);
});

test('amount parsing accepts normal rupees and rejects malformed values', () => {
  assert.equal(F.finParseAmountPaise('1,000.50'), 100050);
  assert.equal(F.finParseAmountPaise('\u20B92,500'), 250000);
  assert.equal(F.finParseOpeningPaise('0'), 0);
  for (const bad of ['', '0', '-5', '1e3', '10.999', 'abc', 'NaN', 'Infinity']) {
    assert.equal(F.finParseAmountPaise(bad), null, bad);
  }
  assert.equal(F.finParseOpeningPaise(''), null);
  assert.equal(F.finParseOpeningPaise('-1'), null);
});

test('Indian formatting and masking match Android', () => {
  assert.equal(F.finFormatINR(12345678), '\u20B91,23,456.78');
  assert.equal(F.finFormatINR(50000), '\u20B9500.00');
  assert.equal(F.finFormatSignedINR(-50000), '-\u20B9500.00');
  assert.equal(F.finFormatSignedINR(50000), '+\u20B9500.00');
  assert.equal(F.finFormatINR(50000, true), '\u2022\u2022');
});

test('filters, recent, categories and balance history use real records', () => {
  const {accounts, txs} = scenario();
  assert.deepEqual(F.finFilterTransactions(txs, accounts, {accountId:'fampay'}).map(t => t.id), ['tr1']);
  assert.deepEqual(F.finFilterTransactions(txs, accounts, {type:'EXPENSE'}).map(t => t.id), ['exp1']);
  assert.deepEqual(F.finFilterTransactions(txs, accounts, {category:'Food'}).map(t => t.id), ['exp1']);
  assert.deepEqual(F.finFilterTransactions(txs, accounts, {query:'salary'}).map(t => t.id), ['inc1']);
  assert.deepEqual(F.finFilterTransactions(txs, accounts, {fromEpochDay:D11, toEpochDay:D11}).map(t => t.id), ['exp1']);
  assert.deepEqual(F.finRecentForAccount('fampay', txs, 5).map(t => t.id), ['tr1']);
  assert.deepEqual(norm(F.finCategoryTotals(txs, 'EXPENSE')), [['Food', 50000]]);
  assert.deepEqual(norm(
    F.finAccountExpenseTotals(accounts, txs).map(p => [p[0].id, p[1]])),
    [['bank1',0],['bank2',0],['fampay',0],['cash',50000]]);
  assert.deepEqual(norm(F.finBalanceHistory('bank1', accounts, txs, [D9, D10, D12])),
    [[D9,5000000],[D10,7500000],[D12,7400000]]);
  assert.deepEqual(norm(F.finTodaySummary(txs, D11)), {incomePaise:0, expensePaise:50000, netPaise:-50000, savingsPaise:-50000});
  assert.equal(F.finSanitizedCategory('INCOME', 'Food'), 'Other');
  assert.equal(F.finSanitizedCategory('TRANSFER', 'Food'), 'Transfer');
});
