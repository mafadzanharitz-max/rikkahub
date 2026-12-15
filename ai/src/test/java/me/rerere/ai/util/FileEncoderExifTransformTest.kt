package me.rerere.ai.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import java.io.File
import java.util.Base64
import me.rerere.ai.ui.UIMessagePart
import org.junit.Test

class FileEncoderExifTransformTest {

    @Test
    fun `all supported exif orientations should map to expected transform`() {
        assertEquals(ExifTransformType.NONE, mapExifOrientationToTransform(ORIENTATION_NORMAL))
        assertEquals(ExifTransformType.FLIP_HORIZONTAL, mapExifOrientationToTransform(ORIENTATION_FLIP_HORIZONTAL))
        assertEquals(ExifTransformType.ROTATE_180, mapExifOrientationToTransform(ORIENTATION_ROTATE_180))
        assertEquals(ExifTransformType.FLIP_VERTICAL, mapExifOrientationToTransform(ORIENTATION_FLIP_VERTICAL))
        assertEquals(ExifTransformType.TRANSPOSE, mapExifOrientationToTransform(ORIENTATION_TRANSPOSE))
        assertEquals(ExifTransformType.ROTATE_90, mapExifOrientationToTransform(ORIENTATION_ROTATE_90))
        assertEquals(ExifTransformType.TRANSVERSE, mapExifOrientationToTransform(ORIENTATION_TRANSVERSE))
        assertEquals(ExifTransformType.ROTATE_270, mapExifOrientationToTransform(ORIENTATION_ROTATE_270))
    }

    @Test
    fun `media MIME validation preserves concrete source types and rejects unknown types`() {
        assertEquals("video/webm", requireMediaMimeType("video/webm", "video"))
        assertEquals("audio/wav", requireMediaMimeType("audio/wav; codecs=pcm", "audio"))
        assertTrue(runCatching { requireMediaMimeType(null, "video") }.isFailure)
        assertTrue(runCatching { requireMediaMimeType("", "video") }.isFailure)
        assertTrue(runCatching { requireMediaMimeType("application/octet-stream", "audio") }.isFailure)
        assertTrue(runCatching { requireMediaMimeType("video/*", "video") }.isFailure)
    }

    @Test
    fun `undefined or unknown orientation should map to none`() {
        assertEquals(ExifTransformType.NONE, mapExifOrientationToTransform(ORIENTATION_UNDEFINED))
        assertEquals(ExifTransformType.NONE, mapExifOrientationToTransform(999))
        assertEquals(ExifTransformType.NONE, mapExifOrientationToTransform(-1))
    }

    @Test
    fun `long screenshots should keep original resolution when under pixel budget`() {
        val sampleSize = calculateImageInSampleSize(
            width = 1272,
            height = 2800,
            maxDimension = 10_000,
            maxPixels = 16_000_000L
        )

        assertEquals(1, sampleSize)
    }

    @Test
    fun `very large images should still be downsampled by pixel budget`() {
        val sampleSize = calculateImageInSampleSize(
            width = 5000,
            height = 5000,
            maxDimension = 10_000,
            maxPixels = 16_000_000L
        )

        assertEquals(2, sampleSize)
    }

    @Test
    fun `extremely long images should still be downsampled by max dimension`() {
        val sampleSize = calculateImageInSampleSize(
            width = 1200,
            height = 20_000,
            maxDimension = 10_000,
            maxPixels = 16_000_000L
        )

        assertEquals(2, sampleSize)
    }

    companion object {
        private const val ORIENTATION_UNDEFINED = 0
        private const val ORIENTATION_NORMAL = 1
        private const val ORIENTATION_FLIP_HORIZONTAL = 2
        private const val ORIENTATION_ROTATE_180 = 3
        private const val ORIENTATION_FLIP_VERTICAL = 4
        private const val ORIENTATION_TRANSPOSE = 5
        private const val ORIENTATION_ROTATE_90 = 6
        private const val ORIENTATION_TRANSVERSE = 7
        private const val ORIENTATION_ROTATE_270 = 8
    }
    @Test
    fun `video and audio encoders preserve source MIME and base64 bytes`() {
        val videoBytes = byteArrayOf(1, 2, 3, 4)
        val audioBytes = byteArrayOf(5, 6, 7, 8)
        val videoFile = File.createTempFile("rikkahub-video", ".bin")
        val audioFile = File.createTempFile("rikkahub-audio", ".bin")
        try {
            videoFile.writeBytes(videoBytes)
            audioFile.writeBytes(audioBytes)
            val video = UIMessagePart.Video("file://${videoFile.absolutePath}", mime = "video/webm")
                .encodeBase64(withPrefix = false).getOrThrow()
            val audio = UIMessagePart.Audio("file://${audioFile.absolutePath}", mime = "audio/wav")
                .encodeBase64(withPrefix = false).getOrThrow()

            assertEquals("video/webm", video.mimeType)
            assertEquals(Base64.getEncoder().encodeToString(videoBytes), video.base64)
            assertEquals("audio/wav", audio.mimeType)
            assertEquals(Base64.getEncoder().encodeToString(audioBytes), audio.base64)
        } finally {
            videoFile.delete()
            audioFile.delete()
        }
    }

    @Test
    fun `video and audio encoders reject files larger than 50 MiB`() {
        val oversizedVideo = File.createTempFile("rikkahub-video-large", ".bin")
        val oversizedAudio = File.createTempFile("rikkahub-audio-large", ".bin")
        try {
            val oversizedLength = 50L * 1024 * 1024 + 1
            java.io.RandomAccessFile(oversizedVideo, "rw").use { it.setLength(oversizedLength) }
            java.io.RandomAccessFile(oversizedAudio, "rw").use { it.setLength(oversizedLength) }

            assertTrue(
                UIMessagePart.Video("file://${oversizedVideo.absolutePath}", mime = "video/webm")
                    .encodeBase64(withPrefix = false).isFailure
            )
            assertTrue(
                UIMessagePart.Audio("file://${oversizedAudio.absolutePath}", mime = "audio/wav")
                    .encodeBase64(withPrefix = false).isFailure
            )
        } finally {
            oversizedVideo.delete()
            oversizedAudio.delete()
        }
    }

}
