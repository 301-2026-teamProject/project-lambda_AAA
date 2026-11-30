package com.example.lambda_aaa.view

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import java.time.format.DateTimeFormatter
import com.example.lambda_aaa.model.OwnerCampsiteReservationsViewModel
import com.example.lambda_aaa.ui.theme.ForestGreen
import com.example.lambda_aaa.model.ReservationView
import com.example.lambda_aaa.model.ReservationItem
import com.example.lambda_aaa.model.Reservation
import com.example.lambda_aaa.model.ReservationStatus
import com.example.lambda_aaa.ui.theme.LightGreen
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.ui.text.style.TextAlign
import java.time.LocalDate
import java.time.YearMonth
import androidx.compose.ui.unit.sp
/**
 * Screen for each of the owner's campsites reservations. Displays each reservation as a card
 * @param ownerId id of owner
 * @param campsiteId id of campsite
 * @param onBack handles going back
 * @param viewModel stores state and logic in the OwnerCampsiteReservationViewModel class
 */
@Composable
fun OwnerCampsiteReservationsView(
    ownerId: String,
    campsiteId: String,
    onBack: () -> Unit,
    viewModel: OwnerCampsiteReservationsViewModel = viewModel()
) {
    val state = viewModel.uiState
    var toReject by remember { mutableStateOf<ReservationItem?>(null) }

    LaunchedEffect(ownerId, campsiteId) { viewModel.load(ownerId, campsiteId) }

    toReject?.let { item ->
        AlertDialog(
            onDismissRequest = { toReject = null },
            title = { Text("Reject reservation?") },
            text = { Text("Reject ${item.entrantName}'s reservation for ${item.reservation.period.start} to ${item.reservation.period.end}?") },
            confirmButton = {
                TextButton(onClick = {
                    toReject = null
                    viewModel.reject(item.reservation)
                }) { Text("Reject") }
            },
            dismissButton = { TextButton(onClick = { toReject = null }) { Text("Keep reservation") } }
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
            }
            Text(
                text = "Reservations",
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                fontSize = 24.sp,
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.weight(1f)
            )
            ViewSelector(selected = state.selectedView, onSelect = viewModel::selectView)
        }

        Spacer(Modifier.height(16.dp))

        state.actionError?.let {
            Text(it, color = MaterialTheme.colorScheme.error)
            Spacer(Modifier.height(8.dp))
        }
        state.actionMessage?.let {
            Text(it, color = ForestGreen)
            Spacer(Modifier.height(8.dp))
        }

        when {
            state.isLoading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = ForestGreen)
            }
            state.error != null -> {
                Text(state.error, color = MaterialTheme.colorScheme.error)
                TextButton(onClick = { viewModel.load(ownerId, campsiteId) }) { Text("Retry") }
            }
            state.selectedView == ReservationView.BOOKED -> BookedDatesCalendar(
                month = state.displayedMonth,
                bookedDates = state.bookedDates,
                onPrevious = viewModel::previousMonth,
                onNext = viewModel::nextMonth,
                onToday = viewModel::goToCurrentMonth
            )
            state.visible.isEmpty() -> Text(
                "No ${state.selectedView.label.lowercase()} reservations.",
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            else -> LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                items(state.visible, key = { it.reservation.id }) { item ->
                    ReservationCard(
                        item = item,
                        isRejecting = item.reservation.id in state.rejectingIds,
                        onReject = if (item.reservation.canBeRejected()) {
                            { toReject = item }
                        } else null
                    )
                }
                }
            }
        }
    }

private val SelectorBackground = Color(0xFFE1ECE2)  // darker, greener version of 0xFFF8FAF7

/**
 * Allows owner to select snd display different reservation views (active, past, canceled)
 */
@Composable
private fun ViewSelector(
    selected: ReservationView,
    onSelect: (ReservationView) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }

    Box {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .clip(RoundedCornerShape(12.dp))
                .background(SelectorBackground)
                .clickable { expanded = true }
                .padding(start = 12.dp, end = 4.dp, top = 6.dp, bottom = 6.dp)
        ) {
            Text(
                selected.label,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = ForestGreen
            )
            Icon(Icons.Default.ArrowDropDown, contentDescription = null, tint = ForestGreen)
        }

        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            ReservationView.entries.forEach { view ->
                DropdownMenuItem(
                    text = { Text(view.label) },
                    onClick = {
                        onSelect(view)
                        expanded = false
                    }
                )
            }
        }
    }
}

private val reservationDateFormat = DateTimeFormatter.ofPattern("MMM d, yyyy")

private val RejectRed = Color(0xFFB3261E)

/**
 * UI for each reservation card
 * @param item stores reservation and entrant name
 * @param onReject handles rejects on active reservation
 */
@Composable
fun ReservationCard(
    item: ReservationItem,
    onReject: (() -> Unit)? = null,
    isRejecting: Boolean = false
) {
    val reservation = item.reservation

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, LightGreen.copy(alpha = 0.5f))
    ) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                StatusBadge(reservation)
                Spacer(Modifier.weight(1f))
                if (onReject != null) {
                    OutlinedButton(
                        onClick = onReject,
                        enabled = !isRejecting,
                        border = BorderStroke(1.dp, RejectRed),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = RejectRed),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
                    ) {
                        Text(if (isRejecting) "Rejecting..." else "Reject")
                    }
                }
            }

            Spacer(Modifier.height(8.dp))

            Text(
                text = item.entrantName,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )

            Spacer(Modifier.height(4.dp))

            Text(
                text = "${reservation.period.start.format(reservationDateFormat)} – " +
                        reservation.period.end.format(reservationDateFormat),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            PolicyAcceptanceText(reservation.rulesAcceptedAt)
        }
    }
}


/**
 * UI for status badge on top left of each reservation card
 * Different color and text for each reservation status type
 */
@Composable
private fun StatusBadge(reservation: Reservation) {
    val (label, color) = when {
        reservation.status == ReservationStatus.REJECTED -> "Rejected" to RejectRed
        reservation.status == ReservationStatus.CANCELLED -> "Cancelled" to Color(0xFF1E3A5F)
        reservation.isPast() -> "Past" to Color(0xFF6B7280)
        else -> "Active" to ForestGreen
    }

    Text(
        text = label,
        color = MaterialTheme.colorScheme.surface,
        style = MaterialTheme.typography.labelMedium,
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier
            .background(color, RoundedCornerShape(50))
            .padding(horizontal = 10.dp, vertical = 4.dp)
    )
}

private val monthFormat = DateTimeFormatter.ofPattern("MMMM yyyy")
private val weekdayLabels = listOf("M", "T", "W", "T", "F", "S", "S")

@Composable
fun BookedDatesCalendar(
    month: YearMonth,
    bookedDates: Set<LocalDate>,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onToday: () -> Unit,
    today: LocalDate = LocalDate.now()
) {
    // Blank cells before the 1st, so it lands under the right weekday (Monday = 1)
    val leadingBlanks = month.atDay(1).dayOfWeek.value - 1
    val cells: List<LocalDate?> =
        List(leadingBlanks) { null } + (1..month.lengthOfMonth()).map { month.atDay(it) }

    Column(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onPrevious) {
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = "Previous month")
            }
            Text(
                month.format(monthFormat),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onBackground
            )
            IconButton(onClick = onNext) {
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "Next month")
            }
            Spacer(Modifier.weight(1f))
            TextButton(onClick = onToday) {
                Text("Today", color = ForestGreen, fontWeight = FontWeight.SemiBold)
            }
        }

        Spacer(Modifier.height(8.dp))

        Row {
            weekdayLabels.forEach { label ->
                Text(
                    label,
                    modifier = Modifier.weight(1f),
                    textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        Spacer(Modifier.height(8.dp))

        cells.chunked(7).forEach { week ->
            Row {
                week.forEach { date ->
                    DayCell(
                        date = date,
                        isToday = date == today,
                        isBooked = date != null && date in bookedDates,
                        modifier = Modifier.weight(1f)
                    )
                }
                // Pad the last week so its days stay in the right columns
                repeat(7 - week.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
private fun DayCell(
    date: LocalDate?,
    isToday: Boolean,
    isBooked: Boolean,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .background(if (isToday) ForestGreen else Color.Transparent, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            if (date != null) {
                Text(
                    text = date.dayOfMonth.toString(),
                    color = if (isToday) MaterialTheme.colorScheme.surface else MaterialTheme.colorScheme.onSurface,
                    fontWeight = if (isToday) FontWeight.Bold else FontWeight.Normal
                )
            }
        }
        Spacer(Modifier.height(4.dp))
        // Always reserve the dot's space so every row lines up
        Box(
            Modifier
                .size(6.dp)
                .background(if (isBooked) ForestGreen else Color.Transparent, CircleShape)
        )
    }
}
