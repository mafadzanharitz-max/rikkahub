package me.rerere.rikkahub.data.files

internal const val MAX_IMAGE_PIXELS = 16_777_216L

internal fun requireImageDimensionsWithinLimit(
    width: Int,
    height: Int,
    maximumPixels: Long = MAX_IMAGE_PIXELS,
) {
    require(width > 0 && height > 0) { "Unsupported or invalid image dimensions" }
    require(maximumPixels > 0) { "Image pixel limit must be positive" }
    require(width.toLong() * height.toLong() <= maximumPixels) {
        "Image dimensions exceed the $maximumPixels pixel limit"
    }
}
