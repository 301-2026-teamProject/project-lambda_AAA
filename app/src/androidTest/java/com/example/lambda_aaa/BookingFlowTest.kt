package com.example.lambda_aaa

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.platform.app.InstrumentationRegistry
import com.example.lambda_aaa.model.*
import com.example.lambda_aaa.view.BookingContent
import com.example.lambda_aaa.view.BookingScreen
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import com.google.firebase.firestore.FirebaseFirestore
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

    @Test fun bookingIsAtomicIdempotentAndVisibleInTrips() = runBlocking { withTimeout(45_000) {
        val db = database()
        val (lottery, campsites) = fixture(db)
        val uid = UUID.randomUUID().toString()
        val entryId = entry(db, lottery, uid)
        val repository = BookingRepository(db)
        val opportunity = repository.load(lottery.id, uid)
        assertEquals(2, opportunity.campsites.size)
        assertEquals(listOf(stay(2, 12)), repository.availableDates(campsites[0], lottery))
        assertTrue(runCatching { repository.book(opportunity, uid, campsites[0].cid, stay(3, 5), false) }.isFailure)
        val saved = repository.book(opportunity, uid, campsites[0].cid, stay(3, 5), true)
        val retry = repository.book(opportunity, uid, campsites[0].cid, stay(3, 5), true)
        assertEquals(entryId, saved.id)
        assertEquals(saved.id, retry.id)
        assertEquals("BOOKED", db.collection("lottery_entries").document(entryId).get().await().getString("status"))
        assertEquals(1, db.collection("reservations").whereEqualTo("entrantUID", uid).get().await().size())
        assertEquals(saved.id, repository.load(lottery.id, uid).reservation?.id)
        assertEquals(listOf(stay(2, 3), stay(5, 12)), repository.availableDates(campsites[0], lottery))
        val trips = CompletableDeferred<OwnerReservations>()
        ReservationRepository(db).getEntrantReservations(uid) { ok, result, message ->
            if (ok && result != null) trips.complete(result) else trips.completeExceptionally(Exception(message))
        }
        assertEquals(saved.id, trips.await().active.single().id)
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
            runCatching { repository.book(opportunities[i], users[i], campsites[0].cid, stay(4, 7), true) }
        } }.awaitAll()
        assertEquals(1, outcomes.count { it.isSuccess })
        assertEquals(1, db.collection("reservations").whereEqualTo("campsiteID", campsites[0].cid).get().await().size())
        val loser = outcomes.indexOfFirst { it.isFailure }
        assertEquals(EntryStatus.SELECTED, repository.load(lottery.id, users[loser]).status)
        // Adjacent checkout/check-in remains valid after the losing entrant refreshes.
        assertNotNull(repository.book(opportunities[loser], users[loser], campsites[0].cid, stay(7, 9), true))
    } }

    @Test fun invalidRequestsAndDeclinedEntriesCannotCreateReservations() = runBlocking { withTimeout(45_000) {
        val db = database()
        val (lottery, campsites) = fixture(db)
        val uid = UUID.randomUUID().toString()
        val entryId = entry(db, lottery, uid)
        val repository = BookingRepository(db)
        val opportunity = repository.load(lottery.id, uid)
        assertTrue(runCatching { repository.book(opportunity, "someone-else", campsites[0].cid, stay(3, 5), true) }.isFailure)
        assertTrue(runCatching { repository.book(opportunity, uid, campsites[0].cid, stay(1, 5), true) }.isFailure)
        db.collection("campsites").document(campsites[0].cid).update("rulesAndPolicy", "New policy").await()
        assertTrue(runCatching { repository.book(opportunity, uid, campsites[0].cid, stay(3, 5), true) }.isFailure)
        repository.decline(entryId, uid)
        repository.decline(entryId, uid)
        assertTrue(repository.wonLotteries(uid).isEmpty())
        assertTrue(runCatching { repository.book(opportunity, uid, campsites[1].cid, stay(3, 5), true) }.isFailure)
        assertFalse(db.collection("reservations").document(entryId).get().await().exists())
        val waitingUid = UUID.randomUUID().toString()
        entry(db, lottery, waitingUid, "WAITING")
        assertTrue(runCatching { repository.load(lottery.id, waitingUid) }.isFailure)
        // Rules reject a direct write that bypasses the entry/version transaction.
        val forged = Reservation(campsites[0].cid, lottery.id, uid, campsites[0].ownerId, stay(3, 5))
        assertTrue(runCatching { db.collection("reservations").document(forged.id).set(forged.toMap()).await() }.isFailure)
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
        compose.runOnIdle { assertEquals(model.state.reservation?.id, handoff); assertNotNull(handoff) }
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
                fixture.second[0].cid, stay(3, 5), true)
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
            BookingContent(state, {}, {}, {}, {}, { _, _ -> }, {}, {}, { declines++ })
        }
        compose.onNodeWithText("Decline opportunity").performScrollTo().performClick()
        compose.onNodeWithText("Keep opportunity").performClick()
        compose.runOnIdle { assertEquals(0, declines) }
        compose.onNodeWithText("Decline opportunity").performClick()
        compose.onNodeWithText("Decline").performClick()
        compose.runOnIdle { assertEquals(1, declines) }
    }

}
