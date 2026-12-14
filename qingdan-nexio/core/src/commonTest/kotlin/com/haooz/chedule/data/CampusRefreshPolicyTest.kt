package com.haooz.chedule.data

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class CampusRefreshPolicyTest {
    private val now = 10_000_000L

    @Test
    fun missingBalanceLoadsOnce() {
        assertTrue(CampusRefreshPolicy.shouldRefreshBalance(now, 0, 0))
        assertFalse(CampusRefreshPolicy.shouldRefreshBalance(now, 0, now - 1))
    }

    @Test
    fun returningWithinThirtyMinutesDoesNotRefresh() {
        assertFalse(CampusRefreshPolicy.shouldRefreshBalance(now, now - 29 * 60_000, 0))
        assertTrue(CampusRefreshPolicy.shouldRefreshBalance(now, now - 30 * 60_000, 0))
    }

    @Test
    fun failedRefreshHasCooldown() {
        assertFalse(CampusRefreshPolicy.shouldRefreshBalance(now, 1, now - 59_999))
        assertTrue(CampusRefreshPolicy.shouldRefreshBalance(now, 1, now - 60_000))
    }

    @Test
    fun futureTimestampDoesNotCacheForever() {
        assertTrue(CampusRefreshPolicy.shouldRefreshBalance(now, now + 1, now + 1))
    }
}
