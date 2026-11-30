const { test } = require('node:test');
const assert = require('node:assert/strict');
const { randomUUID } = require('node:crypto');
const { drawLottery } = require('../draw');

// Opt in explicitly; never fall back to production credentials or a real project.
test('real emulator transactions serialize scheduler retries and preserve a manual draw marker', {
  skip: !process.env.FIRESTORE_EMULATOR_HOST,
}, async () => {
  const { initializeApp, deleteApp } = require('firebase-admin/app');
  const { getFirestore, FieldValue } = require('firebase-admin/firestore');
  const host = process.env.FIRESTORE_EMULATOR_HOST;
  assert.match(host, /^(127\.0\.0\.1|localhost):\d+$/);
  const app = initializeApp({ projectId: 'demo-booking' }, `draw-test-${randomUUID()}`);
  const db = getFirestore(app);
  const id = `scheduled-${randomUUID()}`;
  const lottery = db.collection('lotteries').doc(id);
  const refs = [lottery];
  try {
    await lottery.set({ name: 'Scheduled fixture', registrationPeriodEnd: '2027-05-01', numWinners: 1 });
    for (let index = 0; index < 3; index++) {
      const user = db.collection('users').doc(`${id}-${index}`);
      const entry = db.collection('lottery_entries').doc(`${id}-${index}`);
      refs.push(user, entry, db.collection('notifications').doc(`draw_${id}_${entry.id}`));
      await user.set({ notificationsEnabled: index !== 2 });
      await entry.set({ lotteryId: id, userId: user.id, status: 'WAITING' });
    }
    const draw = () => drawLottery(db, id, '2027-05-02', () => FieldValue.serverTimestamp());
    const results = await Promise.all([draw(), draw()]);
    assert.equal(results.filter(result => result === 'completed').length, 1);
    const entries = await db.collection('lottery_entries').where('lotteryId', '==', id).get();
    assert.equal(entries.docs.filter(entry => entry.get('status') === 'SELECTED').length, 1);
    assert.equal(entries.docs.filter(entry => entry.get('status') === 'NOT_SELECTED').length, 2);
    const notices = await db.collection('notifications').where('lotteryId', '==', id).get();
    assert.equal(notices.size, 2);
    // The same fields are written by Android's manual DrawRepository.
    const manual = db.collection('lotteries').doc(`manual-${id}`);
    refs.push(manual);
    await manual.set({ name: 'Manual fixture', registrationPeriodEnd: '2027-05-01', numWinners: 1,
      drawCompletedAt: FieldValue.serverTimestamp() });
    assert.equal(await drawLottery(db, manual.id, '2027-05-02', () => FieldValue.serverTimestamp()), 'already-completed');
  } finally {
    await Promise.all(refs.map(ref => ref.delete()));
    await db.terminate();
    await deleteApp(app);
  }
});
