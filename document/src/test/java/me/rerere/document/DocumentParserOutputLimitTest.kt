package me.rerere.document

import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DocumentParserOutputLimitTest {
    @Test
    fun docxOutputIsBoundedWhileParsing() {
        val text = "x".repeat(MAX_DOCUMENT_TEXT_CHARS + 100)
        val file = archive(
            "word/document.xml" to "<document><body><p><r><t>$text</t></r></p></body></document>"
        )
        try {
            val output = DocxParser.parse(file)
            assertTrue(output.length <= MAX_DOCUMENT_TEXT_CHARS)
            assertFalse(output.startsWith("Error parsing"))
            assertTrue(output.startsWith("x"))
        } finally {
            file.delete()
        }
    }

    @Test
    fun pptxOutputBudgetIsSharedAcrossSlides() {
        val text = "x".repeat(MAX_DOCUMENT_TEXT_CHARS / 2 + 100)
        val slide = "<sld><sp><p><r><t>$text</t></r></p></sp></sld>"
        val file = archive(
            "ppt/slides/slide1.xml" to slide,
            "ppt/slides/slide2.xml" to slide,
        )
        try {
            val output = PptxParser.parse(file)
            assertTrue(output.length <= MAX_DOCUMENT_TEXT_CHARS)
            assertFalse(output.startsWith("Error parsing"))
            assertTrue(output.contains("Slide 1"))
        } finally {
            file.delete()
        }
    }

    @Test
    fun epubOutputBudgetIsSharedAcrossChapters() {
        val text = "x".repeat(MAX_DOCUMENT_TEXT_CHARS / 2 + 100)
        val file = archive(
            "META-INF/container.xml" to
                "<container><rootfiles><rootfile full-path=\"OEBPS/content.opf\"/></rootfiles></container>",
            "OEBPS/content.opf" to
                "<package><manifest><item id=\"c1\" href=\"one.xhtml\" media-type=\"application/xhtml+xml\"/><item id=\"c2\" href=\"two.xhtml\" media-type=\"application/xhtml+xml\"/></manifest><spine><itemref idref=\"c1\"/><itemref idref=\"c2\"/></spine></package>",
            "OEBPS/one.xhtml" to "<html><body><p>$text</p></body></html>",
            "OEBPS/two.xhtml" to "<html><body><p>$text</p></body></html>",
        )
        try {
            val output = EpubParser.parse(file)
            assertTrue(output.length <= MAX_DOCUMENT_TEXT_CHARS)
            assertFalse(output.startsWith("Error parsing"))
            assertTrue(output.startsWith("x"))
        } finally {
            file.delete()
        }
    }

    private fun archive(vararg entries: Pair<String, String>): File {
        val file = File.createTempFile("document-limit-", ".zip")
        ZipOutputStream(file.outputStream()).use { output ->
            entries.forEach { (name, content) ->
                output.putNextEntry(ZipEntry(name))
                output.write(content.toByteArray(Charsets.UTF_8))
                output.closeEntry()
            }
        }
        return file
    }
}
