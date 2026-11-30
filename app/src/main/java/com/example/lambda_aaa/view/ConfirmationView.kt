package com.example.lambda_aaa.view

import android.util.Log
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.MoreHoriz
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import coil.compose.AsyncImage
import com.example.lambda_aaa.R
import com.example.lambda_aaa.controller.CampsiteManagementController
import com.example.lambda_aaa.controller.ProfileController
import com.example.lambda_aaa.model.Campsite
import com.example.lambda_aaa.model.CampsiteRepository
import com.example.lambda_aaa.model.UserProfile
import com.example.lambda_aaa.model.UserRepository
import com.example.lambda_aaa.ui.theme.Background
import com.example.lambda_aaa.ui.theme.BorderColor
import com.example.lambda_aaa.ui.theme.HeaderColor
import com.example.lambda_aaa.ui.theme.SubText
import com.example.lambda_aaa.ui.theme.AddGreen
import com.example.lambda_aaa.ui.theme.FilterSelectColor
import com.example.lambda_aaa.ui.theme.SelectColor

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

    var inputName by remember { mutableStateOf("No Name Found") }
    var adminReason by remember { mutableStateOf("$inputType violates promotional-content policy.") }
    var subLabel1 by remember { mutableStateOf("N/A") }
    var subLabel2 by remember { mutableStateOf("N/A") }
    var displayImage: String? by remember { mutableStateOf(null) }
    var inputCampsite: Campsite? = null
    var inputUser: UserProfile? = null
    val localContext = LocalContext.current

    when (inputType) {
        "Campsite" -> {
            campsiteRepo.getCampsite(inputID) { boolCheck, campsite, _ ->
                if (boolCheck) {
                    inputCampsite = campsite
                    inputName = campsite!!.name
                    userRepo.getProfile(campsite.ownerId) { boolCheck, profile, _ ->
                        subLabel1 = if (boolCheck) {
                            "Owner: " + (profile?.name ?: "(Not Found)")
                        } else {
                            "Owner: (Not Found)"
                        }
                    }
                    subLabel2 = "Address: " + campsite.address
                    displayImage = campsite.imageUrl
                }
            }
        }

        "Profile" -> {
            userRepo.getProfile(inputID) { boolCheck, profile, _ ->
                if (boolCheck) {
                    inputUser = profile
                    inputName = profile!!.name
                    subLabel1 = "Roles: " + profile.roles.joinToString(separator = ", ")
                    subLabel2 = "ID: " + profile.uid
                    displayImage = profile.profilePhotoUrl
                }
            }
        }

        else -> {
            inputName = "Image"
            displayImage = inputID
            subLabel1 =
                "Number of Campsites using this Image: ${campsiteRepo.campsiteImageNum(inputID)}"
            subLabel2 = "Number of Profiles using this Image: ${userRepo.profileImageNum(inputID)}"
        }
    }


    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Background)
    ) {
        TopBar(
            onBack = onBack,
            browseOption = inputType,
            onExtra = {}
        )

        // This Column encapsulates the rest of the Screen
        // Also the ENTIRE THING is scrollable so it can be used horizontally as well :)
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxSize()
                .verticalScroll(rememberScrollState()),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
            ) {
                Surface(shape = RoundedCornerShape(18.dp), color = Background) {
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .heightIn(min = 180.dp)
                    ) {
                        val fallback = painterResource(R.drawable.campsite_placeholder)
                        AsyncImage(
                            model = displayImage,
                            contentDescription = null,
                            placeholder = fallback,
                            fallback = fallback,
                            error = fallback,
                            contentScale = ContentScale.FillBounds,
                            modifier = Modifier.matchParentSize(),
                        )

                        Column(
                            Modifier
                                .fillMaxWidth()
                                .align(Alignment.BottomStart)
                                .background(
                                    Brush.verticalGradient(
                                        listOf(
                                            Color.Transparent,
                                            Color(0xDD243328)
                                        )
                                    )
                                )
                                .padding(top = 36.dp, start = 16.dp, end = 16.dp, bottom = 16.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text(
                                text = inputName,
                                color = MaterialTheme.colorScheme.surface,
                                style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.semantics { heading() }
                            )
                        }
                    }
                }

                // Displays all the filters (to be fixed soon)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 14.dp),
                    horizontalArrangement = Arrangement.spacedBy(7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Details",
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = HeaderColor
                        )

                        Spacer(modifier = Modifier.height(4.dp))

                        Text(
                            text = subLabel1,
                            fontSize = 12.sp,
                            color = SubText
                        )

                        Spacer(modifier = Modifier.height(4.dp))

                        Text(
                            text = subLabel2,
                            fontSize = 12.sp,
                            color = SubText
                        )
                    }

                    // Report count badge
                    Surface(
                        shape = CircleShape,
                        color = BorderColor
                    ) {
                        Text(
                            text = "placeholder",
                            modifier = Modifier.padding(
                                horizontal = 10.dp,
                                vertical = 6.dp
                            ),
                            fontSize = 11.sp,
                            color = SelectColor
                        )
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                if (inputType == "Campsite") {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        listOf("1").forEach { _ ->
                            SummaryCard(
                                headerText = "Report Summary",
                                summary = "Placeholder"
                            )
                        }
                        Surface(
                            onClick = { },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(41.dp),
                            shape = RoundedCornerShape(13.dp),
                            color = Color.White,
                            border = BorderStroke(1.dp, BorderColor)
                        ) {
                            Box(
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "Remove Report (Doesn't work)",
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = HeaderColor
                                )
                            }
                        }
                    }
                } else if (inputType == "Image") {
                    val shortened =
                        if (inputID.length > 512) inputID.take(507) + " ..." else inputID
                    SummaryCard(
                        headerText = "Image URL",
                        summary = shortened
                    )
                }

                if (inputType == "Profile") {
                    Spacer(modifier = Modifier.height(16.dp))

                    Text(
                        text = "Administrative reason",
                        fontSize = 12.sp,
                        color = SubText
                    )

                    // Editable admin remove notice
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(41.dp),
                        shape = RoundedCornerShape(13.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, BorderColor)
                    ) {

                        BasicTextField(
                            value = adminReason,
                            onValueChange = { adminReason = it },
                            textStyle = MaterialTheme.typography.bodyMedium.copy(
                                fontSize = 12.sp,
                                color = HeaderColor,
                                lineHeight = 19.sp
                            ),
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(11.dp),
                            singleLine = false
                        )
                    }
                }

                if (inputType == "Campsite") {

                    Spacer(modifier = Modifier.height(16.dp))

                    // Editable admin remove notice
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(82.dp),
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, BorderColor)
                    ) {

                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(14.dp),
                            color = BorderColor
                        ) {
                            Text(
                                text = "Before removing: Review active lotteries and reservations affected by this campsite.",
                                fontSize = 12.sp,
                                lineHeight = 21.sp,
                                color = HeaderColor,
                                modifier = Modifier.padding(
                                    horizontal = 13.dp,
                                    vertical = 11.dp
                                )
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    Surface(
                        onClick = { onClickAdminRating(inputID) },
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
                }

                if (inputType == "Profile") {

                    Spacer(modifier = Modifier.height(16.dp))

                    Surface(
                        onClick = {
                            val userController = ProfileController(inputUser!!)
                            userController.deleteProfileContent(localContext, false)
                            inputUser!!.banCheck = adminReason
                            userRepo.updateProfile(
                                inputUser!!,
                                inputUser!!.uid
                            ) { boolCheck, message ->
                                if (!boolCheck) Log.e(
                                    "Error",
                                    message!!
                                )
                            }
                            onBack()
                        },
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
                                text = "Ban Profile",
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Medium,
                                color = HeaderColor
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                Surface(
                    onClick = {
                        when (inputType) {
                            "Campsite" -> {
                                val campsiteController = CampsiteManagementController(
                                    cid = inputCampsite!!.cid,
                                    uid = inputCampsite!!.ownerId,
                                    isNew = false,
                                    repository = campsiteRepo,
                                    context = localContext
                                )
                                campsiteController.deleteCampsite(inputCampsite!!) { _ -> }
                                onBack()
                            }

                            "Profile" -> {
                                val userController = ProfileController(inputUser!!)
                                userController.deleteProfileContent(localContext, true)
                                onBack()
                            }

                            "Image" -> {
                                campsiteRepo.removeImages(inputID)
                                userRepo.removeImages(inputID)
                                onBack()
                            }

                            else -> {
                                onBack()
                            }
                        }
                    },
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
                            text = "Delete $inputType",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium,
                            color = HeaderColor
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TopBar(
    onBack: () -> Unit,
    browseOption: String,
    onExtra: () -> Unit
) {

    Column {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(64.dp)
                .background(MaterialTheme.colorScheme.surface)
                .padding(horizontal = 16.dp)
        ) {
            // Back button
            Surface(
                onClick = onBack,
                modifier = Modifier
                    .size(40.dp)
                    .align(Alignment.CenterStart),
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, BorderColor)
            ) {
                Box(
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                        contentDescription = "Back",
                        tint = HeaderColor,
                        modifier = Modifier.size(19.dp)
                    )
                }
            }

            // Centered title
            Text(
                text = "Review $browseOption",
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                color = HeaderColor,
                modifier = Modifier.align(Alignment.Center)
            )

            // Dropdown menu for searchable results
            Box(modifier = Modifier.align(Alignment.CenterEnd)) {
                // This part is just the textbox that you click to open the list of options
                Surface(
                    onClick = onExtra,
                    modifier = Modifier.size(40.dp),
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, BorderColor)
                ) {
                    Box(
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.MoreHoriz,
                            contentDescription = "Filter",
                            tint = HeaderColor,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                }
            }
        }
        // Bottom divider
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(BorderColor)
        )
    }
}

@Composable
private fun SummaryCard(
    headerText: String,
    summary: String
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, BorderColor)
    ) {
        Column(
            modifier = Modifier.padding(
                horizontal = 14.dp,
                vertical = 13.dp
            )
        ) {

            Text(
                text = headerText,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                color = HeaderColor
            )

            Spacer(modifier = Modifier.height(7.dp))

            Text(
                text = summary,
                fontSize = 12.sp,
                color = SubText
            )
        }
    }
}
