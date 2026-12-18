package com.timesheet.app

import org.junit.Assert.assertEquals
import org.junit.Test

class AuctionTest {
    @Test fun reminderTimeUsesMinutes() {
        assertEquals(4_000_000L, Auction("id", "url", "title", 5_800_000L, 30).alarmTime)
    }
}
