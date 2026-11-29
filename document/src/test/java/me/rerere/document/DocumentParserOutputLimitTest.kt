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
        val runText = "x".repeat(10_000)
        val runs = (0..200).joinToString("") { "<w:r><w:t>$runText</w:t></w:r>" }
        val file = archive(
            "word/document.xml" to
                "<w:document xmlns:w=\"http://schemas.openxmlformats.org/wordprocessingml/2006/main\"><w:body><w:p>$runs</w:p></w:body></w:document>"
        )
        try {
            val output = DocxParser.parse(file)
            println("DOCX_OUTPUT_DIAGNOSTIC=${output.take(512)}")
            assertTrue(output.length <= MAX_DOCUMENT_TEXT_CHARS)
            assertFalse("Parser returned an error: $output", output.startsWith("Error parsing"))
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
        val paragraph = "<p>${"x".repeat(10_000)}</p>"
        val chapter = "<html xmlns=\"http://www.w3.org/1999/xhtml\"><body>${(0..100).joinToString("") { paragraph }}</body></html>"
        val file = archive(
            "META-INF/container.xml" to
                "<container xmlns=\"urn:oasis:names:tc:opendocument:xmlns:container\"><rootfiles><rootfile full-path=\"OEBPS/content.opf\"/></rootfiles></container>",
            "OEBPS/content.opf" to
                "<package xmlns=\"http://www.idpf.org/2007/opf\"><manifest><item id=\"c1\" href=\"one.xhtml\" media-type=\"application/xhtml+xml\"/><item id=\"c2\" href=\"two.xhtml\" media-type=\"application/xhtml+xml\"/></manifest><spine><itemref idref=\"c1\"/><itemref idref=\"c2\"/></spine></package>",
            "OEBPS/one.xhtml" to chapter,
            "OEBPS/two.xhtml" to chapter,
        )
        try {
            val output = EpubParser.parse(file)
            println("EPUB_OUTPUT_DIAGNOSTIC=${output.take(512)}")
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
