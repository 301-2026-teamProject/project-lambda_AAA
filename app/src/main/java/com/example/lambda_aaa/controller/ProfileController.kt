package com.example.lambda_aaa.controller

import android.content.Context
import com.example.lambda_aaa.model.CampsiteFirestoreMapper
import com.example.lambda_aaa.model.CampsiteRepository
import com.example.lambda_aaa.model.UserProfile
import com.google.firebase.Firebase
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.firestore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.tasks.await
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/** Profile writes report completion only after Firestore acknowledges the change. */
class ProfileController(
    private val user: UserProfile,
    private val db: FirebaseFirestore = Firebase.firestore,
) {
    private val usersCollection = db.collection("users")
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    fun getUserName() = user.name
    fun getUserEmail() = user.email
    fun getUserPhone() = user.phone
    fun getUserPhoto() = user.profilePhotoUrl
    fun getNotificationsEnabled() = user.notificationsEnabled

    fun toggleUserNotifications(onResult: (Boolean, String?) -> Unit = { _, _ -> }) {
        val enabled = !user.notificationsEnabled
        writeProfile(mapOf("notificationsEnabled" to enabled), {
            user.notificationsEnabled = enabled
        }, onResult)
    }

    fun updateProfile(
        newName: String = user.name,
        newEmail: String = user.email,
        newPhone: String = user.phone,
        newPhoto: String? = user.profilePhotoUrl,
        onResult: (Boolean, String?) -> Unit = { _, _ -> },
    ) {
        writeProfile(mapOf("name" to newName, "email" to newEmail, "phone" to newPhone,
            "profilePhotoUrl" to newPhoto), {
            user.updateName(newName)
            user.updateEmail(newEmail)
            user.updatePhone(newPhone)
            user.updatePhoto(newPhoto)
        }, onResult)
    }

    private fun writeProfile(
        fields: Map<String, Any?>,
        applySavedValues: () -> Unit,
        onResult: (Boolean, String?) -> Unit,
    ) {
        if (user.uid.isBlank()) {
            onResult(false, "Profile identity is unavailable. Please reopen the app.")
            return
        }
        usersCollection.document(user.uid).update(fields)
            .addOnSuccessListener {
                applySavedValues()
                onResult(true, null)
            }
            .addOnFailureListener { onResult(false, it.message ?: "Could not save profile.") }
    }

    /** Cleanup is awaited before removing the profile; failed cleanup can be retried. */
    fun deleteProfileContent(
        context: Context,
        deleteProfileCheck: Boolean = false,
        onResult: (Boolean, String?) -> Unit = { _, _ -> },
    ) {
        if (user.uid.isBlank()) {
            onResult(false, "Profile identity is unavailable.")
            return
        }
        scope.launch {
            val campsiteRepo = CampsiteRepository(db)
            val result = runCatching {
                val campsites = db.collection("campsites").whereEqualTo("ownerId", user.uid)
                    .get().await().documents.mapNotNull { doc ->
                        doc.data?.let { CampsiteFirestoreMapper.decode(doc.id, it) }
                    }
                for (campsite in campsites) {
                    suspendCancellableCoroutine<Unit> { continuation ->
                        CampsiteManagementController(campsite.cid, user.uid, false, campsiteRepo, context, db = db)
                            .deleteCampsite(campsite, onComplete = { success, message ->
                                if (continuation.isActive) {
                                    if (success) continuation.resume(Unit)
                                    else continuation.resumeWithException(IllegalStateException(message ?: "Could not remove campsite."))
                                }
                            })
                    }
                }
                // Keep reservation history, but release active bookings before removing waitlist entries.
                val reservations = db.collection("reservations").whereEqualTo("entrantUID", user.uid)
                    .get().await().documents
                for (reservation in reservations) {
                    db.runTransaction { transaction ->
                        if (transaction.get(reservation.reference).getString("status") == "ACTIVE") {
                            transaction.update(reservation.reference, "status", "CANCELLED")
                        }
                    }.await()
                }
                val entries = db.collection("lottery_entries").whereEqualTo("userId", user.uid)
                    .get().await().documents
                for (entry in entries) entry.reference.delete().await()
                if (deleteProfileCheck) usersCollection.document(user.uid).delete().await()
            }
            campsiteRepo.close()
            onResult(result.isSuccess, result.exceptionOrNull()?.message)
        }
    }
}
