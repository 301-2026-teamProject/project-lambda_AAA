package com.example.lambda_aaa.model

/** The aggregate stored on a campsite; updated with its rating document in one transaction. */
internal data class RatingSummary(val average: Double, val count: Long) {
    fun add(stars: Int): RatingSummary {
        require(stars in 1..5) { "Choose a rating from 1 to 5." }
        return RatingSummary((average * count + stars) / (count + 1), count + 1)
    }

    fun remove(stars: Int): RatingSummary = if (count <= 1) {
        RatingSummary(0.0, 0)
    } else {
        RatingSummary(((average * count - stars) / (count - 1)).coerceIn(1.0, 5.0), count - 1)
    }

    fun fields(): Map<String, Any> = mapOf("ratingAverage" to average, "ratingCount" to count)

    companion object {
        fun from(average: Double?, count: Long?): RatingSummary {
            val total = count ?: 0L
            require(total >= 0) { "Invalid rating count." }
            if (total == 0L) return RatingSummary(0.0, 0)
            require(average != null && average.isFinite() && average in 1.0..5.0) { "Invalid rating average." }
            return RatingSummary(average, total)
        }
    }
}
