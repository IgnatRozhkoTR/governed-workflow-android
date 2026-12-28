package com.ignatrozhko.governedworkflow.data.api

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class TicketLinkTest {
    @Test
    fun problemWith_shouldAcceptBlankAndHttpUrls() {
        listOf(
            "", "   ", "http://a", "https://tracker.example.com/issue/SHOP-42?x=1#y", "HTTPS://Example.com",
            " https://example.com ", "http://user@host:8080/p", "http://[::1]:5111/", "https://пример.рф/задача",
        ).forEach { assertEquals(it, null, TicketLink.problemWith(it)) }
    }

    @Test
    fun problemWith_shouldRejectOtherSchemesMissingHostsAndForbiddenCharacters() {
        listOf(
            "javascript:alert(1)", "data:text/html,x", "file:///etc/hosts", "ftp://host", "intent://x#Intent;end",
            "example.com", "//example.com", "https://", "https:///path", "http://:80", "http://user@/x", "http://a[b",
            "http://a b", "http://a\tb", "http://a\u0000", "http://a\u00a0b", "http://a\\b", "http://<a>", "http://a\"",
        ).forEach { assertEquals(it, TicketLink.Problem.NotHttpUrl, TicketLink.problemWith(it)) }
    }

    @Test
    fun problemWith_shouldLimitTrimmedLength() {
        val longest = "https://a/" + "x".repeat(2038)

        assertEquals(null, TicketLink.problemWith("  $longest  "))
        assertEquals(TicketLink.Problem.TooLong, TicketLink.problemWith("${longest}x"))
    }

    @Test
    fun canOpen_shouldBeFalse_forBlankOrInvalidLink() {
        assertFalse(TicketLink.canOpen(""))
        assertFalse(TicketLink.canOpen("javascript:alert(1)"))
    }
}
