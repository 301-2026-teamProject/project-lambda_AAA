package com.example.lambda_aaa

import com.example.lambda_aaa.controller.SearchController
import com.example.lambda_aaa.model.*
import com.example.lambda_aaa.view.reservationReceiptCsv
import com.google.firebase.Timestamp
import io.mockk.mockk
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate

class TripReceiptAndSearchTest {
    private val start = LocalDate.of(2030, 6, 1)
    private fun reservation(status: ReservationStatus = ReservationStatus.ACTIVE) = Reservation(
        "site", "lottery", "entrant", "owner", DateRange(start, start.plusDays(3)),
        status = status, id = "receipt-1", guestCount = 4, rulesAcceptedAt = Timestamp(123L, 0))

    @Test fun receiptEscapesCampsiteNamesAndIncludesSavedBookingDetails() {
        val csv = reservationReceiptCsv(reservation(), "Pine, \"Lake\"\nCamp")
        assertTrue(csv.contains("\"Pine, \"\"Lake\"\"\nCamp\""))
        assertTrue(csv.contains("\"ACTIVE\""))
        assertTrue(csv.contains("\"2030-06-01\",\"2030-06-04\",\"4\",\"1970-01-01T00:02:03Z\""))
    }

    @Test fun cancellationReceiptUsesPersistedStatusAndIdentity() {
        val restored = Reservation.fromMap("receipt-1", reservation(ReservationStatus.CANCELLED).toMap())
        val csv = reservationReceiptCsv(restored, "Pine")
        assertTrue(csv.contains("\"receipt-1\",\"CANCELLED\",\"Pine\""))
        assertFalse(csv.contains("\"ACTIVE\""))
        assertEquals(listOf(restored), OwnerReservations.from(listOf(restored), start).cancelled)
    }

    @Test fun receiptTreatsFormulaLikeCampsiteNamesAsText() {
        assertTrue(reservationReceiptCsv(reservation(), "=1+1").contains("\"'=1+1\""))
    }

    @Test fun legacyReceiptDoesNotInventGuestCountOrPolicyConsent() {
        val legacy = Reservation("site", "lottery", "entrant", "owner", DateRange(start, start.plusDays(1)))
        assertTrue(reservationReceiptCsv(legacy, "Pine").endsWith("\"Not recorded\",\"Not recorded\"\r\n"))
    }

    @Test fun searchIncludesEqualOrLongerAvailabilityAndExcludesShorterAvailability() {
        val controller = SearchController(mockk(relaxed = true), mockk(relaxed = true))
        controller.campsites = listOf(
            Campsite(cid = "equal", availablePeriod = DateRange(start, start.plusDays(4))),
            Campsite(cid = "longer", availablePeriod = DateRange(start.minusDays(1), start.plusDays(5))),
            Campsite(cid = "ends-early", availablePeriod = DateRange(start, start.plusDays(3))),
            Campsite(cid = "starts-late", availablePeriod = DateRange(start.plusDays(1), start.plusDays(5)))
        )
        controller.filterCampsite("", null, null, start, start.plusDays(4))
        assertEquals(listOf("equal", "longer"), controller.filteredCampsites.map { it.cid })
        controller.filterCampsite("", null, null, null, null)
        assertEquals(4, controller.filteredCampsites.size)
    }
}
