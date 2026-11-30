package com.example.lambda_aaa.view

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.lambda_aaa.model.*
import com.example.lambda_aaa.controller.NotificationController
import com.example.lambda_aaa.ui.theme.Background
import com.example.lambda_aaa.ui.theme.BorderColor
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

@Composable
fun TripsView(entrantUid: String) {
    val repo = remember { ReservationRepository() }
    val campsiteRepo = remember { CampsiteRepository() }
    DisposableEffect(campsiteRepo) { onDispose { campsiteRepo.close() } }
    val scope = rememberCoroutineScope()
    var refresh by remember { mutableIntStateOf(0) }
    var loading by remember(entrantUid) { mutableStateOf(true) }
    var loadingSites by remember(entrantUid) { mutableStateOf(false) }
    var saving by remember(entrantUid) { mutableStateOf(false) }
    var error by remember(entrantUid) { mutableStateOf<String?>(null) }
    var cancelError by remember(entrantUid) { mutableStateOf<String?>(null) }
    var reservations by remember(entrantUid) { mutableStateOf<OwnerReservations?>(null) }
    var campsites by remember(entrantUid) { mutableStateOf(emptyMap<String, Campsite>()) }

    LaunchedEffect(entrantUid, refresh) {
        loading = true
        error = null
        try {
            val result = suspendCancellableCoroutine<OwnerReservations> { continuation ->
                repo.getEntrantReservations(entrantUid) { ok, grouped, message ->
                    if (ok && grouped != null) continuation.resume(grouped)
                    else continuation.resumeWithException(IllegalStateException(message ?: "Could not load reservations."))
                }
            }
            reservations = result
            loading = false
            loadingSites = true
            campsites = suspendCancellableCoroutine { continuation ->
                campsiteRepo.getCampsites(result.all.map { it.campsiteId }.distinct()) { continuation.resume(it) }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            error = e.message ?: "Could not load reservations."
        } finally {
            loading = false
            loadingSites = false
        }
    }
    key(entrantUid) {
        TripsContent(reservations, campsites, loading, loadingSites, error, saving, cancelError,
            onRetry = { refresh++ }, onCancel = { reservation ->
                if (!saving) {
                    saving = true
                    cancelError = null
                    scope.launch {
                        try {
                            suspendCancellableCoroutine<Unit> { continuation ->
                                repo.cancelForEntrant(reservation.id, entrantUid) { ok, message ->
                                    if (ok) continuation.resume(Unit)
                                    else continuation.resumeWithException(IllegalStateException(message ?: "Could not cancel reservation."))
                                }
                            }
                            NotificationController().sendNotification(
                                recipientId = entrantUid,
                                senderId = "system",
                                lotteryId = reservation.lotteryId,
                                message = "Your reservation for campsite ${reservation.campsiteId} has been cancelled.",
                                type = NotificationType.CANCELLATION
                            ) { _, _ -> }
                            // Replace the record so both the open details and list reflect the saved status.
                            reservations = OwnerReservations.from(reservations?.all.orEmpty().map {
                                if (it.id == reservation.id) Reservation.fromMap(it.id,
                                    it.toMap() + ("status" to ReservationStatus.CANCELLED.name)) else it
                            })
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            cancelError = e.message ?: "Could not cancel reservation. Please try again."
                        } finally {
                            saving = false
                        }
                    }
                }
            }, onClearCancelError = { cancelError = null })
    }
}

/** Stateless data inputs keep the trip controls testable without a live Firestore connection. */
@Composable
fun TripsContent(
    reservations: OwnerReservations?,
    campsites: Map<String, Campsite>,
    loading: Boolean,
    loadingSites: Boolean,
    error: String?,
    saving: Boolean,
    cancelError: String?,
    onRetry: () -> Unit,
    onCancel: (Reservation) -> Unit,
    onClearCancelError: () -> Unit = {}
) {
    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    var selectedId by rememberSaveable { mutableStateOf<String?>(null) }
    var showCancel by rememberSaveable { mutableStateOf(false) }
    val detail = reservations?.all?.firstOrNull { it.id == selectedId }
    BackHandler(enabled = selectedId != null) {
        if (!saving) { selectedId = null; showCancel = false; onClearCancelError() }
    }
    Scaffold(containerColor = Background) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            when {
                loading -> CircularProgressIndicator()
                error != null -> {
                    Text(error, color = MaterialTheme.colorScheme.error)
                    Button(onClick = onRetry) { Text("Retry") }
                }
                detail != null -> {
                    TextButton(enabled = !saving, onClick = { selectedId = null; onClearCancelError() }) { Text("Back to trips") }
                    Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text("Reservation details", style = MaterialTheme.typography.headlineSmall)
                        val campsite = campsites[detail.campsiteId]
                        Text(campsite?.name ?: "Campsite: ${detail.campsiteId}", style = MaterialTheme.typography.titleLarge)
                        Text("Status: ${detail.status.name.lowercase().replaceFirstChar { it.uppercase() }}")
                        Text("Check-in: ${detail.period.start}")
                        Text("Checkout: ${detail.period.end}")
                        Text("Guests: ${detail.guestCount?.toString() ?: "Not recorded"}")
                        PolicyAcceptanceText(detail.rulesAcceptedAt)
                        Text("Reservation ID: ${detail.id}")
                        if (loadingSites) {
                            Text("Loading campsite details…")
                        } else if (campsite == null) {
                            Text("Campsite details are unavailable. Your saved reservation is shown above.")
                            TextButton(onClick = onRetry, enabled = !saving) { Text("Retry campsite details") }
                        } else {
                            Text("Location: ${campsite.address}")
                            Text("Current campsite rules", style = MaterialTheme.typography.titleMedium)
                            Text(campsite.rulesAndPolicy.ifBlank { "No campsite rules provided." })
                            Text("Current cancellation policy", style = MaterialTheme.typography.titleMedium)
                            Text(campsite.cancellationPolicy.ifBlank { "No cancellation policy provided." })
                        }
                        ReservationReceiptButton(detail, campsite?.name ?: detail.campsiteId, enabled = !saving)
                        cancelError?.let {
                            Text(it, color = MaterialTheme.colorScheme.error)
                            TextButton(onClick = onRetry, enabled = !saving) { Text("Refresh reservation") }
                        }
                        if (detail.isActive()) {
                            Button(enabled = !saving, onClick = { showCancel = true; onClearCancelError() }) {
                                Text(if (saving) "Cancelling…" else "Cancel reservation")
                            }
                        } else if (detail.status == ReservationStatus.CANCELLED) {
                            Text("Your reservation has been cancelled. You can download its cancellation receipt above.")
                        }
                    }
                }
                else -> {
                    Text("My trips", style = MaterialTheme.typography.headlineSmall)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        listOf("Active", "Past", "Cancelled").forEachIndexed { index, label ->
                            FilterChip(selected = selectedTab == index, onClick = { selectedTab = index }, label = { Text(label) })
                        }
                    }
                    val list = when (selectedTab) {
                        0 -> reservations?.active.orEmpty()
                        1 -> reservations?.past.orEmpty()
                        else -> reservations?.cancelled.orEmpty() + reservations?.rejected.orEmpty()
                    }
                    if (list.isEmpty()) {
                        Text("No ${listOf("active", "past", "cancelled")[selectedTab]} reservations found.")
                    } else {
                        LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            items(list, key = { it.id }) { reservation ->
                                OutlinedCard(onClick = { selectedId = reservation.id; onClearCancelError() },
                                    modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(18.dp),
                                    border = BorderStroke(1.dp, BorderColor)) {
                                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Text(campsites[reservation.campsiteId]?.name ?: "Campsite: ${reservation.campsiteId}",
                                            style = MaterialTheme.typography.titleMedium)
                                        Text(reservation.status.name)
                                        Text("Dates: ${reservation.period.start} – ${reservation.period.end}")
                                        Text("Guests: ${reservation.guestCount?.toString() ?: "Not recorded"}")
                                        PolicyAcceptanceText(reservation.rulesAcceptedAt)
                                        Text("View reservation details")
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
    if (showCancel && detail != null) {
        AlertDialog(onDismissRequest = { if (!saving) showCancel = false },
            title = { Text("Cancel this reservation?") },
            text = { Text("This releases your reserved dates. You can download a cancellation receipt from this trip afterward.") },
            confirmButton = { TextButton(enabled = !saving, onClick = { showCancel = false; onCancel(detail) }) { Text("Confirm cancellation") } },
            dismissButton = { TextButton(enabled = !saving, onClick = { showCancel = false }) { Text("Keep reservation") } })
    }
}
