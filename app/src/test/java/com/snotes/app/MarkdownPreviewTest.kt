package com.snotes.app

import com.snotes.app.ui.markdownToPreview
import org.junit.Assert.assertEquals
import org.junit.Test

class MarkdownPreviewTest {

    @Test
    fun stripsHtmlLineBreaks() {
        // The Markdown serializer emits <br> for newlines inside a paragraph.
        assertEquals("line one line two", markdownToPreview("line one<br>line two"))
        assertEquals("line one line two", markdownToPreview("line one<br/>line two"))
        assertEquals("line one line two", markdownToPreview("line one<br />line two"))
    }

    @Test
    fun stripsMarkdownFormatting() {
        assertEquals("bold text", markdownToPreview("**bold** text"))
        assertEquals("italic text", markdownToPreview("*italic* text"))
        assertEquals("My Header", markdownToPreview("# My Header"))
        assertEquals("first second", markdownToPreview("- first\n- second"))
        assertEquals("first second", markdownToPreview("1. first\n2. second"))
    }

    @Test
    fun collapsesWhitespaceAndTrims() {
        assertEquals("a b", markdownToPreview("  a\n\n\n b  "))
        assertEquals("", markdownToPreview("<br><br>"))
    }

    @Test
    fun leavesPlainTextIntact() {
        assertEquals("just a normal note", markdownToPreview("just a normal note"))
    }
}
