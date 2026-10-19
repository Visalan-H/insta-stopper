package dev.visalan.instastopper.library

import org.junit.Assert.assertEquals
import org.junit.Test

class BookTextTest {
    @Test fun `title drops pdf extension`() {
        assertEquals("Dune", titleFromFileName("Dune.pdf"))
        assertEquals("Dune", titleFromFileName("Dune.PDF"))
        assertEquals("notes.txt", titleFromFileName("notes.txt"))
        assertEquals("a.pdf", titleFromFileName("a.pdf.pdf"))
    }

    @Test fun `title falls back when name is missing or empty`() {
        assertEquals("Untitled", titleFromFileName(null))
        assertEquals("Untitled", titleFromFileName(".pdf"))
    }

    @Test fun `percent combines page and offset`() {
        assertEquals(0, progressPercent(0, 0f, 100))
        assertEquals(50, progressPercent(25, 0.0f, 50))
        assertEquals(49, progressPercent(49, 0.5f, 100))
        assertEquals(100, progressPercent(99, 1f, 100))
    }

    @Test fun `percent clamps bad input`() {
        assertEquals(0, progressPercent(0, 0f, 0))
        assertEquals(100, progressPercent(500, 1f, 10))
        assertEquals(0, progressPercent(-3, -1f, 10))
    }

    @Test fun `page label is one based`() {
        assertEquals("Page 1 of 10", pageLabel(0, 10))
        assertEquals("Page 10 of 10", pageLabel(9, 10))
    }

    @Test fun `clean title tidies download names`() {
        assertEquals(
            "The Power of Your Subconscious Mind - Joseph Murphy",
            cleanTitle("_OceanofPDF.com_The_Power_of_Your_Subconscious_Mind_-_Joseph_Murphy"),
        )
        assertEquals("Rich Dad Poor Dad", cleanTitle("rich_dad_poor_dad_by_robert_t-_kiyosaki"))
        assertEquals("Harry Potter", cleanTitle("Harry Potter (z-lib.org)"))
        assertEquals("48lawsofpower", cleanTitle("48lawsofpower"))
    }

    @Test fun `clean title keeps short titles with by and existing casing`() {
        assertEquals("Stand by Me", cleanTitle("Stand by Me"))
        assertEquals("Atomic Habits", cleanTitle("Atomic Habits"))
        assertEquals("Untitled", cleanTitle("  "))
    }

    @Test fun `clean title keeps title words that only look like an author or a site`() {
        assertEquals("Life Is Better by the Sea", cleanTitle("Life Is Better by the Sea"))
        assertEquals("Learning to Stand by Yourself", cleanTitle("Learning to Stand by Yourself"))
        assertEquals("Python.in.a.Nutshell", cleanTitle("Python.in.a.Nutshell"))
        assertEquals("Deep Work Rules for Focus", cleanTitle("Deep Work Rules for Focus by Cal Newport"))
    }
}
