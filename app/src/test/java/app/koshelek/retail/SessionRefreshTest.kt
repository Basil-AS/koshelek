package app.koshelek.retail

import java.io.IOException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertSame

class SessionRefreshTest {
    @Test
    fun refreshesAndRetriesReadWithNewSessionOnce() {
        var token = "expired"
        var reads = 0
        var refreshes = 0
        val result = readWithSessionRefresh(
            read = {
                reads++
                if (token == "expired") throw RetailerSessionExpiredException("test")
                token
            },
            refresh = { refreshes++; token = "renewed" },
        )
        assertEquals("renewed", result)
        assertEquals(2, reads)
        assertEquals(1, refreshes)
    }

    @Test
    fun repeatedUnauthorizedCannotLoop() {
        var reads = 0
        var refreshes = 0
        assertFailsWith<RetailerSessionExpiredException> {
            readWithSessionRefresh(
                read = { reads++; throw RetailerSessionExpiredException("test") },
                refresh = { refreshes++ },
            )
        }
        assertEquals(2, reads)
        assertEquals(1, refreshes)
    }

    @Test
    fun networkFailureDoesNotRefreshOrReplayRequest() {
        var reads = 0
        var refreshes = 0
        val expected = IOException("offline")
        val actual = assertFailsWith<IOException> {
            readWithSessionRefresh(
                read = { reads++; throw expected },
                refresh = { refreshes++ },
            )
        }
        assertSame(expected, actual)
        assertEquals(1, reads)
        assertEquals(0, refreshes)
    }

    @Test
    fun failedRefreshDoesNotReplayRead() {
        var reads = 0
        val expected = IOException("refresh failed")
        val actual = assertFailsWith<IOException> {
            readWithSessionRefresh(
                read = { reads++; throw RetailerSessionExpiredException("test") },
                refresh = { throw expected },
            )
        }
        assertSame(expected, actual)
        assertEquals(1, reads)
    }
}
