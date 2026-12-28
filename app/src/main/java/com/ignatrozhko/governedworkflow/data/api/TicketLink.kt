package com.ignatrozhko.governedworkflow.data.api

/** Mirrors the panel's link rule, so the user gets a message before the save is refused. */
object TicketLink {
    private const val MAX_LENGTH = 2048
    private const val FORBIDDEN_CHARACTERS = "\\<>\""
    private val HTTP_URL = Regex("^https?://([^/?#]*).*", RegexOption.IGNORE_CASE)
    private val HOST_AND_PORT = Regex("(\\[[0-9a-fA-F:.]+]|[^:\\[\\]]+)(:.*)?")

    enum class Problem { NotHttpUrl, TooLong }

    /** Null when [link] can be saved; a blank link clears the field. */
    fun problemWith(link: String): Problem? {
        val trimmed = link.trim()
        return when {
            trimmed.isEmpty() -> null
            trimmed.codePointCount(0, trimmed.length) > MAX_LENGTH -> Problem.TooLong
            !isHttpUrl(trimmed) -> Problem.NotHttpUrl
            else -> null
        }
    }

    fun canOpen(link: String): Boolean = link.isNotBlank() && problemWith(link) == null

    private fun isHttpUrl(url: String): Boolean {
        if (url.any { it.isWhitespace() || it.isISOControl() || it in FORBIDDEN_CHARACTERS }) return false
        val authority = HTTP_URL.matchEntire(url)?.groupValues?.get(1) ?: return false
        return HOST_AND_PORT.matches(authority.substringAfterLast('@'))
    }
}
