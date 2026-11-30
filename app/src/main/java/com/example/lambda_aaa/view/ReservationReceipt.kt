package com.example.lambda_aaa.view

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.platform.LocalContext
import com.example.lambda_aaa.model.Reservation
import com.example.lambda_aaa.model.ReservationStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Instant

/** The same saved record supplies booking and cancellation receipts. */
internal fun reservationReceiptCsv(reservation: Reservation, campsiteName: String): String {
    fun cell(value: String): String {
        // Spreadsheet apps must treat user-entered campsite names as text, never as formulas.
        val safe = if (value.trimStart().firstOrNull() in listOf('=', '+', '-', '@')) "'$value" else value
        return "\"${safe.replace("\"", "\"\"")}\""
    }
    val header = listOf("Reservation ID", "Status", "Campsite", "Campsite ID", "Check-in",
        "Checkout", "Guests", "Policy accepted at (UTC)")
    val values = listOf(reservation.id, reservation.status.name, campsiteName,
        reservation.campsiteId, reservation.period.start.toString(), reservation.period.end.toString(),
        reservation.guestCount?.toString() ?: "Not recorded",
        reservation.rulesAcceptedAt?.let { Instant.ofEpochSecond(it.seconds, it.nanoseconds.toLong()).toString() }
            ?: "Not recorded")
    return header.joinToString(",", transform = ::cell) + "\r\n" +
        values.joinToString(",", transform = ::cell) + "\r\n"
}

@Composable
fun ReservationReceiptButton(reservation: Reservation, campsiteName: String, enabled: Boolean = true) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var writing by remember { mutableStateOf(false) }
    var message by remember(reservation.id, reservation.status) { mutableStateOf<String?>(null) }
    var failed by remember { mutableStateOf(false) }
    // Capture the selected receipt before the system picker opens.
    var pendingCsv by rememberSaveable { mutableStateOf<String?>(null) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        if (uri != null && pendingCsv != null) {
            val csv = pendingCsv!!
            writing = true
            scope.launch {
                val result = withContext(Dispatchers.IO) {
                    runCatching {
                        val stream = context.contentResolver.openOutputStream(uri)
                            ?: error("The selected file could not be opened.")
                        stream.bufferedWriter(Charsets.UTF_8).use { it.write(csv) }
                    }
                }
                failed = result.isFailure
                message = if (result.isSuccess) "Receipt saved." else "Could not save receipt. Please try again."
                writing = false
                pendingCsv = null
            }
        } else pendingCsv = null
    }
    OutlinedButton(enabled = enabled && !writing, onClick = {
        message = null
        pendingCsv = reservationReceiptCsv(reservation, campsiteName)
        val kind = if (reservation.status == ReservationStatus.CANCELLED) "cancellation" else "reservation"
        launcher.launch("$kind-${reservation.id.replace(Regex("[^A-Za-z0-9_-]"), "_")}.csv")
    }) {
        Text(if (writing) "Saving receipt…" else if (reservation.status == ReservationStatus.CANCELLED)
            "Download cancellation receipt (CSV)" else "Download receipt (CSV)")
    }
    message?.let { Text(it, color = if (failed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface) }
}
