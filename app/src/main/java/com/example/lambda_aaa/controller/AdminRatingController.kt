package com.example.lambda_aaa.controller

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.example.lambda_aaa.model.CampsiteRepository
import kotlinx.coroutines.CoroutineScope
import com.example.lambda_aaa.model.Rating
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/** Loads campsite reviews and prevents overlapping add/remove requests while a write is pending. */
class AdminRatingController(
    private val cid: String,
    private val repository: CampsiteRepository,
    dispatcher: CoroutineDispatcher = Dispatchers.Main.immediate
) {
    var ratings by mutableStateOf<List<Rating>>(emptyList())
        private set
    var isLoading by mutableStateOf(true)
        private set
    var errorMessage by mutableStateOf<String?>(null)
        private set

    var isSaving by mutableStateOf(false)
        private set

    private val scope = CoroutineScope(SupervisorJob() + dispatcher)

    init {
        refresh()
    }

    fun refresh() {
        isLoading = true
        errorMessage = null
        repository.getCampsiteRatings(campsiteId = cid) { success, ratingList, msg ->
            if (success) ratings = ratingList else errorMessage = "Failed to load ratings: $msg"
            isLoading = false
        }
    }

    /**
     * Communicates with database and remove rating given rid
     *
     * @param rid rating id
     * @param onResult what to do after result is produced
     */
    fun removeRating(
        rid: String,
        onResult: (Boolean, String?) -> Unit,
    ) {
        if (isSaving) { onResult(false, "A rating change is already being saved."); return }
        isSaving = true
        scope.launch {
            repository.removeCampsiteRatings(cid = cid, rid = rid) { success, msg ->
                isSaving = false
                if (success) {
                    refresh()
                }
                onResult(success, msg)
            }
        }
    }

    /**
     * Communicates with database and add rating given rid
     *
     * @param newRating rating to be added
     * @param cid campsite id
     * @param onResult what to do after result is produced
     */
    fun addRating(
        newRating: Rating,
        cid: String,
        onResult: (Boolean, String?) -> Unit,
    ) {
        if (isSaving) { onResult(false, "A rating change is already being saved."); return }
        isSaving = true
        scope.launch {
            repository.addCampsiteRating(rating = newRating, campsiteId = cid) { success, msg ->
                isSaving = false
                if (success) {
                    refresh()
                }
                onResult(success, msg)
            }
        }
    }
}