package com.example.lambda_aaa.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class OwnerReservationsTest {

    private val today = LocalDate.of(2027, 6, 15)

    private fun res(
        id: String,
        startOffset: Long,
        endOffset: Long,
        status: ReservationStatus = ReservationStatus.ACTIVE
    ) = Reservation(
        campsiteId = "c1",
        lotteryId = "l1",
        entrantUid = "e-$id",
        ownerId = "o1",
        period = DateRange(today.plusDays(startOffset), today.plusDays(endOffset)),
        status = status,
        id = id
    )

    private fun List<Reservation>.ids() = map { it.id }

    @Test
    fun from_groupsEachReservationCorrectly() {
        val grouped = OwnerReservations.from(
            listOf(
                res("upcoming", 5, 7),
                res("current", -1, 2),
                res("past", -10, -5),
                res("cancelled", 5, 7, ReservationStatus.CANCELLED),
                res("rejected", 5, 7, ReservationStatus.REJECTED)
            ),
            today
        )

        assertEquals(setOf("upcoming", "current"), grouped.active.ids().toSet())
        assertEquals(listOf("past"), grouped.past.ids())
        assertEquals(listOf("cancelled"), grouped.cancelled.ids())
        assertEquals(listOf("rejected"), grouped.rejected.ids())
    }

    @Test
    fun cancelledInThePast_staysInCancelled_notPast() {
        val grouped = OwnerReservations.from(
            listOf(res("old-cancelled", -10, -5, ReservationStatus.CANCELLED)),
            today
        )
        assertTrue(grouped.past.isEmpty())
        assertEquals(listOf("old-cancelled"), grouped.cancelled.ids())
    }

    @Test
    fun rejectedInThePast_staysInRejected_notPast() {
        val grouped = OwnerReservations.from(
            listOf(res("old-rejected", -10, -5, ReservationStatus.REJECTED)),
            today
        )
        assertTrue(grouped.past.isEmpty())
        assertEquals(listOf("old-rejected"), grouped.rejected.ids())
    }

    @Test
    fun reservationEndingToday_isActive() {
        val grouped = OwnerReservations.from(listOf(res("ends-today", -3, 0)), today)
        assertEquals(listOf("ends-today"), grouped.active.ids())
    }

    @Test
    fun active_isSortedBySoonestStart() {
        val grouped = OwnerReservations.from(
            listOf(res("later", 10, 12), res("soonest", 1, 3), res("middle", 5, 7)),
            today
        )
        assertEquals(listOf("soonest", "middle", "later"), grouped.active.ids())
    }

    @Test
    fun past_isSortedByMostRecentEndFirst() {
        val grouped = OwnerReservations.from(
            listOf(res("oldest", -30, -25), res("recent", -5, -1), res("middle", -15, -10)),
            today
        )
        assertEquals(listOf("recent", "middle", "oldest"), grouped.past.ids())
    }

    @Test
    fun all_containsEveryReservationOnce() {
        val input = listOf(
            res("a", 5, 7),
            res("b", -10, -5),
            res("c", 5, 7, ReservationStatus.CANCELLED),
            res("d", 5, 7, ReservationStatus.REJECTED)
        )
        val grouped = OwnerReservations.from(input, today)

        assertEquals(input.size, grouped.all.size)
        assertEquals(input.ids().toSet(), grouped.all.ids().toSet())
    }

    @Test
    fun from_emptyList_allGroupsEmpty() {
        val grouped = OwnerReservations.from(emptyList(), today)
        assertTrue(grouped.active.isEmpty())
        assertTrue(grouped.past.isEmpty())
        assertTrue(grouped.cancelled.isEmpty())
        assertTrue(grouped.rejected.isEmpty())
        assertTrue(grouped.all.isEmpty())
    }
}