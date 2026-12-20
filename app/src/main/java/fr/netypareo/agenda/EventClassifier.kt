package fr.netypareo.agenda

import java.text.Normalizer
import java.util.Locale

internal object EventClassifier {
    private val tpRegex = Regex("(^|[^a-z0-9])tp([^a-z]|$)")
    private val cmRegex = Regex("(^|[^a-z0-9])cm([^a-z]|$)")
    private val tdRegex = Regex("(^|[^a-z0-9])td([^a-z]|$)")
    private val tpTerms = listOf("travaux pratiques", "travaux pratique", "practical work")
    private val meetingTerms = listOf(
        "reunion",
        "meeting",
        "soutenance",
        "conseil",
        "entretien",
        "visio",
        "jury",
        "comite",
        "rendez vous"
    )
    private val courseTerms = listOf(
        "cours",
        "amphi",
        "amphitheatre",
        "formation",
        "enseignement",
        "travaux diriges",
        "lecture",
        "class"
    )

    fun classify(value: String): EventCategory {
        val normalized = normalize(value)
        return when {
            tpRegex.containsMatchIn(normalized) || tpTerms.any { containsTerm(normalized, it) } -> EventCategory.TP
            meetingTerms.any { containsTerm(normalized, it) } -> EventCategory.MEETING
            cmRegex.containsMatchIn(normalized) ||
                tdRegex.containsMatchIn(normalized) ||
                courseTerms.any { containsTerm(normalized, it) } -> EventCategory.COURSE
            else -> EventCategory.OTHER
        }
    }

    private fun normalize(value: String): String = Normalizer
        .normalize(value.lowercase(Locale.FRANCE), Normalizer.Form.NFD)
        .replace(Regex("\\p{M}+"), "")

    private fun containsTerm(text: String, term: String): Boolean {
        val pattern = term.split(' ').joinToString("\\s+") { Regex.escape(it) }
        return Regex("(^|[^a-z0-9])$pattern([^a-z0-9]|$)").containsMatchIn(text)
    }
}
