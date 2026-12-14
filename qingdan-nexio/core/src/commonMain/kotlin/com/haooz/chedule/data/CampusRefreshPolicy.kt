package com.haooz.chedule.data

object CampusRefreshPolicy {
    const val SHOWER_BALANCE_TTL_MILLIS = 30 * 60_000L
    const val FAILURE_RETRY_MILLIS = 60_000L

    fun shouldRefreshBalance(now: Long, updatedAt: Long, lastAttemptAt: Long): Boolean {
        val fresh = updatedAt > 0 && now >= updatedAt && now - updatedAt < SHOWER_BALANCE_TTL_MILLIS
        val coolingDown = lastAttemptAt > 0 && now >= lastAttemptAt && now - lastAttemptAt < FAILURE_RETRY_MILLIS
        return !fresh && !coolingDown
    }
}
