package com.example.lambda_aaa.view

import java.math.BigDecimal
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.example.lambda_aaa.controller.CampsiteManagementController
import com.example.lambda_aaa.model.Campsite
import com.example.lambda_aaa.model.CampsiteTags
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBackIosNew
import androidx.compose.runtime.saveable.rememberSaveable
import com.google.firebase.firestore.GeoPoint
import java.math.RoundingMode
import kotlin.math.roundToInt
import com.example.lambda_aaa.ui.theme.SubText
import com.example.lambda_aaa.helper.DateField
import java.time.LocalDate

/**
 * View: only displays state from the controller and forwards the Save click.
 * Usage: CampsiteEditView(cid = "abc123", onDone = { navController.popBackStack() })
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TagSelector(
    selected: List<String>,
    onChange: (List<String>) -> Unit,
    options: List<String> = CampsiteTags.ALL,
) {
    Text("Tags", style = MaterialTheme.typography.titleSmall)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        // (options + selected).distinct() keeps any old tag that isn't in the list anymore
        (options + selected).distinct().forEach { tag ->
            FilterChip(
                selected = tag in selected,
                onClick = { onChange(if (tag in selected) selected - tag else selected + tag) },
                label = { Text(tag) },
            )
        }
    }
}

@Composable
fun CampsiteEditorView(
    isNew: Boolean,
    onDone: (Boolean, String) -> Unit,
    onBack: () -> Unit,
    controller: CampsiteManagementController
) {
    CampsiteEditorContent(
        isNew = isNew,
        campsite = controller.campsite,
        isLoading = controller.isLoading,
        isSaving = controller.isSaving,
        isSearching = controller.isSearching,
        errorMessage = controller.errorMessage,
        geoSearchErrorMessage = controller.geoSearchErrorMessage,
        geoResult = controller.geoResult,
        geoSearch = { address -> controller.geoSearch(address) },
        save = { name, address, mapLocation, desc, rule, cancel, tags, maxOcc, availableStart, availableEnd, price, image, onSave ->
            controller.save(
                name = name,
                address = address,
                mapLocation = mapLocation,
                description = desc,
                rulesAndPolicy = rule,
                cancellationPolicy = cancel,
                tags = tags,
                maxOccupancy = maxOcc,
                availableStart = availableStart,
                availableEnd = availableEnd,
                onSave = onSave,
                pricePerNight = price,
                imageUrl = image
            )
        },
        onSave = onDone,
        onBack = onBack  // back button logic
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CampsiteEditorContent(
    isNew: Boolean,
    campsite: Campsite?,
    isLoading: Boolean,
    isSearching: Boolean,
    errorMessage: String?,
    geoSearchErrorMessage: String?,
    geoResult: Pair<String, GeoPoint?>,
    geoSearch: (String) -> Unit,
    save: (String, String, GeoPoint?, String, String, String, List<String>, String, LocalDate?, LocalDate?, String, String?, (Boolean, String) -> Unit) -> Unit,
    onSave: (Boolean, String) -> Unit,
    onBack: () -> Unit,
    isSaving: Boolean = false
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(if (isNew) "Register Campsite" else "Edit Campsite Information")
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.Default.ArrowBackIosNew, contentDescription = "Back")
                    }
                }
            )
        }
    ) { padding ->
        when {
            isLoading -> Box(Modifier.fillMaxSize().padding(padding), Alignment.Center) {
                CircularProgressIndicator()
            }

            campsite == null -> Box(Modifier.fillMaxSize().padding(padding), Alignment.Center) {
                Text(errorMessage ?: "Campsite does not exist.", color = MaterialTheme.colorScheme.error)
            }

            else -> {
                var name by rememberSaveable(campsite) { mutableStateOf(campsite.name) }
                var address by rememberSaveable(campsite) { mutableStateOf(campsite.address) }
                var price by rememberSaveable(campsite) { mutableStateOf(campsite.pricePerNight.toString()) }
                var image by remember(campsite) { mutableStateOf(campsite.imageUrl) }
                val locationMatches = geoResult.first.trim() == address.trim()
                var description by rememberSaveable(campsite) { mutableStateOf(campsite.description) }
                var rules by rememberSaveable(campsite) { mutableStateOf(campsite.rulesAndPolicy) }
                var cancellation by rememberSaveable(campsite) { mutableStateOf(campsite.cancellationPolicy) }
                var tags by rememberSaveable(campsite) { mutableStateOf(campsite.tags.toList()) }
                var maxOccupancy by rememberSaveable(campsite) { mutableStateOf(campsite.maxOccupancy.toString()) }
                var availableStart by remember(campsite, isNew) {
                    mutableStateOf(if (isNew) null else campsite.availablePeriod.start)
                }
                var availableEnd by remember(campsite, isNew) {
                    mutableStateOf(if (isNew) null else campsite.availablePeriod.end)
                }

                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(padding)
                        .verticalScroll(rememberScrollState())
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    // no Spacer hack needed anymore
                    OutlinedTextField(
                        value = name, onValueChange = { name = it },
                        label = { Text("Name of your campsite") },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = address, onValueChange = { address = it },
                        label = { Text("Address") }, modifier = Modifier.fillMaxWidth(),
                    )
                    Button(
                        onClick = {
                            geoSearch(address)
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text("Search") }
                    when {
                        address.isBlank() -> Text("Enter an address and click Search", color = SubText)
                        isSearching -> CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = SubText
                        )
                        !locationMatches || geoResult.second == null -> Text(geoSearchErrorMessage ?: "No result yet. Click Search", color = MaterialTheme.colorScheme.error)
                        else -> {
                            val geoPoint = geoResult.second
                            geoPoint?.let {
                                Text(
                                    text = "Current Result: (${BigDecimal(geoPoint.latitude).setScale(5,
                                        RoundingMode.HALF_UP)}, ${BigDecimal(geoPoint.longitude).setScale(5,
                                        RoundingMode.HALF_UP)})",
                                    color = SubText,
                                )
                            }
                        }
                    }

                    OutlinedTextField(
                        value = description, onValueChange = { description = it },
                        label = { Text("Description") }, minLines = 3,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = price, onValueChange = { price = it },
                        label = { Text("Price per night ($)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.fillMaxWidth(), singleLine = true,
                    )
                    ImageEditor(image, { image = it }, enabled = !isSaving)
                    TagSelector(selected = tags, onChange = { tags = it })
                    OutlinedTextField(
                        value = maxOccupancy,
                        onValueChange = { input ->
                            if (input.all { it.isDigit() }) maxOccupancy = input
                        },
                        label = { Text("Maximum occupancy") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        DateField("Available from", availableStart, Modifier.weight(1f)) {
                            availableStart = it
                        }
                        DateField("Available until", availableEnd, Modifier.weight(1f)) {
                            availableEnd = it
                        }
                    }
                    OutlinedTextField(
                        value = rules, onValueChange = { rules = it },
                        label = { Text("Rules and policy") }, minLines = 3,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = cancellation, onValueChange = { cancellation = it },
                        label = { Text("Cancellation policy") }, minLines = 2,
                        modifier = Modifier.fillMaxWidth(),
                    )

                    errorMessage?.let {
                        Text(it, color = MaterialTheme.colorScheme.error)
                    }

                    Button(
                        onClick = {
                            save(name, address, if (locationMatches) geoResult.second else null, description, rules, cancellation, tags,
                                maxOccupancy, availableStart, availableEnd, price, image, onSave)
                        },
                        modifier = Modifier.fillMaxWidth(),
                        enabled = !isSaving && !isSearching && locationMatches && geoResult.second != null,
                    ) { Text(if (isSaving) "Saving…" else "Save") }
                }
            }
        }
    }
}
