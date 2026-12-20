package fr.netypareo.agenda

import org.junit.Assert.assertEquals
import org.junit.Test

class EventClassifierTest {
    @Test
    fun recognizesCourseAndTpAbbreviations() {
        assertEquals(EventCategory.TP, EventClassifier.classify("TP1 - Java"))
        assertEquals(EventCategory.TP, EventClassifier.classify("Travaux pratiques de chimie"))
        assertEquals(EventCategory.COURSE, EventClassifier.classify("CM2 Mathématiques"))
        assertEquals(EventCategory.COURSE, EventClassifier.classify("Travaux dirigés"))
    }

    @Test
    fun recognizesMeetingsAndUnknownEvents() {
        assertEquals(EventCategory.MEETING, EventClassifier.classify("Réunion pédagogique"))
        assertEquals(EventCategory.MEETING, EventClassifier.classify("Soutenance de projet"))
        assertEquals(EventCategory.OTHER, EventClassifier.classify("Mathématiques"))
        assertEquals(EventCategory.OTHER, EventClassifier.classify("Atp"))
    }
}
