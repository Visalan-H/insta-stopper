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
}
