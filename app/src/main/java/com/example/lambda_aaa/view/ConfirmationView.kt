package com.example.lambda_aaa.view

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import coil.compose.AsyncImage
import com.example.lambda_aaa.controller.CampsiteManagementController
import com.example.lambda_aaa.controller.ProfileController
import com.example.lambda_aaa.model.Campsite
import com.example.lambda_aaa.model.CampsiteRepository
import com.example.lambda_aaa.model.UserProfile
import com.example.lambda_aaa.model.UserRepository
import com.example.lambda_aaa.ui.theme.Background

/** Moderation actions remain unavailable until the selected record has loaded. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ConfirmationView(
    navController: NavController,
    inputType: String,
    inputID: String,
    campsiteRepo: CampsiteRepository,
    userRepo: UserRepository,
    onClickAdminRating: (String) -> Unit,
    onBack: () -> Unit = {},
) {
    var campsite by remember(inputID, inputType) { mutableStateOf<Campsite?>(null) }
    var profile by remember(inputID, inputType) { mutableStateOf<UserProfile?>(null) }
    var loading by remember(inputID, inputType) { mutableStateOf(true) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var loadError by remember { mutableStateOf<String?>(null) }
    var reason by remember(inputID) { mutableStateOf("") }
    var retry by remember { mutableIntStateOf(0) }
    var confirmAction by remember { mutableStateOf<String?>(null) }
    val context = LocalContext.current
    BackHandler(enabled = busy) { }

    LaunchedEffect(inputID, inputType, retry) {
        loading = true
        loadError = null
        when (inputType) {
            "Campsite" -> campsiteRepo.getCampsite(inputID) { success, value, message ->
                campsite = value
                loadError = if (success && value != null) null else message ?: "Campsite not found."
                loading = false
            }
            "Profile" -> userRepo.getProfile(inputID) { success, value, message ->
                profile = value
                loadError = if (success && value != null) null else message ?: "Profile not found."
                loading = false
            }
            "Image" -> { loading = false }
            else -> { loadError = "Unknown moderation item."; loading = false }
        }
    }
    val imageLoading = inputType == "Image" && (campsiteRepo.isLoading || userRepo.isLoading)
    val imageError = if (inputType == "Image") campsiteRepo.errorMessage ?: userRepo.errorMessage else null
    val ready = !loading && !imageLoading && loadError == null && imageError == null && !busy
    val finish: (Boolean, String?) -> Unit = { success, message ->
        busy = false
        confirmAction = null
        if (success) onBack() else error = message ?: "Action failed. Please retry."
    }

    Scaffold(containerColor = Background, topBar = {
        TopAppBar(title = { Text("Review $inputType") }, navigationIcon = {
            IconButton(enabled = !busy, onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
            }
        })
    }) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)) {
            when {
                loading || imageLoading -> CircularProgressIndicator()
                loadError != null || imageError != null -> {
                    Text(loadError ?: imageError.orEmpty(), color = MaterialTheme.colorScheme.error)
                    Button(onClick = { retry++; if (inputType == "Image") { campsiteRepo.refresh(); userRepo.refresh() } }) { Text("Retry") }
                }
                else -> {
                    val photo = when (inputType) {
                        "Campsite" -> campsite?.imageUrl
                        "Profile" -> profile?.profilePhotoUrl
                        else -> inputID
                    }
                    if (!photo.isNullOrBlank()) AsyncImage(model = imageModel(photo), contentDescription = "$inputType image",
                        contentScale = ContentScale.Crop, modifier = Modifier.fillMaxWidth().height(200.dp))
                    Text(campsite?.name ?: profile?.name ?: "Image", style = MaterialTheme.typography.headlineSmall)
                    campsite?.let {
                        Text("Owner ID: ${it.ownerId}")
                        Text("Address: ${it.address}")
                        Text("Removing this campsite also removes it from associated lotteries. Review affected bookings before continuing.")
                        OutlinedButton(enabled = ready, onClick = { onClickAdminRating(inputID) }) { Text("View ratings and reviews") }
                    }
                    profile?.let {
                        Text("Roles: ${it.roles.joinToString()}")
                        Text("Profile ID: ${it.uid}")
                        it.banCheck?.takeIf(String::isNotBlank)?.let { ban -> Text("Banned: $ban") }
                        OutlinedTextField(reason, { reason = it }, enabled = ready,
                            label = { Text("Reason for banning") }, modifier = Modifier.fillMaxWidth())
                        OutlinedButton(enabled = ready && reason.isNotBlank(), onClick = { confirmAction = "Ban" }) { Text("Ban profile") }
                    }
                    if (inputType == "Image") {
                        Text("Used by ${campsiteRepo.campsiteImageNum(inputID)} campsite(s) and ${userRepo.profileImageNum(inputID)} profile(s).")
                    }
                    error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                    if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                    Button(enabled = ready, onClick = { confirmAction = "Delete" }) { Text("Delete $inputType") }
                }
            }
        }
    }
    confirmAction?.let { action ->
        AlertDialog(
            onDismissRequest = { if (!busy) confirmAction = null },
            title = { Text("$action $inputType?") },
            text = { Text(if (action == "Ban") "This removes the profile's campsite and waitlist participation and blocks access to the app." else "This permanently removes the selected $inputType. This cannot be undone.") },
            confirmButton = { TextButton(enabled = !busy, onClick = {
                busy = true
                error = null
                if (action == "Ban") {
                    val target = profile
                    if (target == null) finish(false, "Profile not loaded.")
                    else ProfileController(target).deleteProfileContent(context) { success, message ->
                        if (!success) finish(false, message)
                        else userRepo.updateProfile(target.copy(banCheck = reason.trim()), target.uid, finish)
                    }
                } else when (inputType) {
                    "Campsite" -> {
                        val target = campsite
                        if (target == null) finish(false, "Campsite not loaded.")
                        else CampsiteManagementController(target.cid, target.ownerId, false, campsiteRepo, context)
                            .deleteCampsite(target, onComplete = finish)
                    }
                    "Profile" -> {
                        val target = profile
                        if (target == null) finish(false, "Profile not loaded.")
                        else ProfileController(target).deleteProfileContent(context, true, finish)
                    }
                    "Image" -> campsiteRepo.removeImages(inputID) { success, message ->
                        if (!success) finish(false, message)
                        else userRepo.removeImages(inputID) { ok, result -> finish(ok, result) }
                    }
                    else -> finish(false, "Unknown moderation item.")
                }
            }) { Text(if (busy) "Working…" else action) } },
            dismissButton = { TextButton(enabled = !busy, onClick = { confirmAction = null }) { Text("Cancel") } },
        )
    }
}
