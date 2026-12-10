package com.akshi.app

import com.akshi.app.domain.PackageText
import com.akshi.app.domain.Side
import com.akshi.app.domain.TextLine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PackageTextTest {
    @Test fun tellsFrontFromBack() {
        assertEquals(Side.FRONT, PackageText.classify("Haldiram's\nAloo Bhujia\n200 g"))
        assertEquals(Side.BACK, PackageText.classify("Ingredients: Potato, gram flour, oil\nNutritional information per 100 g"))
        assertEquals(Side.BACK, PackageText.classify("Manufactured by ABC Foods Pvt Ltd\nBest before 6 months\nFSSAI Lic. No 123"))
        assertEquals(Side.UNKNOWN, PackageText.classify("12 3"))
    }

    @Test fun frontNameBrandAndQuantity() {
        val lines = listOf(
            TextLine("Crunchy®", 30, 10),
            TextLine("ALOO", 90, 100),
            TextLine("BHUJIA", 88, 200),
            TextLine("Net Wt 200 g", 20, 400),
        )
        val f = PackageText.front(lines, lines.joinToString("\n") { it.text })
        assertEquals("ALOO BHUJIA", f.name)
        assertEquals("Crunchy", f.brand)
        assertEquals("200 grams", f.quantity)
    }

    @Test fun backFacts() {
        val b = PackageText.back("Ingredients: Wheat flour, sugar, milk solids.\nManufactured by: Good Foods Pvt Ltd, Delhi\nBest before: 9 months from packaging")
        assertEquals("Wheat flour, sugar, milk solids", b.ingredients)
        assertTrue(b.company!!.startsWith("Good Foods"))
        assertTrue(b.bestBefore!!.startsWith("9 months"))
    }

    @Test fun biscoffReadsCompanyAndDescription() {
        val lines = listOf(
            TextLine("Lotus", 40, 10),
            TextLine("Biscoff", 120, 60),
            TextLine("The original caramelised biscuit", 30, 200),
            TextLine("250g", 20, 300),
        )
        val f = PackageText.front(lines, lines.joinToString("\n") { it.text })
        assertEquals("Biscoff", f.name)
        assertEquals("Lotus", f.brand)
        assertEquals(listOf("The original caramelised biscuit"), f.description)
        assertEquals("250 grams", f.quantity)
    }

    @Test fun knownMakerWhenLogoIsNotRead() {
        val lines = listOf(TextLine("Biscoff", 120, 60), TextLine("The original caramelised biscuit", 30, 200))
        val f = PackageText.front(lines, lines.joinToString("\n") { it.text })
        assertEquals("Lotus", f.brand)
    }
}
