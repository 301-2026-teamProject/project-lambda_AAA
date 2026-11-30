package com.example.lambda_aaa.repository

import com.example.lambda_aaa.model.Campsite
import com.example.lambda_aaa.model.DateRange
import com.example.lambda_aaa.model.Lottery
import com.example.lambda_aaa.model.OwnerReservations
import com.example.lambda_aaa.model.Reservation
import com.example.lambda_aaa.model.ReservationRepository
import com.example.lambda_aaa.model.ReservationStatus
import com.google.android.gms.tasks.OnFailureListener
import com.google.android.gms.tasks.OnSuccessListener
import com.google.android.gms.tasks.Task
import com.google.firebase.firestore.CollectionReference
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.QuerySnapshot
import com.google.firebase.firestore.Transaction
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/**
 * Unit tests for ReservationRepository using a fake Firestore (MockK).
 *
 * No network or security rules are involved. Each test decides what the fake
 * database "returns", then checks that the repository asked for the right data
 * and turned the answer into the right result.
 */
class ReservationRepositoryTest {

    // ---------- fake Firestore ----------

    private val db = mockk<FirebaseFirestore>()
    private val collection = mockk<CollectionReference>()
    private val query = mockk<Query>()
    private val document = mockk<DocumentReference>()

    init {
        // Must be set up before the repository is created, since it calls
        // db.collection("reservations") when it's constructed
        every { db.collection("reservations") } returns collection
        every { collection.whereEqualTo(any<String>(), any()) } returns query
        every { query.whereEqualTo(any<String>(), any()) } returns query
        every { collection.document(any()) } returns document
    }

    private val repo = ReservationRepository(db)

    // ---------- fake results ----------

    /** A Task that immediately reports success with [result]. */
    private fun <T> successTask(result: T): Task<T> {
        val task = mockk<Task<T>>()
        every { task.addOnSuccessListener(any<OnSuccessListener<T>>()) } answers {
            firstArg<OnSuccessListener<T>>().onSuccess(result)
            task
        }
        every { task.addOnFailureListener(any<OnFailureListener>()) } returns task
        return task
    }

    /** A Task that immediately reports failure with [message]. */
    private fun <T> failureTask(message: String): Task<T> {
        val task = mockk<Task<T>>()
        every { task.addOnSuccessListener(any<OnSuccessListener<T>>()) } returns task
        every { task.addOnFailureListener(any<OnFailureListener>()) } answers {
            firstArg<OnFailureListener>().onFailure(Exception(message))
            task
        }
        return task
    }

    private fun docFor(id: String, fields: Map<String, Any?>): DocumentSnapshot =
        mockk {
            every { this@mockk.id } returns id
            every { data } returns fields
        }

    private fun snapshotOf(vararg docs: DocumentSnapshot): QuerySnapshot =
        mockk { every { documents } returns docs.toList() }

    /** Makes every query (filtered or whole collection) return these reservations. */
    private fun queryReturns(vararg list: Reservation) {
        val snapshot = snapshotOf(*list.map { docFor(it.id, it.toMap()) }.toTypedArray())
        every { query.get() } returns successTask(snapshot)
        every { collection.get() } returns successTask(snapshot)
    }

    private fun queryReturnsDocs(vararg docs: DocumentSnapshot) {
        val snapshot = snapshotOf(*docs)
        every { query.get() } returns successTask(snapshot)
        every { collection.get() } returns successTask(snapshot)
    }

    private fun queryFails(message: String) {
        every { query.get() } returns failureTask(message)
        every { collection.get() } returns failureTask(message)
    }

    private fun transactionSucceeds(existing: Reservation = res("r1", 5, 7)): Transaction {
        val transaction = mockk<Transaction>(relaxed = true)
        val snapshot = docFor(existing.id, existing.toMap())
        every { snapshot.exists() } returns true
        every { transaction.get(document) } returns snapshot
        every { db.runTransaction(any<Transaction.Function<Unit>>()) } answers {
            firstArg<Transaction.Function<Unit>>().apply(transaction)
            successTask(Unit)
        }
        return transaction
    }

    private fun transactionFails(message: String) {
        every { db.runTransaction(any<Transaction.Function<Unit>>()) } returns failureTask(message)
    }

    // ---------- test data ----------

    private val today = LocalDate.now()

    private fun res(
        id: String,
        startOffset: Long,
        endOffset: Long,
        status: ReservationStatus = ReservationStatus.ACTIVE,
        entrant: String = "entrant1",
        campsite: String = "c1"
    ) = Reservation(
        campsiteId = campsite,
        lotteryId = "l1",
        entrantUid = entrant,
        ownerId = "owner1",
        period = DateRange(today.plusDays(startOffset), today.plusDays(endOffset)),
        status = status,
        id = id
    )

    // ---------- small helpers to capture callback results ----------

    private fun bookedDates(campsiteId: String = "c1"): Triple<Boolean, List<DateRange>, String?> {
        var result: Triple<Boolean, List<DateRange>, String?>? = null
        repo.getBookedDates(campsiteId) { ok, dates, message -> result = Triple(ok, dates, message) }
        return result!!
    }

    private fun ownerReservations(): Triple<Boolean, OwnerReservations?, String?> {
        var result: Triple<Boolean, OwnerReservations?, String?>? = null
        repo.getOwnerReservations("owner1") { ok, grouped, message -> result = Triple(ok, grouped, message) }
        return result!!
    }

    private fun campsiteReservations(): Triple<Boolean, OwnerReservations?, String?> {
        var result: Triple<Boolean, OwnerReservations?, String?>? = null
        repo.getCampsiteReservations("owner1", "c1") { ok, grouped, message ->
            result = Triple(ok, grouped, message)
        }
        return result!!
    }

    private fun entrantReservations(entrant: String = "entrant1"): Triple<Boolean, OwnerReservations?, String?> {
        var result: Triple<Boolean, OwnerReservations?, String?>? = null
        repo.getEntrantReservations(entrant) { ok, grouped, message -> result = Triple(ok, grouped, message) }
        return result!!
    }

    private fun OwnerReservations.ids() = all.map { it.id }.toSet()

    // ---------- getBookedDates ----------

    @Test
    fun getBookedDates_filtersByCampsiteAndActiveStatus() {
        queryReturns()

        bookedDates("c1")

        verify { collection.whereEqualTo("campsiteID", "c1") }
        verify { query.whereEqualTo("status", "ACTIVE") }
    }

    @Test
    fun getBookedDates_returnsEachReservationsPeriod() {
        val first = res("a", 1, 3)
        val second = res("b", 5, 8)
        queryReturns(first, second)

        val (ok, dates, message) = bookedDates()

        assertTrue(ok)
        assertNull(message)
        assertEquals(listOf(first.period, second.period), dates)
    }

    @Test
    fun getBookedDates_noReservations_isEmpty() {
        queryReturns()

        val (ok, dates, _) = bookedDates()

        assertTrue(ok)
        assertTrue(dates.isEmpty())
    }

    @Test
    fun getBookedDates_skipsMalformedDocuments() {
        val good = res("good", 1, 3)
        queryReturnsDocs(
            docFor(good.id, good.toMap()),
            docFor("bad", mapOf("start" to "not-a-date", "end" to "also-not-a-date"))
        )

        val (ok, dates, _) = bookedDates()

        assertTrue(ok)
        assertEquals(listOf(good.period), dates)
    }

    @Test
    fun getBookedDates_failure_reportsError() {
        queryFails("PERMISSION_DENIED")

        val (ok, dates, message) = bookedDates()

        assertFalse(ok)
        assertTrue(dates.isEmpty())
        assertEquals("PERMISSION_DENIED", message)
    }

    // ---------- getOwnerReservations ----------

    @Test
    fun getOwnerReservations_filtersByOwner() {
        queryReturns()

        ownerReservations()

        verify { collection.whereEqualTo("ownerID", "owner1") }
    }

    @Test
    fun getOwnerReservations_groupsByStatus() {
        queryReturns(
            res("upcoming", 5, 7),
            res("past", -10, -5),
            res("cancelled", 5, 7, ReservationStatus.CANCELLED),
            res("rejected", 8, 9, ReservationStatus.REJECTED)
        )

        val (ok, grouped, _) = ownerReservations()

        assertTrue(ok)
        assertEquals(listOf("upcoming"), grouped!!.active.map { it.id })
        assertEquals(listOf("past"), grouped.past.map { it.id })
        assertEquals(listOf("cancelled"), grouped.cancelled.map { it.id })
        assertEquals(listOf("rejected"), grouped.rejected.map { it.id })
    }

    @Test
    fun getOwnerReservations_failure_reportsError() {
        queryFails("offline")

        val (ok, grouped, message) = ownerReservations()

        assertFalse(ok)
        assertNull(grouped)
        assertEquals("offline", message)
    }

    // ---------- getCampsiteReservations ----------

    @Test
    fun getCampsiteReservations_filtersByOwnerAndCampsite() {
        queryReturns()

        campsiteReservations()

        verify { collection.whereEqualTo("ownerID", "owner1") }
        verify { query.whereEqualTo("campsiteID", "c1") }
    }

    @Test
    fun getCampsiteReservations_returnsEveryStatus() {
        queryReturns(
            res("active", 1, 3),
            res("cancelled", 5, 7, ReservationStatus.CANCELLED),
            res("rejected", 8, 9, ReservationStatus.REJECTED)
        )

        val (ok, grouped, _) = campsiteReservations()

        assertTrue(ok)
        assertEquals(setOf("active", "cancelled", "rejected"), grouped!!.ids())
    }

    @Test
    fun getCampsiteReservations_failure_reportsError() {
        queryFails("offline")

        val (ok, grouped, message) = campsiteReservations()

        assertFalse(ok)
        assertNull(grouped)
        assertEquals("offline", message)
    }

    // ---------- getEntrantReservations ----------

    @Test
    fun getEntrantReservations_returnsOnlyThatEntrant_whenTheyHaveReservations() {
        // Firestore returns only documents matching the whereEqualTo query.
        queryReturns(res("mine", 1, 3, entrant = "entrant1"))

        val (ok, grouped, _) = entrantReservations("entrant1")

        assertTrue(ok)
        assertEquals(setOf("mine"), grouped!!.ids())
        verify { collection.whereEqualTo("entrantUID", "entrant1") }
    }

    @Test
    fun getEntrantReservations_usesExactEntrantId() {
        queryReturns()

        val (_, grouped, _) = entrantReservations("  entrant1  ")

        assertTrue(grouped!!.all.isEmpty())
        verify { collection.whereEqualTo("entrantUID", "  entrant1  ") }
    }

    @Test
    fun getEntrantReservations_noMatches_returnsEmpty() {
        queryReturns()

        val (_, grouped, _) = entrantReservations("entrant1")

        assertTrue(grouped!!.all.isEmpty())
    }

    @Test
    fun getEntrantReservations_failure_reportsError() {
        queryFails("offline")

        val (ok, grouped, message) = entrantReservations()

        assertFalse(ok)
        assertNull(grouped)
        assertEquals("offline", message)
    }

    // ---------- getAvailableDates ----------

    private fun availableDates(campsite: Campsite, lottery: Lottery): Triple<Boolean, List<DateRange>, String?> {
        var result: Triple<Boolean, List<DateRange>, String?>? = null
        repo.getAvailableDates(campsite, lottery) { ok, dates, message -> result = Triple(ok, dates, message) }
        return result!!
    }

    private val bookingPeriod = DateRange(today.plusDays(10), today.plusDays(20))

    @Test
    fun getAvailableDates_campsiteNotInLottery_failsWithoutQuerying() {
        val (ok, dates, message) = availableDates(
            Campsite(cid = "c1", name = "Pine Ridge"),
            Lottery(campsiteIDs = listOf("c2"), name = "Test", bookingPeriod = bookingPeriod, numWinners = 1)
        )

        assertFalse(ok)
        assertTrue(dates.isEmpty())
        assertEquals("This campsite is not part of the lottery.", message)
        verify(exactly = 0) { query.get() }
    }

    @Test
    fun getAvailableDates_blankCampsiteId_fails() {
        val (ok, _, message) = availableDates(
            Campsite(cid = "", name = "Pine Ridge"),
            Lottery(campsiteIDs = listOf(""), name = "Test", bookingPeriod = bookingPeriod, numWinners = 1)
        )

        assertFalse(ok)
        assertEquals("This campsite is not part of the lottery.", message)
    }

    @Test
    fun getAvailableDates_noBookingPeriod_failsWithoutQuerying() {
        val (ok, dates, message) = availableDates(
            Campsite(cid = "c1", name = "Pine Ridge"),
            Lottery(campsiteIDs = listOf("c1"), name = "Test", bookingPeriod = null, numWinners = 1)
        )

        assertFalse(ok)
        assertTrue(dates.isEmpty())
        assertEquals("The lottery has no booking period.", message)
        verify(exactly = 0) { query.get() }
    }

    @Test
    fun getAvailableDates_valid_looksUpThatCampsitesBookings() {
        queryReturns(res("booked", 12, 14))

        val (ok, _, message) = availableDates(
            Campsite(cid = "c1", name = "Pine Ridge", availablePeriod = DateRange(today, today.plusDays(60))),
            Lottery(campsiteIDs = listOf("c1"), name = "Test", bookingPeriod = bookingPeriod, numWinners = 1)
        )

        assertTrue("getAvailableDates failed: $message", ok)
        verify { collection.whereEqualTo("campsiteID", "c1") }
    }

    @Test
    fun getAvailableDates_lookupFails_reportsError() {
        queryFails("offline")

        val (ok, dates, message) = availableDates(
            Campsite(cid = "c1", name = "Pine Ridge"),
            Lottery(campsiteIDs = listOf("c1"), name = "Test", bookingPeriod = bookingPeriod, numWinners = 1)
        )

        assertFalse(ok)
        assertTrue(dates.isEmpty())
        assertEquals("offline", message)
    }

    // ---------- reject / cancel ----------

    @Test
    fun reject_updatesStatusToRejected_onThatDocument() {
        val transaction = transactionSucceeds()
        var ok = false

        repo.reject("r1") { success, _ -> ok = success }

        assertTrue(ok)
        verify { collection.document("r1") }
        verify { transaction.update(document, "status", "REJECTED", *anyVararg()) }
    }

    @Test
    fun cancel_updatesStatusToCancelled_onThatDocument() {
        val transaction = transactionSucceeds()
        var ok = false

        repo.cancel("r1") { success, _ -> ok = success }

        assertTrue(ok)
        verify { collection.document("r1") }
        verify { transaction.update(document, "status", "CANCELLED", *anyVararg()) }
    }

    @Test
    fun reject_failure_reportsError() {
        transactionFails("NOT_FOUND")
        var ok = true
        var message: String? = null

        repo.reject("missing") { success, error ->
            ok = success
            message = error
        }

        assertFalse(ok)
        assertEquals("NOT_FOUND", message)
    }

    @Test
    fun cancel_failure_reportsError() {
        transactionFails("offline")
        var ok = true
        var message: String? = null

        repo.cancel("r1") { success, error ->
            ok = success
            message = error
        }

        assertFalse(ok)
        assertEquals("offline", message)
    }
}
