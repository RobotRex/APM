package fr.netypareo.agenda

import java.net.URI

object CalendarUrlValidator {
    fun normalizeOrNull(value: String): String? {
        val trimmed = value.trim()
        if (trimmed.isEmpty()) return null
        return try {
            val uri = URI(trimmed)
            if (!uri.scheme.equals("https", ignoreCase = true)) return null
            if (uri.host.isNullOrBlank()) return null
            if (uri.rawUserInfo != null || uri.rawFragment != null) return null
            uri.toASCIIString()
        } catch (_: Exception) {
            null
        }
    }
}
