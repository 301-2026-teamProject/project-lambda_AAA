package com.example.lambda_aaa

import com.example.lambda_aaa.model.*
import com.google.firebase.Timestamp
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate

class BookingValidationTest {
    private fun period(start: Int, end: Int) = DateRange(LocalDate.of(2027, 5, start), LocalDate.of(2027, 5, end))
    private val available = listOf(period(1, 4), period(6, 10))

    @Test fun stayMustFitOneContinuousAvailableRange() {
        assertTrue(isReservable(period(1, 4), available))
        assertTrue(isReservable(period(7, 9), available))
        assertFalse(isReservable(period(2, 8), available))
        assertFalse(isReservable(period(4, 6), available))
        assertFalse(isReservable(period(9, 11), available))
        assertFalse(isReservable(period(1, 2), emptyList()))
    }

    @Test fun confirmRequiresRulesValidDatesAndFinishedLoading() {
        val ready = BookingUiState(loading = false, available = available,
            campsite = Campsite(cid = "camp", maxOccupancy = 4), guestCount = 2,
            period = period(1, 4), rulesAccepted = true)
        assertTrue(ready.canBook)
        assertFalse(ready.copy(rulesAccepted = false).canBook)
        assertFalse(ready.copy(period = period(2, 8)).canBook)
        assertFalse(ready.copy(period = null).canBook)
        assertFalse(ready.copy(datesLoading = true).canBook)
        assertFalse(ready.copy(saving = true).canBook)
        assertFalse(ready.copy(loading = true).canBook)
        assertFalse(ready.copy(declined = true).canBook)
        assertFalse(ready.copy(reservation = Reservation("camp", "lottery", "guest", "owner", period(1, 4))).canBook)
    }

    @Test fun confirmRequiresGuestCountWithinSelectedCampsiteCapacity() {
        val ready = BookingUiState(loading = false, available = available,
            campsite = Campsite(cid = "camp", maxOccupancy = 4),
            period = period(1, 4), rulesAccepted = true)
        for (count in listOf(1, 2, 4)) assertTrue(ready.copy(guestCount = count).canBook)
        for (count in listOf(-1, 0, 5)) assertFalse(ready.copy(guestCount = count).canBook)
        assertFalse(ready.copy(campsite = null).canBook)
        assertFalse(ready.copy(campsite = Campsite(maxOccupancy = 0)).canBook)
        assertFalse(ready.copy(guestCount = 4, campsite = Campsite(maxOccupancy = 2)).canBook)
    }

    @Test fun reservationHandoffPreservesGuestCountAndExistingFields() {
        val saved = Reservation("camp", "lottery", "guest", "owner", period(1, 4),
            id = "winning-entry", guestCount = 3, rulesAcceptedAt = Timestamp(1_800_000_000, 0))
        val fields = saved.toMap()
        assertEquals(setOf("id", "campsiteID", "lotteryID", "entrantUID", "ownerID", "start", "end", "status", "guestCount", "rulesAcceptedAt"), fields.keys)
        assertEquals("2027-05-01", fields["start"])
        assertEquals("2027-05-04", fields["end"])
        assertEquals(3, fields["guestCount"])
        // Firestore reads integer fields as Long, even when Kotlin saved an Int.
        val restored = Reservation.fromMap(saved.id, fields + ("guestCount" to 3L))
        assertEquals(3, restored.guestCount)
        assertEquals(saved.rulesAcceptedAt, restored.rulesAcceptedAt)
        assertEquals(saved.toMap(), restored.toMap())
    }

    @Test fun oldReservationsWithoutGuestCountStillLoad() {
        val saved = Reservation("camp", "lottery", "guest", "owner", period(1, 4), id = "old-entry")
        val legacyFields = saved.toMap() - "guestCount" - "rulesAcceptedAt"
        val restored = Reservation.fromMap(saved.id, legacyFields)
        assertNull(restored.guestCount)
        assertNull(restored.rulesAcceptedAt)
        assertEquals(legacyFields, restored.toMap() - "guestCount" - "rulesAcceptedAt")
        assertNull(Reservation.fromMap(saved.id, legacyFields + ("guestCount" to null)).guestCount)
    }
}
