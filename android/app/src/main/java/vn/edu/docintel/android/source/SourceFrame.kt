package vn.edu.docintel.android.source

import java.io.IOException

/** Coordinates refer to the server's normalized PNG, never the sampled bitmap dimensions. */
data class SourceFrame(val width: Int, val height: Int) {
    init { SourceLimits.requireFrame(width, height) }

    fun box(left: Double, top: Double, right: Double, bottom: Double): SourceBox {
        if (!listOf(left, top, right, bottom).all { it.isFinite() } ||
            left < 0 || top < 0 || right > width || bottom > height || left >= right || top >= bottom
        ) throw IOException("Invalid source evidence coordinates")
        return SourceBox(left, top, right, bottom)
    }
}

data class SourceBox internal constructor(val left: Double, val top: Double, val right: Double, val bottom: Double)
