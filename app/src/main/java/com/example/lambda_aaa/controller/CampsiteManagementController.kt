package com.example.lambda_aaa.controller

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.example.lambda_aaa.model.Campsite
import com.example.lambda_aaa.model.CampsiteRepository
import com.google.firebase.firestore.GeoPoint
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import android.location.Geocoder
import java.util.Locale
import android.content.Context
import android.util.Log
import androidx.compose.runtime.mutableStateListOf
import com.example.lambda_aaa.model.EntryRepository
import com.example.lambda_aaa.model.Lottery
import com.example.lambda_aaa.model.LotteryEntry
import com.example.lambda_aaa.model.LotteryRepository
import java.io.IOException
import kotlinx.coroutines.withContext
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.LocalDate
import com.example.lambda_aaa.model.DateRange

/**
 * loads the campsite by cid, and pushes the edited values
 * back through CampsiteRepository. The view never touches the repository.
 *
 * @property cid campsite id
 * @property uid user id; used to compared with updated campsite's ownerId
 * @property isNew true if the campsite is being created, false otherwise
 * @property repository contain reference to CampsiteRepository
 * @property campsite stores campsite data
 * @property errorMessage stores error message if error occurs; null otherwise
 */
class CampsiteManagementController(
    private val cid: String,
    private val uid: String,
    private val isNew: Boolean,
    private val repository: CampsiteRepository,
    private val context: Context,
    private val db: com.google.firebase.firestore.FirebaseFirestore? = null,
) {
    var campsite by mutableStateOf<Campsite?>(null)
        private set
    var isLoading by mutableStateOf(true)
        private set
    var isSaving by mutableStateOf(false)
        private set
    var errorMessage by mutableStateOf<String?>(null)
        private set

    var geoResult by mutableStateOf<Pair<String, GeoPoint?>>(Pair("", null))
        private set
    var isSearching by mutableStateOf(false)
        private set
    var geoSearchErrorMessage by mutableStateOf<String?>(null)
        private set

    init {
        if (isNew) {
            this.campsite = Campsite(
                cid = cid,
                ownerId = uid
            )
            isLoading = false
        } else {
            repository.getCampsite(
                cid = cid
            ) { exist, campsite, msg ->
                if (exist && campsite != null) {
                    this.campsite = campsite
                    geoResult = campsite.address to campsite.mapLocation
                } else {
                    errorMessage = "Failed to load campsite: $msg"
                }
                isLoading = false
            }
        }
    }

    /** Called by the view when the user taps Save.
     *
     * @param name campsite name
     * @param address campsite address
     * @param description campsite description
     * @param rulesAndPolicy campsite rules and policy
     * @param cancellationPolicy campsite cancellation policies
     * @param tags campsite tags
     * @param maxOccupancy max occupancy for each campsite
     * @param onSave trigger app to return to main screen after saving
     */
    fun save(
        name: String,
        address: String,
        mapLocation: GeoPoint?,
        description: String,
        rulesAndPolicy: String,
        cancellationPolicy: String,
        tags: List<String>,
        maxOccupancy: String,
        availableStart: LocalDate?,
        availableEnd: LocalDate?,
        onSave: (Boolean, String) -> Unit,
        pricePerNight: String = campsite?.pricePerNight?.toString() ?: "0",
        imageUrl: String? = campsite?.imageUrl,
    ) {
        if (isSaving) return
        val original = campsite ?: return
        val c = original.copy()

        if (name.isBlank() || address.isBlank()) {
            errorMessage = "Name and address are required."
            return
        }
        val maxOccupancy = maxOccupancy.toIntOrNull()
        if (maxOccupancy == null || maxOccupancy <= 0) {
            errorMessage = "Maximum occupancy must be a whole number greater than 0."
            return
        }
        if (availableStart == null || availableEnd == null || !availableEnd.isAfter(availableStart)) {
            errorMessage = "Choose an availability start and end date, with the end after the start."
            return
        }

        val price = pricePerNight.toBigDecimalOrNull()
        if (price == null || price.signum() < 0 || !price.toDouble().isFinite() || price.stripTrailingZeros().scale() > 2) {
            errorMessage = "Price must be a non-negative amount with at most two decimal places."
            return
        }
        if (!isNew && c.ownerId != uid) {
            errorMessage = "You are not the owner of that campsite."
            onSave(false, errorMessage!!)
            return
        }
        c.pricePerNight = price.toDouble()
        c.imageUrl = imageUrl
        // Update the model, then hand it to the repository.
        // ratingAverage is deliberately not touched: it is computed from entrant ratings.
        c.name = name.trim()
        c.address = address.trim()
        c.mapLocation = mapLocation
        c.description = description.trim()
        c.rulesAndPolicy = rulesAndPolicy.trim()
        c.cancellationPolicy = cancellationPolicy.trim()
        c.tags = tags
        c.maxOccupancy = maxOccupancy
        c.availablePeriod = DateRange(availableStart, availableEnd)

        errorMessage = null
        isSaving = true
        val finished: (Boolean, String?) -> Unit = { success, message ->
            isSaving = false
            if (success) campsite = c
            val text = if (success) {
                if (isNew) "Campsite registered!" else "Changes applied!"
            } else "Could not save campsite: ${message ?: "Please try again."}"
            errorMessage = if (success) null else text
            onSave(success, text)
        }
        if (isNew) repository.addCampsite(c, finished) else repository.updateCampsite(c, finished)
    }

    fun geoSearch(address: String) {
        isSearching = true
        geoSearchErrorMessage = null
        @Suppress("DEPRECATION")
        CoroutineScope(Dispatchers.IO).launch {
            val hit = try {
                Geocoder(context, Locale.getDefault())
                    .getFromLocationName(address, 1)?.firstOrNull()
            } catch (e: IOException) { null }
            withContext(Dispatchers.Main) {
                isSearching = false
                if (hit == null) geoSearchErrorMessage = "No matching location found."
                else geoResult = Pair(address.trim(),
                    GeoPoint(hit.latitude, hit.longitude))
            }
        }
    }

    /** Calls each Repository to remove a Campsite, its link to any Lotteries, and the Lottery Entries to those Lotteries (if removed)
     *
     * @param campsite campsite name
     * @param onFail message to be returned if any step fails
     */
    fun deleteCampsite(
        campsite: Campsite,
        onComplete: (Boolean, String?) -> Unit = { _, _ -> },
        onFail: (String) -> Unit = {},
    ) {
        val lotteryRepo = db?.let { LotteryRepository(it) } ?: LotteryRepository()
        val entryRepo = db?.let { EntryRepository(it) } ?: EntryRepository()
        fun finish(ok: Boolean, message: String?) {
            lotteryRepo.close()
            if (!ok) onFail(message ?: "Could not delete campsite.")
            onComplete(ok, message)
        }
        lotteryRepo.getAllLotteries { ok, lotteries, message ->
            if (!ok) {
                finish(false, message)
            } else {
                val linked = lotteries.filter { campsite.cid in it.campsiteIDs }
                fun removeNext(index: Int) {
                    if (index == linked.size) {
                        repository.deleteCampsite(campsite) { success, error -> finish(success, error) }
                        return
                    }
                    val lottery = linked[index]
                    val remaining = lottery.campsiteIDs.filterNot { it == campsite.cid }
                    if (remaining.isNotEmpty()) {
                        lotteryRepo.unlinkCampsite(lottery.id, campsite.cid) { success, error ->
                            if (success) removeNext(index + 1) else finish(false, error)
                        }
                    } else {
                        entryRepo.getEntriesLottery(lottery.id) { success, entries, error ->
                            if (!success) finish(false, error) else {
                                fun deleteEntryAt(entryIndex: Int) {
                                    if (entryIndex == entries.size) {
                                        lotteryRepo.deleteLottery(lottery) { deleted, deleteError ->
                                            if (deleted) removeNext(index + 1) else finish(false, deleteError)
                                        }
                                    } else entryRepo.deleteEntry(entries[entryIndex]) { deleted, deleteError ->
                                        if (deleted) deleteEntryAt(entryIndex + 1) else finish(false, deleteError)
                                    }
                                }
                                deleteEntryAt(0)
                            }
                        }
                    }
                }
                removeNext(0)
            }
        }
    }
}
