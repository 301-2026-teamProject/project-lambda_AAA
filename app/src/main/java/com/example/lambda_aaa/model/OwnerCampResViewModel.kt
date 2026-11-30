package com.example.lambda_aaa.model

import androidx.lifecycle.ViewModel
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import java.time.YearMonth
import java.time.LocalDate

/**
 * Different views in reservations screen
 */
enum class ReservationView(val label: String) {
    ACTIVE("Active"),
    PAST("Past"),
    CANCELLED("Cancelled"),
    BOOKED("Booked dates")
}

/**
 * Stores reservation and entrant name together
 */
data class ReservationItem(
    val reservation: Reservation,
    val entrantName: String
)

/**
 * Handles UI state for campsite's reservation cards
 * @property selectedView holds current view of the reservations page, set to active by default
 * @property rejectingIds reservations being rejected
 * @property visible decides which list is visible depending on current reservation view
 */
data class CampsiteReservationsUiState(
    val isLoading: Boolean = true,
    val selectedView: ReservationView = ReservationView.BOOKED,
    val grouped: OwnerReservations? = null,
    val names: Map<String, String> = emptyMap(),
    val error: String? = null,
    val rejectingIds: Set<String> = emptySet(),  // reservations currently being rejected
    val actionError: String? = null,
    val actionMessage: String? = null,
    val displayedMonth: YearMonth = YearMonth.now()
) {
    // The cards for whichever view is selected
    val visible: List<ReservationItem>
        get() {
            val groups = grouped ?: return emptyList()
            val list = when (selectedView) {
                ReservationView.ACTIVE -> groups.active
                ReservationView.PAST -> groups.past
                ReservationView.CANCELLED -> groups.cancelled + groups.rejected
                ReservationView.BOOKED -> emptyList()   // the calendar shows these instead
            }
            return list.map { ReservationItem(it, names[it.entrantUid] ?: "Unnamed entrant") }
        }

    /** Every day this campsite is booked, from active and past reservations. */
    val bookedDates: Set<LocalDate>
        get() {
            val groups = grouped ?: return emptySet()
            // A departing guest does not occupy the campsite on their checkout date.
            return (groups.active + groups.past).flatMap { reservation ->
                generateSequence(reservation.period.start) { it.plusDays(1) }
                    .takeWhile { it.isBefore(reservation.period.end) }.toList()
            }.toSet()
        }
}

/**
 * Handles logic and state for OwnerCampResScreen
 * @property reservationRepo repo of reservations
 * @property userRepo repo of users
 * @property uiState state of CampsiteReservationUistate
 */
class OwnerCampsiteReservationsViewModel(
    private val reservationRepo: ReservationRepository = ReservationRepository(),
    private val userRepo: UserRepository = UserRepository()
) : ViewModel() {

    var uiState by mutableStateOf(CampsiteReservationsUiState())
        private set

    fun load(ownerId: String, campsiteId: String) {
        uiState = uiState.copy(isLoading = true, error = null)

        reservationRepo.getCampsiteReservations(ownerId, campsiteId) { ok, grouped, message ->
            if (!ok || grouped == null) {
                uiState = uiState.copy(isLoading = false, error = message ?: "Couldn't load reservations")
                return@getCampsiteReservations
            }

            val uids = (grouped.active + grouped.past + grouped.cancelled + grouped.rejected)
                .map { it.entrantUid }
                .toSet()

            if (uids.isEmpty()) {
                uiState = uiState.copy(isLoading = false, grouped = grouped)
                return@getCampsiteReservations
            }

            userRepo.getNames(uids) { names ->
                uiState = uiState.copy(isLoading = false, grouped = grouped, names = names)
            }
        }
    }

    fun selectView(view: ReservationView) {
        uiState = uiState.copy(selectedView = view)
    }

    fun reject(reservation: Reservation) {
        if (reservation.id in uiState.rejectingIds) return  // ignore double taps
        if (!reservation.canBeRejected()) {
            uiState = uiState.copy(actionError = "Only upcoming active reservations can be rejected.", actionMessage = null)
            return
        }

        uiState = uiState.copy(
            rejectingIds = uiState.rejectingIds + reservation.id,
            actionError = null,
            actionMessage = null
        )

        reservationRepo.reject(reservation.id) { ok, message ->
            val stillRejecting = uiState.rejectingIds - reservation.id

            uiState = if (ok) {
                reservation.status = ReservationStatus.REJECTED
                uiState.copy(
                    grouped = uiState.grouped?.let { OwnerReservations.from(it.all) },
                    rejectingIds = stillRejecting,
                    actionMessage = "Reservation rejected. It is now in Cancelled."
                )
            } else {
                uiState.copy(
                    rejectingIds = stillRejecting,
                    actionError = message ?: "Couldn't reject reservation"
                )
            }
        }
    }

    fun previousMonth() {
        uiState = uiState.copy(displayedMonth = uiState.displayedMonth.minusMonths(1))
    }

    fun nextMonth() {
        uiState = uiState.copy(displayedMonth = uiState.displayedMonth.plusMonths(1))
    }

    fun goToCurrentMonth() {
        uiState = uiState.copy(displayedMonth = YearMonth.now())
    }
}
