package com.example.lambda_aaa.view

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.lambda_aaa.model.Reservation
import com.example.lambda_aaa.model.ReservationRepository
import com.example.lambda_aaa.model.OwnerReservations
import com.example.lambda_aaa.model.NotificationType
import com.example.lambda_aaa.controller.NotificationController
import com.example.lambda_aaa.ui.theme.Background
import com.example.lambda_aaa.ui.theme.BorderColor
import com.example.lambda_aaa.ui.theme.HeaderColor
import com.example.lambda_aaa.ui.theme.SubText
import com.example.lambda_aaa.ui.theme.AddGreen
import com.example.lambda_aaa.ui.theme.FilterSelectColor
import com.example.lambda_aaa.ui.theme.SelectColor

/**
 * Displays Trips screen in the Entrant Dashboard with two tabs containing Active Reservations and Past Reservations
 * Opens Details View when a reservation is clicked
 * Collaborators: ReservationRepository, OwnerReservations, Reservation, ReservationDetailsView
 */
@Composable
fun TripsView(entrantUid: String) {
    var selected by remember { mutableStateOf(0) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var reservations by remember { mutableStateOf<OwnerReservations?>(null) }
    var selectedReservation by remember { mutableStateOf<Reservation?>(null) }
    val repo = remember { ReservationRepository() }
    val context = LocalContext.current
    fun reload() {
        loading = true
        repo.getEntrantReservations(entrantUid) { success, ownerRes, msg ->
            loading = false
            if (success) {
                reservations = ownerRes
            } else {
                error = msg ?: "Failed to load reservations."
            }
        }
    }
    LaunchedEffect(entrantUid) {
        reload()
    }
    if (selectedReservation != null) {
        ReservationDetailsView(
            reservation = selectedReservation!!,
            onBack = { selectedReservation = null },
            onCancel = {
                val targetRes = selectedReservation!!
                repo.cancel(targetRes.id) { success, msg ->
                    if (success) {
                        NotificationController().sendNotification(
                            recipientId = entrantUid,
                            senderId = "system",
                            lotteryId = targetRes.lotteryId,
                            message = "Your reservation for campsite ${targetRes.campsiteId} has been cancelled.",
                            type = NotificationType.CANCELLATION
                        ) { _, _ -> }
                        Toast.makeText(context, "Reservation cancelled", Toast.LENGTH_SHORT).show()
                        selectedReservation = null
                        reload()
                    } else {
                        Toast.makeText(context, msg ?: "Cancellation failed", Toast.LENGTH_SHORT).show()
                    }
                }
            }
        )
        return
    }
    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = Background,
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(Background)
                .padding(innerPadding)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 16.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Tab(
                        text = "Active reservations",
                        selected = selected == 0,
                        onClick = { selected = 0 },
                        modifier = Modifier.weight(1f)
                    )
                    Tab(
                        text = "Past reservations",
                        selected = selected == 1,
                        onClick = { selected = 1 },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
            HorizontalDivider(color = BorderColor, thickness = 1.dp)
            when {
                loading -> Box(Modifier.fillMaxSize(), Alignment.Center) {
                    CircularProgressIndicator()
                }
                error != null -> Box(Modifier.fillMaxSize(), Alignment.Center) {
                    Text(error!!, color = MaterialTheme.colorScheme.error)
                }
                else -> {
                    val list = if (selected == 0) reservations?.active.orEmpty() else reservations?.past.orEmpty()
                    if (list.isEmpty()) {
                        Box(Modifier.fillMaxSize().padding(24.dp), Alignment.Center) {
                            Text(
                                text = if (selected == 0) "No active reservations found." else "No past reservations found.",
                                color = SubText,
                                fontSize = 14.sp
                            )
                        }
                    } else {
                        LazyColumn(
                            modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            items(list) { reservation ->
                                Card(
                                    reservation = reservation,
                                    onClick = { selectedReservation = reservation }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
/**
 * Generates a tab for reservations in the Trips tab
 */
@Composable
private fun Tab(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .height(42.dp)
            .clickable { onClick() },
        color = if (selected) SelectColor else MaterialTheme.colorScheme.surface,
        contentColor = if (selected) MaterialTheme.colorScheme.surface else HeaderColor,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, if (selected) SelectColor else BorderColor)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = text,
                fontSize = 12.sp,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
            )
        }
    }
}
/**
 * Generates a Card for individual reservations which displays campsite details
 * Collaborators: Reservation, PolicyAcceptanceText
 */
@Composable
private fun Card(
    reservation: Reservation,
    onClick: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() },
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(1.dp, BorderColor)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Campsite: ${reservation.campsiteId}",
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = HeaderColor
                )
                Surface(
                    color = FilterSelectColor,
                    shape = RoundedCornerShape(50.dp)
                ) {
                    Text(
                        text = reservation.status.name,
                        fontSize = 11.sp,
                        color = HeaderColor,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }
            Text(
                text = "Dates: ${reservation.period.start} – ${reservation.period.end}",
                fontSize = 12.sp,
                color = SubText
            )
            PolicyAcceptanceText(reservation.rulesAcceptedAt)
        }
    }
}
