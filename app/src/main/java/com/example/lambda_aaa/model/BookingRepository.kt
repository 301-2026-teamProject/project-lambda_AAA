package com.example.lambda_aaa.model

import com.google.firebase.Firebase
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.Source
import com.google.firebase.firestore.firestore
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.CancellationException

/** The write succeeded; only reading the server-generated confirmation failed. */
class BookingConfirmationUnavailableException(val reservation: Reservation, cause: Exception) :
    Exception("Your reservation was saved, but its confirmation could not be refreshed. Please reload the confirmation.", cause)

/** Data shown for a winning entry. A saved reservation also lets the user reopen confirmation. */
data class BookingOpportunity(
    val lottery: Lottery,
    val entryId: String,
    val status: EntryStatus,
    val campsites: List<Campsite>,
    val reservation: Reservation? = null
)

/** Checks a complete stay, rather than just its two endpoints. */
fun isReservable(period: DateRange, available: List<DateRange>): Boolean =
    available.any { !period.start.isBefore(it.start) && !period.end.isAfter(it.end) }

/** Firestore operations for selecting, booking, and declining a winning opportunity. */
class BookingRepository(private val db: FirebaseFirestore = Firebase.firestore) {
    private val reservations = db.collection("reservations")
    private val entries = db.collection("lottery_entries")

    suspend fun wonLotteries(userId: String): List<Lottery> {
        val lotteryIds = entries.whereEqualTo("userId", userId).get(Source.SERVER).await()
            .documents.filter { it.getString("status") in listOf("SELECTED", "BOOKED") }
            .mapNotNull { it.getString("lotteryId") }.distinct()
        return lotteryIds.mapNotNull { id ->
            val doc = db.collection("lotteries").document(id).get(Source.SERVER).await()
            doc.data?.let { Lottery.fromMap(doc.id, it) }
        }.sortedBy { it.name }
    }

    suspend fun load(lotteryId: String, userId: String): BookingOpportunity {
        val entry = entries.whereEqualTo("userId", userId).get(Source.SERVER).await()
            .documents.singleOrNull { it.getString("lotteryId") == lotteryId }
            ?: error("No unique lottery entry was found for you.")
        val status = EntryStatus.valueOf(entry.getString("status") ?: "WAITING")
        require(status == EntryStatus.SELECTED || status == EntryStatus.BOOKED) {
            if (status == EntryStatus.DECLINED) "You declined this opportunity." else "You have not won this lottery."
        }
        val lotteryDoc = db.collection("lotteries").document(lotteryId).get(Source.SERVER).await()
        val lottery = Lottery.fromMap(lotteryId, lotteryDoc.data ?: error("This lottery is no longer available."))
        val campsites = lottery.campsiteIDs.mapNotNull { id ->
            val doc = db.collection("campsites").document(id).get(Source.SERVER).await()
            doc.data?.let { CampsiteFirestoreMapper.decode(id, it) }
        }
        val saved = if (status == EntryStatus.BOOKED) {
            val doc = reservations.document(entry.id).get(Source.SERVER).await()
            Reservation.fromMap(doc.id, doc.data ?: error("Your reservation could not be found."))
        } else null
        return BookingOpportunity(lottery, entry.id, status, campsites, saved)
    }

    suspend fun availableDates(campsite: Campsite, lottery: Lottery): List<DateRange> {
        require(campsite.cid in lottery.campsiteIDs) { "This campsite is not in the lottery." }
        return availableReservationPeriods(campsite.availablePeriod, lottery.bookingPeriod,
            bookedReservations(campsite.cid).map { it.period })
    }

    private suspend fun bookedReservations(campsiteId: String): List<Reservation> =
        reservations.whereEqualTo("campsiteID", campsiteId).get(Source.SERVER).await()
            // Fail closed on malformed records: never advertise their nights as free.
            .documents.map { Reservation.fromMap(it.id, it.data.orEmpty()) }
            .filter { it.status == ReservationStatus.ACTIVE }

    suspend fun book(
        opportunity: BookingOpportunity,
        userId: String,
        campsiteId: String,
        period: DateRange,
        rulesAccepted: Boolean,
        guestCount: Int
    ): Reservation {
        require(rulesAccepted) { "Please acknowledge the campsite rules and cancellation policy." }
        val entryRef = entries.document(opportunity.entryId)
        val reservationRef = reservations.document(opportunity.entryId)
        val campsiteRef = db.collection("campsites").document(campsiteId)
        val lotteryRef = db.collection("lotteries").document(opportunity.lottery.id)
        val versionRef = db.collection("reservation_versions").document(campsiteId)

        // Android transactions cannot query a collection. Read the version BEFORE the query,
        // then verify it inside the transaction; every booking increments this shared version.
        val version = versionRef.get(Source.SERVER).await().getLong("version") ?: 0L
        val booked = bookedReservations(campsiteId)
        val reservation = db.runTransaction { transaction ->
            val entry = transaction.get(entryRef)
            val saved = transaction.get(reservationRef)
            require(entry.getString("userId") == userId &&
                entry.getString("lotteryId") == opportunity.lottery.id) { "This opportunity belongs to another entrant." }
            if (entry.getString("status") == EntryStatus.BOOKED.name && saved.exists()) {
                return@runTransaction Reservation.fromMap(saved.id, saved.data.orEmpty())
            }
            require(entry.getString("status") == EntryStatus.SELECTED.name && !saved.exists()) {
                "This opportunity is no longer available to book."
            }
            val currentVersion = transaction.get(versionRef).getLong("version") ?: 0L
            require(currentVersion == version) { "Availability changed. Refresh the dates and try again." }
            val campsiteDoc = transaction.get(campsiteRef)
            val lotteryDoc = transaction.get(lotteryRef)
            val campsite = CampsiteFirestoreMapper.decode(campsiteId,
                campsiteDoc.data ?: error("This campsite is no longer available."))
            val lottery = Lottery.fromMap(lotteryDoc.id,
                lotteryDoc.data ?: error("This lottery is no longer available."))
            require(campsiteId in lottery.campsiteIDs && campsite.ownerId.isNotBlank()) { "This campsite is no longer in the lottery." }

            require(guestCount in 1..campsite.maxOccupancy){
                "Choose between 1 and ${campsite.maxOccupancy} guests."
            } // owner could have changed capacity so recheck the occupancy

            val shownCampsite = opportunity.campsites.firstOrNull { it.cid == campsiteId }
            require(shownCampsite?.rulesAndPolicy == campsite.rulesAndPolicy &&
                shownCampsite.cancellationPolicy == campsite.cancellationPolicy) {
                "The campsite policies changed. Reopen the opportunity and read them again."
            }
            val available = availableReservationPeriods(campsite.availablePeriod, lottery.bookingPeriod, booked.map { it.period })
            require(isReservable(period, available)) { "Those dates are no longer available. Please choose another stay." }
            val reservation = Reservation(campsiteId, lottery.id, userId, campsite.ownerId,
                period, id = opportunity.entryId, guestCount = guestCount)
            transaction.set(reservationRef, reservation.toMap() +
                ("rulesAcceptedAt" to FieldValue.serverTimestamp()))
            transaction.update(entryRef, "status", EntryStatus.BOOKED.name)
            transaction.set(versionRef, mapOf("version" to version + 1, "reservationId" to reservation.id))
            reservation
        }.await()
        // The transaction result cannot contain the timestamp resolved by the server.
        return try {
            val saved = reservationRef.get(Source.SERVER).await()
            Reservation.fromMap(saved.id, saved.data ?: error("Your reservation could not be found."))
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            throw BookingConfirmationUnavailableException(reservation, e)
        }
    }

    suspend fun decline(entryId: String, userId: String) {
        val ref = entries.document(entryId)
        db.runTransaction { transaction ->
            val entry = transaction.get(ref)
            require(entry.getString("userId") == userId) { "This opportunity belongs to another entrant." }
            val status = entry.getString("status")
            require(status == "SELECTED" || status == "DECLINED") { "This opportunity can no longer be declined." }
            transaction.update(ref, "status", EntryStatus.DECLINED.name)
        }.await()
    }
}
