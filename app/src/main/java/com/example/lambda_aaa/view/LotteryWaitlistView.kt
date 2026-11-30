/**
 * Code for implementing the Lottery Waitlist Screen as show on the GUI mockup found in GitHub
 */

package com.example.lambda_aaa.view

import android.util.Log
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.CancellationException
import java.util.UUID
import com.example.lambda_aaa.model.NotificationRepository
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardBackspace
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import android.widget.Toast
import androidx.compose.ui.platform.LocalContext
import com.example.lambda_aaa.controller.DrawController
import com.example.lambda_aaa.model.Lottery
import androidx.navigation.NavController
import com.example.lambda_aaa.model.LotteryEntry
import com.example.lambda_aaa.model.UserProfile
import com.google.firebase.Firebase
import com.google.firebase.firestore.firestore
import kotlinx.coroutines.tasks.await
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.TextButton
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import com.example.lambda_aaa.model.LotteryRepository
import com.example.lambda_aaa.ui.theme.Background
import com.example.lambda_aaa.ui.theme.BorderColor
import com.example.lambda_aaa.ui.theme.HeaderColor
import com.example.lambda_aaa.ui.theme.SubText
import com.example.lambda_aaa.ui.theme.AddGreen
import com.example.lambda_aaa.ui.theme.FilterSelectColor
import com.example.lambda_aaa.ui.theme.SelectColor
import androidx.compose.material3.MaterialTheme
import com.example.lambda_aaa.model.EntrantStatus
import androidx.compose.foundation.lazy.items
import androidx.compose.ui.text.style.TextAlign


/**
 * Implements the UI from the GitHub GUI mockup of Lottery Waitlist Screen
 *
 * @param lotteryWaitlistNavController the controller that handles navigation into and out of
 * LotteryWaitlistView
 */
@Composable
fun LotteryWaitlistView(
    lotteryWaitlistNavController: NavController,
    lotteryId: String,
    ownerId: String
) {

    var loadError by remember(lotteryId) { mutableStateOf<String?>(null) }
    var drawing by remember(lotteryId) { mutableStateOf(false) }
    var drawFinished by remember(lotteryId) { mutableStateOf(false) }
    var retryKey by remember(lotteryId) { mutableIntStateOf(0) }
    val scope = rememberCoroutineScope()
    val entries = remember(lotteryId) { mutableStateListOf<LotteryEntry>() }
    val entrants = remember(lotteryId) { mutableStateListOf<EntrantStatus>() }
    //val entriesStatus = remember(lotteryId) { mutableStateListOf<String>() }
    var numEntries by remember(lotteryId) { mutableIntStateOf(0) }
    var numWinners by remember(lotteryId) { mutableIntStateOf(0) }
    var currentLottery by remember { mutableStateOf<Lottery?>(null) }
    val context = LocalContext.current
    val lotteryDB = remember { LotteryRepository() }

    DisposableEffect(lotteryDB) {
        onDispose { lotteryDB.close() }
    }

    LaunchedEffect(lotteryId, retryKey) {
        lotteryDB.getLottery(lotteryId) { success, lottery, msg ->
            if (success && lottery != null) {
                numWinners = lottery.numWinners
                currentLottery = lottery
                loadError = null
            } else {
                loadError = msg ?: "Could not load lottery."
            }
        }
    }

    // Both manual and scheduled draws update this listener without reopening the page.
    DisposableEffect(lotteryId, retryKey) {
        var namesJob: kotlinx.coroutines.Job? = null
        val listener = Firebase.firestore.collection("lottery_entries")
            .whereEqualTo("lotteryId", lotteryId)
            .addSnapshotListener { snapshot, error ->
                namesJob?.cancel()
                if (error != null) {
                    loadError = error.message ?: "Could not load waitlist."
                    return@addSnapshotListener
                }
                val fresh = snapshot?.documents.orEmpty().mapNotNull { doc ->
                    runCatching { doc.toObject(LotteryEntry::class.java)?.copy(id = doc.id) }.getOrNull()
                }
                entries.clear()
                entries.addAll(fresh)
                if (fresh.any { it.status.name !in listOf("WAITING", "WITHDRAWN") }) drawFinished = true
                numEntries = fresh.size
                namesJob = scope.launch {
                    val rows = fresh.map { entry ->
                        val name = try {
                            Firebase.firestore.collection("users").document(entry.userId)
                                .get().await().getString("name") ?: "Unknown entrant"
                        } catch (cancelled: CancellationException) {
                            throw cancelled
                        } catch (_: Exception) {
                            "Unknown entrant"
                        }
                        EntrantStatus(name = name, status = entry.status.name)
                    }
                    entrants.clear()
                    entrants.addAll(rows)
                }
            }
        onDispose {
            namesJob?.cancel()
            listener.remove()
        }
    }


    var showNotifyDialog by rememberSaveable { mutableStateOf(false) }
    val notificationRepo = remember { NotificationRepository() }
    var broadcastId by rememberSaveable(lotteryId) { mutableStateOf("") }
    var sending by remember { mutableStateOf(false) }
    var sendError by rememberSaveable { mutableStateOf("") }
    var feedback by rememberSaveable { mutableStateOf("") }
    var notificationMessage by rememberSaveable { mutableStateOf("") }
    var statusOption by remember { mutableIntStateOf(0) }
    val filteredEntrants = when (statusOption) {
        1 -> entrants.filter { it.status == "WAITING" }
        2 -> entrants.filter { it.status == "WITHDRAWN" }
        else -> entrants.toList()
    }


    Scaffold(
        containerColor = Background,
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .background(Background)
        ) {
            HorizontalDivider(color = BorderColor, thickness = 1.dp)

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(62.dp)
                    .background(MaterialTheme.colorScheme.surface)
                    .padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {

                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, BorderColor),
                    modifier = Modifier.size(40.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.KeyboardBackspace,
                            contentDescription = "Backspace",
                            tint = HeaderColor,
                            modifier = Modifier.size(20.dp).clickable {
                                lotteryWaitlistNavController.popBackStack()
                            },
                        )
                    }
                }

                Row(
                    modifier = Modifier.width(300.dp),
                    horizontalArrangement = Arrangement.Center
                ) {
                    Text(
                        "Lottery Waitlist",
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 14.sp
                    )
                }

            }

            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 16.dp)
                    .padding(top = 20.dp, bottom = 20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                loadError?.let { error ->
                    item {
                        Text(error, color = MaterialTheme.colorScheme.error)
                        TextButton(onClick = { retryKey++ }) { Text("Retry") }
                    }
                }


                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column {
                            Text(
                                text = if (currentLottery?.isRegistrationOpen() ?: false) "REGISTRATION IS OPEN"
                                else if (currentLottery?.isRegistrationEnded() ?: false) "REGISTRATION HAS ENDED"
                                else "REGISTRATION IS CLOSED",

                                fontSize = 13.sp,
                                color = SubText,
                                fontWeight = FontWeight.Medium
                            )

                            Text(
                                text = "$numEntries entrants",
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }

                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = FilterSelectColor,
                            contentColor = HeaderColor,
                            modifier = Modifier.fillMaxWidth(0.3f),
                        ) {
                            Text(
                                "$numWinners winners",
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 13.sp,
                                modifier = Modifier.padding(4.dp)
                            )
                        }
                    }
                }

                item { Spacer(modifier = Modifier.width(10.dp)) }

                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = AddGreen,
                            border = BorderStroke(1.dp, BorderColor),
                            modifier = Modifier.fillMaxWidth().height(45.dp)
                                .clickable(enabled = !drawing && !drawFinished && currentLottery?.isRegistrationEnded() == true) {
                                    currentLottery?.let { lottery ->
                                        drawing = true
                                        DrawController().draw(lottery) { success, msg ->
                                            drawing = false
                                            if (success) drawFinished = true
                                            Toast.makeText(context, msg ?: (if (success) "Draw completed." else "Draw failed."), Toast.LENGTH_LONG).show()
                                        }
                                    }
                                },
                        ) {

                            Box(
                                modifier = Modifier.fillMaxSize(),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = if (drawing) "Drawing…" else if (drawFinished) "Draw completed" else if (currentLottery?.isRegistrationEnded() == true) "Draw winners" else "Draw after registration closes",
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.surface
                                )
                            }

                        }
                    }
                }


                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            "Entrants",
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 16.sp
                        )

                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, BorderColor),
                            modifier = Modifier.fillMaxWidth(0.28f)
                                .clickable {
                                    statusOption += 1

                                    if (statusOption > 2) {
                                        statusOption = 0
                                    }
                                },
                        ) {
                            Text(
                                text = when (statusOption) {
                                    0 -> "All statuses"
                                    1 -> "Waiting"
                                    else -> "Withdrawn"
                                },
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 13.sp,
                                modifier = Modifier.padding(5.dp),
                                textAlign = TextAlign.Center
                            )
                        }


                    }
                }

                item { Spacer(modifier = Modifier.width(10.dp)) }

                if (!filteredEntrants.isEmpty()) {

                    items(filteredEntrants) { user ->

                        val userInitials = getInitials(user.name)

                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, BorderColor),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier.background(
                                        color = FilterSelectColor,
                                        shape = CircleShape
                                    )
                                ) {
                                    Text(
                                        userInitials,
                                        fontSize = 16.sp,
                                        modifier = Modifier.padding(5.dp)
                                    )
                                }

                                Spacer(modifier = Modifier.width(8.dp))

                                Column() {

                                    Text(
                                        user.name,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 16.sp
                                    )

                                    Text(
                                        user.status,
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 13.sp,
                                        color = SubText,
                                    )

                                }
                            }

                        }
                    }
                } else {
                    item {

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Text(
                                "No Entrants Found",
                                fontWeight = FontWeight.Bold,
                                fontSize = 24.sp
                            )
                        }
                    }

                }



                if (feedback.isNotEmpty()) item { Text(feedback) }
                item {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, BorderColor),
                        modifier = Modifier.fillMaxWidth(1f)
                    ) {
                        Button(
                            onClick = { showNotifyDialog = true },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.surface,
                                contentColor = MaterialTheme.colorScheme.onSurface
                            )
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.Send,
                                contentDescription = null,
                                modifier = Modifier.size(ButtonDefaults.IconSize)
                            )

                            Spacer(modifier = Modifier.size(ButtonDefaults.IconSpacing))

                            Text("Notify waitlist")
                        }
                    }
                }

            }


        }
    }

    if (showNotifyDialog) {
        AlertDialog(
            onDismissRequest = { if (!sending) showNotifyDialog = false },
            title = { Text(if (broadcastId.isEmpty()) "Notify waitlist" else "Confirm notification") },
            text = {
                Column {
                    Text("Recipients: entrants currently waiting for this lottery with notifications enabled.")
                    if (broadcastId.isEmpty()) {
                        OutlinedTextField(value = notificationMessage,
                            onValueChange = { notificationMessage = it }, label = { Text("Message") })
                    } else {
                        Text(notificationMessage.trim())
                    }
                    if (sendError.isNotEmpty()) Text(sendError)
                }
            },
            confirmButton = {
                TextButton(enabled = !sending && notificationMessage.isNotBlank(), onClick = {
                    if (broadcastId.isEmpty()) {
                        broadcastId = UUID.randomUUID().toString()
                    } else {
                        sending = true
                        sendError = ""
                        scope.launch {
                            try {
                                val count = notificationRepo.sendWaitlistBroadcast(
                                    ownerId, lotteryId, notificationMessage, broadcastId)
                                feedback = if (count == 0) "No eligible waitlist entrants."
                                    else "Notification sent to $count waitlist entrant(s)."
                                showNotifyDialog = false
                                notificationMessage = ""
                                broadcastId = ""
                            } catch (cancelled: CancellationException) {
                                throw cancelled
                            } catch (e: Exception) {
                                sendError = e.localizedMessage ?: "Could not finish sending."
                            } finally {
                                sending = false
                            }
                        }
                    }
                }) {
                    Text(when {
                        sending -> "Sending…"
                        broadcastId.isEmpty() -> "Preview"
                        sendError.isNotEmpty() -> "Retry"
                        else -> "Send"
                    })
                }
            },
            dismissButton = {
                TextButton(enabled = !sending, onClick = {
                    if (broadcastId.isNotEmpty() && sendError.isEmpty()) broadcastId = ""
                    else showNotifyDialog = false
                }) { Text(if (broadcastId.isNotEmpty() && sendError.isEmpty()) "Edit" else "Close") }
            }
        )
    }
}


/**
 * Helper function to extract the Entrant's initials for display
 *
 * @param name the name of the Entrant whose initials are to be extracted
 * @return the initials of the Entrant as a string of capital characters
 */
// removed private modifier otherwise it raises error
fun getInitials(name: String) : String {
    val cleanName = name.trim()
    val initials = cleanName.filter { it.isUpperCase() }
    return initials
}
