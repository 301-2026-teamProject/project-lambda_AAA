/**
 * UI code for the Rating screen shown in the GUI storyboard in the wiki on GitHub.
 */

package com.example.lambda_aaa.view

import android.util.Log
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.lambda_aaa.controller.AdminRatingController
import com.example.lambda_aaa.controller.CampsiteManagementController
import com.example.lambda_aaa.model.CampsiteRepository
import com.example.lambda_aaa.model.Rating
import com.example.lambda_aaa.ui.theme.Background
import com.example.lambda_aaa.ui.theme.BorderColor
import com.example.lambda_aaa.ui.theme.HeaderColor
import com.example.lambda_aaa.ui.theme.SubText
import com.example.lambda_aaa.ui.theme.AddGreen
import com.example.lambda_aaa.ui.theme.FilterSelectColor
import com.example.lambda_aaa.ui.theme.SelectColor
import androidx.compose.material3.MaterialTheme

/**
 * Implements the Rating screen for Entrants to rate campsites found in the dashboard.
 *
 * @param onCancel the lambda callback to handle interaction when user decides to cancel
 * rating the campsite
 * @param campsiteId the unique ID of the campsite being reviewed
 */
@Composable
fun EntrantRatingView (
    name: String,
    onCancel: () -> Unit,
    campsiteId: String,
    controller: AdminRatingController
) {
    val campsiteDB = remember { CampsiteRepository() }
    var campsiteName by remember { mutableStateOf("") }
    var userReview by remember { mutableStateOf("") }
    var campScore by remember { mutableIntStateOf(1) }
    var loadError by remember { mutableStateOf<String?>(null) }
    var submitError by remember { mutableStateOf<String?>(null) }
    var loading by remember { mutableStateOf(true) }
    var retry by remember { mutableIntStateOf(0) }
    androidx.activity.compose.BackHandler(enabled = controller.isSaving) { }

    DisposableEffect(campsiteDB) {
        onDispose { campsiteDB.close() }
    }

    LaunchedEffect(campsiteId, retry) {
        loading = true
        loadError = null
        campsiteDB.getCampsite(campsiteId) {success, campsite, msg ->
            loading = false
            if (success && campsite != null) {
                campsiteName = campsite.name
            } else {
                loadError = msg ?: "This campsite could not be loaded."
            }
        }

    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = Background,
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(Background)
                .padding(innerPadding),
        ) {

            // This Column encapsulates the rest of the Screen
            // Also the ENTIRE THING is scrollable so it can be used horizontally as well :)
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                ) {
                    Text(
                        text = "ENTRANT · DISCOVER",
                        color = SubText,
                        fontSize = 10.sp,
                        letterSpacing = 0.75.sp,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.padding(top = 20.dp),
                    )
                    Text(
                        text = "Find your next campsite",
                        color = HeaderColor,
                        fontSize = 16.sp,
                        lineHeight = 21.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(top = 3.dp),
                    )
                }

                // Code for Ratings Screen starts here
                Column (modifier = Modifier.fillMaxSize().padding(8.dp)) {

                    Spacer(modifier = Modifier.height(16.dp))

                    Text(
                        text = "Rate campsite",
                        color = Color(0xFF06402B),
                        fontSize = 24.sp
                    )

                    HorizontalDivider(
                        thickness = 4.dp,
                        color = Color(0xFF06402B)
                    )

                    Spacer(modifier = Modifier.height(16.dp))

                    Text(campsiteName, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                    if (loading || controller.isSaving) androidx.compose.material3.LinearProgressIndicator(Modifier.fillMaxWidth())
                    loadError?.let { Text(it, color = MaterialTheme.colorScheme.error)
                        TextButton(onClick = { retry++ }) { Text("Retry") } }
                    submitError?.let { Text(it, color = MaterialTheme.colorScheme.error) }

                    Spacer(modifier = Modifier.height(16.dp))

                    StarScore(
                        modifier = Modifier,
                        onNewScore = {newScore -> if (!controller.isSaving) campScore = newScore},
                        score = campScore)

                    Spacer(modifier = Modifier.height(16.dp))

                    OutlinedTextField(
                        modifier = Modifier.fillMaxWidth().height(height = 140.dp),
                        value = userReview,
                        enabled = !controller.isSaving,
                        onValueChange = { userReview = it },
                        placeholder = {
                            Text(
                                "Leave feedback to improve the experience for others.",
                                color = SubText
                            )
                        }
                    )

                    Spacer(modifier = Modifier.height(16.dp))

                    Row(modifier = Modifier) {

                        TextButton(
                            onClick = onCancel,
                            enabled = !controller.isSaving,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.surface, contentColor = Color.Black),
                            shape = RectangleShape,
                            border = BorderStroke(width = 1.5.dp, color = Color.Gray)
                        ) {
                            Text("CANCEL")
                        }

                        Spacer(modifier = Modifier.width(20.dp))

                        TextButton(
                            enabled = !loading && loadError == null && !controller.isSaving,
                            onClick = {
                                submitError = null
                                val newRating = Rating(name = name, stars = campScore, feedback = userReview)
                                controller.addRating(newRating, campsiteId) { success, msg ->
                                    if (success) {
                                        onCancel()
                                    } else {
                                        submitError = msg ?: "Could not save your rating. Please retry."
                                    }
                                }
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = Color(0xFF246B45), contentColor = MaterialTheme.colorScheme.surface),
                            shape = RectangleShape,
                        ) {
                            Text("SUBMIT RATING")
                        }

                    }


                }


            }
        }

    }
}

/**
 * Implements the star rating feature for Rating screen.
 *
 * @param modifier the modifier to control UI placement of the stars
 * @param onNewScore the lambda function that controls how campScore is updated outside the function
 * @param score the number used to "turn on" stars depending on the score the user wants to give
 */
@Composable
fun StarScore(modifier: Modifier, onNewScore: (Int) -> Unit, score: Int) {

    Row(modifier = Modifier) {

        IconButton(onClick = {onNewScore(1)}, modifier.size(50.dp)) {
            Icon(
                imageVector = if (score >= 1) Icons.Filled.Star else Icons.Outlined.StarOutline,
                contentDescription = "Star 1",
                modifier.size(36.dp),
                tint = Color(0xFFFFC107)
            )
        }

        IconButton(onClick = {onNewScore(2)}, modifier.size(50.dp)) {
            Icon(
                imageVector = if (score >= 2) Icons.Filled.Star else Icons.Outlined.StarOutline,
                contentDescription = "Star 2",
                modifier.size(36.dp),
                tint = Color(0xFFFFC107)
            )
        }

        IconButton(onClick = {onNewScore(3)}, modifier.size(50.dp)) {
            Icon(
                imageVector = if (score >= 3) Icons.Filled.Star else Icons.Outlined.StarOutline,
                contentDescription = "Star 3",
                modifier.size(36.dp),
                tint = Color(0xFFFFC107)
            )
        }

        IconButton(onClick = {onNewScore(4)}, modifier.size(50.dp)) {
            Icon(
                imageVector = if (score >= 4) Icons.Filled.Star else Icons.Outlined.StarOutline,
                contentDescription = "Star 4",
                modifier.size(36.dp),
                tint = Color(0xFFFFC107)
            )
        }

        IconButton(onClick = {onNewScore(5)}, modifier.size(50.dp)) {
            Icon(
                imageVector = if (score == 5) Icons.Filled.Star else Icons.Outlined.StarOutline,
                contentDescription = "Star 5",
                modifier.size(36.dp),
                tint = Color(0xFFFFC107)
            )
        }

    }
}