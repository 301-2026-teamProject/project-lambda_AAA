package com.example.lambda_aaa

import androidx.compose.foundation.layout.Column
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.platform.app.InstrumentationRegistry
import com.example.lambda_aaa.model.*
import com.example.lambda_aaa.view.BookingContent
import com.example.lambda_aaa.view.BookingScreen
import com.example.lambda_aaa.view.ReservationConfirmation
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.FirebaseFirestoreSettings
import kotlinx.coroutines.*
import kotlinx.coroutines.tasks.await
import org.junit.Assert.*
import org.junit.Assume.assumeNotNull
import org.junit.Rule
import org.junit.Test
import java.time.LocalDate
import java.util.UUID

/** Runs only against an explicitly requested local Firestore emulator. */
class BookingFlowTest {
    @get:Rule val compose = createComposeRule()
    private val today = LocalDate.now()
    private fun stay(start: Long, end: Long) = DateRange(today.plusDays(start), today.plusDays(end))

    private fun database(): FirebaseFirestore {
        val port = InstrumentationRegistry.getArguments().getString("bookingEmulatorPort")?.toInt()
        assumeNotNull(port)
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val app = FirebaseApp.initializeApp(context, FirebaseOptions.Builder().setProjectId("demo-booking")
            .setApplicationId("1:123:android:booking").setApiKey("demo-api-key").build(), UUID.randomUUID().toString())
        return FirebaseFirestore.getInstance(app).apply {
            firestoreSettings = FirebaseFirestoreSettings.Builder().setPersistenceEnabled(false).build()
            useEmulator("127.0.0.1", port!!)
        }
    }

    private suspend fun fixture(db: FirebaseFirestore): Pair<Lottery, List<Campsite>> {
        val id = UUID.randomUUID().toString()
        val campsites = listOf("Pine", "Lake").map { name ->
            Campsite(cid = "$name-$id", name = name, ownerId = "owner-$name", maxOccupancy = 4,
                availablePeriod = stay(1, 15), rulesAndPolicy = "Quiet after 10 PM", cancellationPolicy = "Contact owner")
        }
        campsites.forEach {
            db.collection("users").document(it.ownerId).set(mapOf("name" to it.ownerId, "isOwner" to true)).await()
        }
        val lottery = Lottery(campsites.map { it.cid }, "Weekend lottery", bookingPeriod = stay(2, 12),
            registrationPeriod = stay(-10, -1), numWinners = 3, id = id)
        db.collection("lotteries").document(id).set(lottery.toMap()).await()
        campsites.forEach { db.collection("campsites").document(it.cid).set(CampsiteFirestoreMapper.encode(it)).await() }
        return lottery to campsites
    }

    private suspend fun entry(db: FirebaseFirestore, lottery: Lottery, user: String, status: String = "SELECTED"): String {
        val id = UUID.randomUUID().toString()
        db.collection("lottery_entries").document(id)
            .set(mapOf("lotteryId" to lottery.id, "userId" to user, "status" to status)).await()
        return id
    }

    @Test fun lotteryDatesMustFitEverySelectedCampsite() = runBlocking { withTimeout(45_000) {
        val db = database()
        val (_, campsites) = fixture(db)
        val repository = LotteryRepository(db)
        try {
            val lottery = Lottery(campsites.map { it.cid }, "Availability lottery", bookingPeriod = stay(2, 12),
                registrationPeriod = stay(-10, -1), numWinners = 1, id = UUID.randomUUID().toString())
            val shortened = stay(4, 10)
            val lakeRef = db.collection("campsites").document(campsites[1].cid)
            lakeRef.update("availablePeriod", mapOf("start" to shortened.start.toString(),
                "end" to shortened.end.toString())).await()
            suspend fun save(update: Boolean): Pair<Boolean, String?> {
                val result = CompletableDeferred<Pair<Boolean, String?>>()
                val callback: (Boolean, String?) -> Unit = { ok, message -> result.complete(ok to message) }
                if (update) repository.updateLottery(lottery, lottery.id, callback)
                else repository.create(lottery, callback)
                return result.await()
            }

            val rejectedCreate = save(false)
            assertFalse(rejectedCreate.first)
            assertTrue(rejectedCreate.second.orEmpty().contains("Lake"))
            assertFalse(db.collection("lotteries").document(lottery.id).get().await().exists())

            lakeRef.update("availablePeriod", mapOf("start" to stay(1, 15).start.toString(),
                "end" to stay(1, 15).end.toString())).await()
            assertTrue(save(false).first)
            assertFalse(save(false).first) // creating again must not overwrite the existing lottery
            lottery.bookingPeriod = stay(2, 16)
            assertFalse(save(true).first)
            assertEquals(stay(2, 12).end.toString(),
                db.collection("lotteries").document(lottery.id).get().await().getString("bookingPeriodEnd"))
            lottery.bookingPeriod = stay(2, 12)
            db.collection("lotteries").document(lottery.id).update("drawCompletedAt", FieldValue.serverTimestamp()).await()
            val completedEdit = save(true)
            assertFalse(completedEdit.first)
            assertTrue(completedEdit.second.orEmpty().contains("completed"))
        } finally { repository.close() }
    } }

    @Test fun bookingIsAtomicIdempotentAndVisibleInTrips() = runBlocking { withTimeout(45_000) {
        val db = database()
        val (lottery, campsites) = fixture(db)
        val uid = UUID.randomUUID().toString()
        val entryId = entry(db, lottery, uid)
        val repository = BookingRepository(db)
        val opportunity = repository.load(lottery.id, uid)
        assertEquals(2, opportunity.campsites.size)
        assertEquals(listOf(stay(2, 12)), repository.availableDates(campsites[0], lottery))
        assertTrue(runCatching { repository.book(opportunity, uid, campsites[0].cid, stay(3, 5), false, guestCount = 3) }.isFailure)
        val saved = repository.book(opportunity, uid, campsites[0].cid, stay(3, 5), true, guestCount = 3)
        val retry = repository.book(opportunity, uid, campsites[0].cid, stay(3, 5), true, guestCount = 2)
        assertEquals(entryId, saved.id)
        assertEquals(saved.id, retry.id)
        assertEquals(3, saved.guestCount)
        assertEquals(3, retry.guestCount)
        assertNotNull(saved.rulesAcceptedAt)
        assertEquals(saved.rulesAcceptedAt, retry.rulesAcceptedAt)
        assertEquals(saved.rulesAcceptedAt, db.collection("reservations").document(entryId).get().await().getTimestamp("rulesAcceptedAt"))
        assertEquals(3L, db.collection("reservations").document(entryId).get().await().getLong("guestCount"))
        assertEquals("BOOKED", db.collection("lottery_entries").document(entryId).get().await().getString("status"))
        assertEquals(1, db.collection("reservations").whereEqualTo("entrantUID", uid).get().await().size())
        val reopened = repository.load(lottery.id, uid).reservation
        assertEquals(saved.id, reopened?.id)
        assertEquals(3, reopened?.guestCount)
        assertEquals(saved.rulesAcceptedAt, reopened?.rulesAcceptedAt)
        assertEquals(listOf(stay(2, 3), stay(5, 12)), repository.availableDates(campsites[0], lottery))
        val trips = CompletableDeferred<OwnerReservations>()
        ReservationRepository(db).getEntrantReservations(uid) { ok, result, message ->
            if (ok && result != null) trips.complete(result) else trips.completeExceptionally(Exception(message))
        }
        val trip = trips.await().active.single()
        assertEquals(saved.id, trip.id)
        assertEquals(3, trip.guestCount)
        assertEquals(saved.rulesAcceptedAt, trip.rulesAcceptedAt)
        // Teammate's existing cancellation API releases availability without changing the schema.
        val cancelled = CompletableDeferred<Boolean>()
        ReservationRepository(db).cancel(saved.id) { ok, _ -> cancelled.complete(ok) }
        assertTrue(cancelled.await())
        assertEquals(listOf(stay(2, 12)), repository.availableDates(campsites[0], lottery))
        assertTrue(runCatching { repository.decline(entryId, uid) }.isFailure)
    } }

    @Test fun concurrentWinnersCannotBookTheSameNights() = runBlocking { withTimeout(45_000) {
        val db = database()
        val (lottery, campsites) = fixture(db)
        val users = listOf(UUID.randomUUID().toString(), UUID.randomUUID().toString())
        users.forEach { entry(db, lottery, it) }
        val repository = BookingRepository(db)
        val opportunities = users.map { repository.load(lottery.id, it) }
        val outcomes = users.indices.map { i -> async {
            runCatching { repository.book(opportunities[i], users[i], campsites[0].cid, stay(4, 7), true, guestCount = 2) }
        } }.awaitAll()
        assertEquals(1, outcomes.count { it.isSuccess })
        assertEquals(1, db.collection("reservations").whereEqualTo("campsiteID", campsites[0].cid).get().await().size())
        val loser = outcomes.indexOfFirst { it.isFailure }
        assertEquals(EntryStatus.SELECTED, repository.load(lottery.id, users[loser]).status)
        // Adjacent checkout/check-in remains valid after the losing entrant refreshes.
        assertNotNull(repository.book(opportunities[loser], users[loser], campsites[0].cid, stay(7, 9), true, guestCount = 2))
    } }

    @Test fun invalidRequestsAndDeclinedEntriesCannotCreateReservations() = runBlocking { withTimeout(45_000) {
        val db = database()
        val (lottery, campsites) = fixture(db)
        val uid = UUID.randomUUID().toString()
        val entryId = entry(db, lottery, uid)
        val repository = BookingRepository(db)
        val opportunity = repository.load(lottery.id, uid)
        assertTrue(runCatching { repository.book(opportunity, "someone-else", campsites[0].cid, stay(3, 5), true, guestCount = 2) }.isFailure)
        assertTrue(runCatching { repository.book(opportunity, uid, campsites[0].cid, stay(1, 5), true, guestCount = 2) }.isFailure)
        db.collection("campsites").document(campsites[0].cid).update("rulesAndPolicy", "New policy").await()
        assertTrue(runCatching { repository.book(opportunity, uid, campsites[0].cid, stay(3, 5), true, guestCount = 2) }.isFailure)
        repository.decline(entryId, uid)
        repository.decline(entryId, uid)
        assertTrue(repository.wonLotteries(uid).isEmpty())
        assertTrue(runCatching { repository.book(opportunity, uid, campsites[1].cid, stay(3, 5), true, guestCount = 2) }.isFailure)
        assertFalse(db.collection("reservations").document(entryId).get().await().exists())
        val waitingUid = UUID.randomUUID().toString()
        entry(db, lottery, waitingUid, "WAITING")
        assertTrue(runCatching { repository.load(lottery.id, waitingUid) }.isFailure)
        // Rules reject a direct write that bypasses the entry/version transaction.
        val forged = Reservation(campsites[0].cid, lottery.id, uid, campsites[0].ownerId, stay(3, 5), guestCount = 2)
        assertTrue(runCatching { db.collection("reservations").document(forged.id).set(forged.toMap()).await() }.isFailure)
    } }

    @Test fun repositoryRejectsInvalidGuestCountsAndRechecksChangedCapacity() = runBlocking { withTimeout(45_000) {
        val db = database()
        val (lottery, campsites) = fixture(db)
        val uid = UUID.randomUUID().toString()
        val entryId = entry(db, lottery, uid)
        val repository = BookingRepository(db)
        val opportunity = repository.load(lottery.id, uid)
        for (count in listOf(-1, 0, 5)) {
            val failure = runCatching {
                repository.book(opportunity, uid, campsites[0].cid, stay(3, 5), true, guestCount = count)
            }.exceptionOrNull()
            assertTrue("Expected repository rejection for $count guests, got $failure", failure is IllegalArgumentException)
            assertEquals("Choose between 1 and 4 guests.", failure?.message)
        }
        // Keep the already loaded opportunity, but reduce the authoritative capacity.
        db.collection("campsites").document(campsites[0].cid).update("maxOccupancy", 2).await()
        val failure = runCatching {
            repository.book(opportunity, uid, campsites[0].cid, stay(3, 5), true, guestCount = 3)
        }.exceptionOrNull()
        assertTrue(failure is IllegalArgumentException)
        assertEquals("Choose between 1 and 2 guests.", failure?.message)
        assertFalse(db.collection("reservations").document(entryId).get().await().exists())
        assertEquals("SELECTED", db.collection("lottery_entries").document(entryId).get().await().getString("status"))
        assertFalse(db.collection("reservation_versions").document(campsites[0].cid).get().await().exists())
        val saved = repository.book(opportunity, uid, campsites[0].cid, stay(3, 5), true, guestCount = 1)
        assertEquals(1, saved.guestCount)
    } }

    @Test fun firestoreRulesRejectInvalidGuestCountsEvenWhenClientValidationIsBypassed() = runBlocking { withTimeout(60_000) {
        val db = database()
        val (lottery, campsites) = fixture(db)
        val uid = UUID.randomUUID().toString()
        val entryId = entry(db, lottery, uid)
        val entryRef = db.collection("lottery_entries").document(entryId)
        val reservationRef = db.collection("reservations").document(entryId)
        val versionRef = db.collection("reservation_versions").document(campsites[0].cid)
        val fields = Reservation(campsites[0].cid, lottery.id, uid, campsites[0].ownerId,
            stay(3, 5), id = entryId, guestCount = 4).toMap() +
            ("rulesAcceptedAt" to FieldValue.serverTimestamp())

        // Keep the entry/version protocol valid so only guest-count rules can reject the write.
        suspend fun writeDirectly(data: Map<String, Any?>) {
            db.runTransaction { transaction ->
                val version = transaction.get(versionRef).getLong("version") ?: 0L
                transaction.set(reservationRef, data)
                transaction.update(entryRef, "status", "BOOKED")
                transaction.set(versionRef, mapOf("version" to version + 1, "reservationId" to entryId))
            }.await()
        }

        val invalidFields = listOf(fields - "guestCount") +
            listOf(null, -1, 0, 5, "3", 2.5).map { fields + ("guestCount" to it) }
        for (invalid in invalidFields) {
            val failure = runCatching { writeDirectly(invalid) }.exceptionOrNull()
            assertTrue("Expected Firestore rejection for $invalid, got $failure", failure is FirebaseFirestoreException)
            assertEquals(FirebaseFirestoreException.Code.PERMISSION_DENIED,
                (failure as FirebaseFirestoreException).code)
            assertFalse(reservationRef.get().await().exists())
            assertFalse(versionRef.get().await().exists())
            assertEquals("SELECTED", entryRef.get().await().getString("status"))
        }
        // A valid upper-bound count must succeed through the exact same write path.
        writeDirectly(fields)
        assertEquals(4L, reservationRef.get().await().getLong("guestCount"))
        assertEquals("BOOKED", entryRef.get().await().getString("status"))
        assertEquals(1L, versionRef.get().await().getLong("version"))
    } }

    @Test fun userCanChooseCampsiteDatesAcknowledgeRulesAndSeeConfirmation() {
        val db = database()
        val uid = UUID.randomUUID().toString()
        val fixture = runBlocking { withTimeout(30_000) { fixture(db).also { entry(db, it.first, uid) } } }
        lateinit var model: BookingViewModel
        var handoff: String? = null
        compose.runOnUiThread { model = BookingViewModel(fixture.first.id, uid, BookingRepository(db)) }
        compose.setContent { BookingScreen(model, onBack = {}, onTrips = {}, onReservationBooked = { handoff = it }) }
        compose.waitUntil(20_000) { compose.onAllNodesWithText("Pine").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("Pine").performClick()
        compose.waitUntil(20_000) { !model.state.datesLoading && model.state.available.isNotEmpty() }
        compose.onNodeWithText("Fewer guests").performScrollTo().assertIsNotEnabled()
        repeat(3) { compose.onNodeWithText("More guests").performScrollTo().performClick() }
        compose.onNodeWithText("Guests: 4").assertExists()
        compose.onNodeWithText("More guests").assertIsNotEnabled()
        compose.onNodeWithText("Fewer guests").performClick()
        compose.onNodeWithText("Guests: 3").assertExists()
        compose.onNodeWithText("Choose dates").performScrollTo().performClick()
        compose.onNodeWithText("Use dates").assertIsNotEnabled()
        // Exercise the date dialog's text-entry mode to avoid locale-specific calendar labels.
        compose.onNodeWithContentDescription("Switch to text input mode").performClick()
        val format = java.time.format.DateTimeFormatter.ofPattern("MMddyyyy")
        compose.onAllNodes(hasSetTextAction())[0].performTextInput(today.plusDays(3).format(format))
        compose.onAllNodes(hasSetTextAction())[1].performTextInput(today.plusDays(5).format(format))
        compose.onNodeWithText("Use dates").performClick()
        compose.onNodeWithText("Confirm booking").performScrollTo().assertIsNotEnabled()
        compose.onNode(isToggleable()).performScrollTo().performClick()
        compose.onNodeWithText("Confirm booking").performScrollTo().assertIsEnabled().performClick()
        compose.waitUntil(20_000) { compose.onAllNodesWithText("Reservation confirmed").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("Reservation confirmed").assertIsDisplayed()
        compose.onNodeWithText("Guests: 3").performScrollTo().assertIsDisplayed()
        compose.runOnIdle { assertEquals(model.state.reservation?.id, handoff); assertNotNull(handoff) }
        compose.runOnIdle { model.load() }
        compose.waitUntil(20_000) { !model.state.loading && model.state.reservation != null }
        compose.onNodeWithText("Guests: 3").performScrollTo().assertIsDisplayed()
    }

    @Test fun changingCampsiteClearsDatesAndPolicyConsent() {
        val db = database()
        val uid = UUID.randomUUID().toString()
        val fixture = runBlocking { withTimeout(30_000) { fixture(db).also { entry(db, it.first, uid) } } }
        lateinit var model: BookingViewModel
        compose.runOnUiThread { model = BookingViewModel(fixture.first.id, uid, BookingRepository(db)); model.load() }
        compose.waitUntil(20_000) { !model.state.loading }
        compose.runOnIdle { model.select(fixture.second[0]) }
        compose.waitUntil(20_000) { !model.state.datesLoading }
        compose.runOnIdle {
            model.chooseDates(today.plusDays(3), today.plusDays(5)); model.acceptRules(true)
            assertTrue(model.state.canBook)
            model.select(fixture.second[1])
            assertNull(model.state.period); assertFalse(model.state.rulesAccepted); assertFalse(model.state.canBook)
        }
    }

    @Test fun switchingToSmallerCampsiteRequiresReducingGuestCount() {
        val db = database()
        val uid = UUID.randomUUID().toString()
        val fixture = runBlocking { withTimeout(30_000) {
            fixture(db).also {
                entry(db, it.first, uid)
                db.collection("campsites").document(it.second[1].cid).update("maxOccupancy", 2).await()
            }
        } }
        lateinit var model: BookingViewModel
        compose.runOnUiThread { model = BookingViewModel(fixture.first.id, uid, BookingRepository(db)) }
        compose.setContent { BookingScreen(model, onBack = {}, onTrips = {}) }
        compose.waitUntil(20_000) { !model.state.loading }
        compose.onNodeWithText("Pine").performClick()
        compose.waitUntil(20_000) { !model.state.datesLoading }
        repeat(3) { compose.onNodeWithText("More guests").performScrollTo().performClick() }
        compose.onNodeWithText("Lake").performScrollTo().performClick()
        compose.waitUntil(20_000) { !model.state.datesLoading }
        compose.runOnIdle {
            model.chooseDates(today.plusDays(3), today.plusDays(5))
            model.acceptRules(true)
            assertEquals(4, model.state.guestCount)
        }
        compose.onNodeWithText("Choose a guest count within the campsite's capacity.").assertExists()
        compose.onNodeWithText("Confirm booking").performScrollTo().assertIsNotEnabled()
        repeat(2) { compose.onNodeWithText("Fewer guests").performScrollTo().performClick() }
        compose.onNodeWithText("Guests: 2").assertExists()
        compose.onNodeWithText("Confirm booking").performScrollTo().assertIsEnabled()
    }

    @Test fun oldReservationConfirmationShowsGuestCountNotRecorded() {
        val original = Reservation("camp", "lottery", "guest", "owner", stay(3, 5))
        val legacy = Reservation.fromMap(original.id, original.toMap() - "guestCount")
        compose.setContent {
            Column { ReservationConfirmation(legacy, "Pine", onTrips = {}) }
        }
        compose.onNodeWithText("Guests: Not recorded").assertIsDisplayed()
    }

    @Test fun staleSelectionRefreshesWhenAnotherWinnerBooksFirst() {
        val db = database()
        val uid = UUID.randomUUID().toString()
        val otherUid = UUID.randomUUID().toString()
        val fixture = runBlocking { withTimeout(30_000) {
            fixture(db).also { entry(db, it.first, uid); entry(db, it.first, otherUid) }
        } }
        val repository = BookingRepository(db)
        lateinit var model: BookingViewModel
        compose.runOnUiThread { model = BookingViewModel(fixture.first.id, uid, repository); model.load() }
        compose.waitUntil(20_000) { !model.state.loading }
        compose.runOnIdle { model.select(fixture.second[0]) }
        compose.waitUntil(20_000) { !model.state.datesLoading }
        compose.runOnIdle { model.chooseDates(today.plusDays(3), today.plusDays(5)); model.acceptRules(true) }
        runBlocking { withTimeout(30_000) {
            repository.book(repository.load(fixture.first.id, otherUid), otherUid,
                fixture.second[0].cid, stay(3, 5), true, guestCount = 2)
        } }
        compose.runOnIdle { model.book() }
        compose.waitUntil(20_000) { !model.state.saving && !model.state.datesLoading }
        compose.runOnIdle {
            assertNull(model.state.reservation)
            assertNull(model.state.period)
            assertNotNull(model.state.error)
            assertFalse(model.state.canBook)
            assertFalse(isReservable(stay(3, 5), model.state.available))
        }
    }

    @Test fun declineDialogRequiresExplicitConfirmation() {
        val campsite = Campsite(cid = "camp", name = "Pine")
        val lottery = Lottery(listOf(campsite.cid), "Lottery", numWinners = 1)
        val state = BookingUiState(loading = false,
            opportunity = BookingOpportunity(lottery, "entry", EntryStatus.SELECTED, listOf(campsite)))
        var declines = 0
        compose.setContent {
            BookingContent(state, {}, {}, {}, {}, { _, _ -> }, {}, {}, { declines++ }, onGuestCount = { _ -> })
        }
        compose.onNodeWithText("Decline opportunity").performScrollTo().performClick()
        compose.onNodeWithText("Keep opportunity").performClick()
        compose.runOnIdle { assertEquals(0, declines) }
        compose.onNodeWithText("Decline opportunity").performClick()
        compose.onNodeWithText("Decline").performClick()
        compose.runOnIdle { assertEquals(1, declines) }
    }

}
