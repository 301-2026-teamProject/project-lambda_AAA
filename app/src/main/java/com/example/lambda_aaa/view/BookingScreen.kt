package com.example.lambda_aaa.view

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.lambda_aaa.model.*
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

@Composable
fun BookingScreen(
    viewModel: BookingViewModel,
    onBack: () -> Unit,
    onTrips: () -> Unit,
    onReservationBooked: (String) -> Unit = {}
) {
    LaunchedEffect(viewModel) { viewModel.load() }
    val state = viewModel.state
    LaunchedEffect(state.reservation?.id) {
        state.reservation?.let { onReservationBooked(it.id) }
    }
    BackHandler(enabled = state.saving) { /* Wait for the server's booking result. */ }
    BookingContent(state, onBack, onTrips, viewModel::load, viewModel::select,
        viewModel::chooseDates, viewModel::acceptRules, viewModel::book, viewModel::decline, onGuestCount = viewModel:: changeGuestCount)
}

@Composable
fun BookingContent(
    state: BookingUiState,
    onBack: () -> Unit,
    onTrips: () -> Unit,
    onRetry: () -> Unit,
    onSelect: (Campsite) -> Unit,
    onDates: (LocalDate, LocalDate) -> Unit,
    onRules: (Boolean) -> Unit,
    onBook: () -> Unit,
    onDecline: () -> Unit,
    onGuestCount: (Int)-> Unit
) {
    var showCalendar by rememberSaveable(state.campsite?.cid) { mutableStateOf(false) }
    var showDecline by rememberSaveable { mutableStateOf(false) }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        TextButton(onClick = onBack, enabled = !state.saving) { Text("Back") }
        Text("Reserve a campsite", style = MaterialTheme.typography.headlineSmall)
        when {
            state.loading -> CircularProgressIndicator()
            state.reservation != null -> {
                val reservation = state.reservation
                val campsite = state.opportunity?.campsites?.firstOrNull { it.cid == reservation.campsiteId }
                ReservationConfirmation(reservation, campsite?.name ?: reservation.campsiteId, onTrips,
                    awaitingConfirmation = state.error != null)
                state.error?.let {
                    Text(it, color = MaterialTheme.colorScheme.error)
                    TextButton(onClick = onRetry) { Text("Reload confirmation") }
                }
            }
            state.declined -> {
                Text("Reservation opportunity declined.")
                Text("No reservation was created.")
            }
            else -> {
                state.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                if (state.opportunity == null) {
                    Button(onClick = onRetry) { Text("Retry") }
                } else {
                    Text(state.opportunity.lottery.name, style = MaterialTheme.typography.titleLarge)
                    Text("Choose a campsite")
                    if (state.opportunity.campsites.isEmpty()) Text("No campsites remain in this lottery.")
                    state.opportunity.campsites.forEach { campsite ->
                        OutlinedButton(onClick = { onSelect(campsite) }, enabled = !state.saving,
                            modifier = Modifier.fillMaxWidth()) {
                            Column(Modifier.fillMaxWidth()) {
                                Text(if (state.campsite?.cid == campsite.cid) "Selected: ${campsite.name}" else campsite.name)
                                Text(campsite.address)
                                Text("Up to ${campsite.maxOccupancy} guests · $${campsite.pricePerNight} per night")
                            }
                        }
                    }
                    state.campsite?.let { campsite ->
                        Text("Guests: ${state.guestCount}")
                        Text("Maximum guest: ${campsite.maxOccupancy}")

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)){
                            OutlinedButton(
                                onClick = { onGuestCount(state.guestCount -1)},
                                enabled = !state.saving && state.guestCount > 1
                            ) { Text("Fewer guests")}

                            OutlinedButton(
                                onClick = { onGuestCount(state.guestCount + 1)},
                                enabled = !state.saving && state.guestCount < campsite.maxOccupancy
                            ) { Text("More guests")}

                        if (state.guestCount !in 1..campsite.maxOccupancy){
                            Text("Choose a guest count within the campsite's capacity.",
                                color = MaterialTheme.colorScheme.error)
                        }


                        }
                        Text("Available stays", style = MaterialTheme.typography.titleMedium)
                        Text("Dates are check-in to checkout. Your whole stay must fit within one available range.")
                        when {
                            state.datesLoading -> CircularProgressIndicator()
                            state.available.isEmpty() -> Text("No reservable dates are currently available.")
                            else -> state.available.forEach { Text(it.displayDates()) }
                        }
                        OutlinedButton(onClick = { onSelect(campsite) }, enabled = !state.saving && !state.datesLoading) {
                            Text("Refresh available dates")
                        }
                        Button(onClick = { showCalendar = true },
                            enabled = !state.saving && !state.datesLoading && state.available.isNotEmpty()) {
                            Text("Choose dates")
                        }
                        state.period?.let { Text("Selected stay: ${it.displayDates()}") }
                        Text("Campsite rules", style = MaterialTheme.typography.titleMedium)
                        Text(campsite.rulesAndPolicy.ifBlank { "No additional rules listed." })
                        Text("Cancellation policy", style = MaterialTheme.typography.titleMedium)
                        Text(campsite.cancellationPolicy.ifBlank { "No cancellation policy listed." })
                        Row {
                            Checkbox(checked = state.rulesAccepted, onCheckedChange = onRules, enabled = !state.saving)
                            Text("I have read the campsite rules and cancellation policy.", Modifier.padding(top = 12.dp))
                        }
                        Button(onClick = onBook, enabled = state.canBook, modifier = Modifier.fillMaxWidth()) {
                            Text(if (state.saving) "Booking…" else "Confirm booking")
                        }
                    }
                    OutlinedButton(onClick = { showDecline = true }, enabled = !state.saving) {
                        Text("Decline opportunity")
                    }
                    if (state.saving) CircularProgressIndicator()
                }
            }
        }
    }
    if (showCalendar && state.available.isNotEmpty()) {
        BookingDatesDialog(state.available, state.period, onDismiss = { showCalendar = false }) { start, end ->
            onDates(start, end)
            showCalendar = false
        }
    }
    if (showDecline) {
        AlertDialog(onDismissRequest = { showDecline = false }, title = { Text("Decline this opportunity?") },
            text = { Text("You will give up your chance to book through this lottery.") },
            confirmButton = { TextButton(onClick = { showDecline = false; onDecline() }) { Text("Decline") } },
            dismissButton = { TextButton(onClick = { showDecline = false }) { Text("Keep opportunity") } })
    }
}

/** Teammates can attach export controls using [actions]; the record is already saved at this point. */
@Composable
fun ReservationConfirmation(
    reservation: Reservation,
    campsiteName: String,
    onTrips: () -> Unit,
    awaitingConfirmation: Boolean = false,
    actions: @Composable (Reservation) -> Unit = {}
) {
    Text(if (reservation.status == ReservationStatus.ACTIVE) "Reservation confirmed" else "Reservation ${reservation.status.name.lowercase()}",
        style = MaterialTheme.typography.titleLarge)
    Text(campsiteName)
    Text("Check-in: ${reservation.period.start.format(bookingDateFormat)}")
    Text("Checkout: ${reservation.period.end.format(bookingDateFormat)}")
    Text("Guests: ${reservation.guestCount?.toString()?: "Not recorded"}")
    PolicyAcceptanceText(reservation.rulesAcceptedAt, awaitingConfirmation)
    Text("Reservation ID: ${reservation.id}")
    ReservationReceiptButton(reservation, campsiteName, enabled = !awaitingConfirmation)
    actions(reservation)
    Button(onClick = onTrips) { Text("View my trips") }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BookingDatesDialog(
    available: List<DateRange>,
    selected: DateRange?,
    onDismiss: () -> Unit,
    onSelect: (LocalDate, LocalDate) -> Unit
) {
    val picker = rememberDateRangePickerState(
        initialSelectedStartDateMillis = selected?.start?.utcMillis(),
        initialSelectedEndDateMillis = selected?.end?.utcMillis(),
        initialDisplayedMonthMillis = (selected?.start ?: available.first().start).utcMillis(),
        yearRange = available.first().start.year..available.last().end.year,
        selectableDates = object : SelectableDates {
            override fun isSelectableDate(utcTimeMillis: Long): Boolean {
                val date = utcTimeMillis.localDate()
                // Checkout at the boundary is allowed; validation below rejects crossing a booked night.
                return available.any { !date.isBefore(it.start) && !date.isAfter(it.end) }
            }
        }
    )
    val start = picker.selectedStartDateMillis?.localDate()
    val end = picker.selectedEndDateMillis?.localDate()
    val valid = start != null && end != null && end.isAfter(start) && isReservable(DateRange(start, end), available)
    DatePickerDialog(onDismissRequest = onDismiss,
        confirmButton = { TextButton(enabled = valid, onClick = { onSelect(start!!, end!!) }) { Text("Use dates") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }) {
        Column {
            DateRangePicker(state = picker, modifier = Modifier.weight(1f, fill = false),
                title = { Text("Check-in and checkout", Modifier.padding(16.dp)) })
            if (start != null && end != null && !valid) {
                Text("This stay crosses unavailable nights. Choose dates within one available range.",
                    color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(16.dp))
            }
        }
    }
}

private val bookingDateFormat = DateTimeFormatter.ofPattern("MMM d, yyyy")
private fun DateRange.displayDates() = "${start.format(bookingDateFormat)} – ${end.format(bookingDateFormat)}"
private fun LocalDate.utcMillis() = atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
private fun Long.localDate() = Instant.ofEpochMilli(this).atZone(ZoneOffset.UTC).toLocalDate()
