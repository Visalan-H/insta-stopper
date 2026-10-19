package dev.visalan.instastopper.reader

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReaderMathTest {
    @Test fun `page height keeps the aspect ratio`() {
        assertEquals(1528, ReaderMath.pageHeightPx(595, 842, 1080))
        assertEquals(1440, ReaderMath.pageHeightPx(100, 200, 720))
    }

    @Test fun `page height survives bad sizes`() {
        assertEquals(720, ReaderMath.pageHeightPx(0, 0, 720))
        assertEquals(1, ReaderMath.pageHeightPx(0, 0, 0))
    }

    @Test fun `offset fraction clamps to the page`() {
        assertEquals(0.5f, ReaderMath.offsetFraction(500, 1000), 0.0001f)
        assertEquals(0f, ReaderMath.offsetFraction(-20, 1000), 0f)
        assertEquals(1f, ReaderMath.offsetFraction(2000, 1000), 0f)
        assertEquals(0f, ReaderMath.offsetFraction(10, 0), 0f)
    }

    @Test fun `offset px round trips and stays inside the page`() {
        assertEquals(250, ReaderMath.offsetPx(0.25f, 1000))
        assertEquals(999, ReaderMath.offsetPx(1f, 1000))
        assertEquals(0, ReaderMath.offsetPx(-1f, 1000))
        assertEquals(0, ReaderMath.offsetPx(0.5f, 0))
    }

    @Test fun `saved page is clamped to the document`() {
        assertEquals(0, ReaderMath.clampPage(-3, 10))
        assertEquals(9, ReaderMath.clampPage(40, 10))
        assertEquals(4, ReaderMath.clampPage(4, 10))
        assertEquals(0, ReaderMath.clampPage(4, 0))
    }

    @Test fun `page label is one based`() {
        assertEquals("12 / 300", ReaderMath.pageLabel(11, 300))
        assertEquals("300 / 300", ReaderMath.pageLabel(999, 300))
    }

    @Test fun `cache takes an eighth of the heap`() {
        assertEquals(32 * 1024 * 1024, ReaderMath.cacheBudgetBytes(256L * 1024 * 1024))
    }

    @Test fun `screen stays on for three idle minutes`() {
        val last = 1_000L
        assertTrue(ScreenOnPolicy.shouldKeepOn(last + 179_999, last))
        assertFalse(ScreenOnPolicy.shouldKeepOn(last + 180_000, last))
        assertEquals(180_000L, ScreenOnPolicy.remainingMs(last, last))
        assertEquals(0L, ScreenOnPolicy.remainingMs(last + 999_999, last))
    }

    @Test fun `zoom past one and a half renders at double width`() {
        assertEquals(1, ReaderMath.renderScale(1f))
        assertEquals(1, ReaderMath.renderScale(1.49f))
        assertEquals(2, ReaderMath.renderScale(1.5f))
        assertEquals(2, ReaderMath.renderScale(4f))
    }

    @Test fun `slider value rounds to the nearest page inside the book`() {
        assertEquals(0, ReaderMath.sliderToPage(0.4f, 300))
        assertEquals(1, ReaderMath.sliderToPage(0.6f, 300))
        assertEquals(299, ReaderMath.sliderToPage(999f, 300))
        assertEquals(0, ReaderMath.sliderToPage(-3f, 300))
    }

    @Test fun `zoomed render width is capped but never below screen width`() {
        assertEquals(1080, ReaderMath.renderWidth(1080, 1f))
        assertEquals(2048, ReaderMath.renderWidth(1080, 3f))
        assertEquals(1440, ReaderMath.renderWidth(1440, 1f))
        assertEquals(2048, ReaderMath.renderWidth(1440, 3f))
        assertEquals(2560, ReaderMath.renderWidth(2560, 3f))
    }

    @Test fun `normal pages keep their render width`() {
        assertEquals(1080, ReaderMath.fitWidth(595, 842, 1080))
        assertEquals(2048, ReaderMath.fitWidth(595, 842, 2048))
    }

    @Test fun `a very tall page is narrowed to stay under the texture limit`() {
        val w = ReaderMath.fitWidth(600, 20_000, 1080)
        assertTrue(w < 1080)
        assertTrue(ReaderMath.pageHeightPx(600, 20_000, w) <= 4096)
    }

    @Test fun `a huge page is narrowed to stay under the pixel budget`() {
        val w = ReaderMath.fitWidth(1000, 1000, 4000)
        assertTrue(w.toLong() * ReaderMath.pageHeightPx(1000, 1000, w) <= 2048L * 3072)
    }
}
