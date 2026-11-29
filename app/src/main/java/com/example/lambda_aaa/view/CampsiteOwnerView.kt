package com.example.lambda_aaa.view

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.NotificationsNone
import androidx.compose.material.icons.filled.Terrain
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.example.lambda_aaa.model.Campsite
import com.example.lambda_aaa.controller.CampsiteOwnerController
import androidx.compose.runtime.remember
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.example.lambda_aaa.controller.MessagingController
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import com.example.lambda_aaa.model.Role
import com.example.lambda_aaa.ui.theme.Background
import com.example.lambda_aaa.ui.theme.BorderColor
import com.example.lambda_aaa.ui.theme.HeaderColor
import com.example.lambda_aaa.ui.theme.SubText
import com.example.lambda_aaa.ui.theme.AddGreen
import com.example.lambda_aaa.ui.theme.FilterSelectColor
import com.example.lambda_aaa.view.theme.DarkModeToggle

@Composable
fun CampsiteOwnerView(
    uid: String,
    ownerController: CampsiteOwnerController,
    onClickRegister: () -> Unit,  // clicking register lead user to register page
    onClickCampsite: (String) -> Unit,  // clicking an owned campsite lead user to edit page
    editMessage: Pair<Boolean, String>?,
    onEditMessageShown: () -> Unit,
    messagingController: MessagingController,
    onClickMessage: () -> Unit,
    onSentNotifications: () -> Unit,
    isAdmin: Boolean,
    roles: List<Role>,
    onSwitchRole: (Role) -> Unit,
) {
    LaunchedEffect(Unit) {
        ownerController.refresh()
        messagingController.refresh()
    }
    val filteredCampsites = ownerController.campsites.filter { campsite ->
        val matchID = (campsite.ownerId == uid)
        matchID
    }
    val contactNumber = messagingController.contacts.size

    CampsiteOwnerContent(
        campsiteEditMessage = editMessage,
        onMessageShown = onEditMessageShown,
        isLoading = ownerController.isLoading,
        campsites = filteredCampsites,
        errorMessage = ownerController.errorMessage,
        onClickRegister = onClickRegister,
        onClickCampsite = onClickCampsite,
        contactNumber = contactNumber,
        onClickMessage = onClickMessage,
        onSentNotifications = onSentNotifications,
        isAdmin = isAdmin,
        roles = roles,
        onSwitchRole = onSwitchRole,
    )
}

//@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CampsiteOwnerContent(
    campsiteEditMessage: Pair<Boolean, String>?,
    onMessageShown: () -> Unit,
    isLoading: Boolean,
    campsites: List<Campsite>,
    errorMessage: String?,
    onClickRegister: () -> Unit,
    onClickCampsite: (String) -> Unit,
    contactNumber: Int,
    onClickMessage: () -> Unit,
    onSentNotifications: () -> Unit,
    isAdmin: Boolean,
    roles: List<Role>,
    onSwitchRole: (Role) -> Unit
) {
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(campsiteEditMessage) {
        campsiteEditMessage?.let {
            snackbarHostState.showSnackbar(it.second)
            onMessageShown()
        }
    }

    Scaffold(
        containerColor = Background,
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { innerPadding  ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .background(Background)
        ) {

            // TOP HEADER
            TopBar(
                roles = roles,
                onSentNotifications = onSentNotifications,
                isAdmin = isAdmin,
                onSwitchRole = onSwitchRole,
            )
            HorizontalDivider(color = BorderColor, thickness = 1.dp)

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp)
                    .padding(top = 20.dp, bottom = 20.dp),

                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {

                // DASHBOARD GREETING
                Column(
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {

                    Text(
                        text = "OWNER DASHBOARD",
                        fontSize = 10.sp,
                        color = SubText,
                        fontWeight = FontWeight.Medium,
                        letterSpacing = 0.4.sp
                    )

                    Text(
                        text = "Good afternoon!",
                        fontSize = 16.sp,
                        color = HeaderColor,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                RegisterCampsiteButton(
                    onClick = onClickRegister
                )

                when {
                    isLoading -> Box(Modifier.fillMaxSize().padding(innerPadding), Alignment.Center) {
                        CircularProgressIndicator()
                    }
                    errorMessage != null -> Box(Modifier.fillMaxSize().padding(innerPadding), Alignment.Center) {
                        Text(errorMessage, color = MaterialTheme.colorScheme.error)
                    }
                    else -> Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        if (campsites.isEmpty()) {
                            Text("You haven't registered any campsites yet.")
                        }
                        campsites.forEach { campsite ->
                            CampsiteCard(
                                campsite = campsite, // just sends the entire object which might not be efficient, but it works
                                onClick = { onClickCampsite(campsite.cid)}, // PUT CLICK ACTION HERE
                            )
                            HorizontalDivider(color = BorderColor, thickness = 1.dp)
                        }
                    }
                }

                // Attention notifications ig
                Text(
                    text = "Needs attention",
                    fontSize = 15.sp,
                    color = HeaderColor,
                    fontWeight = FontWeight.SemiBold
                )

                AttentionCard(
                    title = "Sent notifications",
                    description = "View messages and recipients",
                    onClick = onSentNotifications
                )

                AttentionCard(
                    title = "New reservation",
                    description = "May 14–16 · Nobody",
                    onClick = {} // onReservationClick
                )

                Text(
                    text = "Message your Lottery Entrants",
                    fontSize = 15.sp,
                    color = HeaderColor,
                    fontWeight = FontWeight.SemiBold
                )

                AttentionCard(
                    title = "Message",
                    description = "$contactNumber contacts",  // placeholder, later will show amount of contact
                    onClick = onClickMessage // onClickMessage
                )
            }
        }
    }
}

@Composable
private fun TopBar(
    roles: List<Role>,
    onSentNotifications: () -> Unit,
    isAdmin: Boolean,
    onSwitchRole: (Role) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(62.dp)
            .background(MaterialTheme.colorScheme.surface)
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // This is just the thing that states your role
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                imageVector = Icons.Filled.Terrain,
                contentDescription = null,
                tint = HeaderColor,
                modifier = Modifier.size(19.dp),
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = "Campsite Owner",
                color = HeaderColor,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
            )
            DarkModeToggle()
        }
        Spacer(modifier = Modifier.weight(1f))

        Box {
            Button(onClick = { expanded = true }) {
                Text("Switch Role")
            }

            DropdownMenu(
                expanded = expanded,
                onDismissRequest = { expanded = false }
            ) {
                roles.forEach { role ->
                    DropdownMenuItem(
                        text = { Text(
                            when (role) {
                                Role.ENTRANT -> "Entrant"
                                Role.OWNER -> "Owner"
                                Role.ADMIN -> "Admin"
                            }
                        ) },
                        onClick = {
                            onSwitchRole(role)
                            expanded = false
                        }
                    )
                }
            }
        }

        // The notification button
        Surface(
            onClick = onSentNotifications,
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, BorderColor),
            modifier = Modifier.size(40.dp),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Filled.NotificationsNone,
                    contentDescription = "Sent notifications",
                    tint = HeaderColor,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}

@Composable
private fun RegisterCampsiteButton(onClick: () -> Unit) {

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .height(57.dp)
            .clickable {
                onClick() // You can click it yaaay
            },
        color = AddGreen,
        shape = RoundedCornerShape(13.dp)
    ) {
        // Used for the text boxes
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center
        ) {
            // The goofy plus Icon on the left
            Icon(
                imageVector = Icons.Outlined.Add,
                contentDescription = "Add campsite",
                tint = MaterialTheme.colorScheme.surface,
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .padding(start = 15.dp)
                    .size(19.dp)
            )

            // button text
            Text(
                text = "Register campsite",
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.surface
            )
        }
    }
}

@Composable
private fun CampsiteCard(campsite: Campsite, onClick: () -> Unit) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clickable {
                onClick() // You can click it to open the menu
            },
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(1.dp, BorderColor)
    ) {

        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {

            // campsite name and status
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {

                Text(
                    text = campsite.name,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = HeaderColor
                )

                // ACTIVE STATUS LABEL
                Surface(
                    color = FilterSelectColor,
                    shape = RoundedCornerShape(50.dp)
                ) {

                    Text(
                        text = "Active",
                        fontSize = 11.sp,
                        color = HeaderColor,
                        modifier = Modifier.padding(
                            horizontal = 11.dp,
                            vertical = 5.dp
                        )
                    )
                }
            }

            Text(
                text = "Published · ${campsite.address}",
                fontSize = 12.sp,
                color = SubText
            )

            Row(
                horizontalArrangement = Arrangement.spacedBy(9.dp)
            ) {
                if (campsite.lottery != null) {
                    Text(
                        text = "1 active lottery",
                        fontSize = 11.sp,
                        color = SubText
                    )
                }

                Text(
                    text = "${campsite.maxOccupancy} reservations",
                    fontSize = 11.sp,
                    color = SubText
                )
            }
        }
    }
    if (campsite.lottery != null) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            StatCard(
                number = campsite.lottery!!.numWinners.toString(), // Edit these later
                label = "Waiting entrants",
                modifier = Modifier.weight(1f)
            )
            StatCard(
                number = campsite.lottery!!.numWinners.toString(),
                label = "Upcoming stays",
                modifier = Modifier.weight(1f)
            )
        }
    }

}

@Composable
private fun StatCard(
    number: String,
    label: String,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.height(74.dp),
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(17.dp),
        border = BorderStroke(1.dp, BorderColor)
    ) {
        // Has the two bits of text on it
        Column(
            modifier = Modifier.padding(
                horizontal = 13.dp,
                vertical = 11.dp
            ),
            verticalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Text(
                text = number,
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold,
                color = HeaderColor
            )
            Text(
                text = label,
                fontSize = 11.sp,
                color = SubText
            )
        }
    }
}

@Composable
private fun AttentionCard(
    title: String,
    description: String,
    onClick: () -> Unit
) {
    // Can be clicked because it has the arrow thingy
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clickable {
                onClick() // clicky
            },

        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(17.dp),
        border = BorderStroke(1.dp, BorderColor)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    horizontal = 14.dp,
                    vertical = 15.dp
                ),
            verticalAlignment = Alignment.CenterVertically
        ) {

            // card text
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = title,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = HeaderColor
                )
                Text(
                    text = description,
                    fontSize = 11.sp,
                    color = SubText
                )
            }

            // the right arrow icon
            Icon(
                imageVector = Icons.Outlined.ChevronRight,
                contentDescription = "View details",
                tint = HeaderColor,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}
