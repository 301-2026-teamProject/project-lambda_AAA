# Automatic lottery draw (local implementation; not deployed)

`drawClosedLotteries` is a Firebase scheduled function. Once deployed, Cloud Scheduler invokes it every 15 minutes even when no owner opens the app. Registration includes its closing day, using `America/Edmonton`; a May 1 closing date becomes eligible at midnight starting May 2.

Each lottery draw reads current entries in a Firestore transaction, selects only WAITING entries, writes SELECTED/NOT_SELECTED results and notification records, and sets `lotteries/{id}.drawCompletedAt`. Withdrawn entrants are excluded. Entrants who disabled notifications receive their result in the entry record without an inbox notification. Notification IDs are `draw_<lotteryId>_<entryId>`.

Android's `DrawRepository` uses the same completion marker and notification IDs. Its manual button remains usable before backend deployment. Competing manual/scheduled draws cannot both commit: both transactions read and update the lottery document. Old lotteries with any SELECTED, NOT_SELECTED, BOOKED, or DECLINED entry are marked complete without redrawing or repeating notifications. Empty closed lotteries complete too. A failed transaction leaves neither partial results nor partial notifications.

Joining rechecks the stored registration period, draw marker and capacity. `entryVersion` serializes capacity changes; a concurrent join that loses its snapshot receives an explicit retry message. Manual draws also check that version before using their queried entry list.

Editing keeps owner IDs and the draw marker, and completed lotteries cannot be edited. `unlinkCampsite` is a separate deletion-cleanup operation so deleting a campsite does not need to reopen a completed lottery.

## Local checks

From `functions/`, run `npm ci` and `npm test`. The integration test is skipped unless `FIRESTORE_EMULATOR_HOST` is explicitly set to localhost; it always uses the isolated `demo-booking` project. With the local emulator listening on port 8085:

```
FIRESTORE_EMULATOR_HOST=127.0.0.1:8085 npm test
```

Tests cover the inclusive closing day and timezone, withdrawals and notification opt-out, failed atomic commits and retries, concurrent transactions, legacy results, empty waitlists and a marker written in the Android manual-draw format. Android `DrawFlowTest` separately checks concurrent manual transactions and joining capacity/date guards against that emulator.

## Activation still required

No deployment, billing change, or cloud configuration was performed. The team must review the backend source, use Node 22 and the locked dependencies, select its intended Firebase project, and deploy this function separately when authorized. Firebase scheduled functions require the project's billing/Scheduler setup described in the [official scheduled-functions documentation](https://firebase.google.com/docs/functions/schedule-functions). Source configuration is in the root `firebase.json` under codebase `lottery-draw`.

Until that deployment occurs, drawing works through the guarded manual button; the independent scheduled trigger is not active. Existing open Firestore rules and installation-based identities are unchanged by this work.

The scheduled scan pages lotteries in groups of 100, including legacy nested dates. Each draw is one transaction, so a very large draw approaching Firestore's request-size/time limits needs a resumable job design; failures are logged and retried rather than partially committed.
