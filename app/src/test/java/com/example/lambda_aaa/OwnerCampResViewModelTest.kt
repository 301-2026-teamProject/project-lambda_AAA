package com.example.lambda_aaa.viewmodel

import com.example.lambda_aaa.model.DateRange
import com.example.lambda_aaa.model.OwnerCampsiteReservationsViewModel
import com.example.lambda_aaa.model.OwnerReservations
import com.example.lambda_aaa.model.Reservation
import com.example.lambda_aaa.model.ReservationRepository
import com.example.lambda_aaa.model.ReservationStatus
import com.example.lambda_aaa.model.ReservationView
import com.example.lambda_aaa.model.UserRepository
import io.mockk.Runs
import io.mockk.every
import io.mockk.just
import io.mockk.mockk
import io.mockk.slot
import io.mockk.verify
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth

class OwnerCampsiteReservationsViewModelTest {

    private val reservationRepo = mockk<ReservationRepository>()
    private val userRepo = mockk<UserRepository>()
    private val viewModel = OwnerCampsiteReservationsViewModel(
        reservationRepo = reservationRepo,
        userRepo = userRepo
    )

    // The ViewModel groups by the real current date, so dates here are relative to now
    private val today = LocalDate.now()
    private val owner = "owner1"
    private val campsite = "c1"

    private fun res(
        id: String,
        startOffset: Long,
        endOffset: Long,
        status: ReservationStatus = ReservationStatus.ACTIVE,
        entrant: String = "e-$id"
    ) = Reservation(
        campsiteId = campsite,
        lotteryId = "l1",
        entrantUid = entrant,
        ownerId = owner,
        period = DateRange(today.plusDays(startOffset), today.plusDays(endOffset)),
        status = status,
        id = id
    )

    // ---------- fake repository answers ----------

    private fun reservations(vararg list: Reservation) {
        every { reservationRepo.getCampsiteReservations(owner, campsite, any()) } answers {
            thirdArg<(Boolean, OwnerReservations?, String?) -> Unit>()
                .invoke(true, OwnerReservations.from(list.toList()), null)
        }
    }

    private fun names(map: Map<String, String> = emptyMap()) {
        every { userRepo.getNames(any(), any()) } answers {
            secondArg<(Map<String, String>) -> Unit>().invoke(map)
        }
    }

    private fun rejectResponds(ok: Boolean, message: String? = null) {
        every { reservationRepo.reject(any(), any()) } answers {
            secondArg<(Boolean, String?) -> Unit>().invoke(ok, message)
        }
    }

    private fun visibleIds() = viewModel.uiState.visible.map { it.reservation.id }

    // ---------- loading ----------

    @Test
    fun load_requestsThisOwnersCampsite() {
        reservations()
        viewModel.load(owner, campsite)
        verify { reservationRepo.getCampsiteReservations(owner, campsite, any()) }
    }

    @Test
    fun load_ActiveView() {
        reservations(
            res("upcoming", 5, 7),
            res("past", -10, -5),
            res("cancelled", 5, 7, ReservationStatus.CANCELLED)
        )
        names()

        viewModel.load(owner, campsite)
        viewModel.selectView(ReservationView.ACTIVE)
        assertFalse(viewModel.uiState.isLoading)
        assertEquals(ReservationView.ACTIVE, viewModel.uiState.selectedView)
        assertEquals(listOf("upcoming"), visibleIds())
    }

    @Test
    fun load_showsEntrantNames_withFallbackForUnknown() {
        reservations(
            res("a", 2, 4, entrant = "alice"),
            res("b", 5, 6, entrant = "bob")
        )
        names(mapOf("alice" to "Alice"))

        viewModel.load(owner, campsite)
        viewModel.selectView(ReservationView.ACTIVE)
        assertEquals(
            listOf("Alice", "Unnamed entrant"),
            viewModel.uiState.visible.map { it.entrantName }
        )
    }

    @Test
    fun load_requestsNamesForEveryEntrant() {
        reservations(
            res("a", 2, 4, entrant = "alice"),
            res("b", -10, -5, entrant = "bob"),
            res("c", 5, 7, ReservationStatus.REJECTED, entrant = "carol")
        )
        names()

        viewModel.load(owner, campsite)

        verify { userRepo.getNames(setOf("alice", "bob", "carol"), any()) }
    }

    @Test
    fun load_noReservations_skipsNameLookup() {
        reservations()

        viewModel.load(owner, campsite)

        assertFalse(viewModel.uiState.isLoading)
        assertTrue(viewModel.uiState.visible.isEmpty())
        verify(exactly = 0) { userRepo.getNames(any(), any()) }
    }

    @Test
    fun load_failure_setsError() {
        every { reservationRepo.getCampsiteReservations(owner, campsite, any()) } answers {
            thirdArg<(Boolean, OwnerReservations?, String?) -> Unit>().invoke(false, null, "PERMISSION_DENIED")
        }

        viewModel.load(owner, campsite)

        assertFalse(viewModel.uiState.isLoading)
        assertEquals("PERMISSION_DENIED", viewModel.uiState.error)
    }

    // ---------- switching views ----------

    @Test
    fun selectView_past_showsPastReservations() {
        reservations(res("upcoming", 5, 7), res("past", -10, -5))
        names()
        viewModel.load(owner, campsite)

        viewModel.selectView(ReservationView.PAST)

        assertEquals(listOf("past"), visibleIds())
    }

    @Test
    fun selectView_cancelled_includesRejected() {
        reservations(
            res("upcoming", 5, 7),
            res("cancelled", 5, 7, ReservationStatus.CANCELLED),
            res("rejected", 8, 9, ReservationStatus.REJECTED)
        )
        names()
        viewModel.load(owner, campsite)

        viewModel.selectView(ReservationView.CANCELLED)

        assertEquals(setOf("cancelled", "rejected"), visibleIds().toSet())
    }

    @Test
    fun selectView_booked_showsNoCards_butKeepsBookedDates() {
        reservations(res("upcoming", 5, 7))
        names()
        viewModel.load(owner, campsite)

        viewModel.selectView(ReservationView.BOOKED)

        assertTrue(viewModel.uiState.visible.isEmpty())
        assertTrue(today.plusDays(5) in viewModel.uiState.bookedDates)
    }

    @Test
    fun selectView_doesNotReload() {
        reservations(res("upcoming", 5, 7))
        names()
        viewModel.load(owner, campsite)

        viewModel.selectView(ReservationView.PAST)
        viewModel.selectView(ReservationView.BOOKED)

        verify(exactly = 1) { reservationRepo.getCampsiteReservations(owner, campsite, any()) }
    }

    // ---------- booked dates calendar ----------

    @Test
    fun bookedDates_afterLoad_containEveryReservedDay() {
        reservations(res("stay", 2, 4))
        names()

        viewModel.load(owner, campsite)

        assertEquals(
            setOf(today.plusDays(2), today.plusDays(3), today.plusDays(4)),
            viewModel.uiState.bookedDates
        )
    }

    @Test
    fun calendar_startsOnCurrentMonth() =
        assertEquals(YearMonth.now(), viewModel.uiState.displayedMonth)

    @Test
    fun nextMonth_movesForwardOneMonth() {
        viewModel.nextMonth()
        assertEquals(YearMonth.now().plusMonths(1), viewModel.uiState.displayedMonth)
    }

    @Test
    fun previousMonth_movesBackOneMonth() {
        viewModel.previousMonth()
        assertEquals(YearMonth.now().minusMonths(1), viewModel.uiState.displayedMonth)
    }

    @Test
    fun monthNavigation_crossesYearBoundary() {
        repeat(13) { viewModel.nextMonth() }
        assertEquals(YearMonth.now().plusMonths(13), viewModel.uiState.displayedMonth)
    }

    @Test
    fun goToCurrentMonth_returnsToToday() {
        viewModel.nextMonth()
        viewModel.nextMonth()

        viewModel.goToCurrentMonth()

        assertEquals(YearMonth.now(), viewModel.uiState.displayedMonth)
    }

    // ---------- rejecting ----------

    @Test
    fun reject_success_movesReservationOutOfActive() {
        val upcoming = res("upcoming", 5, 7)
        reservations(upcoming)
        names()
        viewModel.load(owner, campsite)
        rejectResponds(ok = true)

        viewModel.reject(upcoming)

        assertEquals(ReservationStatus.REJECTED, upcoming.status)
        assertTrue(visibleIds().isEmpty())

        viewModel.selectView(ReservationView.CANCELLED)
        assertEquals(listOf("upcoming"), visibleIds())

        assertTrue(viewModel.uiState.rejectingIds.isEmpty())
        assertNull(viewModel.uiState.actionError)
    }

    @Test
    fun reject_success_removesDatesFromCalendar() {
        val upcoming = res("upcoming", 5, 7)
        reservations(upcoming)
        names()
        viewModel.load(owner, campsite)
        rejectResponds(ok = true)

        viewModel.reject(upcoming)

        assertTrue(viewModel.uiState.bookedDates.isEmpty())
    }

    @Test
    fun reject_sendsReservationIdToRepository() {
        val upcoming = res("upcoming", 5, 7)
        reservations(upcoming)
        names()
        viewModel.load(owner, campsite)
        rejectResponds(ok = true)

        viewModel.reject(upcoming)

        verify { reservationRepo.reject("upcoming", any()) }
    }

    @Test
    fun reject_failure_keepsReservationActive_andShowsError() {
        val upcoming = res("upcoming", 5, 7)
        reservations(upcoming)
        names()
        viewModel.load(owner, campsite)
        rejectResponds(ok = false, message = "offline")

        viewModel.reject(upcoming)
        viewModel.selectView(ReservationView.ACTIVE)
        assertEquals(ReservationStatus.ACTIVE, upcoming.status)
        assertEquals(listOf("upcoming"), visibleIds())
        assertEquals("offline", viewModel.uiState.actionError)
        assertTrue(viewModel.uiState.rejectingIds.isEmpty())
    }

    @Test
    fun reject_failureWithoutMessage_usesDefaultError() {
        val upcoming = res("upcoming", 5, 7)
        reservations(upcoming)
        names()
        viewModel.load(owner, campsite)
        rejectResponds(ok = false, message = null)

        viewModel.reject(upcoming)

        assertEquals("Couldn't reject reservation", viewModel.uiState.actionError)
    }

    @Test
    fun reject_whileInProgress_tracksIdUntilFinished() {
        val upcoming = res("upcoming", 5, 7)
        reservations(upcoming)
        names()
        viewModel.load(owner, campsite)

        // Hold on to the callback instead of answering straight away
        val callback = slot<(Boolean, String?) -> Unit>()
        every { reservationRepo.reject(any(), capture(callback)) } just Runs

        viewModel.reject(upcoming)
        assertTrue("upcoming" in viewModel.uiState.rejectingIds)

        callback.captured.invoke(true, null)
        assertFalse("upcoming" in viewModel.uiState.rejectingIds)
    }

    @Test
    fun reject_doubleTap_onlyRejectsOnce() {
        val upcoming = res("upcoming", 5, 7)
        reservations(upcoming)
        names()
        viewModel.load(owner, campsite)
        every { reservationRepo.reject(any(), any()) } just Runs // never answers

        viewModel.reject(upcoming)
        viewModel.reject(upcoming)

        verify(exactly = 1) { reservationRepo.reject("upcoming", any()) }
    }

    @Test
    fun reject_newAttempt_clearsPreviousError() {
        val upcoming = res("upcoming", 5, 7)
        reservations(upcoming)
        names()
        viewModel.load(owner, campsite)

        rejectResponds(ok = false, message = "offline")
        viewModel.reject(upcoming)
        assertEquals("offline", viewModel.uiState.actionError)

        every { reservationRepo.reject(any(), any()) } just Runs
        viewModel.reject(upcoming)
        assertNull(viewModel.uiState.actionError)
    }
}