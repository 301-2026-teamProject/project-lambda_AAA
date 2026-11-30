package com.example.lambda_aaa.model

import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.google.android.gms.tasks.Task
import com.google.android.gms.tasks.Tasks
import com.google.firebase.Firebase
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldPath
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Source
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.QuerySnapshot
import com.google.firebase.firestore.firestore
import kotlin.collections.orEmpty

/**
 * Profile access and installation-based identity for the "users" collection (document id == uid).
 */
class UserRepository(
    db: FirebaseFirestore = Firebase.firestore,
    observeProfiles: Boolean = true,
) {
    private val _profiles = mutableStateListOf<UserProfile>()
    private val usersRef = db.collection("users")
    var isLoading by mutableStateOf(observeProfiles)
        private set
    var errorMessage by mutableStateOf<String?>(null)
        private set
    private var listener: ListenerRegistration? = null

    // Identity-only callers do not need a listener on every user profile.
    init { if (observeProfiles) refresh() }

    /** Resolves a unique saved profile using its document ID as the UID. */
    fun findByDeviceId(deviceId: String): Task<UserProfile?> {
        if (deviceId.isBlank()) {
            return Tasks.forException(IllegalArgumentException("Installation ID is unavailable. Please retry."))
        }
        // A cached or arbitrary first profile must never identify an entrant.
        return usersRef.whereEqualTo("deviceId", deviceId)
            .limit(2).get(Source.SERVER).continueWith { task ->
                val documents = task.result.documents
                check(documents.size <= 1) {
                    "Multiple profiles match this installation. Please contact support."
                }
                documents.singleOrNull()?.let { ProfileFirestoreMapper.decode(it.id, it.data.orEmpty()) }
            }
    }

    fun getOrCreate(deviceId: String, initialProfile: UserProfile): Task<UserProfile> =
        findByDeviceId(deviceId).onSuccessTask { existing ->
            if (existing != null) {
                Tasks.forResult(existing)
            } else {
                val ref = usersRef.document()
                val profile = initialProfile.copy(uid = ref.id, deviceId = deviceId)
                val fields = ProfileFirestoreMapper.encode(profile) +
                    ("creationDate" to FieldValue.serverTimestamp())
                ref.set(fields).onSuccessTask { Tasks.forResult(profile) }
            }
        }

    fun refresh() {
        listener?.remove()
        isLoading = true
        errorMessage = null
        listener = usersRef.addSnapshotListener { snapshots, exception ->
            isLoading = false
            _profiles.clear()
            if (exception != null) {
                errorMessage = "Could not load profiles. Check your connection and try again."
            } else {
                try {
                    _profiles.addAll(snapshots?.documents?.mapNotNull { decode(it) }.orEmpty())
                    errorMessage = null
                } catch (_: RuntimeException) {
                    errorMessage = "Profile information could not be read. Please try again later."
                }
            }
        }
    }

    fun close() { listener?.remove() }
    fun getAllProfiles(onResult: (Boolean, List<UserProfile>, String?) -> Unit) {
        usersRef.get()
            .addOnSuccessListener { snapshot ->
                deliverList(snapshot, onResult)
            }
            .addOnFailureListener { e ->
                onResult(false, emptyList(), e.message)
            }
    }

    private fun decode(snapshot: DocumentSnapshot): UserProfile? =
        snapshot.data?.let { ProfileFirestoreMapper.decode( snapshot.id, it) }

    private fun deliverList(snapshot: QuerySnapshot, onResult: (Boolean, List<UserProfile>, String?) -> Unit) {
        val profiles = try {
            snapshot.documents.mapNotNull { decode(it) }
        } catch (e: RuntimeException) {
            onResult(false, emptyList(), e.message)
            return
        }
        onResult(true, profiles, null)
    }

    fun updateProfile(profile: UserProfile, profileID: String, onResult: (Boolean, String?) -> Unit) {
        val docRef = usersRef.document(profileID)
        Log.w("Listener", "ID: ${profile.uid}")
        docRef.get()
            .addOnSuccessListener { snapshot ->
                if (!snapshot.exists()) {
                    onResult(false, "Profile does not exist.")
                    return@addOnSuccessListener
                }
                val fields = try {
                    ProfileFirestoreMapper.encode(profile)
                } catch (e: RuntimeException) {
                    onResult(false, e.message)
                    return@addOnSuccessListener
                }
                docRef.set(fields)
                    .addOnSuccessListener { onResult(true, null) }
                    .addOnFailureListener { e -> onResult(false, e.message) }
            }
            .addOnFailureListener { e -> onResult(false, e.message) }
    }

    // get campsite details and also used in campsite information editing
    fun getProfile(uid: String, onResult: (Boolean, UserProfile?, String?) -> Unit) {
        usersRef.document(uid).get()
            .addOnSuccessListener { snapshot ->
                val profile = try {
                    decode(snapshot)
                } catch (e: RuntimeException) {
                    onResult(false, null, e.message)
                    return@addOnSuccessListener
                }
                onResult(true, profile, null)
            }
            .addOnFailureListener { e ->
                onResult(false, null, e.message)
            }
    }

    fun profileImageNum(
        inputID: String
    ): Int {
        val distinctImages  = _profiles.count { it.profilePhotoUrl.toString() == inputID }
        return distinctImages
    }

    fun getImages(): List<String> {
        if (_profiles.isNotEmpty()) {
            val imageList: List<String> = _profiles.mapNotNull { it.profilePhotoUrl?.takeIf(String::isNotBlank) }.distinct()
            return imageList
        } else {
            return emptyList()
        }
    }

    fun removeImages(
        inputID: String,
        onSave: (Boolean, String) -> Unit = {_,_ ->}
    ) {
        // Embedded images exceed Firestore's indexed string size, so compare the fetched values.
        usersRef.get()
            .onSuccessTask { snapshot ->
                Tasks.whenAll(snapshot.documents.filter { it.getString("profilePhotoUrl") == inputID }.map { document ->
                    document.reference.update("profilePhotoUrl", null)
                })
            }
            .addOnSuccessListener { onSave(true, "Changes applied!") }
            .addOnFailureListener { onSave(false, "Failed to remove image: ${it.message}") }
    }

    /**
     * Looks up display names for a set of user ids.
     *
     * Never fails: UID's that are missing, unreadable, or have a blank name are simply absent from
     * the returned map, so callers should fall back to a default label.
     *
     * @param uids user ids to look up
     * @param onResult called once with a map of uid -> name
     */
    fun getNames(uids: Set<String>, onResult: (Map<String, String>) -> Unit) {
        if (uids.isEmpty()) {
            onResult(emptyMap())
            return
        }
        // whereIn on document id accepts a limited number of values, so query in small chunks
        val chunks = uids.chunked(10)
        val names = mutableMapOf<String, String>()
        var remaining = chunks.size
        chunks.forEach { chunk ->
            usersRef.whereIn(FieldPath.documentId(), chunk).get()
                .addOnSuccessListener { snapshot ->
                    snapshot.documents.forEach { doc ->
                        doc.getString("name")?.takeIf { it.isNotBlank() }?.let { names[doc.id] = it }
                    }
                }
                .addOnCompleteListener {
                    remaining--
                    if (remaining == 0) onResult(names)
                }
        }
    }
}