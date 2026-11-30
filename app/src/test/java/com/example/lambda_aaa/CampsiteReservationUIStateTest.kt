package com.example.lambda_aaa.viewmodel

import com.example.lambda_aaa.model.CampsiteReservationsUiState
import com.example.lambda_aaa.model.DateRange
import com.example.lambda_aaa.model.OwnerReservations
import com.example.lambda_aaa.model.Reservation
import com.example.lambda_aaa.model.ReservationStatus
import com.example.lambda_aaa.model.ReservationView
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth

/**
 * Tests [CampsiteReservationsUiState]: which cards each dropdown view shows,
 * and which days get a dot on the booked-dates calendar.
 */
class CampsiteReservationsUiStateTest {

    private val today = LocalDate.now()
    private fun res(
        id: String,
        startOffset: Long,
        endOffset: Long,
        status: ReservationStatus = ReservationStatus.ACTIVE,
        entrant: String = "e-$id"
    ) = Reservation(
        campsiteId = "c1",
        lotteryId = "l1",
        entrantUid = entrant,
        ownerId = "o1",
        period = DateRange(today.plusDays(startOffset), today.plusDays(endOffset)),
        status = status,
        id = id
    )

    // Dates are check-in to checkout; the checkout day is not booked.
    private val grouped = OwnerReservations.from(
        listOf(
            res("upcoming", 5, 7, entrant = "alice"),
            res("past", -10, -5),
            res("cancelled", 5, 7, ReservationStatus.CANCELLED),
            res("rejected", 8, 9, ReservationStatus.REJECTED)
        ),
        today
    )

    private fun CampsiteReservationsUiState.visibleIds() = visible.map { it.reservation.id }

    // ---------- defaults ----------

    @Test
    fun defaults_areLoadingActiveViewAndCurrentMonth() {
        val state = CampsiteReservationsUiState()
        assertTrue(state.isLoading)
        assertEquals(ReservationView.BOOKED, state.selectedView)
        assertEquals(YearMonth.now(), state.displayedMonth)
    }

    @Test
    fun visible_beforeDataLoads_isEmpty() =
        assertTrue(CampsiteReservationsUiState().visible.isEmpty())

    // ---------- visible ----------

    @Test
    fun activeView_showsActiveOnly() {
        val state = CampsiteReservationsUiState(grouped = grouped, selectedView = ReservationView.ACTIVE)
        assertEquals(listOf("upcoming"), state.visibleIds())
    }

    @Test
    fun pastView_showsPastOnly() {
        val state = CampsiteReservationsUiState(grouped = grouped, selectedView = ReservationView.PAST)
        assertEquals(listOf("past"), state.visibleIds())
    }

    @Test
    fun cancelledView_includesCancelledAndRejected() {
        val state = CampsiteReservationsUiState(grouped = grouped, selectedView = ReservationView.CANCELLED)
        assertEquals(setOf("cancelled", "rejected"), state.visibleIds().toSet())
    }

    @Test
    fun bookedView_showsNoCards() {
        val state = CampsiteReservationsUiState(grouped = grouped, selectedView = ReservationView.BOOKED)
        assertTrue(state.visible.isEmpty())
    }

    @Test
    fun visible_usesEntrantName_whenKnown() {
        val state = CampsiteReservationsUiState(grouped = grouped, names = mapOf("alice" to "Alice"), selectedView = ReservationView.ACTIVE)
        assertEquals("Alice", state.visible.single().entrantName)
    }

    @Test
    fun visible_unknownEntrant_showsFallbackName() {
        val state = CampsiteReservationsUiState(grouped = grouped, names = emptyMap(), selectedView = ReservationView.ACTIVE)
        assertEquals("Unnamed entrant", state.visible.single().entrantName)
    }

    // ---------- bookedDates ----------

    @Test
    fun bookedDates_beforeDataLoads_isEmpty() =
        assertTrue(CampsiteReservationsUiState().bookedDates.isEmpty())

    @Test
    fun bookedDates_includeEveryDayOfActiveReservation() {
        val state = CampsiteReservationsUiState(grouped = grouped)
        (5L until 7L).forEach { assertTrue(today.plusDays(it) in state.bookedDates) }
        assertFalse(today.plusDays(7) in state.bookedDates)
    }

    @Test
    fun bookedDates_includePastReservations() {
        val state = CampsiteReservationsUiState(grouped = grouped)
        (-10L until -5L).forEach { assertTrue(today.plusDays(it) in state.bookedDates) }
        assertFalse(today.plusDays(-5) in state.bookedDates)
    }

    @Test
    fun bookedDates_excludeRejectedReservations() {
        val state = CampsiteReservationsUiState(grouped = grouped)
        assertFalse(today.plusDays(8) in state.bookedDates)
        assertFalse(today.plusDays(9) in state.bookedDates)
    }

    @Test
    fun bookedDates_excludeCancelledReservations() {
        val onlyCancelled = OwnerReservations.from(
            listOf(res("cancelled", 20, 22, ReservationStatus.CANCELLED)),
            today
        )
        val state = CampsiteReservationsUiState(grouped = onlyCancelled)
        assertTrue(state.bookedDates.isEmpty())
    }

    @Test
    fun bookedDates_sharedChangeoverDay_appearsOnce() {
        val backToBack = OwnerReservations.from(
            listOf(res("first", 1, 3), res("second", 3, 5)),
            today
        )
        val state = CampsiteReservationsUiState(grouped = backToBack)

        // Nights +1..+4 are booked; +3 is a checkout and check-in day.
        assertEquals(4, state.bookedDates.size)
    }

    @Test
    fun bookedDates_doNotDependOnSelectedView() {
        val active = CampsiteReservationsUiState(grouped = grouped)
        val booked = active.copy(selectedView = ReservationView.BOOKED)
        assertEquals(active.bookedDates, booked.bookedDates)
    }
}
