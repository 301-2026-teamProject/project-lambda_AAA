// Defines the Android entry point and the initial Compose application shell.
package com.example.lambda_aaa

import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.lambda_aaa.model.BookingViewModel
import com.example.lambda_aaa.view.BookingScreen
import android.os.Bundle
import android.util.Log
import android.net.Uri
import androidx.compose.runtime.DisposableEffect
import androidx.navigation.NavType
import androidx.navigation.navArgument
import com.example.lambda_aaa.model.CampsiteRepository
import com.example.lambda_aaa.controller.CampsiteDetailController
import com.example.lambda_aaa.view.CampsiteDetailView
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ConfirmationNumber
import androidx.compose.material.icons.filled.EventAvailable
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.PersonOutline
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.Forest
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.example.lambda_aaa.controller.ProfileController
import com.google.firebase.Firebase
import com.google.firebase.firestore.firestore
import com.example.lambda_aaa.model.Role
import com.example.lambda_aaa.model.UserProfile
import com.example.lambda_aaa.ui.theme.CampsiteReservationTheme
import com.example.lambda_aaa.view.EntrantDashboardView
import com.example.lambda_aaa.view.EntrantProfileView
import com.example.lambda_aaa.view.TripsView
import com.example.lambda_aaa.view.LotteryWaitlistView
import com.google.firebase.installations.FirebaseInstallations
import kotlinx.coroutines.tasks.await
import com.example.lambda_aaa.model.LotteryRepository
import androidx.compose.material.icons.filled.Email
import com.example.lambda_aaa.controller.AdminNotificationController
import com.example.lambda_aaa.controller.AdminRatingController
import com.example.lambda_aaa.controller.MessagingController
import com.example.lambda_aaa.controller.SearchController
import com.example.lambda_aaa.model.EntryRepository
import com.example.lambda_aaa.model.MessagingRepository
import com.example.lambda_aaa.view.AdminNotificationView
import com.example.lambda_aaa.view.MessagingView
import com.example.lambda_aaa.view.NotificationView
import com.example.lambda_aaa.ui.theme.Background
import com.example.lambda_aaa.ui.theme.BorderColor
import com.example.lambda_aaa.ui.theme.HeaderColor
import com.example.lambda_aaa.ui.theme.SubText
import com.example.lambda_aaa.model.NotificationRepository
import com.example.lambda_aaa.view.AdminDashboardView
import com.example.lambda_aaa.view.ConfirmationView
import com.example.lambda_aaa.view.EntrantLotteryView
import com.example.lambda_aaa.view.ModerationView
import com.example.lambda_aaa.view.OwnerLotteryView
import androidx.compose.material3.Button
import kotlinx.coroutines.CancellationException
import com.example.lambda_aaa.model.UserRepository
import com.example.lambda_aaa.view.BanNoticeScreen
import com.example.lambda_aaa.view.EntrantRatingView
import com.example.lambda_aaa.view.OwnerCampsiteView
import com.example.lambda_aaa.view.OwnerCampsiteReservationsView
import com.example.lambda_aaa.view.QrScreenView
import com.google.firebase.auth.auth
import com.example.lambda_aaa.view.AdminRatingView
import com.example.lambda_aaa.view.theme.LocalThemeController
import com.example.lambda_aaa.view.theme.ThemeController
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.SideEffect

// ids for testing before identification is fixed
private const val OWNER_ID = "1hQDbywHu0OqUQ0TGWwE"   // owner id

private data class ScreenTabs(
    val id: String,
    val label: String,
    val icon: ImageVector
)

private val EntrantTabs = listOf(
    ScreenTabs("EntrantExplore", "Explore", Icons.Filled.Explore),
    ScreenTabs("EntrantLottery", "Lotteries", Icons.Filled.ConfirmationNumber),
    ScreenTabs("EntrantMessage", "Message", Icons.Filled.Email),
    ScreenTabs("EntrantTrips", "Trips", Icons.Filled.EventAvailable),
    ScreenTabs("Profile", "Profile", Icons.Filled.PersonOutline),
)
private val OwnerTabs = listOf(
    ScreenTabs("OwnerHome", "Home", Icons.Outlined.Dashboard),
    ScreenTabs("OwnerCampsites", "Campsites", Icons.Outlined.Forest),
    ScreenTabs("OwnerMessage", "Message", Icons.Filled.Email),
    ScreenTabs("OwnerLottery", "Lotteries", Icons.Filled.ConfirmationNumber),
    ScreenTabs("Profile", "Profile", Icons.Filled.PersonOutline),
)
private val AdminTabs = listOf(
    ScreenTabs("AdminDashboard", "Home", Icons.Outlined.Dashboard),
    ScreenTabs("Profile", "Profile", Icons.Filled.PersonOutline),
)

/** Hosts the Compose user interface. */
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Firebase.firestore
        enableEdgeToEdge()
        setContent {
            val systemDark = isSystemInDarkTheme()
            val themeController = remember { ThemeController(initialDark = systemDark) }

            CompositionLocalProvider(LocalThemeController provides themeController)
            {
                CampsiteReservationTheme(darkTheme = themeController.isDarkMode) {
                    Surface(
                        modifier = Modifier.fillMaxSize(),
                        color = MaterialTheme.colorScheme.background
                    ) {
                        CampsiteReservationApp()
                    }
                }
            }
        }
    }
}

/** Displays the baseline screen until feature navigation is introduced. */
@Composable
fun CampsiteReservationApp(
) {
    var sessionVersion by remember { mutableStateOf(0) }
    val navController = androidx.compose.runtime.key(sessionVersion) { rememberNavController() }
    val campsiteRepo = remember { CampsiteRepository() }
    DisposableEffect(campsiteRepo) { onDispose { campsiteRepo.close() } }
    val lotteryRepo = remember { LotteryRepository() }
    DisposableEffect(lotteryRepo) { onDispose { lotteryRepo.close() } }
    val entryRepo = remember { EntryRepository() }
    val userRepo = remember { UserRepository() }
    DisposableEffect(userRepo) { onDispose { userRepo.close() } }
    val searchRepo = remember { SearchController( campsiteRepo, userRepo ) }
    val messagingRepo = remember { MessagingRepository(
        campsites = campsiteRepo,
        lotteries = lotteryRepo,
        entries = entryRepo,
        users = userRepo,
    ) }
    val notificationRepo = remember { NotificationRepository() }

    var identityError by remember { mutableStateOf<String?>(null) }
    var identityAttempt by remember { mutableStateOf(0) }
    var identifiedUser by remember { mutableStateOf(false) }
    var currentUser by remember { mutableStateOf(
        UserProfile(
            name = "Alex Camper",
            email = "alex@example.ca",
            phone = "780-555-0123",
            profilePhotoUrl = "https://picsum.photos/200",
            roles = arrayListOf(Role.ENTRANT, Role.ADMIN),
            isOwner = true,
        )
    )} // A default user initialized for first time users


    LaunchedEffect(identityAttempt) {
        identityError = null
        try {
            val installationId = FirebaseInstallations.getInstance().id.await()
            currentUser = userRepo.getOrCreate(installationId, currentUser).await()
            identifiedUser = true
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e("Identification Error", "Unable to identify user", e)
            identityError = e.message ?: "Unable to identify your profile. Please retry."
        }
    }

    if (identifiedUser && currentUser.banCheck == null) {
        Log.d("Check my uid", "Your uid is: ${currentUser.uid}")
        var activeRole by rememberSaveable {
            mutableStateOf(
                when {
                    currentUser.roles.contains(Role.ADMIN) -> Role.ADMIN
                    currentUser.roles.contains(Role.OWNER) -> Role.OWNER
                    else -> Role.ENTRANT
                }
            )
        }
        val selectedMenu = when (activeRole) {
            Role.ADMIN -> AdminTabs
            Role.OWNER -> OwnerTabs
            else -> EntrantTabs
        }
        var profileController = remember(currentUser) { ProfileController(currentUser) }
        var selectedTab by rememberSaveable { mutableStateOf(selectedMenu.first().id) }

        DisposableEffect(Unit) {
            Log.d("Tabs", "App created")
            onDispose { Log.d("Tabs", "App destroyed") }
        }
        SideEffect { Log.d("Tabs", "activeRole = $activeRole, menu = ${selectedMenu.first().id}") }

        val waitlistRoute = "OwnerLotteryWaitlist/{lotteryId}"
        val lotteryArg = navArgument("lotteryId"){
            type = NavType.StringType
        }

        Scaffold(
            containerColor = Background,

            bottomBar = {
                DrawBottomBar(
                    tabs = selectedMenu,
                    selectedTab = selectedTab,
                    onTabSelected = { tab ->
                        selectedTab = tab.id
                        navController.navigate(tab.id)
                    },
                )
            }
        ) { innerPadding ->
            NavHost(
                navController = navController,
                startDestination = selectedMenu.first().id,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
            ) {

                composable("EntrantExplore") {
                    EntrantDashboardView(navController,
                        repo = searchRepo,
                        isAdmin = currentUser.roles.contains(Role.ADMIN),
                        roles = currentUser.roles,
                        onSwitchRole = { role ->
                            activeRole = role
                            val menu = when (role) {
                                Role.ENTRANT -> EntrantTabs
                                Role.OWNER -> OwnerTabs
                                Role.ADMIN -> AdminTabs
                            }
                            selectedTab = menu.first().id
                            navController.navigate(selectedTab)
                            Log.d("Tabs", "switching to $role")
                        },
                        onCampsiteClick = { navController.navigate("campsite/${Uri.encode(it)}") },
                        onQrScan = { navController.navigate("EntrantQrScanner") }
                    )
                }
                composable("campsite/{cid}", arguments = listOf(navArgument("cid") { type = NavType.StringType })) { entry ->
                    val cid = entry.arguments?.getString("cid") ?: return@composable
                    val controller = remember(cid, campsiteRepo) { CampsiteDetailController(cid, campsiteRepo) }
                    CampsiteDetailView(
                        controller,
                        onBack = { navController.popBackStack() },
                        onRate = { campsiteId -> navController.navigate("EntrantReviewCampsite/$campsiteId")},
                        onClickAdminRating = { navController.navigate("EntrantRatingView_${Uri.encode(cid)}") },
                    ) }
                composable("EntrantLottery") {
                    EntrantLotteryView(userId = currentUser.uid, onOpenBooking = { lotteryId ->
                        navController.navigate("Booking/${Uri.encode(lotteryId)}")
                    })
                }
                composable("Booking/{lotteryId}", arguments = listOf(navArgument("lotteryId") { type = NavType.StringType })) { entry ->
                    val lotteryId = entry.arguments?.getString("lotteryId") ?: return@composable
                    val bookingViewModel = viewModel<BookingViewModel>(
                        key = "booking-$lotteryId-${currentUser.uid}",
                        factory = viewModelFactory {
                            initializer { BookingViewModel(lotteryId, currentUser.uid) }
                        }
                    )
                    BookingScreen(bookingViewModel,
                        onBack = { navController.popBackStack() },
                        onTrips = {
                            selectedTab = "EntrantTrips"
                            navController.navigate("EntrantTrips") { popUpTo("Booking/{lotteryId}") { inclusive = true } }
                        })
                }
                composable("EntrantTrips") { TripsView(entrantUid = currentUser.uid) }
                composable("Profile") {
                    EntrantProfileView(navController, profileController, onDeleted = {
                        identifiedUser = false
                        currentUser = UserProfile()
                        sessionVersion++
                        identityAttempt++
                    })
                }
                composable("EntrantNotifications") {
                    NotificationView(userId = currentUser.uid, onBack = { navController.popBackStack() },
                        onWinnerClick = { lotteryId -> navController.navigate("Booking/${Uri.encode(lotteryId)}") })
                }
                composable("OwnerMessage") {
                    val controller = remember(currentUser.uid) { MessagingController(currentUser.uid, Role.OWNER, messagingRepo) }
                    MessagingView(controller, onBack = { navController.popBackStack() })
                }
                composable("EntrantMessage") {
                    val messagingController = remember { MessagingController(currentUser.uid, Role.ENTRANT, messagingRepo) }
                    MessagingView(messagingController, onBack = {
                        navController.navigate("EntrantExplore")
                        selectedTab = selectedMenu.first().id
                    })
                }

                composable("EntrantQrScanner") { QrScreenView(
                    onBack = { navController.popBackStack() },
                    onSuccess = { campsiteId -> navController.navigate("campsite/$campsiteId")})
                }

                composable(
                    route = "EntrantReviewCampsite/{campsiteId}",
                    arguments = listOf(navArgument("campsiteId") {type = NavType.StringType })
                ) { entry ->
                    val campsiteId = entry.arguments?.getString("campsiteId")

                    if (campsiteId != null) {
                        EntrantRatingView(
                            name = currentUser.name,
                            onCancel = { navController.popBackStack() },
                            campsiteId = campsiteId,
                            controller = AdminRatingController(
                                cid = campsiteId,
                                repository = campsiteRepo
                            )
                        )
                    }
                }

                composable("OwnerHome") {
                    //replaced with currentUser.uid, and added onOpenWaitlist arg to pass
                    com.example.lambda_aaa.view.CampsiteReservationApp(
                        uid = currentUser.uid,
                        name = currentUser.name,
                        onWinnerClick = { lotteryId -> navController.navigate("Booking/${Uri.encode(lotteryId)}") },
                        onOpenWaitlist = { selectedLotteryId ->
                            navController.navigate("OwnerLotteryWaitlist/$selectedLotteryId")
                        },
                        isAdmin = currentUser.roles.contains(Role.ADMIN),
                        roles = currentUser.roles,
                        onSwitchRole = { role ->
                            activeRole = role
                            val menu = when (role) {
                                Role.ENTRANT -> EntrantTabs
                                Role.OWNER -> OwnerTabs
                                Role.ADMIN -> AdminTabs
                            }
                            selectedTab = menu.first().id
                            navController.navigate(selectedTab)
                            Log.d("Tabs", "switching to $role")
                        },
                    )
                }
                composable("OwnerCampsites") {
                    OwnerCampsiteView(
                        ownerId = currentUser.uid,
                        onOpenCampsite = { campsiteId ->
                            navController.navigate("OwnerCampsiteReservations/$campsiteId")
                        }
                    )
                }

                composable(
                    route = "OwnerCampsiteReservations/{campsiteId}",
                    arguments = listOf(navArgument("campsiteId") { type = NavType.StringType })
                ) { entry ->
                    Log.d("AuthCheck", "auth uid = ${Firebase.auth.currentUser?.uid}, app uid = ${currentUser.uid}")
                    val campsiteId = entry.arguments?.getString("campsiteId") ?: return@composable
                    OwnerCampsiteReservationsView(
                        ownerId = currentUser.uid,
                        campsiteId = campsiteId,
                        onBack = { navController.popBackStack() }
                    )
                }
                composable("OwnerLottery") { OwnerLotteryView(
                    ownerId = currentUser.uid,
                    onOpenWaitlist = { lotteryId ->
                        navController.navigate("OwnerLotteryWaitlist/$lotteryId")
                    }
                ) }
                composable(
                    route = waitlistRoute,
                        arguments = listOf(lotteryArg)) { entry ->
                    val selectedLotteryId = entry.arguments?.getString("lotteryId")

                    if (selectedLotteryId != null) {
                        LotteryWaitlistView(
                            lotteryWaitlistNavController = navController,
                            lotteryId = selectedLotteryId,
                            ownerId = currentUser.uid
                        )
                    }
                }

                composable("AdminDashboard") { AdminDashboardView(navController,
                    repo = searchRepo,
                    onOpenCard = {
                        searchRepo.refresh()
                        navController.navigate("ModerationView_${Uri.encode(it)}")
                    },
                    roles = currentUser.roles,
                    onSwitchRole = { role ->
                        activeRole = role
                        val menu = when (role) {
                            Role.ENTRANT -> EntrantTabs
                            Role.OWNER -> OwnerTabs
                            Role.ADMIN -> AdminTabs
                        }
                        selectedTab = menu.first().id
                        navController.navigate(selectedTab)
                        Log.d("Tabs", "switching to $role")
                    },
                    onOpenLogs = { navController.navigate("AdminNotificationLogs") }
                    )
                }
                composable("ModerationView_{destination}", arguments = listOf(navArgument("destination") { type = NavType.StringType })) { entry ->
                    val destination = entry.arguments?.getString("destination") ?: return@composable
                    ModerationView(navController,
                        repo = searchRepo,
                        browseStartOption = destination,
                        selfID = currentUser.uid,
                        onBack = { navController.navigate("AdminDashboard") },
                        onCardClick = { type, id -> navController.navigate("ConfirmationView_${Uri.encode(type)}-${Uri.encode(id)}")}
                    ) }

                composable("ConfirmationView_{type}-{id}", arguments = listOf(navArgument("type") { type = NavType.StringType }, navArgument("id") { type = NavType.StringType })) { entry ->
                    val type = entry.arguments?.getString("type") ?: return@composable
                    val id = entry.arguments?.getString("id") ?: return@composable
                    ConfirmationView(navController, type, id, campsiteRepo, userRepo,
                        onClickAdminRating = { navController.navigate("AdminRatingView_${Uri.encode(id)}") },
                        onBack = {
                            searchRepo.refresh()
                            userRepo.getProfile(currentUser.uid) { boolCheck, profile, _ ->
                                if (boolCheck) { currentUser = profile!! }
                                Log.d("agh", "yay")
                            }
                            profileController = ProfileController(currentUser)
                            navController.navigate("ModerationView_${Uri.encode(type)}")
                    })
                }

                composable("AdminNotificationLogs") { AdminNotificationView(
                    adminNotificationController = AdminNotificationController(notificationRepo)
                ) { navController.popBackStack() }
                }

                composable("AdminRatingView_{id}", arguments = listOf(navArgument("id") { type = NavType.StringType })) { entry ->
                    val cid = entry.arguments?.getString("id") ?: return@composable
                    AdminRatingView(
                        controller = AdminRatingController(cid = cid, repository = campsiteRepo),
                        admin = true,
                    ) {
                        navController.popBackStack()
                    }
                }

                composable("EntrantRatingView_{id}", arguments = listOf(navArgument("id") { type = NavType.StringType })) { entry ->
                    val cid = entry.arguments?.getString("id") ?: return@composable
                    AdminRatingView(
                        controller = AdminRatingController(cid = cid, repository = campsiteRepo),
                        admin = false,
                    ) {
                        navController.popBackStack()
                    }
                }
            }
        }
    } else if (identifiedUser) { // I.e. if currentUser.banCheck is NOT null, i.e. they're banned
        Scaffold(
            containerColor = Background,
        ) { innerPadding ->
            NavHost(
                navController = navController,
                startDestination = "BannedView",
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
            ) {

                composable("BannedView") {
                    BanNoticeScreen(currentUser.banCheck!!)
                }
            }
        }

    } else {

        Column (
            modifier = Modifier
                .fillMaxSize()
                .padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Text(identityError ?: "Identifying user...", fontSize = 24.sp)
            Spacer(modifier = Modifier.height(8.dp))
            if (identityError == null) {
                CircularProgressIndicator()
            } else {
                Button(onClick = { identityAttempt++ }) { Text("Retry") }
            }
        }

    }
}

/**
 * Creates specific buttons for each selectable tab at the bottom of the screen.
 *
 * The user can move between the various screens (that are different by role)
 * by pressing their respective buttons.
 *
 * @return nothing
 */
@Composable
private fun DrawBottomBar(
    tabs: List<ScreenTabs>,
    selectedTab: String,
    onTabSelected: (ScreenTabs) -> Unit
) {
    if (tabs.isNotEmpty()) {
        // If the previously selected tab isn't available then we highlight the first available tab instead
        val effectiveSelectedTab = tabs.firstOrNull { it.id == selectedTab }?.id

        Surface(
            color = MaterialTheme.colorScheme.surface,
            shadowElevation = 0.dp
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                HorizontalDivider(color = BorderColor, thickness = 1.dp)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .height(62.dp)
                        .padding(horizontal = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    tabs.forEach { tab ->
                        val selected = tab.id == effectiveSelectedTab
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxSize()
                                .clickable {
                                    onTabSelected(tab)
                                }
                                .padding(top = 7.dp, bottom = 4.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(3.dp),
                        ) {
                            Icon(
                                imageVector = tab.icon,
                                contentDescription = tab.label,
                                tint = if (selected) HeaderColor else SubText,
                                modifier = Modifier.size(18.dp),
                            )
                            Text(
                                text = tab.label,
                                color = if (selected) HeaderColor else SubText,
                                fontSize = 10.sp,
                                lineHeight = 12.sp,
                                fontWeight = FontWeight.Normal,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }
        }
    }
}