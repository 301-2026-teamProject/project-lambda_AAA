package com.example.lambda_aaa.model

/**
 * Resolves messaging contacts from actual reservations and their campsite owners.
 *
 * It only composes the existing repositories; it does not write anything. Pass in the shared
 * CampsiteRepository / LotteryRepository instances so extra snapshot listeners are not created.
 *
 * @property campsites source of campsites and their owners
 * @property lotteries source of lotteries and their campsite ids
 * @property entries source of waitlist entries (lotteryId + userId)
 * @property users source of display names
 */
class MessagingRepository(
    private val campsites: CampsiteRepository,
    private val lotteries: LotteryRepository,
    private val entries: EntryRepository,
    private val users: UserRepository,
    private val reservationSource: ReservationRepository? = null,
) {
    private val reservations by lazy { reservationSource ?: ReservationRepository() }

    fun allowContact(entryStatus: EntryStatus): Boolean = when (entryStatus) {
        EntryStatus.WITHDRAWN -> return false
        EntryStatus.NOT_SELECTED -> return false
        EntryStatus.DECLINED -> return false
        else -> return true
    }

    /** Display name of one user, or null if unknown. */
    fun displayName(uid: String, onResult: (String?) -> Unit) {
        users.getNames(setOf(uid)) { onResult(it[uid]) }
    }

    /** Contacts are derived from actual bookings, including past stays. */
    fun ownerContacts(ownerId: String, onResult: (Boolean, List<MessageContact>, String?) -> Unit) {
        reservations.getOwnerReservations(ownerId) { ok, grouped, error ->
            if (!ok || grouped == null) onResult(false, emptyList(), error)
            else bookingContacts(grouped.active + grouped.past, true, onResult)
        }
    }

    /** Uses the booked campsite's owner, including collaborative lotteries. */
    fun entrantContacts(entrantId: String, onResult: (Boolean, List<MessageContact>, String?) -> Unit) {
        reservations.getEntrantReservations(entrantId) { ok, grouped, error ->
            if (!ok || grouped == null) onResult(false, emptyList(), error)
            else bookingContacts(grouped.active + grouped.past, false, onResult)
        }
    }

    private fun bookingContacts(
        bookings: List<Reservation>, ownerView: Boolean,
        onResult: (Boolean, List<MessageContact>, String?) -> Unit
    ) {
        if (bookings.isEmpty()) { onResult(true, emptyList(), null); return }
        fanOut<String, Pair<Campsite?, String?>>(
            bookings.map { it.campsiteId }.distinct(),
            { id, done -> campsites.getCampsite(id) { ok, site, error ->
                done(site to if (ok) null else (error ?: "Could not load campsite."))
            } }
        ) { loaded ->
            val error = loaded.firstOrNull { it.second != null }?.second
            if (error != null) onResult(false, emptyList(), error) else {
                val byId = loaded.mapNotNull { it.first }.associateBy { it.cid }
                users.getNames(bookings.map { if (ownerView) it.entrantUid else it.ownerId }.toSet()) { names ->
                    val contacts = bookings.map { reservation ->
                        val uid = if (ownerView) reservation.entrantUid else reservation.ownerId
                        MessageContact(uid = uid, name = names[uid] ?: "Campsite user",
                            lotteryId = reservation.lotteryId, lotteryName = "Reservation",
                            campsiteName = byId[reservation.campsiteId]?.name ?: "Campsite unavailable")
                    }.groupBy { it.uid to it.lotteryId }.values.map { group ->
                        group.first().copy(campsiteName = group.map { it.campsiteName }.distinct().joinToString(", "))
                    }.sortedBy { it.name.lowercase() }
                    onResult(true, contacts, null)
                }
            }
        }
    }

    /**
     * Runs an async call for every item and calls onDone once, after all of them finished,
     * with the results in the same order as items. Firebase callbacks arrive on the main thread,
     * so the plain counter is safe.
     */
    private fun <T, R> fanOut(
        items: List<T>,
        start: (T, (R) -> Unit) -> Unit,
        onDone: (List<R>) -> Unit
    ) {
        if (items.isEmpty()) {
            onDone(emptyList())
            return
        }
        val results = arrayOfNulls<Any?>(items.size)
        var remaining = items.size
        items.forEachIndexed { index, item ->
            start(item) { result ->
                results[index] = result
                remaining--
                if (remaining == 0) {
                    @Suppress("UNCHECKED_CAST")
                    onDone(results.toList() as List<R>)
                }
            }
        }
    }
}
