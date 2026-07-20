package com.snotes.app.ui

import java.text.DateFormat
import java.util.Date

fun formatTimestamp(millis: Long): String =
    DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(millis))

/** Line breaks are exported as <br> by the Markdown serializer. */
private val htmlTags = Regex("""<[^>]*>""")
private val markdownTokens = Regex("""[*_#>`~-]+|^\s*\d+\.\s""", RegexOption.MULTILINE)
private val whitespace = Regex("""\s+""")

/**
 * Strips HTML tags and common Markdown syntax to a plain-text snippet for list previews,
 * so things like `<br>` or `**bold**` never leak into the UI.
 */
fun markdownToPreview(markdown: String): String =
    markdown
        .replace(htmlTags, " ")
        .replace(markdownTokens, " ")
        .replace(whitespace, " ")
        .trim()
