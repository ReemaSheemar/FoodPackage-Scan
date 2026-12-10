package com.akshi.app

import com.akshi.app.speech.VoiceCommands
import com.akshi.app.ui.VoiceOption
import com.akshi.app.ui.matchOption
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class VoiceTest {
    @Test fun yesNoNeverGuesses() {
        assertEquals(true, VoiceCommands.yesNo("haan ji"))
        assertEquals(true, VoiceCommands.yesNo("continue"))
        assertEquals(true, VoiceCommands.yesNo("आगे बढ़ो"))
        assertEquals(true, VoiceCommands.yesNo("ਹਾਂ"))
        assertEquals(false, VoiceCommands.yesNo("nahi"))
        assertEquals(false, VoiceCommands.yesNo("ਨਹੀਂ"))
        assertNull(VoiceCommands.yesNo(null))
        assertNull(VoiceCommands.yesNo("hello there"))
        assertNull(VoiceCommands.yesNo("haan nahi"))
        // Hindi words that merely contain "ना" are not a no.
        assertNull(VoiceCommands.yesNo("नाम बताओ"))
    }

    @Test fun numbersAndDigits() {
        assertEquals(2, VoiceCommands.number("number two"))
        assertEquals(3, VoiceCommands.number("तीन"))
        assertEquals(1, VoiceCommands.number("ਇੱਕ"))
        assertEquals(4, VoiceCommands.number("remove 4"))
        assertEquals("9876543210", VoiceCommands.digitsOf("98765 43210"))
        assertEquals("9876543210", VoiceCommands.digitsOf("९८७६५४३२१०"))
        assertEquals("987", VoiceCommands.digitsOf("nine eight seven"))
    }

    @Test fun longestPhraseWins() {
        val options = listOf(
            VoiceOption("fast", "Fast", listOf("fast")),
            VoiceOption("very_fast", "Very fast", listOf("very fast")),
        )
        assertEquals("very_fast", matchOption("very fast please", options)?.id)
        assertEquals("fast", matchOption("fast", options)?.id)
        assertNull(matchOption("slow", options))
    }

    @Test fun spokenAllergensInAnyScript() {
        val a = com.akshi.app.domain.Allergens
        assertEquals(setOf("peanut", "milk"), a.fromSpeech("मुझे पीनट और मिल्क से एलर्जी है"))
        assertEquals(setOf("peanut"), a.fromSpeech("peanuts | peanut | peanut s"))
        assertEquals(setOf("egg", "gluten"), a.fromSpeech("ਅੰਡੇ ਅਤੇ ਕਣਕ"))
    }
}
