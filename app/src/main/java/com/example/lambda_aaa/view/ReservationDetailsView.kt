package com.example.lambda_aaa.view

import android.content.ContentValues
import android.content.Context
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.lambda_aaa.model.CsvFormatter
import com.example.lambda_aaa.model.Reservation
import com.example.lambda_aaa.model.ReservationStatus
import com.example.lambda_aaa.ui.theme.Background
import com.example.lambda_aaa.ui.theme.BorderColor
import com.example.lambda_aaa.ui.theme.FilterSelectColor
import com.example.lambda_aaa.ui.theme.HeaderColor
import com.example.lambda_aaa.ui.theme.SubText
import java.io.File
import java.io.FileOutputStream

/**
 * Renders the reservation details screen which displays campsite details
 * Options to cancel or download a reservation
 * Collaborators: Reservation, CsvFormatter, save, PolicyAcceptanceText
 */
@Composable
fun ReservationDetailsView(
    reservation: Reservation,
    onBack: () -> Unit,
    onCancel: () -> Unit
) {
    var show by remember { mutableStateOf(false) }
    val context = LocalContext.current
    BackHandler { onBack() }
    val dismiss = { show = false }
    if (show) {
        AlertDialog(
            onDismissRequest = dismiss,
            title = { Text("Cancel Reservation") },
            text = { Text("Are you sure you want to cancel this reservation?") },
            confirmButton = {
                Button(
                    onClick = {
                        dismiss()
                        onCancel()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) {
                    Text("Cancel Reservation")
                }
            },
            dismissButton = {
                TextButton(onClick = dismiss) {
                    Text("Go back")
                }
            }
        )
    }
    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = Background,
        topBar = {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBack) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Back",
                        tint = HeaderColor
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Reservation Details",
                    fontSize = 18.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = HeaderColor
                )
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(Background)
                .padding(innerPadding)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                color = MaterialTheme.colorScheme.surface,
                shape = RoundedCornerShape(18.dp),
                border = BorderStroke(1.dp, BorderColor)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Status",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium,
                            color = SubText
                        )
                        Surface(
                            color = FilterSelectColor,
                            shape = RoundedCornerShape(50.dp)
                        ) {
                            Text(
                                text = reservation.status.name,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = HeaderColor,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                            )
                        }
                    }
                    HorizontalDivider(color = BorderColor, thickness = 1.dp)
                    Detail(label = "Campsite ID", value = reservation.campsiteId)
                    Detail(label = "Lottery ID", value = reservation.lotteryId)
                    Detail(label = "Dates", value = "${reservation.period.start} – ${reservation.period.end}")
                    if (reservation.guestCount != null) {
                        Detail(label = "Guests", value = "${reservation.guestCount}")
                    }
                    PolicyAcceptanceText(reservation.rulesAcceptedAt)
                }
            }
            Button(
                onClick = {
                    val csv = CsvFormatter.formatReservation(reservation)
                    val filename = "Reservation_${reservation.id.take(8)}.csv"
                    save(context, csv, filename)
                },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
            ) {
                Text("Download CSV", fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            }
            if (!reservation.isPast() && reservation.status == ReservationStatus.ACTIVE) {
                Button(
                    onClick = { show = true },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) {
                    Text("Cancel Reservation", fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}
/**
 * Saves the generated CSV reservation to the device's Downloads folder
 * Collaborators: Context, MediaStore, ContentValues, Environment, Toast, File, FileOutputStream
 */
private fun save(context: Context, csvContent: String, filename: String) {
    var success = false
    try {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val resolver = context.contentResolver
            val contentValues = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, filename)
                put(MediaStore.MediaColumns.MIME_TYPE, "text/csv")
                put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
            }
            val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, contentValues)
            if (uri != null) {
                resolver.openOutputStream(uri)?.use { out ->
                    out.write(csvContent.toByteArray())
                    success = true
                }
            }
        } else {
            val downloadsDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
            val file = File(downloadsDir, filename)
            FileOutputStream(file).use { out ->
                out.write(csvContent.toByteArray())
                success = true
            }
        }
    } catch (_: Exception) {
        success = false
    }
    val msg = if (success) "Downloaded '$filename'." else "Failed to save."
    Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
}
/**
 * Generates a detail row for reservation details
 */
@Composable
private fun Detail(label: String, value: String) {
    Column {
        Text(
            text = label,
            fontSize = 12.sp,
            color = SubText,
            fontWeight = FontWeight.Medium
        )
        Text(
            text = value,
            fontSize = 14.sp,
            color = HeaderColor,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(top = 2.dp)
        )
    }
}
