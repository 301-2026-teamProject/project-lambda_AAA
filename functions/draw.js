const { randomInt } = require('node:crypto');

const PROJECT_TIME_ZONE = 'America/Edmonton';

function registrationEnd(lottery) {
  const end = lottery.registrationPeriodEnd ?? lottery.registrationPeriod?.end;
  if (typeof end === 'string' && /^\d{4}-\d{2}-\d{2}$/.test(end)) return end;
  if (end && Number.isInteger(end.year) && Number.isInteger(end.monthValue) && Number.isInteger(end.dayOfMonth)) {
    return `${end.year}-${String(end.monthValue).padStart(2, '0')}-${String(end.dayOfMonth).padStart(2, '0')}`;
  }
  return null;
}

function projectDate(now = new Date()) {
  return new Intl.DateTimeFormat('en-CA', {
    timeZone: PROJECT_TIME_ZONE, year: 'numeric', month: '2-digit', day: '2-digit',
  }).format(now);
}

// shortcut: one transaction per draw; use a resumable job if a draw approaches Firestore request limits.
/** Atomic with Android DrawRepository: either all results/notices and marker commit, or none do. */
async function drawLottery(db, lotteryId, today, timestamp, choose = randomInt) {
  const lotteryRef = db.collection('lotteries').doc(lotteryId);
  return db.runTransaction(async transaction => {
    const lotterySnapshot = await transaction.get(lotteryRef);
    if (!lotterySnapshot.exists) return 'missing';
    const lottery = lotterySnapshot.data();
    if (lottery.drawCompletedAt != null) return 'already-completed';
    const end = registrationEnd(lottery);
    if (!end || today <= end) return 'not-due';
    if (!Number.isInteger(lottery.numWinners) || lottery.numWinners <= 0) {
      throw new Error(`Lottery ${lotteryId} must have a positive winner count.`);
    }
    const entries = await transaction.get(db.collection('lottery_entries').where('lotteryId', '==', lotteryId));
    // Recognize pre-marker draws even when every winner has since booked or declined.
    if (entries.docs.some(doc => !['WAITING', 'WITHDRAWN'].includes(doc.data().status))) {
      transaction.update(lotteryRef, { drawCompletedAt: timestamp() });
      return 'already-completed';
    }
    const waiting = entries.docs.filter(doc => doc.data().status === 'WAITING');
    for (let i = waiting.length - 1; i > 0; i--) {
      const j = choose(i + 1);
      [waiting[i], waiting[j]] = [waiting[j], waiting[i]];
    }
    const users = new Map();
    for (const entry of waiting) {
      const uid = entry.data().userId;
      if (typeof uid !== 'string' || !uid.trim()) throw new Error(`Entry ${entry.id} has no entrant ID.`);
      if (!users.has(uid)) users.set(uid, await transaction.get(db.collection('users').doc(uid)));
    }
    for (const [index, entry] of waiting.entries()) {
      const won = index < lottery.numWinners;
      const uid = entry.data().userId;
      transaction.update(entry.ref, { status: won ? 'SELECTED' : 'NOT_SELECTED' });
      const user = users.get(uid);
      if (user.exists && user.data().notificationsEnabled !== false) {
        transaction.set(db.collection('notifications').doc(`draw_${lotteryId}_${entry.id}`), {
          recipientId: uid, senderId: 'system', lotteryId, lotteryName: lottery.name || '',
          message: won ? `You were selected for ${lottery.name}!` : `You were not selected for ${lottery.name}.`,
          type: won ? 'WINNER' : 'NOT_SELECTED', isRead: false, timestamp: timestamp(),
          senderName: '', senderUid: '', sendeeName: '', sendeeUid: '', broadcastId: '',
        });
      }
    }
    transaction.update(lotteryRef, { drawCompletedAt: timestamp() });
    return 'completed';
  });
}

module.exports = { drawLottery, projectDate, registrationEnd, PROJECT_TIME_ZONE };
