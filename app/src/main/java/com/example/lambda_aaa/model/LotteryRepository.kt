package com.example.lambda_aaa.model

import com.google.firebase.Firebase
import com.google.firebase.firestore.firestore
import androidx.compose.runtime.mutableStateListOf
import android.util.Log
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Transaction
import com.google.firebase.firestore.SetOptions
import com.google.firebase.firestore.FieldValue

/**
 * Retrieves lotteries from Firestore on startup
 * @property _lotteries stores all decoded Firestore lotteries
 * @property campsiteDb Firestore connection
 * @property lotteryRef Firestore lotteries collection
 * @property lotteryRef decodes Firestore lotteries and adds to _lotteries, handles failures
 */
class LotteryRepository(private val campsiteDb: FirebaseFirestore = Firebase.firestore) {

    private val _lotteries = mutableStateListOf<Lottery>()
    private val lotteryRef = campsiteDb.collection("lotteries")

    private val listener = lotteryRef.addSnapshotListener { snapshots, exception ->
            if (exception != null) {
                Log.e("LotteryRepo", "Listen failed", exception)
                return@addSnapshotListener
            }

            val decoded = snapshots?.documents.orEmpty().mapNotNull { doc ->
                runCatching { Lottery.fromMap(doc.id, doc.data.orEmpty()) }
                    .onFailure { Log.w("LotteryRepo", "Skipping bad lottery ${doc.id}", it) }
                    .getOrNull()
            }

            _lotteries.clear()
            _lotteries.addAll(decoded)
        }

    fun close() { listener.remove() }

    fun create(lottery: Lottery, onResult: (Boolean, String?) -> Unit) {
        saveWithAvailabilityCheck(lottery, lottery.id, false, onResult)
    }

    fun deleteLottery(lottery: Lottery, onResult: (Boolean, String?) -> Unit) {
        lotteryRef.document(lottery.id).delete()
            .addOnSuccessListener { onResult(true, null) }
            .addOnFailureListener { e -> onResult(false, e.message)  }
    }
    fun updateLottery(lottery: Lottery, lotteryID: String, onResult: (Boolean, String?) -> Unit) {
        saveWithAvailabilityCheck(lottery, lotteryID, true, onResult)
    }

    /** Deletion cleanup preserves draw history and collaborators, including completed lotteries. */
    fun unlinkCampsite(lotteryId: String, campsiteId: String, onResult: (Boolean, String?) -> Unit) {
        lotteryRef.document(lotteryId).update("campsiteIDs", FieldValue.arrayRemove(campsiteId))
            .addOnSuccessListener { onResult(true, null) }
            .addOnFailureListener { onResult(false, it.message ?: "Could not unlink deleted campsite.") }
    }

    private fun saveWithAvailabilityCheck(
        lottery: Lottery,
        lotteryID: String,
        requireExisting: Boolean,
        onResult: (Boolean, String?) -> Unit
    ) {
        val period = lottery.bookingPeriod
        if (period == null || lottery.campsiteIDs.isEmpty()) {
            onResult(false, "Choose lottery stay dates and at least one campsite.")
            return
        }
        val registration = lottery.registrationPeriod
        if (lottery.name.isBlank() || lottery.numWinners <= 0 || lottery.waitlistCapacity < 0 ||
            (lottery.waitlistCapacity > 0 && lottery.waitlistCapacity < lottery.numWinners) ||
            registration == null || !registration.start.isBefore(registration.end) ||
            !registration.end.isBefore(period.start) || !period.start.isBefore(period.end) ||
            lottery.campsiteIDs.any { it.isBlank() } || lottery.ownerIds.any { it.isBlank() }) {
            onResult(false, "Choose valid dates, a positive winner count, and capacity at least the winner count (or no limit).")
            return
        }
        val lotteryDoc = lotteryRef.document(lotteryID)
        val campsiteDocs = lottery.campsiteIDs.distinct().map { campsiteDb.collection("campsites").document(it) }
        campsiteDb.runTransaction { transaction: Transaction ->
            val existing = transaction.get(lotteryDoc)
            if (requireExisting) {
                require(existing.exists()) { "Lottery does not exist." }
                require(existing.get("drawCompletedAt") == null) { "A completed lottery cannot be edited." }
            } else {
                require(!existing.exists()) { "This lottery already exists. Reopen it to edit its details." }
            }
            val campsites = campsiteDocs.map { doc ->
                val snapshot = transaction.get(doc)
                require(snapshot.get("availablePeriod") != null) {
                    "Set availability for ${snapshot.getString("name") ?: snapshot.id} before adding it to a lottery."
                }
                CampsiteFirestoreMapper.decode(snapshot.id,
                    snapshot.data ?: throw IllegalArgumentException("A selected campsite no longer exists."))
            }
            campsites.forEach { campsite ->
                require(!campsite.availablePeriod.start.isAfter(period.start) &&
                    !campsite.availablePeriod.end.isBefore(period.end)) {
                    "${campsite.name.ifBlank { campsite.cid }} must be available from ${period.start} through ${period.end}."
                }
            }
            val ownerIds = (lottery.ownerIds + campsites.map { it.ownerId }).distinct()
            ownerIds.forEach { ownerId ->
                require(ownerId.isNotBlank() && transaction.get(campsiteDb.collection("users").document(ownerId))
                    .getBoolean("isOwner") == true) { "A selected collaborator is no longer a campsite owner." }
            }
            transaction.set(lotteryDoc, lottery.toMap() + mapOf("id" to lotteryID, "ownerIDs" to ownerIds), SetOptions.merge())
        }.addOnSuccessListener { onResult(true, null) }
            .addOnFailureListener { e -> onResult(false, e.message) }
    }

    fun getLottery(id: String, onResult: (Boolean, Lottery?, String?) -> Unit) {
        lotteryRef.document(id).get()
            .addOnSuccessListener { snapshot ->
                val lottery = try {
                    snapshot.data?.let { Lottery.fromMap(snapshot.id, it) }
                } catch (e: RuntimeException) {
                    onResult(false, null, e.message)
                    return@addOnSuccessListener
                }
                onResult(true, lottery, null)
            }
            .addOnFailureListener { e ->
                onResult(false, null, e.message)
            }
    }

    fun getAllLotteries(onResult: (Boolean, List<Lottery>, String?) -> Unit) {
        lotteryRef.get()
            .addOnSuccessListener { snapshot ->
                val lotteries = try {
                    snapshot.documents.map { Lottery.fromMap(it.id, it.data.orEmpty()) }
                } catch (e: RuntimeException) {
                    onResult(false, emptyList(), e.message)
                    return@addOnSuccessListener
                }
                onResult(true, lotteries, null)
            }
            .addOnFailureListener { e ->
                onResult(false, emptyList(), e.message)
            }
    }
}
