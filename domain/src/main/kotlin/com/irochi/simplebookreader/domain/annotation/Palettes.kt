package com.irochi.simplebookreader.domain.annotation

/** The colours offered for choosing, a page of them at a time. */
object Palettes {
    /** For pens, highlighters and the style tool. */
    val INK: List<List<InkColor>> = pages(
        "FF3B30 FFC72C F7EA00 2FE8D2 3399FF 1447FF 9B30FF 252525",
        "E91E63 FF7043 FFC107 CDDC39 00BCD4 2962FF 795548 9E9E9E",
        "FBE04E F0506E 6EDC8C 788CFF D9D9D9 646464 FFC000 36D364",
        "F08070 D95040 143848 408880 6088B0 504898 A06030 D0B8A0",
    )

    /** For tapes: soft colours that cover without shouting. */
    val TAPE: List<List<InkColor>> = pages(
        "F3D6D0 F8C9A8 FFE3A3 D8EFE0 BFE6EA CFDDF4 DDD3F0 EADCC8",
        "F0A8A0 F4A46C FFD060 A8DDB8 88D4DC A0BCEC BCA8E4 D4B890",
    )

    /**
     * The grid a colour is picked from: thirteen columns, greys first and then the colours round
     * the wheel, each running in thirteen rows from nearly white through the full colour to nearly black.
     */
    fun swatches(): List<List<InkColor>> = (0 until ROWS).map { row ->
        listOf(grey(row)) + (0 until HUES).map { column -> shade(column * WHEEL / HUES, row) }
    }

    private fun grey(row: Int): InkColor = Hsv(0f, 0f, 1f - row / (ROWS - 1f)).color()

    /** Above the middle row the colour is mixed with white, below it with black. */
    private fun shade(hue: Float, row: Int): InkColor {
        val fromMiddle = (row - MIDDLE) / MIDDLE.toFloat()
        val saturation = if (fromMiddle < 0) 1f + fromMiddle * PALEST else 1f
        val value = if (fromMiddle > 0) 1f - fromMiddle * DARKEST else 1f
        return Hsv(hue, saturation, value).color()
    }

    private fun pages(vararg written: String): List<List<InkColor>> =
        written.map { page -> page.split(" ").mapNotNull(::colorOfHex) }

    private const val ROWS = 13
    private const val HUES = 12
    private const val MIDDLE = 6
    private const val WHEEL = 360f
    private const val PALEST = 0.9f
    private const val DARKEST = 0.75f
}
