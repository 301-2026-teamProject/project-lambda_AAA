package com.example.lambda_aaa

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.platform.app.InstrumentationRegistry
import com.example.lambda_aaa.controller.CampsiteDetailController
import com.example.lambda_aaa.model.Campsite
import com.example.lambda_aaa.model.CampsiteRepository
import com.example.lambda_aaa.model.DateRange
import com.example.lambda_aaa.model.Lottery
import com.example.lambda_aaa.model.UserRepository
import com.example.lambda_aaa.model.UserProfile
import com.example.lambda_aaa.model.Role
import com.example.lambda_aaa.model.LotteryRepository
import com.example.lambda_aaa.model.detail.FirestoreCampsiteDetailDataSource
import com.example.lambda_aaa.ui.theme.CampsiteReservationTheme
import com.example.lambda_aaa.view.CampsiteDetailView
import com.google.android.gms.tasks.Tasks
import com.google.android.gms.tasks.TaskCompletionSource
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreSettings
import com.google.firebase.firestore.Source
import org.junit.*
import org.junit.Assert.*
import java.time.LocalDate
import java.util.UUID
import java.util.concurrent.TimeUnit

/** Real UI/controller/repository flow against a demo-project emulator, never production. */
class CampsiteJoinFlowTest {
    @get:Rule val compose = createComposeRule()
    private lateinit var db: FirebaseFirestore
    private lateinit var campsites: CampsiteRepository
    private lateinit var source: FirestoreCampsiteDetailDataSource
    private val prefix = "details-test-${UUID.randomUUID()}"
    private val campsiteId = "$prefix-campsite"
    private val lotteryId = "$prefix-lottery"
    private val userId = "$prefix-user"
    private val deviceId = "$prefix-device"
    private val today = LocalDate.now()
    private val extraUserIds = mutableListOf<String>()

    @Before fun prepare() {
        Assume.assumeTrue("Requires local Firestore emulator", InstrumentationRegistry.getArguments()
            .getString("firestoreEmulator") == "true")
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        FirebaseApp.getApps(context).find { it.name == FirebaseApp.DEFAULT_APP_NAME }?.delete()
        FirebaseApp.initializeApp(context, FirebaseOptions.Builder()
            .setProjectId("demo-lambda-details")
            .setApplicationId("1:1234567890:android:${UUID.randomUUID().toString().replace("-", "")}")
            .setApiKey("demo-api-key").build())
        db = FirebaseFirestore.getInstance()
        db.useEmulator("127.0.0.1", 8085)
        db.firestoreSettings = FirebaseFirestoreSettings.Builder().setPersistenceEnabled(false).build()
        assertEquals("demo-lambda-details", db.app.options.projectId)
        val campsite = Campsite(cid = campsiteId, name = "Integration Pine Ridge", address = "Jasper",
            maxOccupancy = 8, description = "Forest campsite", rulesAndPolicy = "Quiet after 10 PM",
            cancellationPolicy = "48 hours")
        val lottery = Lottery(listOf(campsite.cid), name = "testing",
            bookingPeriod = DateRange(today.plusDays(10), today.plusDays(12)),
            registrationPeriod = DateRange(today.minusDays(1), today.plusDays(1)), numWinners = 2, waitlistCapacity = 30, id = lotteryId)
        Tasks.await(db.collection("campsites").document(campsiteId).set(campsite), 20, TimeUnit.SECONDS)
        Tasks.await(db.collection("lotteries").document(lotteryId).set(lottery.toMap()), 20, TimeUnit.SECONDS)
        Tasks.await(db.collection("users").document(userId).set(mapOf("deviceId" to deviceId)), 20, TimeUnit.SECONDS)
        campsites = CampsiteRepository()
        source = FirestoreCampsiteDetailDataSource(campsites, db, installationId = { Tasks.forResult(deviceId) })
    }

    @After fun cleanup() {
        if (!::db.isInitialized) return
        if (::campsites.isInitialized) campsites.close()
        val entries = Tasks.await(db.collection("lottery_entries").whereEqualTo("lotteryId", lotteryId)
            .get(Source.SERVER), 20, TimeUnit.SECONDS)
        val batch = db.batch()
        entries.documents.forEach { batch.delete(it.reference) }
        batch.delete(db.collection("campsites").document(campsiteId))
        batch.delete(db.collection("lotteries").document(lotteryId))
        batch.delete(db.collection("users").document(userId))
        extraUserIds.forEach { batch.delete(db.collection("users").document(it)) }
        Tasks.await(batch.commit(), 20, TimeUnit.SECONDS)
        Tasks.await(db.terminate(), 20, TimeUnit.SECONDS)
        db.app.delete()
    }

    @Test fun detailLoadsJoinsPersistsAndReloadsMembership() {
        val controller = CampsiteDetailController(campsiteId, source)
        var back = false
        compose.setContent {
            CampsiteReservationTheme { CampsiteDetailView(controller, onBack = { back = true }, onRate = {}, onClickAdminRating = {}) }
        }
        compose.waitUntil(20_000) {
            controller.joinStates[lotteryId]?.phase == com.example.lambda_aaa.controller.LotteryJoinPhase.READY
        }
        compose.onNodeWithText("Integration Pine Ridge").assertIsDisplayed()
        compose.onNodeWithText("Booking: ${today.plusDays(10)} – ${today.plusDays(12)}")
            .performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Join lottery").performScrollTo().assertIsEnabled().performClick()
        compose.waitUntil(20_000) {
            controller.joinStates[lotteryId]?.phase == com.example.lambda_aaa.controller.LotteryJoinPhase.JOINED
        }
        compose.onNodeWithText("Leave waiting list").assertIsEnabled()
        val saved = Tasks.await(db.collection("lottery_entries").whereEqualTo("lotteryId", lotteryId)
            .get(Source.SERVER), 20, TimeUnit.SECONDS)
        assertFalse(saved.metadata.isFromCache)
        assertEquals(1, saved.size())
        assertEquals(userId, saved.documents.single().getString("userId"))
        assertEquals("WAITING", saved.documents.single().getString("status"))
        val reloaded = CampsiteDetailController(campsiteId, source)
        compose.runOnIdle { reloaded.fetchCampsiteAndLottery(); reloaded.identifyEntrant() }
        compose.waitUntil(20_000) {
            reloaded.joinStates[lotteryId]?.phase == com.example.lambda_aaa.controller.LotteryJoinPhase.JOINED
        }
        compose.onNodeWithText("Leave waiting list").performScrollTo().performClick()
        compose.waitUntil(20_000) {
            controller.joinStates[lotteryId]?.phase == com.example.lambda_aaa.controller.LotteryJoinPhase.READY
        }
        val withdrawn = Tasks.await(db.collection("lottery_entries").whereEqualTo("lotteryId", lotteryId)
            .get(Source.SERVER), 20, TimeUnit.SECONDS)
        assertEquals("WITHDRAWN", withdrawn.documents.single().getString("status"))
        compose.onNodeWithText("Join lottery").performScrollTo().performClick()
        compose.waitUntil(20_000) {
            controller.joinStates[lotteryId]?.phase == com.example.lambda_aaa.controller.LotteryJoinPhase.JOINED
        }
        compose.onNodeWithContentDescription("Back").performClick()
        compose.runOnIdle { assertTrue(back) }
    }

    @Test fun closedLotteryCannotBeJoined() {
        Tasks.await(db.collection("lotteries").document(lotteryId).update(mapOf(
            "registrationPeriodStart" to today.minusDays(5).toString(),
            "registrationPeriodEnd" to today.minusDays(1).toString())), 20, TimeUnit.SECONDS)
        val controller = CampsiteDetailController(campsiteId, source)
        compose.setContent {
            CampsiteReservationTheme { CampsiteDetailView(controller, onBack = {}, onRate = {}, onClickAdminRating = {}) }
        }
        compose.waitUntil(20_000) {
            controller.joinStates[lotteryId]?.phase == com.example.lambda_aaa.controller.LotteryJoinPhase.CLOSED
        }
        compose.onNodeWithText("Registration is closed").performScrollTo().assertIsNotEnabled()
        val entries = Tasks.await(db.collection("lottery_entries").whereEqualTo("lotteryId", lotteryId)
            .get(Source.SERVER), 20, TimeUnit.SECONDS)
        assertTrue(entries.isEmpty)
    }
    @Test fun campsiteRepositoryRoundTripsNewFieldsAndAttachedLottery() {
        val original = Campsite(cid = campsiteId, ownerId = userId, name = "Availability test",
            pricePerNight = 65.0, availablePeriod = DateRange(today.plusDays(10), today.plusDays(20)))
        original.lottery = Lottery(listOf(original.cid), name="testing", bookingPeriod = DateRange(today.plusDays(10), today.plusDays(12)),
            registrationPeriod = DateRange(today.minusDays(1), today.plusDays(1)), numWinners = 2, waitlistCapacity = 30, id = lotteryId)
        writeCampsite { campsites.addCampsite(original, it) }
        val stored = Tasks.await(db.collection("campsites").document(campsiteId).get(Source.SERVER), 20, TimeUnit.SECONDS)
        assertFalse(stored.metadata.isFromCache)
        assertEquals(today.plusDays(10).toString(), stored.getString("availablePeriod.start"))
        assertEquals(lotteryId, stored.getString("lottery.id"))
        assertNull(stored.get("lottery.campsite"))
        assertNotNull(stored.getTimestamp("creationDate"))
        val loaded = readCampsite()
        assertEquals(original.availablePeriod, loaded.availablePeriod)
        assertEquals(65.0, loaded.pricePerNight, 0.0)
        assertEquals(lotteryId, loaded.lottery!!.id)
        assertEquals(listOf(loaded.cid), loaded.lottery!!.campsiteIDs)
        assertEquals(original.lottery!!.bookingPeriod, loaded.lottery!!.bookingPeriod)
        loaded.availablePeriod = DateRange(today.plusDays(11), today.plusDays(21))
        loaded.pricePerNight = 70.0
        writeCampsite { campsites.updateCampsite(loaded, it) }
        val reloaded = readCampsite()
        assertEquals(loaded.availablePeriod, reloaded.availablePeriod)
        assertEquals(70.0, reloaded.pricePerNight, 0.0)
        assertEquals(stored.getTimestamp("creationDate"), reloaded.creationDate)
        assertNotNull(reloaded.lastUpdatedDate)
        val all = TaskCompletionSource<List<Campsite>>()
        campsites.getAllCampsites { success, result, message ->
            if (success) all.setResult(result) else all.setException(IllegalStateException(message))
        }
        assertTrue(Tasks.await(all.task, 20, TimeUnit.SECONDS).any { it.cid == campsiteId })
        val owned = TaskCompletionSource<List<Campsite>>()
        campsites.getOwnerCampsites(userId) { success, result, message ->
            if (success) owned.setResult(result) else owned.setException(IllegalStateException(message))
        }
        assertEquals(campsiteId, Tasks.await(owned.task, 20, TimeUnit.SECONDS).single().cid)
        compose.waitUntil(20_000) { campsites.campsiteList.any { it.cid == campsiteId && it.pricePerNight == 70.0 } }
        writeCampsite { campsites.deleteCampsite(reloaded, it) }
        assertFalse(Tasks.await(db.collection("campsites").document(campsiteId).get(Source.SERVER), 20, TimeUnit.SECONDS).exists())
    }

    @Test fun capacityBlocksNewAndWithdrawnEntries() {
        Tasks.await(db.collection("lotteries").document(lotteryId).update("waitlistCapacity", 1), 20, TimeUnit.SECONDS)
        val occupied = db.collection("lottery_entries").document("$prefix-occupied")
        Tasks.await(occupied.set(mapOf("lotteryId" to lotteryId, "userId" to "other", "status" to "WAITING")), 20, TimeUnit.SECONDS)
        fun joinResult(): Pair<Boolean, String?> {
            val result = TaskCompletionSource<Pair<Boolean, String?>>()
            source.join(lotteryId, userId) { success, message -> result.setResult(success to message) }
            return Tasks.await(result.task, 20, TimeUnit.SECONDS)
        }
        assertEquals(false to "Full.", joinResult())
        val withdrawn = db.collection("lottery_entries").document("$prefix-withdrawn")
        Tasks.await(withdrawn.set(mapOf("lotteryId" to lotteryId, "userId" to userId, "status" to "WITHDRAWN")), 20, TimeUnit.SECONDS)
        assertEquals(false to "Full.", joinResult())
        assertEquals("WITHDRAWN", Tasks.await(withdrawn.get(Source.SERVER), 20, TimeUnit.SECONDS).getString("status"))
        Tasks.await(occupied.delete(), 20, TimeUnit.SECONDS)
        assertTrue(joinResult().first)
        assertEquals("WAITING", Tasks.await(withdrawn.get(Source.SERVER), 20, TimeUnit.SECONDS).getString("status"))
    }

    @Test fun selectedEntryCannotBeResetByJoinOrLeave() {
        val doc = db.collection("lottery_entries").document("$prefix-selected")
        Tasks.await(doc.set(mapOf("lotteryId" to lotteryId, "userId" to userId, "status" to "SELECTED")), 20, TimeUnit.SECONDS)
        val join = TaskCompletionSource<Boolean>()
        source.join(lotteryId, userId) { success, _ -> join.setResult(success) }
        assertFalse(Tasks.await(join.task, 20, TimeUnit.SECONDS))
        val leave = TaskCompletionSource<Boolean>()
        source.leave(lotteryId, userId) { success, _ -> leave.setResult(success) }
        assertFalse(Tasks.await(leave.task, 20, TimeUnit.SECONDS))
        assertEquals("SELECTED", Tasks.await(doc.get(Source.SERVER), 20, TimeUnit.SECONDS).getString("status"))
    }

    @Test fun lotteryRepositoryCreateUpdateAndReadUseSameSchema() {
        val repo = LotteryRepository()
        try {
            val lottery = Lottery(listOf(campsiteId), "Repository lottery", bookingPeriod = DateRange(today.plusDays(10), today.plusDays(12)),
                registrationPeriod = DateRange(today.minusDays(1), today.plusDays(1)), numWinners = 2, waitlistCapacity = 5, id = lotteryId)
            writeCampsite { repo.create(lottery, it) }
            lottery.waitlistCapacity = 7
            lottery.bookingPeriod = DateRange(today.plusDays(11), today.plusDays(13))
            writeCampsite { repo.updateLottery(lottery, lottery.id, it) }
            val read = TaskCompletionSource<Lottery>()
            repo.getLottery(lotteryId) { success, loaded, message ->
                if (success && loaded != null) read.setResult(loaded)
                else read.setException(IllegalStateException(message))
            }
            val loaded = Tasks.await(read.task, 20, TimeUnit.SECONDS)
            assertEquals(lotteryId, loaded.id)
            assertEquals(listOf(campsiteId), loaded.campsiteIDs)
            assertEquals(lottery.bookingPeriod, loaded.bookingPeriod)
            assertEquals(7, loaded.waitlistCapacity)
            val all = TaskCompletionSource<List<Lottery>>()
            repo.getAllLotteries { success, values, message ->
                if (success) all.setResult(values) else all.setException(IllegalStateException(message))
            }
            assertEquals(lotteryId, Tasks.await(all.task, 20, TimeUnit.SECONDS).single().id)
            val saved = Tasks.await(db.collection("lotteries").document(lotteryId).get(Source.SERVER), 20, TimeUnit.SECONDS)
            assertEquals(today.plusDays(11).toString(), saved.getString("bookingPeriodStart"))
            assertNull(saved.get("bookingPeriod"))
        } finally { repo.close() }
    }

    @Test fun identityUsesDeviceIdEvenWhenLegacyFieldPointsToAnotherUser() {
        addOtherUser(mapOf("deviceId" to "another-device", "userDeviceID" to deviceId))
        val startupProfile = Tasks.await(UserRepository(db, observeProfiles = false)
            .getOrCreate(deviceId, UserProfile(uid = "placeholder")), 20, TimeUnit.SECONDS)
        val resolved = identify(source)
        assertTrue(resolved.first)
        assertEquals(userId, startupProfile.uid)
        assertEquals(startupProfile.uid, resolved.second)
        writeCampsite { source.join(lotteryId, requireNotNull(resolved.second), it) }
        val entries = Tasks.await(db.collection("lottery_entries").whereEqualTo("lotteryId", lotteryId)
            .get(Source.SERVER), 20, TimeUnit.SECONDS)
        assertEquals(startupProfile.uid, entries.documents.single().getString("userId"))
    }

    @Test fun missingProfileDoesNotFallBackToAnotherUser() {
        val missing = FirestoreCampsiteDetailDataSource(campsites, db,
            installationId = { Tasks.forResult("$deviceId-missing") })
        val result = identify(missing)
        assertFalse(result.first)
        assertNull(result.second)
        assertNotNull(result.third)
    }

    @Test fun duplicateProfilesAreRejected() {
        addOtherUser(mapOf("deviceId" to deviceId))
        val result = identify(source)
        assertFalse(result.first)
        assertNull(result.second)
        assertNotNull(result.third)
    }

    @Test fun blankOrFailedInstallationCannotChooseAProfile() {
        addOtherUser(mapOf("deviceId" to ""))
        val blank = FirestoreCampsiteDetailDataSource(campsites, db,
            installationId = { Tasks.forResult("") })
        assertFalse(identify(blank).first)
        val failed = FirestoreCampsiteDetailDataSource(campsites, db,
            installationId = { Tasks.forException(IllegalStateException("Installation unavailable")) })
        assertFalse(identify(failed).first)
    }

    @Test fun firstLaunchUsesSavedDocumentIdAndReusesProfileOnNextLookup() {
        val newDevice = "$deviceId-new"
        val repo = UserRepository(db, observeProfiles = false)
        val initial = UserProfile(uid = "placeholder-uid", name = "New entrant",
            roles = arrayListOf(Role.ENTRANT), notificationsEnabled = true)
        val created = Tasks.await(repo.getOrCreate(newDevice, initial), 20, TimeUnit.SECONDS)
        extraUserIds.add(created.uid)
        assertNotEquals(initial.uid, created.uid)
        assertEquals(newDevice, created.deviceId)
        val stored = Tasks.await(db.collection("users").document(created.uid).get(Source.SERVER), 20, TimeUnit.SECONDS)
        assertTrue(stored.exists())
        assertEquals(newDevice, stored.getString("deviceId"))
        assertFalse(stored.contains("uid"))
        assertNotNull(stored.getTimestamp("creationDate"))
        val reloaded = Tasks.await(repo.getOrCreate(newDevice, initial), 20, TimeUnit.SECONDS)
        assertEquals(created.uid, reloaded.uid)
        assertEquals(initial.name, reloaded.name)
        assertEquals(initial.roles, reloaded.roles)
        assertTrue(reloaded.notificationsEnabled)
        val profiles = Tasks.await(db.collection("users").whereEqualTo("deviceId", newDevice)
            .get(Source.SERVER), 20, TimeUnit.SECONDS)
        assertEquals(1, profiles.size())
        val newSource = FirestoreCampsiteDetailDataSource(campsites, db,
            installationId = { Tasks.forResult(newDevice) })
        assertEquals(created.uid, identify(newSource).second)
    }

    @Test fun startupRejectsDuplicateProfilesWithoutCreatingAnother() {
        addOtherUser(mapOf("deviceId" to deviceId))
        val task = UserRepository(db, observeProfiles = false).getOrCreate(deviceId, UserProfile(uid = "placeholder"))
        try {
            Tasks.await(task, 20, TimeUnit.SECONDS)
            fail("Duplicate profiles must not be selected or replaced")
        } catch (_: java.util.concurrent.ExecutionException) {
            assertFalse(task.isSuccessful)
        }
        val profiles = Tasks.await(db.collection("users").whereEqualTo("deviceId", deviceId)
            .get(Source.SERVER), 20, TimeUnit.SECONDS)
        assertEquals(2, profiles.size())
    }

    private fun addOtherUser(fields: Map<String, Any?>) {
        val ref = db.collection("users").document()
        extraUserIds.add(ref.id)
        Tasks.await(ref.set(fields), 20, TimeUnit.SECONDS)
    }

    private fun identify(data: FirestoreCampsiteDetailDataSource): Triple<Boolean, String?, String?> {
        val completion = TaskCompletionSource<Triple<Boolean, String?, String?>>()
        data.getEntrantId { success, uid, message -> completion.setResult(Triple(success, uid, message)) }
        return Tasks.await(completion.task, 20, TimeUnit.SECONDS)
    }

    private fun writeCampsite(operation: ((Boolean, String?) -> Unit) -> Unit) {
        val completion = TaskCompletionSource<Boolean>()
        operation { success, message ->
            if (success) completion.setResult(true) else completion.setException(IllegalStateException(message))
        }
        Tasks.await(completion.task, 20, TimeUnit.SECONDS)
    }

    private fun readCampsite(): Campsite {
        val completion = TaskCompletionSource<Campsite>()
        campsites.getCampsite(campsiteId) { success, campsite, message ->
            if (success && campsite != null) completion.setResult(campsite)
            else completion.setException(IllegalStateException(message ?: "Campsite missing"))
        }
        return Tasks.await(completion.task, 20, TimeUnit.SECONDS)
    }

}
