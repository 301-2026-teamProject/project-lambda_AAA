const { initializeApp } = require('firebase-admin/app');
const { getFirestore, FieldValue, FieldPath } = require('firebase-admin/firestore');
const { onSchedule } = require('firebase-functions/v2/scheduler');
const logger = require('firebase-functions/logger');
const { drawLottery, projectDate, registrationEnd, PROJECT_TIME_ZONE } = require('./draw');

initializeApp();

exports.drawClosedLotteries = onSchedule({
  schedule: 'every 15 minutes', timeZone: PROJECT_TIME_ZONE,
  retryCount: 3, timeoutSeconds: 540, maxInstances: 1,
}, async () => {
  const db = getFirestore();
  const today = projectDate();
  let cursor;
  let failures = 0;
  // Page the collection so legacy nested date records are included too.
  while (true) {
    let query = db.collection('lotteries').orderBy(FieldPath.documentId()).limit(100);
    if (cursor) query = query.startAfter(cursor);
    const page = await query.get();
    if (page.empty) break;
    for (const lottery of page.docs) {
      const data = lottery.data();
      const end = registrationEnd(data);
      if (data.drawCompletedAt != null || !end || today <= end) continue;
      try {
        await drawLottery(db, lottery.id, today, () => FieldValue.serverTimestamp());
      } catch (error) {
        failures++;
        logger.error('Lottery draw failed; will retry.', { lotteryId: lottery.id, error: String(error) });
      }
    }
    cursor = page.docs[page.docs.length - 1];
    if (page.size < 100) break;
  }
  if (failures) throw new Error(`${failures} lottery draws failed.`);
});
