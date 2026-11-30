package com.example.lambda_aaa.view

import android.net.Uri
import com.example.lambda_aaa.model.LotteryRepository
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.rememberNavController
import androidx.navigation.compose.composable
import androidx.navigation.navArgument
import com.example.lambda_aaa.controller.CampsiteOwnerController
import com.example.lambda_aaa.controller.CampsiteManagementController
import com.example.lambda_aaa.model.CampsiteRepository
import androidx.navigation.NavType
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import com.example.lambda_aaa.controller.CampsiteDetailController
import com.example.lambda_aaa.controller.MessagingController
import com.example.lambda_aaa.model.EntryRepository
import com.example.lambda_aaa.model.Lottery
import com.example.lambda_aaa.model.MessagingRepository
import com.example.lambda_aaa.model.Role
import com.example.lambda_aaa.model.UserRepository
import androidx.compose.ui.platform.LocalContext
import com.example.lambda_aaa.controller.AdminRatingController

/**
 * Main app logic */
@Composable
fun CampsiteReservationApp(
    uid: String,
    name: String,
    onOpenWaitlist: (String) -> Unit,
    isAdmin: Boolean,
    roles: List<Role>,
    onSwitchRole: (Role) -> Unit,
    onWinnerClick: (String) -> Unit = {},
) {
    val navController = rememberNavController()
    val repo = remember { CampsiteRepository() }
    DisposableEffect(repo) { onDispose { repo.close() } }
    val ownerController = remember {
        CampsiteOwnerController(
            uid = uid,
            repository = repo
        )
    }

    val lotteryRepo = remember { LotteryRepository() }
    DisposableEffect(lotteryRepo) { onDispose { lotteryRepo.close() } }
    val entryRepo = remember { EntryRepository() }
    val userRepo = remember { UserRepository() }
    DisposableEffect(userRepo) { onDispose { userRepo.close() } }
    val messagingRepo = remember {
        MessagingRepository(
            campsites = repo,
            lotteries = lotteryRepo,
            entries = entryRepo,
            userRepo,
        ) }

    var editMessage by remember { mutableStateOf<Pair<Boolean, String>?>(null) }
    var selectedLottery by remember {mutableStateOf<Lottery?>(null)}

    fun goHome(success: Boolean, msg: String) {
        editMessage = success to msg
        if (success) navController.popBackStack("ownerHome", inclusive = false)
    }

    val context = LocalContext.current

    NavHost(navController, startDestination = "ownerHome") {
        composable("ownerHome") {
            val messagingController = remember { MessagingController(uid, Role.OWNER, messagingRepo) }
            CampsiteOwnerView(
                uid = uid,
                ownerController = ownerController,
                onClickRegister = { navController.navigate("registerScreen") },
                onClickCampsite = { cid -> navController.navigate("detailScreen/$cid") },
                editMessage = editMessage,
                onEditMessageShown = { editMessage = null },
                messagingController = messagingController,
                onInbox = { navController.navigate("ownerInbox") },
                onSentNotifications = { navController.navigate("sentNotifications") },
                onClickMessage = { navController.navigate("ownerMessages") },
                isAdmin = isAdmin,
                roles = roles,
                onSwitchRole = onSwitchRole,
            )
        }
        composable("registerScreen") {
            val controller = remember {
                CampsiteManagementController(repo.newCampsiteId(), uid, true, repo, context)
            }
            CampsiteEditorView(
                isNew = true,
                onDone = { ok, msg -> goHome(ok, msg) },
                onBack = { navController.popBackStack() },
                controller = controller
            )
        }
        composable(
            "detailScreen/{cid}",
            arguments = listOf(navArgument("cid") { type = NavType.StringType })
        ) { entry ->
            val cid = entry.arguments?.getString("cid") ?: return@composable
            val controller = remember(cid, repo) { CampsiteDetailController(cid = cid, repository = repo) }
            CampsiteDetailView(
                campsiteDetailController = controller,
                onBack = { navController.popBackStack() },
                onEdit = { navController.navigate("editScreen/$cid") },
                onLotteryUpdate = { lottery ->
                    selectedLottery = lottery
                    navController.navigate("lotteryEdit/$cid") },
                onOpenWaitlist = onOpenWaitlist,
                onRate = { campsiteId -> navController.navigate("EntrantReviewCampsite/$campsiteId")},
                onClickAdminRating = { navController.navigate("EntrantRatingView_${Uri.encode(cid)}") },
            )
        }
        composable(
            "editScreen/{cid}",
            arguments = listOf(navArgument("cid") { type = NavType.StringType })
        ) { entry ->
            val cid = entry.arguments?.getString("cid") ?: return@composable
            val controller = remember(cid) { CampsiteManagementController(cid, uid, false, repo, context) }
            CampsiteEditorView(
                isNew = false,
                onDone = { ok, msg -> goHome(ok, msg) },
                onBack = { navController.popBackStack() },
                controller = controller
            )
        }
        composable(
            "lotteryEdit/{cid}",
            arguments = listOf(navArgument("cid") { type = NavType.StringType })
        ) {
            EditLotteryScreen(
                lottery = selectedLottery ?: return@composable,
                onClose = {
                    navController.popBackStack()
                    //selectedLottery = null
                },
            )
        }
        composable("ownerMessages") {
            val controller = remember { MessagingController(uid, Role.OWNER, messagingRepo) }
            MessagingView(controller, onBack = { navController.popBackStack() })
        }
        composable("ownerInbox") {
            NotificationView(userId = uid, onBack = { navController.popBackStack() }, onWinnerClick = onWinnerClick)
        }
        composable("sentNotifications") {
            NotificationView(userId = uid, showSent = true, onBack = { navController.popBackStack() })
        }

        composable(
            route = "EntrantReviewCampsite/{campsiteId}",
            arguments = listOf(navArgument("campsiteId") {type = NavType.StringType })
        ) { entry ->
            val campsiteId = entry.arguments?.getString("campsiteId")

            if (campsiteId != null) {
                EntrantRatingView(
                    name = name,
                    onCancel = { navController.popBackStack() },
                    campsiteId = campsiteId,
                    controller = AdminRatingController(
                        cid = campsiteId,
                        repository = repo,
                    )
                )
            }
        }

        composable("EntrantRatingView_{id}", arguments = listOf(navArgument("id") { type = NavType.StringType })) { entry ->
            val cid = entry.arguments?.getString("id") ?: return@composable
            AdminRatingView(
                controller = AdminRatingController(cid = cid, repository = repo),
                admin = false,
            ) {
                navController.popBackStack()
            }
        }
    }
}