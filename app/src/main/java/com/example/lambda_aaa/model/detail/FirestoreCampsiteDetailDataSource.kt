package com.example.lambda_aaa.model.detail

import com.example.lambda_aaa.model.*
import com.google.android.gms.tasks.Task
import com.google.firebase.Firebase
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.firestore
import com.google.firebase.installations.FirebaseInstallations

/** Reads the current Lottery.toMap() schema without changing the team's shared classes. */
class FirestoreCampsiteDetailDataSource(
    private val campsites: CampsiteRepository,
    private val db: FirebaseFirestore = Firebase.firestore,
    private val entries: EntryRepository = EntryRepository(),
    private val installationId: () -> Task<String> = { FirebaseInstallations.getInstance().id },
) : CampsiteDetailDataSource {
    private val users = UserRepository(db, observeProfiles = false)

    override fun getCampsite(cid: String, result: (Boolean, Campsite?, String?) -> Unit) =
        campsites.getCampsite(cid, result)

    override fun getLotteries(campsite: Campsite, result: (Boolean, List<Lottery>, String?) -> Unit) {
        db.collection("lotteries").whereArrayContains("campsiteIDs", campsite.cid).get()
            .addOnSuccessListener { snapshot ->
                val lotteries = try {
                    snapshot.documents.map { decodeLottery(it.id, it.data.orEmpty(), campsite) }
                } catch (e: RuntimeException) {
                    result(false, emptyList(), e.message)
                    return@addOnSuccessListener
                }
                result(true, lotteries, null)
            }.addOnFailureListener { result(false, emptyList(), it.message) }
    }

    override fun getEntrantId(result: (Boolean, String?, String?) -> Unit) {
        installationId().onSuccessTask { deviceId ->
            users.findByDeviceId(deviceId)
        }.addOnSuccessListener { profile ->
            if (profile == null) result(false, null, "A saved profile is required. Please restart the app.")
            else result(true, profile.uid, null)
        }.addOnFailureListener { result(false, null, it.message) }
    }

    override fun getEntry(lotteryId: String, uid: String, result: (Boolean, LotteryEntry?, String?) -> Unit) =
        entries.getEntry(lotteryId, uid, result)

    override fun join(lotteryId: String, uid: String, result: (Boolean, String?) -> Unit) {
        db.collection("lotteries").document(lotteryId).get()
            .addOnSuccessListener { snapshot ->
                val lottery = try {
                    snapshot.data?.let { Lottery.fromMap(snapshot.id, it) }
                } catch (e: RuntimeException) {
                    result(false, e.message)
                    return@addOnSuccessListener
                }
                if (lottery == null) result(false, "Lottery no longer exists.")
                else entries.joinWaitlist(lotteryId, uid, lottery.waitlistCapacity, result)
            }.addOnFailureListener { result(false, it.message) }
    }

    override fun leave(lotteryId: String, uid: String, result: (Boolean, String?) -> Unit) {
        entries.leaveWaitlist(lotteryId, uid, result)
    }

    companion object {
        fun decodeLottery(id: String, fields: Map<String, Any?>, campsite: Campsite): Lottery {
            val ids = fields["campsiteIDs"] as? List<*> ?: listOfNotNull(fields["campsiteID"] as? String)
            require(ids.contains(campsite.cid) || fields["campsiteID"] == campsite.cid) { "Invalid lottery campsite." }
            return Lottery.fromMap(id, fields)
        }
    }

    override fun getRatings(cid: String, result: (Boolean, List<Rating>, String?) -> Unit) {
        campsites.getCampsiteRatings(campsiteId = cid) { success, ratings, msg ->
            result(success, ratings, msg)
        }
    }
}
