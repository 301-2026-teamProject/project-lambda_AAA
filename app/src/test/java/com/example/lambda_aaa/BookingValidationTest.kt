package com.example.lambda_aaa

import com.example.lambda_aaa.model.*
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

    @Test fun reservationHandoffPreservesExistingSchema() {
        val saved = Reservation("camp", "lottery", "guest", "owner", period(1, 4), id = "winning-entry")
        val fields = saved.toMap()
        assertEquals(setOf("id", "campsiteID", "lotteryID", "entrantUID", "ownerID", "start", "end", "status"), fields.keys)
        assertEquals("2027-05-01", fields["start"])
        assertEquals("2027-05-04", fields["end"])
        val restored = Reservation.fromMap(saved.id, fields)
        assertEquals(saved.toMap(), restored.toMap())
    }
}
