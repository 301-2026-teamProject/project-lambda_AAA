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

class CampsiteRepository {
    private val _campsites = mutableStateListOf<Campsite>()
    private val campsiteDb = Firebase.firestore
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
        campsitesRef.document(campsite.cid).delete()
            .addOnSuccessListener { onResult(true, null) }
            .addOnFailureListener { e -> onResult(false, e.message)  }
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
                    CampsiteFirestoreMapper.encode(campsite) + mapOf(
                        "creationDate" to snapshot.getTimestamp("creationDate"),
                        "lastUpdatedDate" to FieldValue.serverTimestamp(),
                    )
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

    /**
     * Adds a rating of a campsite to the Firestore subcollection
     *
     * @param rating the rating that was given to the campsite
     * @param campsiteId the unique ID identifying the campsite that was reviewed
     * @param onResult the lambda handling the result of the database interaction
     */
//    fun addCampsiteRating(
//        rating: Rating,
//        campsiteId: String,
//        onResult: (Boolean, String?) -> Unit
//    ) {
//        campsitesRef.document(campsiteId)
//            .collection("ratings")
//            .add(rating)
//            .addOnSuccessListener { onResult(true, null) }
//            .addOnFailureListener { e -> onResult(false, e.message ) }
//    }

    suspend fun addCampsiteRating(
        rating: Rating,
        campsiteId: String,
        onResult: (Boolean, String?) -> Unit
    ) {
        try {
            val db = Firebase.firestore
            val newRatingDoc = campsitesRef.document(campsiteId).collection("ratings").document()

            val ratings = campsitesRef.document(campsiteId)
                .collection("ratings")
                .get()
                .await()
                .toObjects<Rating>()
            val ratingSum = ratings.sumOf { it.stars } + rating.stars
            val ratingCount = ratings.size + 1

            db.runTransaction { transaction ->
                transaction.set(newRatingDoc, rating)
                transaction.update(
                    campsitesRef.document(campsiteId),
                    mapOf(
                        "ratingAverage" to ratingSum.toDouble()/ratingCount,
                        "ratingCount" to ratingCount
                    )
                )
            }.await()

            onResult(true, null)
        } catch(e: Exception) {
            onResult(false, e.message)
        }
    }

    suspend fun removeCampsiteRatings(
        cid: String,
        rid: String,
        onResult: (Boolean, String?) -> Unit,
    ) {
        try {
            val db = Firebase.firestore
            val docRef = campsitesRef.document(cid).collection("ratings").document(rid)

            val ratings = campsitesRef.document(cid)
                .collection("ratings")
                .get()
                .await()
                .toObjects<Rating>()
            var ratingSum = ratings.sumOf { it.stars }
            val ratingCount = ratings.size - 1

            db.runTransaction { transaction ->
                val snapshot = transaction.get(docRef)

                if (snapshot.exists()) {
                    ratingSum -= (snapshot.getLong("stars") ?: 0L).toInt()
                    transaction.delete(docRef)
                }

                transaction.update(
                    campsitesRef.document(cid),
                    mapOf(
                        "ratingAverage" to ratingSum.toDouble()/ratingCount,
                        "ratingCount" to ratingCount
                    )
                )
            }.await()

            onResult(true, null)
        } catch(e: Exception) {
            onResult(false, e.message)
        }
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

    fun removeCampsiteRatings(
        cid: String,
        rid: String,
        onResult: (Boolean, String?) -> Unit,
    ) {
        campsitesRef.document(cid)
            .collection("ratings")
            .document(rid)
            .delete()
            .addOnSuccessListener { onResult(true, null) }
            .addOnFailureListener { e -> onResult(false, e.message) }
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
        _campsites.forEach { campsite ->
            if (campsite.imageUrl == inputID) {
                campsite.imageUrl = null
                updateCampsite(campsite) { success, msg ->
                    if (success) {
                        onSave(true, "Changes applied!")
                    } else {
                        onSave(false, "Failed to apply changes: $msg")
                    }
                }
            }
        }

    }
}
