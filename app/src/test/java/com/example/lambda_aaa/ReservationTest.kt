package com.example.lambda_aaa.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class ReservationTest {

    // A fixed "today" so results never depend on when the tests run
    private val today = LocalDate.of(2027, 6, 15)

    private fun reservation(
        startOffset: Long,
        endOffset: Long,
        status: ReservationStatus = ReservationStatus.ACTIVE
    ) = Reservation(
        campsiteId = "c1",
        lotteryId = "l1",
        entrantUid = "e1",
        ownerId = "o1",
        period = DateRange(today.plusDays(startOffset), today.plusDays(endOffset)),
        status = status
    )

    private fun validFields(status: String = "ACTIVE"): Map<String, Any?> = mapOf(
        "campsiteID" to "c1",
        "lotteryID" to "l1",
        "entrantUID" to "e1",
        "ownerID" to "o1",
        "start" to "2027-06-20",
        "end" to "2027-06-23",
        "status" to status
    )

    // ---------- isPast ----------

    @Test
    fun isPast_activeAndEndedBeforeToday_isTrue() =
        assertTrue(reservation(-5, -1).isPast(today))

    @Test
    fun isPast_endsToday_isFalse() =
        assertFalse(reservation(-3, 0).isPast(today))

    @Test
    fun isPast_inFuture_isFalse() =
        assertFalse(reservation(1, 3).isPast(today))

    @Test
    fun isPast_cancelledInThePast_isFalse() =
        assertFalse(reservation(-5, -1, ReservationStatus.CANCELLED).isPast(today))

    @Test
    fun isPast_rejectedInThePast_isFalse() =
        assertFalse(reservation(-5, -1, ReservationStatus.REJECTED).isPast(today))

    // ---------- isActive ----------

    @Test
    fun isActive_upcoming_isTrue() =
        assertTrue(reservation(1, 3).isActive(today))

    @Test
    fun isActive_currentlyRunning_isTrue() =
        assertTrue(reservation(-1, 2).isActive(today))

    @Test
    fun isActive_endsToday_isTrue() =
        assertTrue(reservation(-3, 0).isActive(today))

    @Test
    fun isActive_past_isFalse() =
        assertFalse(reservation(-5, -1).isActive(today))

    @Test
    fun isActive_cancelled_isFalse() =
        assertFalse(reservation(1, 3, ReservationStatus.CANCELLED).isActive(today))

    @Test
    fun isActive_rejected_isFalse() =
        assertFalse(reservation(1, 3, ReservationStatus.REJECTED).isActive(today))

    // ---------- canBeRejected ----------

    @Test
    fun canBeRejected_startsTomorrow_isTrue() =
        assertTrue(reservation(1, 3).canBeRejected(today))

    @Test
    fun canBeRejected_startsToday_isFalse() =
        assertFalse(reservation(0, 3).canBeRejected(today))

    @Test
    fun canBeRejected_alreadyStarted_isFalse() =
        assertFalse(reservation(-1, 2).canBeRejected(today))

    @Test
    fun canBeRejected_past_isFalse() =
        assertFalse(reservation(-5, -1).canBeRejected(today))

    @Test
    fun canBeRejected_cancelled_isFalse() =
        assertFalse(reservation(1, 3, ReservationStatus.CANCELLED).canBeRejected(today))

    @Test
    fun canBeRejected_alreadyRejected_isFalse() =
        assertFalse(reservation(1, 3, ReservationStatus.REJECTED).canBeRejected(today))

    // ---------- Firestore conversion ----------

    @Test
    fun toMap_storesFirestoreFields() {
        val map = Reservation(
            campsiteId = "c1",
            lotteryId = "l1",
            entrantUid = "e1",
            ownerId = "o1",
            period = DateRange(LocalDate.of(2027, 6, 20), LocalDate.of(2027, 6, 23)),
            status = ReservationStatus.REJECTED,
            id = "r1"
        ).toMap()

        assertEquals("r1", map["id"])
        assertEquals("c1", map["campsiteID"])
        assertEquals("l1", map["lotteryID"])
        assertEquals("e1", map["entrantUID"])
        assertEquals("o1", map["ownerID"])
        assertEquals("2027-06-20", map["start"])
        assertEquals("2027-06-23", map["end"])
        assertEquals("REJECTED", map["status"])
    }

    @Test
    fun toMap_fromMap_roundTrip() {
        val original = reservation(5, 8, ReservationStatus.CANCELLED)
        val copy = Reservation.fromMap(original.id, original.toMap())

        assertEquals(original.id, copy.id)
        assertEquals(original.campsiteId, copy.campsiteId)
        assertEquals(original.lotteryId, copy.lotteryId)
        assertEquals(original.entrantUid, copy.entrantUid)
        assertEquals(original.ownerId, copy.ownerId)
        assertEquals(original.period, copy.period)
        assertEquals(original.status, copy.status)
    }

    @Test
    fun fromMap_usesDocumentIdNotMapId() {
        val reservation = Reservation.fromMap("doc-id", validFields() + ("id" to "other-id"))
        assertEquals("doc-id", reservation.id)
    }

    @Test
    fun fromMap_parsesEveryStatus() {
        ReservationStatus.entries.forEach { status ->
            assertEquals(status, Reservation.fromMap("r1", validFields(status.name)).status)
        }
    }

    @Test
    fun fromMap_unknownStatus_defaultsToActive() =
        assertEquals(
            ReservationStatus.ACTIVE,
            Reservation.fromMap("r1", validFields("SOMETHING_ELSE")).status
        )

    @Test
    fun fromMap_missingEntrant_givesEmptyId() =
        assertEquals("", Reservation.fromMap("r1", validFields() - "entrantUID").entrantUid)

    @Test
    fun fromMap_missingOwner_givesEmptyId() =
        assertEquals("", Reservation.fromMap("r1", validFields() - "ownerID").ownerId)

    @Test
    fun fromMap_invalidDate_throws() {
        assertThrows(RuntimeException::class.java) {
            Reservation.fromMap("r1", validFields() + ("start" to "not-a-date"))
        }
    }

    @Test
    fun fromMap_endBeforeStart_throws() {
        assertThrows(IllegalArgumentException::class.java) {
            Reservation.fromMap("r1", validFields() + ("start" to "2027-06-25"))
        }
    }
}