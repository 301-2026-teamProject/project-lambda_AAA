package com.example.lambda_aaa.model

import com.google.firebase.Firebase
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.QuerySnapshot
import com.google.firebase.firestore.firestore

/**
 * Repository of reservations
 * @property db connection to Firestore
 * @property reservationRef Firestore's reservations collection
 */
class ReservationRepository(private val db: FirebaseFirestore = Firebase.firestore) {

    private val reservationRef = db.collection("reservations")

    /** Availability for a campsite in this lottery; winner authorization belongs to the booking flow. */
    fun getAvailableDates(
        campsite: Campsite,
        lottery: Lottery,
        result: (Boolean, List<DateRange>, String?) -> Unit
    ) {
        if (campsite.cid.isBlank() || campsite.cid !in lottery.campsiteIDs) {
            result(false, emptyList(), "This campsite is not part of the lottery.")
            return
        }
        if (lottery.bookingPeriod == null) {
            result(false, emptyList(), "The lottery has no booking period.")
            return
        }
        getBookedDates(campsite.cid) { ok, booked, message ->
            if (!ok) {
                result(false, emptyList(), message)
            } else {
                result(true, availableReservationPeriods(
                    campsite.availablePeriod, lottery.bookingPeriod, booked
                ), null)
            }
        }
    }

    // Create bookings through BookingRepository.book so the entry and availability version
    // change in the same transaction. This repository serves trips and status updates.

    // Booked dates for one campsite (active reservations only)
    fun getBookedDates(campsiteId: String, result: (Boolean, List<DateRange>, String?) -> Unit) {
        reservationRef
            .whereEqualTo("campsiteID", campsiteId)
            .whereEqualTo("status", ReservationStatus.ACTIVE.name)
            .get()
            .addOnSuccessListener { snapshot ->
                result(true, snapshot.decode().map { it.period }, null)
            }
            .addOnFailureListener { result(false, emptyList(), it.message) }
    }

    // All reservations for an owner's campsites, grouped
    fun getOwnerReservations(ownerId: String, result: (Boolean, OwnerReservations?, String?) -> Unit) {
        reservationRef
            .whereEqualTo("ownerID", ownerId)
            .get()
            .addOnSuccessListener { snapshot ->
                result(true, OwnerReservations.from(snapshot.decode()), null)
            }
            .addOnFailureListener { result(false, null, it.message) }
    }

    // All reservations for an entrant, grouped
    fun getEntrantReservations(entrantUid: String, result: (Boolean, OwnerReservations?, String?) -> Unit) {
        reservationRef
            .whereEqualTo("entrantUID", entrantUid)
            .get()
            .addOnSuccessListener { snapshot ->
                result(true, OwnerReservations.from(snapshot.decode()), null)
            }
            .addOnFailureListener { result(false, null, it.message) }
    }

    fun reject(reservationId: String, onResult: (Boolean, String?) -> Unit) =
        updateStatus(reservationId, ReservationStatus.REJECTED, onResult)

    fun cancel(reservationId: String, onResult: (Boolean, String?) -> Unit) =
        updateStatus(reservationId, ReservationStatus.CANCELLED, onResult)

    /** Recheck the saved owner and status: an open Trips screen may be stale. */
    fun cancelForEntrant(reservationId: String, entrantUid: String, onResult: (Boolean, String?) -> Unit) =
        updateStatus(reservationId, ReservationStatus.CANCELLED, onResult, entrantUid)

    private fun updateStatus(
        reservationId: String,
        status: ReservationStatus,
        onResult: (Boolean, String?) -> Unit,
        entrantUid: String? = null
    ) {
        val reference = reservationRef.document(reservationId)
        db.runTransaction { transaction ->
            val snapshot = transaction.get(reference)
            require(snapshot.exists()) { "This reservation no longer exists." }
            val reservation = Reservation.fromMap(snapshot.id, snapshot.data.orEmpty())
            if (entrantUid != null) {
                require(entrantUid.isNotBlank() && reservation.entrantUid == entrantUid) {
                    "This reservation belongs to another entrant."
                }
            }
            if (reservation.status != status) {
                if (status == ReservationStatus.REJECTED) {
                    require(reservation.canBeRejected()) { "Only an active reservation that has not started can be rejected." }
                } else {
                    require(reservation.isActive()) { "Only an active reservation can be cancelled." }
                }
                transaction.update(reference, "status", status.name)
            }
        }.addOnSuccessListener { onResult(true, null) }
            .addOnFailureListener { onResult(false, it.message) }
    }

    // Skip malformed documents instead of crashing (same lesson as the lotteries)
    private fun QuerySnapshot.decode(): List<Reservation> =
        documents.mapNotNull { doc ->
            runCatching { Reservation.fromMap(doc.id, doc.data.orEmpty()) }.getOrNull()
        }

    fun getCampsiteReservations(
        ownerId: String,
        campsiteId: String,
        result: (Boolean, OwnerReservations?, String?) -> Unit
    ) {
        reservationRef
            .whereEqualTo("ownerID", ownerId)
            .whereEqualTo("campsiteID", campsiteId)
            .get()
            .addOnSuccessListener { snapshot ->
                result(true, OwnerReservations.from(snapshot.decode()), null)
            }
            .addOnFailureListener { result(false, null, it.message) }
    }
}
