package com.akshi.app

import com.akshi.app.data.Product
import com.akshi.app.domain.AllergenStatus
import com.akshi.app.domain.Allergens
import com.akshi.app.domain.ProductReport
import com.akshi.app.scan.Framing
import com.akshi.app.scan.ScanAnalyzer
import com.akshi.app.speech.VoiceCommands
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AllergensTest {
    @Test fun findsContainsAndMayContainSeparately() {
        val f = Allergens.scanText("Ingredients: Wheat flour (maida), sugar, milk solids. May contain traces of peanuts and sesame.")
        assertEquals(setOf("gluten", "milk"), f.contains)
        assertEquals(setOf("peanut", "sesame"), f.mayContain)
    }

    @Test fun ignoresLookAlikes() {
        val f = Allergens.scanText("Cocoa butter, coconut milk, nutmeg, buckwheat")
        assertTrue(f.contains.isEmpty())
    }

    @Test fun readsHindiAndPunjabi() {
        assertEquals(setOf("peanut", "milk"), Allergens.scanText("सामग्री: मूंगफली, चीनी, दूध").contains)
        assertEquals(setOf("gluten"), Allergens.scanText("ਸਮੱਗਰੀ: ਕਣਕ ਦਾ ਆਟਾ, ਲੂਣ").contains)
    }

    @Test fun spokenAllergens() {
        assertEquals(setOf("peanut", "milk"), Allergens.fromSpeech("peanuts and milk"))
        assertEquals(setOf("gluten"), Allergens.fromSpeech("मैदा"))
    }

    @Test fun extractsIngredientList() {
        val text = "CHANA\nIngredients: Bengal gram, salt, turmeric.\nNutritional information per 100g"
        assertEquals("Bengal gram, salt, turmeric", Allergens.extractIngredients(text))
        assertNull(Allergens.extractIngredients("Best before 6 months"))
    }

    @Test fun neverSafeWithoutIngredients() {
        val p = Product(barcode = "1", name = "Mystery")
        assertEquals(AllergenStatus.UNKNOWN, ProductReport.evaluate(p, setOf("milk")).status)
        val q = p.copy(ingredients = "Potatoes, oil, salt")
        assertEquals(AllergenStatus.NONE_FOUND, ProductReport.evaluate(q, setOf("milk")).status)
        val r = p.copy(ingredients = "Milk solids")
        assertEquals(AllergenStatus.CONTAINS, ProductReport.evaluate(r, setOf("milk")).status)
    }

    @Test fun voiceCommands() {
        assertEquals(VoiceCommands.Command.YES, VoiceCommands.parse("haan ji"))
        assertEquals(VoiceCommands.Command.NO, VoiceCommands.parse("नहीं"))
        assertEquals(VoiceCommands.Command.FAVOURITES, VoiceCommands.parse("open my favourites"))
        assertEquals(VoiceCommands.Command.SETTINGS, VoiceCommands.parse("ਸੈਟਿੰਗਾਂ"))
    }

    @Test fun framing() {
        assertEquals(Framing.NOTHING, ScanAnalyzer.framingFor(null, 100, 100))
    }
}
