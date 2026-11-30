package com.example.lambda_aaa.view

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.example.lambda_aaa.controller.ProfileController
import com.example.lambda_aaa.ui.theme.Background

/** Profile drafts are saved only after the database acknowledges the update. */
@Composable
fun EntrantProfileView(
    entrantProfileNavController: NavController,
    profileControl: ProfileController,
    onDeleted: () -> Unit = {},
) {
    var name by rememberSaveable { mutableStateOf(profileControl.getUserName()) }
    var email by rememberSaveable { mutableStateOf(profileControl.getUserEmail()) }
    var phone by rememberSaveable { mutableStateOf(profileControl.getUserPhone()) }
    var photo by remember { mutableStateOf(profileControl.getUserPhoto()) }
    var notify by remember { mutableStateOf(profileControl.getNotificationsEnabled()) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var saved by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    var showPolicies by rememberSaveable { mutableStateOf(false) }
    val context = LocalContext.current
    BackHandler(enabled = busy) { }

    Scaffold(containerColor = Background) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState())
            .padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Profile and Settings", style = MaterialTheme.typography.headlineSmall)
            HorizontalDivider()
            ImageEditor(imageUrl = photo, onImageChange = { photo = it; saved = false }, enabled = !busy)
            OutlinedTextField(name, { name = it; saved = false }, label = { Text("Name") }, enabled = !busy, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(email, { email = it; saved = false }, label = { Text("Email") }, enabled = !busy, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(phone, { phone = it; saved = false }, label = { Text("Phone") }, enabled = !busy, modifier = Modifier.fillMaxWidth())
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Notifications")
                Switch(checked = notify, enabled = !busy, onCheckedChange = {
                    busy = true
                    error = null
                    profileControl.toggleUserNotifications { success, message ->
                        busy = false
                        if (success) notify = profileControl.getNotificationsEnabled()
                        else error = message ?: "Could not save notification preference."
                    }
                })
            }
            TextButton(onClick = { showPolicies = !showPolicies }) { Text("Policies and guidelines") }
            if (showPolicies) {
                Text("Enter accurate contact information and keep messages and reviews respectful. " +
                    "Join a lottery during its registration period. If selected, choose available dates and a guest count within the campsite limit, " +
                    "then read and accept the campsite rules before booking. " +
                    "Manage notification preferences here and check your trips for booking details. " +
                    "Administrators can remove profiles, campsites, images, ratings and reviews.")
            }
            error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            if (saved) Text("Profile saved.")
            if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
            Button(enabled = !busy, onClick = {
                busy = true
                saved = false
                error = null
                profileControl.updateProfile(name, email, phone, photo) { success, message ->
                    busy = false
                    saved = success
                    if (!success) error = message ?: "Could not save profile."
                }
            }) { Text("Save profile") }
            OutlinedButton(enabled = !busy, onClick = { confirmDelete = true }) { Text("Delete profile") }
            TextButton(enabled = !busy, onClick = { entrantProfileNavController.popBackStack() }) { Text("Back") }
        }
    }
    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { if (!busy) confirmDelete = false },
            title = { Text("Delete profile?") },
            text = { Text("This removes your profile, waitlist entries and owned campsites, and cancels your active bookings. This cannot be undone.") },
            confirmButton = {
                TextButton(enabled = !busy, onClick = {
                    busy = true
                    error = null
                    profileControl.deleteProfileContent(context, true) { success, message ->
                        busy = false
                        confirmDelete = false
                        if (success) onDeleted() else error = message ?: "Could not delete profile. Please retry."
                    }
                }) { Text(if (busy) "Deleting…" else "Delete") }
            },
            dismissButton = { TextButton(enabled = !busy, onClick = { confirmDelete = false }) { Text("Cancel") } },
        )
    }
}
