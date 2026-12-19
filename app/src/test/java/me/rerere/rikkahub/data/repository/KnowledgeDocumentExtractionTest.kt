package me.rerere.rikkahub.data.repository

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

class KnowledgeDocumentExtractionTest {
    @Test
    fun syntheticTextMarkdownAndPdfFilesUseProductionExtractionAndChunking() {
        val directory = Files.createTempDirectory("knowledge-document-fixtures-").toFile()
        try {
            listOf(
                "notes.txt" to "TXT fixture: production extraction preserves this exact phrase.",
                "notes.md" to "# Markdown fixture\n\nProduction extraction preserves this paragraph.",
            ).forEach { (name, content) ->
                val file = File(directory, name).apply { writeText(content, Charsets.UTF_8) }
                val extracted = extractKnowledgeText(file, name.substringAfterLast('.'))
                assertTrue(name, extracted.contains("Production extraction"))
                val chunks = chunkKnowledgeText(name, extracted)
                assertTrue(name, chunks.isNotEmpty())
                assertTrue(name, chunks.all { it.content.isNotBlank() && it.charEnd > it.charStart })
            }

            val pdfText = "Synthetic PDF fixture extraction"
            val pdf = File(directory, "fixture.pdf").apply { writeBytes(syntheticPdf(pdfText)) }
            val extractedPdf = extractKnowledgeText(pdf, "pdf")
            assertTrue(extractedPdf, extractedPdf.contains(pdfText))
            val chunks = chunkKnowledgeText("pdf-fixture", extractedPdf)
            assertTrue(chunks.isNotEmpty())
            assertTrue(chunks.first().content.contains(pdfText))
        } finally {
            directory.deleteRecursively()
        }
    }

    private fun syntheticPdf(text: String): ByteArray {
        val escaped = text.replace("\\", "\\\\").replace("(", "\\(").replace(")", "\\)")
        val stream = "BT /F1 12 Tf 72 200 Td ($escaped) Tj ET\n"
        val streamLength = stream.toByteArray(Charsets.ISO_8859_1).size
        val objects = listOf(
            "<< /Type /Catalog /Pages 2 0 R >>",
            "<< /Type /Pages /Kids [3 0 R] /Count 1 >>",
            "<< /Type /Page /Parent 2 0 R /MediaBox [0 0 300 300] /Resources << /Font << /F1 4 0 R >> >> /Contents 5 0 R >>",
            "<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica >>",
            "<< /Length $streamLength >>\nstream\n${stream}endstream",
        )
        val output = StringBuilder("%PDF-1.4\n")
        val offsets = mutableListOf<Int>()
        objects.forEachIndexed { index, body ->
            offsets += output.length
            output.append("${index + 1} 0 obj\n").append(body).append("\nendobj\n")
        }
        val xrefOffset = output.length
        output.append("xref\n0 6\n")
        output.append("0000000000 65535 f \n")
        offsets.forEach { offset -> output.append(offset.toString().padStart(10, '0')).append(" 00000 n \n") }
        output.append("trailer\n<< /Size 6 /Root 1 0 R >>\nstartxref\n")
            .append(xrefOffset).append("\n%%EOF\n")
        return output.toString().toByteArray(Charsets.ISO_8859_1)
    }
}
