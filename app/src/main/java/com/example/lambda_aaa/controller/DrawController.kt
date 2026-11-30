package com.example.lambda_aaa.controller

import com.example.lambda_aaa.model.*
import java.time.LocalDate
import java.time.ZoneId

@Suppress("UNUSED_PARAMETER")
class DrawController(
    entryRepository: EntryRepository? = null,
    notificationRepository: NotificationRepository? = null,
    lotteryRepository: LotteryRepository? = null,
    private val drawRepository: DrawRepository = DrawRepository()
) {
    fun auto(lottery: Lottery, onResult: (Boolean, String?) -> Unit) = draw(lottery, onResult)

    fun draw(lottery: Lottery, onResult: (Boolean, String?) -> Unit) {
        if (!lottery.isRegistrationEnded(LocalDate.now(ZoneId.of("America/Edmonton")))) {
            onResult(false, "Registration period has not ended.")
            return
        }
        if (lottery.numWinners <= 0) {
            onResult(false, "Lottery must have at least one winner.")
            return
        }
        // The repository rechecks the stored dates and completion marker inside the transaction.
        drawRepository.draw(lottery.id, onResult)
    }
}
