package io.github.zzzyyylllty.sertraline.util

import org.junit.Test
import org.junit.Assert.assertEquals

class TextLinesTest {

    @Test
    fun `splits on every line terminator`() {
        assertEquals(listOf("a", "b"), "a\nb".textLines())
        assertEquals(listOf("a", "b"), "a\r\nb".textLines())
        assertEquals(listOf("a", "b"), "a\rb".textLines())
        assertEquals(listOf("a", "", "b"), "a\r\n\r\nb".textLines())
    }

    @Test
    fun `drops only the trailing empty line`() {
        assertEquals(listOf("a"), "a\r\n".textLines())
        assertEquals(listOf("a", ""), "a\n\n".textLines())
        assertEquals(emptyList<String>(), "".textLines())
    }
}
