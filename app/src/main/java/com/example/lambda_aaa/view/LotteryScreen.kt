package com.example.lambda_aaa.view

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.lambda_aaa.model.Campsite
import com.example.lambda_aaa.model.LotteryForm
import com.example.lambda_aaa.controller.CapacityCheck
import androidx.compose.material3.ButtonDefaults
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.foundation.layout.height
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import com.example.lambda_aaa.model.Lottery
import com.example.lambda_aaa.model.LotteryViewModel
import com.example.lambda_aaa.helper.DateField
import com.example.lambda_aaa.model.CreateLotteryViewModel
import com.example.lambda_aaa.controller.MultiSelectDropdown
import androidx.compose.runtime.LaunchedEffect

/**
 * Owners create lottery screen view
 * @param ownerId owners id string
 * @param campsites list of owner's own campsites
 * @param onClose returns to lotteries screen
 */
@Composable
fun CreateLotteryScreen(
    ownerId: String,
    campsites: List<Campsite>,   // the creator's own campsites
    onClose: () -> Unit,
    viewModel: LotteryViewModel = viewModel(),
    createViewModel: CreateLotteryViewModel = viewModel()
) {
    var form by remember { mutableStateOf(LotteryForm()) }
    val lottery = form.toLotteryOrNull(ownerId)
    var isSaving by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(ownerId) { createViewModel.loadOwners(ownerId) }

    val otherOwners = createViewModel.otherOwners
    val ownerNames = otherOwners.associate { it.uid to it.name }

    // Own campsites + campsites of every selected collaborator
    val availableCampsites = campsites + form.collaboratorIds.flatMap {
        createViewModel.collaboratorCampsites[it].orEmpty()
    }

    Column(Modifier.fillMaxSize()) {
        // Top bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onClose) {
                Icon(
                    Icons.Default.Close,
                    contentDescription = "Close"
                )
            }
            Text(
                "Create lottery",
                style = MaterialTheme.typography.titleMedium,
                textAlign = TextAlign.Center,
                modifier = Modifier.weight(1f)
            )
            Spacer(Modifier.width(48.dp)) // balances the close button so the title stays centred
        }
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            errorMessage?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            MultiSelectDropdown(
                label = "Collaborators",
                options = otherOwners,
                selected = otherOwners.filter { it.uid in form.collaboratorIds },
                itemLabel = { it.name },
                onToggle = { owner ->
                    form = if (owner.uid in form.collaboratorIds) {
                        val theirIds = createViewModel.collaboratorCampsites[owner.uid].orEmpty()
                            .map { it.cid }
                            .toSet()
                        form.removeCollaborator(owner.uid, theirIds)
                    } else {
                        createViewModel.loadCampsitesFor(owner.uid)
                        form.addCollaborator(owner.uid)
                    }
                }
            )

            if (createViewModel.loadingOwnerIds.isNotEmpty()) {
                Text(
                    "Loading collaborators' campsites…",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            createViewModel.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }

            MultiSelectDropdown(
                label = "Campsites",
                options = availableCampsites,
                selected = availableCampsites.filter { it.cid in form.campsiteIDs },
                itemLabel = { campsite ->
                    // Label collaborators' campsites with their owner, in case two share a name
                    if (campsite.ownerId == ownerId) campsite.name
                    else "${campsite.name} (${ownerNames[campsite.ownerId] ?: "collaborator"})"
                },
                onToggle = { campsite -> form = form.toggleCampsite(campsite.cid) }
            )
            OutlinedTextField(
                value = form.name,
                onValueChange = { form = form.copy(name = it) },
                label = { Text("Lottery name") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                DateField("Registration opens", form.regStart, Modifier.weight(1f)) {
                    form = form.copy(regStart = it)
                }
                DateField("Registration closes", form.regEnd, Modifier.weight(1f)) {
                    form = form.copy(regEnd = it)
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                DateField("Booking starts", form.bookStart, Modifier.weight(1f)) {
                    form = form.copy(bookStart = it)
                }
                DateField("Booking ends", form.bookEnd, Modifier.weight(1f)) {
                    form = form.copy(bookEnd = it)
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                NumberField("Number of winners", form.winnersText, Modifier.weight(1f).testTag("winnersField")) {
                    form = form.copy(winnersText = it)
                }
                NumberField("Waitlist capacity", form.capacityText, Modifier.weight(1f).testTag("capacityField")) {
                    form = form.copy(capacityText = it)
                }
            }

            Text("Choose at least one campsite, ordered dates, and a positive winner count. Leave capacity blank for no limit.", style = MaterialTheme.typography.bodySmall)
            CapacityCheck(form.numWinners, form.waitlistCapacity)
            Button(
                enabled = lottery != null && !isSaving,
                onClick = {
                    lottery?.let {
                        isSaving = true
                        errorMessage = null
                        viewModel.createLottery(it) { success, error ->
                            isSaving = false
                            if (success) onClose()
                            else errorMessage = error ?: "Couldn't create lottery"
                        }
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF3D5A40)),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("createLotteryButton")
            ) { Text(if (isSaving) "Creating" else "Create lottery") }
        }
    }
}


/**
 * Used to edit and update an existing Lottery
 *
 * It takes a Lottery class and updates it by updating every value, other than the ID
 *
 * @param lottery an existing Lottery class
 * @param onClose a callback to return to the previous screen once the user is done with their edit
 * @param viewModel a function used to send data to the LotteryRepository, which updates the database
 * @return null
 */
@Composable
fun EditLotteryScreen(
    lottery: Lottery,
    onClose: () -> Unit,
    viewModel: LotteryViewModel = viewModel()
) {
    var form by remember(lottery.id) { mutableStateOf(LotteryForm(
        collaboratorIds = lottery.ownerIds.toSet(),
        campsiteIDs = lottery.campsiteIDs,
        name = lottery.name,
        regStart = lottery.registrationPeriod?.start,
        regEnd = lottery.registrationPeriod?.end,
        bookStart = lottery.bookingPeriod?.start,
        bookEnd = lottery.bookingPeriod?.end,
        winnersText = lottery.numWinners.toString(),
        capacityText = lottery.waitlistCapacity.takeIf { it > 0 }?.toString().orEmpty()
    )) }
    val updatedLottery = form.toLotteryOrNull() // Basically the format of a lottery
    var isSaving by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    Column(Modifier.fillMaxSize()) {
        // Top bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onClose) {
                Icon(
                    Icons.Default.Close,
                    contentDescription = "Close"
                )
            }
            Text(
                "Edit lottery",
                style = MaterialTheme.typography.titleMedium,
                textAlign = TextAlign.Center,
                modifier = Modifier.weight(1f)
            )
            Spacer(Modifier.width(48.dp)) // balances the close button so the title stays centred
        }
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            errorMessage?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            OutlinedTextField(
                value = form.name,
                onValueChange = { form = form.copy(name = it) },
                label = { Text("Lottery name") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                DateField("Registration opens", form.regStart, Modifier.weight(1f)) {
                    form = form.copy(regStart = it)
                }
                DateField("Registration closes", form.regEnd, Modifier.weight(1f)) {
                    form = form.copy(regEnd = it)
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                DateField("Booking starts", form.bookStart, Modifier.weight(1f)) {
                    form = form.copy(bookStart = it)
                }
                DateField("Booking ends", form.bookEnd, Modifier.weight(1f)) {
                    form = form.copy(bookEnd = it)
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                NumberField("Number of winners", form.winnersText, Modifier.weight(1f).testTag("winnersField")) {
                    form = form.copy(winnersText = it)
                }
                NumberField("Waitlist capacity", form.capacityText, Modifier.weight(1f).testTag("capacityField")) {
                    form = form.copy(capacityText = it)
                }
            }

            Text("Choose at least one campsite, ordered dates, and a positive winner count. Leave capacity blank for no limit.", style = MaterialTheme.typography.bodySmall)
            CapacityCheck(form.numWinners, form.waitlistCapacity)
            Button(
                enabled = updatedLottery != null && !isSaving,
                onClick = {
                    updatedLottery?.let {
                        isSaving = true
                        errorMessage = null
                        viewModel.editLottery(it, lotteryID = lottery.id) { success, error -> // calls helper function to update database
                            isSaving = false
                            if (success) onClose() // if it successfully updates, we automatically return
                            else errorMessage = error ?: "Couldn't edit lottery"
                        }
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF3D5A40)),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("createLotteryButton")
            ) { Text(if (isSaving) "Saving" else "Update lottery") }
        }
    }
}

/**
 * Handles logic for numeric fields such as numWinners and waitlistCapacity
 * @param label string for the name of the field
 * @param value current value stored in the field
 * @param onValueChange changes field when value changes
 */
@Composable
fun NumberField(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    onValueChange: (String) -> Unit
) {
    OutlinedTextField(
        value = value,
        onValueChange = { if (it.all(Char::isDigit) && it.length <= 5) onValueChange(it) },
        label = { Text(label) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        modifier = modifier
    )
}

// The picker returns UTC milliseconds, so convert using UTC