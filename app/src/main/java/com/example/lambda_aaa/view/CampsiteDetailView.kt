package com.example.lambda_aaa.view

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.lambda_aaa.R
import com.example.lambda_aaa.controller.CampsiteDetailController
import com.example.lambda_aaa.controller.LotteryJoinPhase
import com.example.lambda_aaa.controller.LotteryJoinState
import kotlinx.coroutines.delay
import com.example.lambda_aaa.model.Campsite
import com.example.lambda_aaa.model.Lottery
import com.example.lambda_aaa.model.QrCodeGenerator
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.foundation.Image
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.sp
import com.example.lambda_aaa.ui.theme.Background
import com.example.lambda_aaa.ui.theme.BorderColor
import com.example.lambda_aaa.ui.theme.HeaderColor
import com.example.lambda_aaa.ui.theme.SubText
import com.example.lambda_aaa.ui.theme.AddGreen
import com.example.lambda_aaa.ui.theme.FilterSelectColor

@Composable
fun CampsiteDetailView(
    campsiteDetailController: CampsiteDetailController,
    onBack: () -> Unit,
    onEdit: (() -> Unit)? = null,
    onLotteryUpdate: ((Lottery) -> Unit)? = null,
    onOpenWaitlist: ((String) -> Unit)? = null,
    onRate: (String) -> Unit,
    onClickAdminRating: (String) -> Unit,
) {
    LaunchedEffect(campsiteDetailController, onEdit == null) {
        campsiteDetailController.fetchCampsiteAndLottery()
        if (onEdit == null) {
            campsiteDetailController.identifyEntrant()
            while (true) {
                delay(60_000)
                campsiteDetailController.refreshEligibility()
            }
        }
    }
    CampsiteDetailContent(
        campsite = campsiteDetailController.campsite,
        isLoading = campsiteDetailController.isLoading,
        errorMessage = campsiteDetailController.errorMessage,
        onRetry = campsiteDetailController::fetchCampsiteAndLottery,
        onBack = onBack,
        onEdit = onEdit,
        lotteries = campsiteDetailController.lotteries,
        lotteriesLoading = campsiteDetailController.lotteriesLoading,
        lotteriesFailed = campsiteDetailController.lotteriesFailed,
        onRetryLotteries = campsiteDetailController::fetchLotteries,
        showJoinActions = onEdit == null,
        joinStates = campsiteDetailController.joinStates,
        identityLoading = campsiteDetailController.identityLoading,
        identityFailed = campsiteDetailController.identityFailed,
        onRetryIdentity = campsiteDetailController::identifyEntrant,
        onJoin = campsiteDetailController::joinLottery,
        onLeave = campsiteDetailController::leaveLottery,
        onRetryEntry = campsiteDetailController::refreshEntry,
        onLotteryUpdate = onLotteryUpdate,
        onOpenWaitlist = onOpenWaitlist,
        onRate = onRate,
        onClickAdminRating = onClickAdminRating,
    )
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun CampsiteDetailContent(
    campsite: Campsite?,
    isLoading: Boolean,
    errorMessage: String?,
    onRetry: () -> Unit,
    onBack: () -> Unit,
    onEdit: (() -> Unit)? = null,
    lotteries: List<Lottery> = emptyList(),
    lotteriesLoading: Boolean = false,
    lotteriesFailed: Boolean = false,
    onRetryLotteries: () -> Unit = {},
    showJoinActions: Boolean = false,
    joinStates: Map<String, LotteryJoinState> = emptyMap(),
    identityLoading: Boolean = false,
    identityFailed: Boolean = false,
    onRetryIdentity: () -> Unit = {},
    onJoin: (String) -> Unit = {},
    onLeave: (String) -> Unit = {},
    onRetryEntry: (String) -> Unit = {},
    onLotteryUpdate: ((Lottery) -> Unit)? = {},
    onOpenWaitlist: ((String) -> Unit)? = null,
    onRate: (String) -> Unit,
    onClickAdminRating: (String) -> Unit,
) {
    val context = LocalContext.current
    Scaffold(
        containerColor = Background,
        contentColor = HeaderColor,
        topBar = {
            CenterAlignedTopAppBar(
                title = { Text(stringResource(R.string.campsite_details), style = MaterialTheme.typography.titleMedium) },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface, titleContentColor = HeaderColor),
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back), tint = HeaderColor)
                    }
                },
            )
        },
    ) { padding ->
        when {
            isLoading -> Box(Modifier.fillMaxSize().padding(padding), Alignment.Center) {
                CircularProgressIndicator()
            }
            errorMessage != null || campsite == null -> Column(
                Modifier.fillMaxSize().padding(padding).padding(24.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(errorMessage ?: stringResource(R.string.campsite_not_found))
                Button(onClick = onRetry) { Text(stringResource(R.string.retry)) }
            }
            else -> Column(
                Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Surface(shape = RoundedCornerShape(18.dp), color = Background) {
                    Box(Modifier.fillMaxWidth().heightIn(min = 180.dp)) {
                        CampsiteImage(campsite, Modifier.matchParentSize())
                        Column(
                            Modifier.fillMaxWidth().align(Alignment.BottomStart)
                                .background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xDD243328))))
                                .padding(top = 36.dp, start = 16.dp, end = 16.dp, bottom = 16.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text(campsite.name, color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.SemiBold, modifier = Modifier.semantics { heading() })
                            Text(campsite.address.ifBlank { stringResource(R.string.location_unavailable) }, color = MaterialTheme.colorScheme.onSurface)
                            Text(ratingText(campsite = campsite), color = MaterialTheme.colorScheme.onSurface)
                        }
                    }
                }
                Text(occupancyText(campsite), fontWeight = FontWeight.Medium)
                if (campsite.tags.isNotEmpty()) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        campsite.tags.forEach { tag ->
                            Surface(shape = RoundedCornerShape(12.dp), color =
                                MaterialTheme.colorScheme.surface, contentColor = HeaderColor,
                                border = BorderStroke(1.dp, BorderColor)) {
                                Text(tag, Modifier.padding(horizontal = 12.dp, vertical = 8.dp))
                            }
                        }
                    }
                }
                DetailSection(stringResource(R.string.description), campsite.description)
                DetailSection(stringResource(R.string.rules_and_policy), campsite.rulesAndPolicy)
                DetailSection(stringResource(R.string.cancellation_policy), campsite.cancellationPolicy)

                Surface(
                    onClick = { onClickAdminRating(campsite.cid) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(41.dp),
                    shape = RoundedCornerShape(13.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, BorderColor)
                ) {
                    Box(
                        contentAlignment = Alignment.Center
                    ) {

                        Text(
                            text = "View Related Ratings/Reviews",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium,
                            color = HeaderColor
                        )
                    }
                }
                // Button to go to EntrantRatingView
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center
                ) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = AddGreen,
                        border = BorderStroke(1.dp, BorderColor),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Button(
                            onClick = { onRate(campsite.cid) },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onSurface
                            )
                        ) { Text("Rate Campsite") }
                    }
                }

                CampsiteLotteriesSection(
                    lotteries, lotteriesLoading, lotteriesFailed, onRetryLotteries,
                    showJoinActions, joinStates, identityLoading, identityFailed,
                    onRetryIdentity, onJoin, onLeave, onRetryEntry, onLotteryUpdate = { lottery ->
                        onLotteryUpdate?.invoke(lottery)},onOpenWaitlist = onOpenWaitlist
                )
                campsite.mapLocation?.let { point ->
                    OutlinedButton(
                        onClick = {
                            val location = "${point.latitude},${point.longitude}"
                            val uri = Uri.parse("geo:$location?q=" + Uri.encode("$location (${campsite.name})"))
                            try {
                                context.startActivity(Intent(Intent.ACTION_VIEW, uri))
                            } catch (_: ActivityNotFoundException) {
                                Toast.makeText(context, R.string.no_map_app, Toast.LENGTH_SHORT).show()
                            }
                        },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.outlinedButtonColors(containerColor = MaterialTheme.colorScheme.primary, contentColor = HeaderColor),
                    ) {
                        Icon(Icons.Default.LocationOn, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.view_on_map))
                    }
                }

                var showQr by remember { mutableStateOf(false) }
                val hasQr = !campsite.imageUrl.isNullOrBlank() && campsite.imageUrl!!.startsWith("data:image/")
                onEdit?.let { edit ->
                    Button(onClick = {
                        showQr = true
                        val existingUrl = campsite.imageUrl
                        if (existingUrl.isNullOrBlank() || !existingUrl.startsWith("data:image/")) {
                            val bitmap = QrCodeGenerator.generateBitmap("campsite://details/${campsite.cid}")
                            QrCodeGenerator.upload(campsite.cid, bitmap) { _, _ -> }
                        }
                    }, modifier = Modifier.fillMaxWidth()) {
                        Text(if (hasQr) "View QR Code" else "Generate QR Code")
                    }
                    Spacer(Modifier.height(8.dp))
                    Button(onClick = edit, modifier = Modifier.fillMaxWidth()) {
                        Text(stringResource(R.string.edit_campsite))
                    }
                }
                if (showQr && campsite != null) {
                    val qrBitmap = remember(campsite.cid, campsite.imageUrl) {
                        val existingUrl = campsite.imageUrl
                        if (!existingUrl.isNullOrBlank() && existingUrl.startsWith("data:image/")) {
                            QrCodeGenerator.base64ToBitmap(existingUrl)
                        } else {
                            null
                        } ?: QrCodeGenerator.generateBitmap("campsite://details/${campsite.cid}")
                    }
                    AlertDialog(
                        onDismissRequest = { showQr = false },
                        title = { Text("Campsite QR Code") },
                        text = {
                            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                Text("Scan this QR code to view campsite details.")
                                Image(
                                    bitmap = qrBitmap.asImageBitmap(),
                                    contentDescription = "Campsite QR Code",
                                    modifier = Modifier.size(200.dp)
                                )
                            }
                        },
                        confirmButton = {
                            TextButton(
                                onClick = {
                                    QrCodeGenerator.save(context, qrBitmap, campsite.name)
                                }
                            ) {
                                Text("Download JPG")
                            }
                        },
                        dismissButton = {
                            TextButton(onClick = { showQr = false }) {
                                Text("Close")
                            }
                        }
                    )
                }
            }
        }
    }
}

@Composable
internal fun CampsiteLotteriesSection(
    lotteries: List<Lottery>,
    isLoading: Boolean,
    failed: Boolean,
    onRetry: () -> Unit,
    showJoinActions: Boolean = false,
    joinStates: Map<String, LotteryJoinState> = emptyMap(),
    identityLoading: Boolean = false,
    identityFailed: Boolean = false,
    onRetryIdentity: () -> Unit = {},
    onJoin: (String) -> Unit = {},
    onLeave: (String) -> Unit = {},
    onRetryEntry: (String) -> Unit = {},
    onLotteryUpdate: (Lottery) -> Unit = {},
    onOpenWaitlist: ((String) -> Unit)? = null
) {
    Surface(shape = RoundedCornerShape(14.dp), color = FilterSelectColor, contentColor = HeaderColor) {
        Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {

            Text(stringResource(R.string.campsite_lotteries), fontWeight = FontWeight.SemiBold,
                modifier = Modifier.semantics { heading() })
            when {
                isLoading -> {
                    CircularProgressIndicator()
                    Text(stringResource(R.string.lotteries_loading))
                }
                failed -> {
                    Text(stringResource(R.string.lotteries_load_failed))
                    TextButton(onClick = onRetry) { Text(stringResource(R.string.retry)) }
                }
                lotteries.isEmpty() -> Text(stringResource(R.string.no_campsite_lotteries))
                else -> lotteries.forEachIndexed { index, lottery ->
                    if (index > 0) HorizontalDivider()
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(stringResource(R.string.campsite_lottery_number, index + 1),
                            fontWeight = FontWeight.Medium)
                        Text(lottery.bookingPeriod?.let {
                            stringResource(R.string.lottery_booking_period, it.start.toString(), it.end.toString())
                        } ?: stringResource(R.string.lottery_booking_unavailable))
                        Text(lottery.registrationPeriod?.let {
                            stringResource(R.string.lottery_registration_period, it.start.toString(), it.end.toString())
                        } ?: stringResource(R.string.lottery_registration_unavailable))
                        Text(stringResource(R.string.lottery_winner_count, lottery.numWinners))
                        if (showJoinActions) {
                            when {
                                identityLoading -> Text(stringResource(R.string.lottery_identifying))
                                identityFailed -> {
                                    Text(stringResource(R.string.lottery_identity_failed))
                                    TextButton(onClick = onRetryIdentity) { Text(stringResource(R.string.retry)) }
                                }
                                else -> LotteryJoinAction(
                                    joinStates[lottery.id] ?: LotteryJoinState(LotteryJoinPhase.CHECKING),
                                    onJoin = { onJoin(lottery.id) },
                                    onRetry = { onRetryEntry(lottery.id) },
                                    onLeave = { onLeave(lottery.id) },
                                )
                            }
                        } else {
                            when {
                                identityLoading -> Text(stringResource(R.string.lottery_identifying))
                                identityFailed -> {
                                    Text(stringResource(R.string.lottery_identity_failed))
                                    TextButton(onClick = onRetryIdentity) { Text(stringResource(R.string.retry)) }
                                }

                                else -> {
                                    Button(onClick = {onLotteryUpdate(lottery) } ) {
                                        Text("Edit Lottery")
                                    }

                                    if (onOpenWaitlist != null) {
                                        Button(onClick = { onOpenWaitlist(lottery.id) }) { Text("View waitlist") }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DetailSection(title: String, value: String) {
    Surface(shape = RoundedCornerShape(14.dp), color = MaterialTheme.colorScheme.surface, contentColor = MaterialTheme.colorScheme.onSurface,
        border = BorderStroke(1.dp, BorderColor)) {
        Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(title, fontWeight = FontWeight.SemiBold, modifier = Modifier.semantics { heading() })
            Text(value.ifBlank { stringResource(R.string.not_provided) })
        }
    }
}

@Composable
internal fun LotteryJoinAction(state: LotteryJoinState, onJoin: () -> Unit, onRetry: () -> Unit, onLeave: () -> Unit = {}) {
    val label = when (state.phase) {
        LotteryJoinPhase.CHECKING -> R.string.lottery_checking_entry
        LotteryJoinPhase.READY -> R.string.lottery_join
        LotteryJoinPhase.JOINING -> R.string.lottery_joining
        LotteryJoinPhase.JOINED -> R.string.lottery_leave
        LotteryJoinPhase.NOT_OPEN -> R.string.lottery_not_open
        LotteryJoinPhase.CLOSED -> R.string.lottery_closed
        LotteryJoinPhase.UNAVAILABLE -> R.string.lottery_unavailable
        LotteryJoinPhase.FULL -> R.string.lottery_full
        LotteryJoinPhase.ERROR -> R.string.lottery_entry_error
        LotteryJoinPhase.FINISHED -> R.string.lottery_finished
    }
    Button(onClick = if (state.phase == LotteryJoinPhase.JOINED) onLeave else onJoin,
        enabled = state.phase == LotteryJoinPhase.READY || state.phase == LotteryJoinPhase.JOINED,
        modifier = Modifier.fillMaxWidth()) {
        Text(stringResource(label))
    }
    state.message?.let { Text(it) }
    if (state.phase == LotteryJoinPhase.ERROR || state.phase == LotteryJoinPhase.FULL) {
        TextButton(onClick = onRetry) { Text(stringResource(R.string.retry)) }
    }
}
