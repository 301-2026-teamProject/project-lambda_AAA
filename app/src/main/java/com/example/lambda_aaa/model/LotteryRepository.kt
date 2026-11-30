package com.example.lambda_aaa.model

import com.google.firebase.Firebase
import com.google.firebase.firestore.firestore
import androidx.compose.runtime.mutableStateListOf
import android.util.Log
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Transaction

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
            !registration.end.isBefore(period.start) || !period.start.isBefore(period.end)) {
            onResult(false, "Choose valid lottery dates, winner count, and waitlist capacity.")
            return
        }
        val lotteryDoc = lotteryRef.document(lotteryID)
        val campsiteDocs = lottery.campsiteIDs.distinct().map { campsiteDb.collection("campsites").document(it) }
        campsiteDb.runTransaction { transaction: Transaction ->
            val existing = transaction.get(lotteryDoc)
            if (requireExisting) {
                require(existing.exists()) { "Lottery does not exist." }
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
            val savedOwners = (lottery.ownerIds +
                (existing.get("ownerIDs") as? List<*>)?.filterIsInstance<String>().orEmpty()).distinct()
            transaction.set(lotteryDoc, lottery.toMap() + mapOf("id" to lotteryID, "ownerIDs" to savedOwners))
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
