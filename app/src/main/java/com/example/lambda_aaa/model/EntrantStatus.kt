package com.example.lambda_aaa.model

/**
 * Helper class for LotteryWaitlistView
 *
 * Couples information about an entrant and their status into one place for ease of use.
 *
 * @param name the name of the entrant
 * @param status the status of the entrant
 */
class EntrantStatus(val name: String = "Default", val status: String = "WAITING")