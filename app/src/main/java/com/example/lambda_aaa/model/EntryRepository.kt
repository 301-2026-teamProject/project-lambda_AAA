package com.example.lambda_aaa.model
import com.google.firebase.Firebase
import com.google.firebase.firestore.firestore
import com.google.firebase.firestore.FirebaseFirestore
import java.time.LocalDate
import java.time.ZoneId

class EntryRepository(private val db: FirebaseFirestore = Firebase.firestore) {
    private val entriesRef = db.collection("lottery_entries")

    /**
     * Allows an entrant (userId) to join a lottery waitlist (lotteryId)
     * Checks if user has already joined, and if they are WITHDRAWN to keep entrants under maxCapacity
     * Collaborators: EntryStatus, LotteryEntry, Firestore
     */
    @Suppress("UNUSED_PARAMETER")
    fun joinWaitlist(
        lotteryId: String,
        userId: String,
        maxCapacity: Int,
        onResult: (Boolean, String?) -> Unit
    ) {
        val lotteryRef = db.collection("lotteries").document(lotteryId)
        lotteryRef.get().addOnSuccessListener { initial ->
            val initialVersion = initial.getLong("entryVersion") ?: 0L
            entriesRef.whereEqualTo("lotteryId", lotteryId).get().addOnSuccessListener { query ->
                val newEntryRef = entriesRef.document()
                db.runTransaction { transaction ->
                    val snapshot = transaction.get(lotteryRef)
                    val lottery = Lottery.fromMap(lotteryId, snapshot.data
                        ?: throw IllegalArgumentException("Lottery no longer exists."))
                    require(lottery.isRegistrationOpen(LocalDate.now(ZoneId.of("America/Edmonton"))) &&
                        snapshot.get("drawCompletedAt") == null) { "Registration is closed for this lottery." }
                    require(userId.isNotBlank()) { "An entrant profile is required." }
                    // Serializes joins so two entrants cannot both take the final waitlist place.
                    require((snapshot.getLong("entryVersion") ?: 0L) == initialVersion) {
                        "The waitlist changed. Please try joining again."
                    }
                    val current = query.documents.map { transaction.get(it.reference) }.filter { it.exists() }
                    val existing = current.firstOrNull { it.getString("userId") == userId }
                    if (existing != null && existing.getString("status") != EntryStatus.WITHDRAWN.name) {
                        return@runTransaction "Already joined."
                    }
                    val waitingCount = current.count { it.getString("status") == EntryStatus.WAITING.name }
                    require(lottery.waitlistCapacity == 0 || waitingCount < lottery.waitlistCapacity) { "This waitlist is full." }
                    if (existing == null) {
                        transaction.set(newEntryRef, LotteryEntry(id = newEntryRef.id, lotteryId = lotteryId,
                            userId = userId, status = EntryStatus.WAITING).toMap())
                    } else {
                        transaction.update(existing.reference, "status", EntryStatus.WAITING.name)
                    }
                    transaction.update(lotteryRef, "entryVersion", initialVersion + 1)
                    null
                }.addOnSuccessListener { onResult(true, it) }
                    .addOnFailureListener { onResult(false, it.message ?: "Could not join the waitlist.") }
            }.addOnFailureListener { onResult(false, it.message ?: "Could not load the waitlist.") }
        }.addOnFailureListener { onResult(false, it.message ?: "Could not load the lottery.") }
    }

    /**
     * Allows a user (userId) to leave a waitlist (lotteryId)
     * Checks if user has already joined a lottery in which the status will be changed to WITHDRAWN
     * Collaborators: EntryStatus, Firestore
     */
    fun leaveWaitlist(
        lotteryId: String,
        userId: String,
        onResult: (Boolean, String?) -> Unit
    ) {
        entriesRef.whereEqualTo("lotteryId", lotteryId)
            .get()
            .addOnSuccessListener { snapshot ->
                val snapshotDocs = snapshot.documents.filter { it.getString("userId") == userId }
                if (snapshotDocs.isEmpty()) {
                    onResult(true, null)
                } else {
                    db.runTransaction { transaction ->
                        val current = snapshotDocs.map { transaction.get(it.reference) }
                        require(current.all { it.getString("status") in listOf("WAITING", "WITHDRAWN") }) {
                            "This entry has already been drawn and cannot leave the waitlist."
                        }
                        current.forEach { transaction.update(it.reference, "status", EntryStatus.WITHDRAWN.name) }
                    }.addOnSuccessListener { onResult(true, null) }
                        .addOnFailureListener { e -> onResult(false, e.message) }
                }
            }
            .addOnFailureListener { e -> onResult(false, e.message) }
    }

    /**
     * Fetches an entrants records for a lottery including if they are WAITING, SELECTED, or WITHDRAWN
     * Collaborators: LotteryEntry, EntryStatus, Firestore
     */
    fun getEntry(
        lotteryId: String,
        userId: String,
        onResult: (Boolean, LotteryEntry?, String?) -> Unit
    ) {
        entriesRef.whereEqualTo("lotteryId", lotteryId)
            .get()
            .addOnSuccessListener { snapshot ->
                try {
                    val doc = snapshot.documents.firstOrNull { it.getString("userId") == userId }
                    if (doc == null) {
                        onResult(true, null, null)
                    } else {
                        val statusStr = doc.getString("status") ?: EntryStatus.WAITING.name
                        val status = try { EntryStatus.valueOf(statusStr) } catch (_: Exception) { EntryStatus.WAITING }
                        val entry = LotteryEntry(
                            id = doc.id,
                            lotteryId = doc.getString("lotteryId") ?: lotteryId,
                            userId = doc.getString("userId") ?: userId,
                            status = status,
                            timestamp = doc.getTimestamp("timestamp")
                        )
                        onResult(true, entry, null)
                    }
                } catch (e: Exception) {
                    onResult(false, null, e.message ?: "Could not read lottery entry.")
                }
            }
            .addOnFailureListener { e -> onResult(false, null, e.message) }
    }

    /**
     * Fetches all entrant records associated with a specific lottery including if they are WAITING, SELECTED, or WITHDRAWN
     * Collaborators: LotteryEntry, EntryStatus, Firestore
     */
    fun getEntriesLottery(
        lotteryId: String,
        onResult: (Boolean, List<LotteryEntry>, String?) -> Unit
    ) {
        entriesRef.whereEqualTo("lotteryId", lotteryId)
            .get()
            .addOnSuccessListener { snapshot ->
                val list = mutableListOf<LotteryEntry>()
                for (doc in snapshot.documents) {
                    try {
                        val statusStr = doc.getString("status") ?: EntryStatus.WAITING.name
                        val status = try { EntryStatus.valueOf(statusStr) } catch (_: Exception) { EntryStatus.WAITING }
                        list.add(LotteryEntry(
                            id = doc.id,
                            lotteryId = doc.getString("lotteryId") ?: lotteryId,
                            userId = doc.getString("userId") ?: "",
                            status = status,
                            timestamp = doc.getTimestamp("timestamp")
                        ))
                    } catch (_: Exception) {}
                }
                onResult(true, list, null)
            }
            .addOnFailureListener { e -> onResult(false, emptyList(), e.message) }
    }

    /**
     * Fetches all lottery entries for a specific entrant across all lotteries
     * Collaborators: LotteryEntry, EntryStatus, Firestore
     */
    fun getEntriesEntrant(
        userId: String,
        onResult: (Boolean, List<LotteryEntry>, String?) -> Unit
    ) {
        entriesRef.whereEqualTo("userId", userId)
            .get()
            .addOnSuccessListener { snapshot ->
                val list = mutableListOf<LotteryEntry>()
                for (doc in snapshot.documents) {
                    try {
                        val statusStr = doc.getString("status") ?: EntryStatus.WAITING.name
                        val status = try { EntryStatus.valueOf(statusStr) } catch (_: Exception) { EntryStatus.WAITING }
                        list.add(LotteryEntry(
                            id = doc.id,
                            lotteryId = doc.getString("lotteryId") ?: "",
                            userId = doc.getString("userId") ?: userId,
                            status = status,
                            timestamp = doc.getTimestamp("timestamp")
                        ))
                    } catch (_: Exception) {}
                }
                onResult(true, list, null)
            }
            .addOnFailureListener { e -> onResult(false, emptyList(), e.message) }
    }

    fun deleteEntry(entry: LotteryEntry, onResult: (Boolean, String?) -> Unit) {
        entriesRef.document(entry.id).delete()
            .addOnSuccessListener { onResult(true, null) }
            .addOnFailureListener { e -> onResult(false, e.message)  }
    }

    /**
     * Updates the status of a list of lottery entries at the same time
     * Collaborators: LotteryEntry, Firestore
     */
    fun updateStatus(entries: List<LotteryEntry>, onResult: (Boolean, String?) -> Unit) {
        if (entries.isEmpty()) {
            onResult(true, null)
            return
        }
        val batch = db.batch()
        for (entry in entries) {
            val docRef = entriesRef.document(entry.id)
            batch.set(docRef, entry.toMap())
        }
        batch.commit()
            .addOnSuccessListener { onResult(true, null) }
            .addOnFailureListener { e -> onResult(false, e.message) }
    }
}
