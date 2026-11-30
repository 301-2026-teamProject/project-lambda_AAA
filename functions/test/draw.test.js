const { test } = require('node:test');
const assert = require('node:assert/strict');
const { drawLottery, projectDate, registrationEnd } = require('../draw');

function database(seed) {
  const data = new Map(Object.entries(seed).map(([k, v]) => [k, structuredClone(v)]));
  let chain = Promise.resolve();
  let fail = false;
  const ref = path => ({ path, id: path.split('/').pop() });
  const snap = (path, source) => ({ ...ref(path), ref: ref(path), exists: source.has(path), data: () => structuredClone(source.get(path)) });
  return {
    data,
    failNextCommit() { fail = true; },
    collection(name) { return {
      doc: id => ref(`${name}/${id}`),
      where: (field, op, value) => ({ collection: name, field, value }),
    }; },
    runTransaction(work) {
      const result = chain.then(async () => {
        const pending = new Map(data);
        let wrote = false;
        const result = await work({
          async get(target) {
            assert.equal(wrote, false, 'all reads must precede writes');
            if (target.path) return snap(target.path, data);
            return { docs: [...data.keys()].filter(path => path.startsWith(`${target.collection}/`) && data.get(path)[target.field] === target.value)
              .map(path => snap(path, data)) };
          },
          update(target, fields) { wrote = true; pending.set(target.path, { ...pending.get(target.path), ...fields }); },
          set(target, fields) { wrote = true; pending.set(target.path, structuredClone(fields)); },
        });
        if (fail) { fail = false; throw new Error('simulated commit failure'); }
        data.clear(); for (const entry of pending) data.set(...entry);
        return result;
      });
      chain = result.catch(() => {});
      return result;
    },
  };
}

function fixture() {
  return database({
    'lotteries/l': { name: 'Lake', registrationPeriodEnd: '2027-05-01', numWinners: 2 },
    'users/a': { notificationsEnabled: false }, 'users/b': {}, 'users/c': {}, 'users/d': {},
    'lottery_entries/a': { lotteryId: 'l', userId: 'a', status: 'WAITING' },
    'lottery_entries/b': { lotteryId: 'l', userId: 'b', status: 'WAITING' },
    'lottery_entries/c': { lotteryId: 'l', userId: 'c', status: 'WAITING' },
    'lottery_entries/d': { lotteryId: 'l', userId: 'd', status: 'WITHDRAWN' },
  });
}
const run = db => drawLottery(db, 'l', '2027-05-02', () => 'server-time', max => max - 1);

test('closing day remains open and project day is Edmonton, including midnight', async () => {
  const db = fixture();
  assert.equal(await drawLottery(db, 'l', '2027-05-01', () => 'time'), 'not-due');
  assert.equal(db.data.get('lottery_entries/a').status, 'WAITING');
  assert.equal(projectDate(new Date('2027-05-02T05:59:59Z')), '2027-05-01');
  assert.equal(projectDate(new Date('2027-05-02T06:00:00Z')), '2027-05-02');
  assert.equal(registrationEnd({ registrationPeriod: { end: { year: 2027, monthValue: 5, dayOfMonth: 1 } } }), '2027-05-01');
});

test('concurrent retries produce one draw, preserve withdrawals, and respect notification opt-out', async () => {
  const db = fixture();
  assert.deepEqual(await Promise.all([run(db), run(db)]), ['completed', 'already-completed']);
  const entries = [...db.data].filter(([key]) => key.startsWith('lottery_entries/')).map(([, value]) => value);
  assert.equal(entries.filter(e => e.status === 'SELECTED').length, 2);
  assert.equal(entries.filter(e => e.status === 'NOT_SELECTED').length, 1);
  assert.equal(db.data.get('lottery_entries/d').status, 'WITHDRAWN');
  assert.equal([...db.data.keys()].filter(key => key.startsWith('notifications/')).length, 2);
  assert.equal(db.data.has('notifications/draw_l_a'), false);
  assert.equal(db.data.get('lotteries/l').drawCompletedAt, 'server-time');
});

test('failed commit leaves every entry and notification unchanged; retry completes', async () => {
  const db = fixture();
  db.failNextCommit();
  await assert.rejects(run(db), /commit failure/);
  assert.equal(db.data.get('lottery_entries/a').status, 'WAITING');
  assert.equal(db.data.get('lotteries/l').drawCompletedAt, undefined);
  assert.equal([...db.data.keys()].some(key => key.startsWith('notifications/')), false);
  assert.equal(await run(db), 'completed');
});

test('legacy drawn, booked, and declined entries prevent another draw', async () => {
  for (const status of ['SELECTED', 'NOT_SELECTED', 'BOOKED', 'DECLINED']) {
    const db = fixture();
    db.data.get('lottery_entries/a').status = status;
    assert.equal(await run(db), 'already-completed');
    assert.equal(db.data.get('lottery_entries/b').status, 'WAITING');
    assert.equal([...db.data.keys()].some(key => key.startsWith('notifications/')), false);
  }
});

test('empty waitlist completes, and invalid winner count fails without writes', async () => {
  const empty = database({ 'lotteries/l': { registrationPeriodEnd: '2027-05-01', numWinners: 2 } });
  assert.equal(await run(empty), 'completed');
  const invalid = fixture();
  invalid.data.get('lotteries/l').numWinners = 0;
  await assert.rejects(run(invalid), /positive winner count/);
  assert.equal(invalid.data.get('lotteries/l').drawCompletedAt, undefined);
});
