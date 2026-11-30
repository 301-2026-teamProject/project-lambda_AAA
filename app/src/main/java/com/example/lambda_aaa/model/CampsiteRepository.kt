package com.example.lambda_aaa.model

import com.google.firebase.firestore.toObjects
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import com.google.firebase.firestore.ListenerRegistration
import androidx.compose.runtime.mutableStateListOf
import com.example.lambda_aaa.view.AdminCampsiteCard
import com.google.firebase.Firebase
import com.google.firebase.firestore.firestore
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.QuerySnapshot
import kotlinx.coroutines.tasks.await

class CampsiteRepository(private val campsiteDb: com.google.firebase.firestore.FirebaseFirestore = Firebase.firestore) {
    private val _campsites = mutableStateListOf<Campsite>()
    private val campsitesRef = campsiteDb.collection("campsites")

    var isLoading by mutableStateOf(true)
        private set
    var errorMessage by mutableStateOf<String?>(null)
        private set
    private var listener: ListenerRegistration? = null

    init { refresh() }

    fun refresh() {
        listener?.remove()
        isLoading = true
        errorMessage = null
        listener = campsitesRef.addSnapshotListener { snapshots, exception ->
            isLoading = false
            _campsites.clear()
            if (exception != null) {
                errorMessage = "Could not load campsites. Check your connection and try again."
            } else {
                try {
                    _campsites.addAll(snapshots?.documents?.mapNotNull { decode(it) }.orEmpty())
                    errorMessage = null
                } catch (_: RuntimeException) {
                    errorMessage = "Campsite information could not be read. Please try again later."
                }
            }
        }
    }

    fun close() { listener?.remove() }

    fun newCampsiteId(): String = campsitesRef.document().id
    val campsiteList: List<Campsite> = _campsites

    fun addCampsite(campsite: Campsite, onResult: (Boolean, String?) -> Unit) {
        campsite.creationDate = null
        campsite.lastUpdatedDate = null
        val fields = try {
            CampsiteFirestoreMapper.encode(campsite) + mapOf(
                "creationDate" to FieldValue.serverTimestamp(),
                "lastUpdatedDate" to FieldValue.serverTimestamp(),
            )
        } catch (e: RuntimeException) {
            onResult(false, e.message)
            return
        }
        campsitesRef.document(campsite.cid).set(fields)
            .addOnSuccessListener { onResult(true, null) }
            .addOnFailureListener { e -> onResult(false, e.message) }
    }

    fun deleteCampsite(campsite: Campsite, onResult: (Boolean, String?) -> Unit) {
        val document = campsitesRef.document(campsite.cid)
        // Recheck each reservation inside its transaction: a simultaneous cancellation must stay cancelled.
        campsiteDb.collection("reservations").whereEqualTo("campsiteID", campsite.cid).get()
            .onSuccessTask { reservations ->
                com.google.android.gms.tasks.Tasks.whenAll(reservations.documents.map { reservation ->
                    campsiteDb.runTransaction { transaction ->
                        val latest = transaction.get(reservation.reference)
                        if (latest.getString("status") == "ACTIVE") {
                            transaction.update(reservation.reference, "status", "REJECTED")
                        }
                    }
                })
            }.onSuccessTask { document.collection("ratings").get() }
            .onSuccessTask { snapshot ->
                com.google.android.gms.tasks.Tasks.whenAll(snapshot.documents.map { it.reference.delete() })
            }.onSuccessTask { document.delete() }
            .addOnSuccessListener { onResult(true, null) }
            .addOnFailureListener { e -> onResult(false, e.message) }
    }

    fun updateCampsite(campsite: Campsite, onResult: (Boolean, String?) -> Unit) {
        val docRef = campsitesRef.document(campsite.cid)
        docRef.get()
            .addOnSuccessListener { snapshot ->
                if (!snapshot.exists()) {
                    onResult(false, "Campsite does not exist.")
                    return@addOnSuccessListener
                }
                campsite.lastUpdatedDate = null
                val fields = try {
                    (CampsiteFirestoreMapper.encode(campsite) - setOf("ratingAverage", "ratingCount")) + mapOf(
                        "creationDate" to snapshot.getTimestamp("creationDate"),
                        "lastUpdatedDate" to FieldValue.serverTimestamp(),
                    )
                } catch (e: RuntimeException) {
                    onResult(false, e.message)
                    return@addOnSuccessListener
                }
                docRef.update(fields)
                    .addOnSuccessListener { onResult(true, null) }
                    .addOnFailureListener { e -> onResult(false, e.message) }
            }
            .addOnFailureListener { e -> onResult(false, e.message) }
    }

    // get campsite details and also used in campsite information editing
    fun getCampsite(cid: String, onResult: (Boolean, Campsite?, String?) -> Unit) {
        campsitesRef.document(cid).get()
            .addOnSuccessListener { snapshot ->
                val campsite = try {
                    decode(snapshot)
                } catch (e: RuntimeException) {
                    onResult(false, null, e.message)
                    return@addOnSuccessListener
                }
                onResult(true, campsite, null)
            }
            .addOnFailureListener { e ->
                onResult(false, null, e.message)
            }
    }

    fun getOwnerCampsites(ownerId: String, onResult: (Boolean, List<Campsite>, String?) -> Unit) {
        campsitesRef
            .whereEqualTo("ownerId", ownerId)
            .get()
            .addOnSuccessListener { snapshot ->
                deliverList(snapshot, onResult)
            }
            .addOnFailureListener { e ->
                onResult(false, emptyList(), e.message)
            }
    }

    fun getAllCampsites(onResult: (Boolean, List<Campsite>, String?) -> Unit) {
        campsitesRef.get()
            .addOnSuccessListener { snapshot ->
                deliverList(snapshot, onResult)
            }
            .addOnFailureListener { e ->
                onResult(false, emptyList(), e.message)
            }
    }

    private fun decode(snapshot: DocumentSnapshot): Campsite? =
        snapshot.data?.let { CampsiteFirestoreMapper.decode(snapshot.id, it) }

    private fun deliverList(snapshot: QuerySnapshot, onResult: (Boolean, List<Campsite>, String?) -> Unit) {
        val campsites = try {
            snapshot.documents.mapNotNull { decode(it) }
        } catch (e: RuntimeException) {
            onResult(false, emptyList(), e.message)
            return
        }
        onResult(true, campsites, null)
    }

    fun getCampsites(
        ids: Collection<String>,
        done: (Map<String, Campsite>) -> Unit
    ) {
        if (ids.isEmpty()) {
            done(emptyMap())
            return
        }
        val found = mutableMapOf<String, Campsite>()
        var remaining = ids.size
        ids.forEach { cid ->
            getCampsite(cid) { ok, campsite, _ ->
                if (ok && campsite != null) found[cid] = campsite
                if (--remaining == 0) done(found)
            }
        }
    }

    /** Read the parent aggregate inside the transaction so concurrent reviews cannot lose updates. */
    suspend fun addCampsiteRating(
        rating: Rating,
        campsiteId: String,
        onResult: (Boolean, String?) -> Unit,
    ) {
        val result = runCatching {
            require(rating.stars in 1..5) { "Choose a rating from 1 to 5." }
            val campsite = campsitesRef.document(campsiteId)
            val ratingRef = campsite.collection("ratings").document()
            campsiteDb.runTransaction { transaction ->
                val parent = transaction.get(campsite)
                check(parent.exists()) { "This campsite no longer exists." }
                val summary = RatingSummary.from(parent.getDouble("ratingAverage"), parent.getLong("ratingCount"))
                    .add(rating.stars)
                transaction.set(ratingRef, mapOf("name" to rating.name, "stars" to rating.stars,
                    "feedback" to rating.feedback, "creationDate" to FieldValue.serverTimestamp()))
                transaction.update(campsite, summary.fields())
            }.await()
        }
        onResult(result.isSuccess, result.exceptionOrNull()?.message)
    }

    /** Missing ratings are already removed; deleting the last review resets the average to zero. */
    suspend fun removeCampsiteRatings(
        cid: String,
        rid: String,
        onResult: (Boolean, String?) -> Unit,
    ) {
        val result = runCatching {
            val campsite = campsitesRef.document(cid)
            val ratingRef = campsite.collection("ratings").document(rid)
            campsiteDb.runTransaction { transaction ->
                val rating = transaction.get(ratingRef)
                val parent = transaction.get(campsite)
                if (rating.exists()) {
                    if (parent.exists()) {
                        val summary = RatingSummary.from(parent.getDouble("ratingAverage"), parent.getLong("ratingCount"))
                            .remove((rating.getLong("stars") ?: 0L).toInt())
                        transaction.update(campsite, summary.fields())
                    }
                    transaction.delete(ratingRef)
                }
            }.await()
        }
        onResult(result.isSuccess, result.exceptionOrNull()?.message)
    }

    fun getCampsiteRatings(
        campsiteId: String,
        onResult: (Boolean, List<Rating>, String?) -> Unit
    ) {
        campsitesRef.document(campsiteId)
            .collection("ratings")
            .get()
            .addOnSuccessListener { ratingListSnapshot ->
                val ratingList = ratingListSnapshot.toObjects<Rating>()
                onResult(true, ratingList, null) }
            .addOnFailureListener { e -> onResult(false, listOf(), e.message) }
    }

    fun campsiteImageNum(
        inputID: String
    ): Int {
        val distinctImages  = _campsites.count { it.imageUrl.toString() == inputID }
        return distinctImages
    }

    fun getImages(): List<String> {
        if (_campsites.isNotEmpty()) {
            val imageList: List<String> = _campsites.mapNotNull { it.imageUrl?.takeIf(String::isNotBlank) }.distinct()
            return imageList
        } else {
            return emptyList()
        }
    }

    fun removeImages(
        inputID: String,
        onSave: (Boolean, String) -> Unit = {_,_ ->}
    ) {
        // Query current documents rather than the UI's possibly stale list; report once for the whole operation.
        // Embedded images exceed Firestore's indexed string size, so compare the fetched values.
        campsitesRef.get()
            .onSuccessTask { snapshot ->
                com.google.android.gms.tasks.Tasks.whenAll(snapshot.documents.filter { it.getString("imageUrl") == inputID }.map { document ->
                    document.reference.update("imageUrl", null)
                })
            }
            .addOnSuccessListener { onSave(true, "Changes applied!") }
            .addOnFailureListener { onSave(false, "Failed to remove image: ${it.message}") }
    }
}
