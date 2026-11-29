package com.example.lambda_aaa.view

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import com.google.firebase.Timestamp
import java.text.DateFormat

/** Use the same acceptance wording and local date/time format on all reservation screens. */
@Composable
fun PolicyAcceptanceText(acceptedAt: Timestamp?, awaitingConfirmation: Boolean = false) {
    Text(when {
        acceptedAt != null -> "Rules and cancellation policy accepted: " +
            DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(acceptedAt.toDate())
        awaitingConfirmation -> "Policy acceptance: Reload confirmation to check the recorded time."
        else -> "Policy acceptance: Not recorded"
    })
}
