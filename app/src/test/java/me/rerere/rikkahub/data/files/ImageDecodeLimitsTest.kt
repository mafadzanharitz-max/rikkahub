package me.rerere.rikkahub.data.files

import org.junit.Assert.assertThrows
import org.junit.Test

class ImageDecodeLimitsTest {
    @Test
    fun acceptsCommonCameraImageDimensions() {
        requireImageDimensionsWithinLimit(4_160, 3_120)
    }

    @Test
    fun rejectsImagesAbovePixelBudget() {
        assertThrows(IllegalArgumentException::class.java) {
            requireImageDimensionsWithinLimit(6_000, 4_000)
        }
    }

    @Test
    fun rejectsInvalidAndOverflowSizedDimensions() {
        assertThrows(IllegalArgumentException::class.java) {
            requireImageDimensionsWithinLimit(0, 100)
        }
        assertThrows(IllegalArgumentException::class.java) {
            requireImageDimensionsWithinLimit(Int.MAX_VALUE, Int.MAX_VALUE)
        }
    }
}
