package com.example.lambda_aaa.view

import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import com.example.lambda_aaa.model.BookingRepository
import com.example.lambda_aaa.model.Lottery
import kotlinx.coroutines.CancellationException
import com.example.lambda_aaa.model.EntrantLotteriesViewModel
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.Spacer
import androidx.compose.material3.MaterialTheme
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Text
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.foundation.lazy.items
import androidx.compose.ui.Alignment
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material3.*
import com.example.lambda_aaa.model.LotteryItem
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.filled.Close
import androidx.compose.ui.text.style.TextAlign
import java.time.format.DateTimeFormatter
import com.example.lambda_aaa.model.DateRange

/**
 * Screen for entrants lottery
 */
@Composable
fun EntrantLotteryView(
    userId: String,
    onOpenBooking: (String) -> Unit,
    viewModel: EntrantLotteriesViewModel = viewModel()
) {
    val state = viewModel.uiState
    var showingWon by rememberSaveable { mutableStateOf(false) }
    var selectedId by rememberSaveable { mutableStateOf<String?>(null) }
    val selected = state.lotteries.find { it.lottery.id == selectedId }

    LaunchedEffect(Unit) { viewModel.load() }

    if (selected != null) {
        BackHandler { selectedId = null }
        LotteryDetailsScreen(item = selected, onClose = { selectedId = null })
    } else {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(16.dp)
        ) {
            Text(
                text = "Lottery",
                style = MaterialTheme.typography.headlineLarge,
                fontWeight = FontWeight.Bold
            )

            Spacer(Modifier.height(16.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = !showingWon, onClick = { showingWon = false }, label = { Text("Open lotteries") })
                FilterChip(selected = showingWon, onClick = { showingWon = true }, label = { Text("Won lotteries") })
            }
            if (showingWon) {
                WonLotteries(userId, onOpenBooking)
            } else when {
                state.isLoading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
                state.error != null -> Text(state.error, color = MaterialTheme.colorScheme.error)
                state.lotteries.isEmpty() -> Text("No lotteries are open for registration right now.")
                else -> LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(state.lotteries, key = { it.lottery.id }) { item ->
                        LotteryCard(
                            item = item,
                            onClick = { selectedId = item.lottery.id }
                        )
                    }
                }
            }
        }
    }
}

/**
 * Displays lottery details when lottery is clicked on
 * @param item stores lottery and its associated campsite names
 */
@Composable
fun LotteryDetailsScreen(item: LotteryItem, onClose: () -> Unit) {
    val lottery = item.lottery

    Column(Modifier.fillMaxSize()) {
        // Top bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onClose) {
                Icon(Icons.Default.Close, contentDescription = "Close")
            }
            Text(
                text = lottery.name,
                style = MaterialTheme.typography.titleMedium,
                textAlign = TextAlign.Center,
                modifier = Modifier.weight(1f)
            )
            Spacer(Modifier.width(48.dp)) // balances the close button so the title stays centred
        }

        Column(
            modifier = Modifier
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            DetailRow("Campsites", item.campsiteNames.ifBlank { "Not available" })
            DetailRow("Registration period", lottery.registrationPeriod.display())
            DetailRow("Booking period", lottery.bookingPeriod.display())
            DetailRow("Number of winners", lottery.numWinners.toString())
            DetailRow("Waitlist capacity", lottery.waitlistCapacity.toString())
        }
    }
}

/**
 * Helper function that displays each line in LotteryDetailScreen
 */
@Composable
private fun DetailRow(label: String, value: String) {
    Column {
        Text(
            label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(value, style = MaterialTheme.typography.bodyLarge)
    }
}

private val dateFormat = DateTimeFormatter.ofPattern("MMM d, yyyy")

private fun DateRange?.display(): String =
    this?.let { "${it.start.format(dateFormat)} – ${it.end.format(dateFormat)}" } ?: "Not set"

@Composable
private fun WonLotteries(userId: String, onOpenBooking: (String) -> Unit) {
    val repository = remember { BookingRepository() }
    var lotteries by remember { mutableStateOf<List<Lottery>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var refresh by remember { mutableStateOf(0) }
    LaunchedEffect(userId, refresh) {
        loading = true
        error = null
        try { lotteries = repository.wonLotteries(userId) }
        catch (e: Exception) {
            if (e is CancellationException) throw e
            error = e.message ?: "Could not load won lotteries."
        } finally { loading = false }
    }
    when {
        loading -> CircularProgressIndicator()
        error != null -> Column {
            Text(error!!, color = MaterialTheme.colorScheme.error)
            Button(onClick = { refresh++ }) { Text("Retry") }
        }
        lotteries.isEmpty() -> Text("You have no winning opportunities yet.")
        else -> LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(lotteries, key = { it.id }) { lottery ->
                OutlinedButton(onClick = { onOpenBooking(lottery.id) }, modifier = Modifier.fillMaxWidth()) {
                    Column { Text(lottery.name); Text("View available dates or your reservation") }
                }
            }
        }
    }
}
