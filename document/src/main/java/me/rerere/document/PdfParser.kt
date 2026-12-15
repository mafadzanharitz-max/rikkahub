package me.rerere.document

import me.rerere.document.pdf.PdfFile
import me.rerere.document.pdf.PdfTextExtractor
import java.io.File

object PdfParser {
    fun parserPdf(file: File): String {
        requireDocumentFileSize(file.length(), MAX_PDF_INPUT_BYTES)
        val pdf = PdfFile(file.readBytes())
        val extractor = PdfTextExtractor(pdf)
        val pages = pdf.pages()
        if (pages.isEmpty()) throw IllegalStateException("No pages found in PDF")
        val result = StringBuilder()
        pages.forEachIndexed { i, page ->
            if (result.length >= MAX_DOCUMENT_TEXT_CHARS) return@forEachIndexed
            result.append("---")
            result.append("Page ${i + 1}:\n")
            val text = try {
                extractor.extract(page)
            } catch (e: Exception) {
                "[Failed to extract text from this page: ${e.message}]"
            }
            val remaining = MAX_DOCUMENT_TEXT_CHARS - result.length
            if (remaining > 0) result.append(text.take(remaining))
            if (result.length < MAX_DOCUMENT_TEXT_CHARS) result.appendLine()
        }
        return result.toString()
    }
}
