package com.example.lambda_aaa.model

import com.google.firebase.Firebase
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.firestore
import java.time.LocalDate
import java.time.ZoneId

// shortcut: one transaction per draw; use a resumable job if a draw approaches Firestore request limits.
/** Manual drawing and the scheduled function share one completion marker and notification IDs. */
class DrawRepository(private val db: FirebaseFirestore = Firebase.firestore) {
    fun draw(lotteryId: String, onResult: (Boolean, String?) -> Unit) {
        val lotteryRef = db.collection("lotteries").document(lotteryId)
        lotteryRef.get().addOnSuccessListener { initialLottery ->
            val initialVersion = initialLottery.getLong("entryVersion") ?: 0L
            db.collection("lottery_entries").whereEqualTo("lotteryId", lotteryId).get()
                .addOnSuccessListener { query ->
                    db.runTransaction { transaction ->
                        val snapshot = transaction.get(lotteryRef)
                        val lottery = Lottery.fromMap(lotteryId, snapshot.data
                            ?: throw IllegalArgumentException("Lottery no longer exists."))
                        require(lottery.isRegistrationEnded(LocalDate.now(ZoneId.of("America/Edmonton")))) {
                            "Registration period has not ended."
                        }
                        require(lottery.numWinners > 0) { "Lottery must have at least one winner." }
                        if (snapshot.get("drawCompletedAt") != null) return@runTransaction "Draw already completed."
                        require((snapshot.getLong("entryVersion") ?: 0L) == initialVersion) {
                            "The waitlist changed. Please retry the draw."
                        }
                        val entries = query.documents.mapNotNull { doc ->
                            val fresh = transaction.get(doc.reference)
                            if (!fresh.exists()) null else fresh.toObject(LotteryEntry::class.java)?.copy(id = fresh.id)
                        }
                        // Old draws had no marker. Never draw again after winners have booked/declined.
                        if (entries.any { it.status !in setOf(EntryStatus.WAITING, EntryStatus.WITHDRAWN) }) {
                            transaction.update(lotteryRef, "drawCompletedAt", FieldValue.serverTimestamp())
                            return@runTransaction "Draw already completed."
                        }
                        val (winners, others) = LotteryDrawer.selectWinners(entries, lottery.numWinners)
                        val results = winners + others
                        val recipients = results.map { it.userId }.distinct().associateWith { uid ->
                            require(uid.isNotBlank()) { "An entry has no entrant ID." }
                            transaction.get(db.collection("users").document(uid))
                        }
                        results.forEach { entry ->
                            transaction.update(db.collection("lottery_entries").document(entry.id), "status", entry.status.name)
                            val recipient = recipients.getValue(entry.userId)
                            if (recipient.exists() && recipient.getBoolean("notificationsEnabled") != false) {
                                val won = entry.status == EntryStatus.SELECTED
                                val notice = AppNotification(
                                    recipientId = entry.userId,
                                    senderId = "system",
                                    lotteryId = lotteryId,
                                    lotteryName = lottery.name,
                                    message = if (won) "You were selected for ${lottery.name}!" else "You were not selected for ${lottery.name}.",
                                    type = if (won) NotificationType.WINNER else NotificationType.NOT_SELECTED
                                )
                                transaction.set(db.collection("notifications").document("draw_${lotteryId}_${entry.id}"), notice.toMap())
                            }
                        }
                        transaction.update(lotteryRef, "drawCompletedAt", FieldValue.serverTimestamp())
                        "Draw completed."
                    }.addOnSuccessListener { onResult(true, it) }
                        .addOnFailureListener { onResult(false, it.message ?: "Could not draw lottery. Please retry.") }
                }.addOnFailureListener { onResult(false, it.message ?: "Could not load entries. Please retry.") }
        }.addOnFailureListener { onResult(false, it.message ?: "Could not load lottery. Please retry.") }
    }
}
