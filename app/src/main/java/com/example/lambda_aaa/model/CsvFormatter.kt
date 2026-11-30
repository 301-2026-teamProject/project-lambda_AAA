package com.example.lambda_aaa.model

object CsvFormatter {
    /**
     * Converts a Reservation object to formatted CSV file
     */
    fun formatReservation(reservation: Reservation): String {
        val headers = "Reservation ID,Campsite ID,Lottery ID,Entrant UID,Start Date,End Date,Status,Guest Count,Rules Accepted At"
        val row = listOf(
            reservation.id,
            reservation.campsiteId,
            reservation.lotteryId,
            reservation.entrantUid,
            reservation.period.start.toString(),
            reservation.period.end.toString(),
            reservation.status.name,
            reservation.guestCount?.toString() ?: "",
            reservation.rulesAcceptedAt?.toDate()?.toString() ?: ""
        ).joinToString(",") { "\"$it\"" }
        return "$headers\n$row"
    }
}
