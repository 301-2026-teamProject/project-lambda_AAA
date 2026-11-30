package com.example.lambda_aaa.model

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import java.time.LocalDate

data class BookingUiState(
    val loading: Boolean = true,
    val opportunity: BookingOpportunity? = null,
    val campsite: Campsite? = null,
    val available: List<DateRange> = emptyList(),
    val datesLoading: Boolean = false,
    val period: DateRange? = null,
    val rulesAccepted: Boolean = false,
    val saving: Boolean = false,
    val reservation: Reservation? = null,
    val declined: Boolean = false,
    val error: String? = null,
    val guestCount: Int =1
) {
    val canBook: Boolean get() = !loading && !datesLoading && !saving && !declined && reservation == null && rulesAccepted &&
        period?.let { isReservable(it, available) } == true && campsite?.let { guestCount in 1..it.maxOccupancy } == true
}

class BookingViewModel(
    private val lotteryId: String,
    private val userId: String,
    private val repository: BookingRepository = BookingRepository()
) : ViewModel() {
    var state by mutableStateOf(BookingUiState())
        private set
    // Ignore old requests when the entrant switches campsites before a response arrives.
    private var selectionVersion = 0

    fun load() {
        if (state.saving) return
        val version = ++selectionVersion
        state = BookingUiState()
        viewModelScope.launch {
            try {
                val opportunity = repository.load(lotteryId, userId)
                if (version != selectionVersion) return@launch
                state = state.copy(loading = false, opportunity = opportunity, reservation = opportunity.reservation)
                if (opportunity.reservation == null && opportunity.campsites.size == 1) select(opportunity.campsites.single())
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                if (version == selectionVersion) { showError(e); state = state.copy(loading = false) }
            }
        }
    }

    fun select(campsite: Campsite) {
        if (state.saving) return
        val opportunity = state.opportunity ?: return
        val version = ++selectionVersion
        state = state.copy(campsite = campsite, available = emptyList(), datesLoading = true,
            period = null, rulesAccepted = false, error = null)
        viewModelScope.launch {
            try {
                val dates = repository.availableDates(campsite, opportunity.lottery)
                if (version == selectionVersion) state = state.copy(available = dates, datesLoading = false)
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                if (version == selectionVersion) { showError(e); state = state.copy(datesLoading = false) }
            }
        }
    }

    fun chooseDates(start: LocalDate, end: LocalDate) {
        if (state.saving) return
        val period = if (end.isAfter(start)) DateRange(start, end) else null
        state = if (period != null && isReservable(period, state.available)) state.copy(period = period, error = null)
        else state.copy(period = null, error = "Choose a stay entirely within one available date range.")
    }

    fun acceptRules(accepted: Boolean) { if (!state.saving) state = state.copy(rulesAccepted = accepted) }

    fun changeGuestCount(count: Int ){
        if (state.saving) return
        state = state.copy(guestCount = count)

    }

    fun book() {
        if (!state.canBook) return
        val opportunity = state.opportunity ?: return
        val campsite = state.campsite ?: return
        val period = state.period ?: return
        val guestCount = state.guestCount
        state = state.copy(saving = true, error = null)
        viewModelScope.launch {
            try {
                val reservation = repository.book(opportunity, userId, campsite.cid, period, state.rulesAccepted, guestCount = guestCount)
                state = state.copy(saving = false, reservation = reservation)
            } catch (e: BookingConfirmationUnavailableException) {
                // Keep confirmation visible and booking disabled after a successful write.
                state = state.copy(saving = false, reservation = e.reservation, error = e.message)
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                // Drop the stale selection even when refreshing fails (for example, offline).
                val refreshVersion = ++selectionVersion
                state = state.copy(saving = false, period = null, available = emptyList(), datesLoading = true,
                    rulesAccepted = false, error = e.message ?: "Could not book. Please try again.")
                try {
                    val available = repository.availableDates(campsite, opportunity.lottery)
                    if (refreshVersion == selectionVersion) state = state.copy(available = available)
                } catch (refreshError: Exception) {
                    if (refreshError is CancellationException) throw refreshError
                } finally {
                    if (refreshVersion == selectionVersion) state = state.copy(datesLoading = false)
                }
            }
        }
    }

    fun decline() {
        val opportunity = state.opportunity ?: return
        if (state.saving || state.reservation != null) return
        state = state.copy(saving = true, error = null)
        viewModelScope.launch {
            try {
                repository.decline(opportunity.entryId, userId)
                selectionVersion++
                state = state.copy(saving = false, declined = true)
            } catch (e: Exception) { showError(e); state = state.copy(saving = false) }
        }
    }

    private fun showError(e: Exception) {
        if (e is CancellationException) throw e
        state = state.copy(error = e.message ?: "Could not load the reservation opportunity.")
    }
}
