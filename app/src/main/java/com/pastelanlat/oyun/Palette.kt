package com.pastelanlat.oyun

import android.graphics.Color

/** Bir renk teması. cost = kilidi açmak için gereken yıldız (0 = ücretsiz). */
class Theme(
    val id: String,
    val name: String,
    val cost: Int,
    val dark: Boolean,
    background: String,
    board: String,
    emptyCell: String,
    text: String,
    textSoft: String,
    gold: String,
    accent: String,
    card: String,
    shadow: String,
    button: String,
    blocks: List<String>
) {
    val background = Color.parseColor(background)
    val board = Color.parseColor(board)
    val emptyCell = Color.parseColor(emptyCell)
    val text = Color.parseColor(text)
    val textSoft = Color.parseColor(textSoft)
    val gold = Color.parseColor(gold)
    val accent = Color.parseColor(accent)
    val card = Color.parseColor(card)
    val shadow = Color.parseColor(shadow)
    val button = Color.parseColor(button)
    val blocks = IntArray(blocks.size) { Color.parseColor(blocks[it]) }
}

/** Pastel Blok ile aynı 7 tema. */
object Themes {
    val all = listOf(
        Theme(
            "pastel", "Pastel", 0, false,
            "#FBF7F2", "#EFE7DD", "#E3D9CD", "#4E4A57", "#9A93A3", "#D9A04A", "#E07A9A",
            "#FFFFFF", "#E8DFD4", "#A8E0C2",
            listOf("#F7A8B8", "#F9C79A", "#F6E19C", "#A8E0C2", "#A7CDF2", "#C9B6EC", "#F4A79D")
        ),
        Theme(
            "gece", "Gece", 0, true,
            "#23212B", "#2E2B38", "#3A3646", "#F1ECF7", "#9C95AB", "#F2C46D", "#F59AB5",
            "#34303F", "#18161E", "#8FD3B0",
            listOf("#F49AB0", "#F7BE8C", "#F2DA88", "#93D9B5", "#92C2F0", "#BEA8EC", "#F29A8E")
        ),
        Theme(
            "okyanus", "Okyanus", 3, false,
            "#EEF6FA", "#DCEBF2", "#CADFE9", "#2F4858", "#7F9AA8", "#E0A44E", "#3E9CC9",
            "#FFFFFF", "#D3E3EB", "#9EDFD3",
            listOf("#7FC8E8", "#5FA8D3", "#9EDFD3", "#B8E0F6", "#F5D9A8", "#F4A7A0", "#A9B8F0")
        ),
        Theme(
            "gunbatimi", "Gün Batımı", 6, false,
            "#FFF3EA", "#F8E1D3", "#EFCFBE", "#5A3E4B", "#A98A93", "#E39B3F", "#E46F8E",
            "#FFFFFF", "#F0D9CB", "#FFC27A",
            listOf("#FF9E80", "#FFC27A", "#FFD98E", "#F48FB1", "#CE93D8", "#B39DDB", "#FFAB91")
        ),
        Theme(
            "orman", "Orman", 10, false,
            "#F1F5EC", "#E0E9D6", "#CEDCC2", "#3E4B37", "#8A9A80", "#C99A3C", "#6FA46F",
            "#FFFFFF", "#D8E2CD", "#A5D6A7",
            listOf("#A5D6A7", "#C5E1A5", "#80CBC4", "#DCE775", "#FFE082", "#BCAAA4", "#9CCC65")
        ),
        Theme(
            "seker", "Şeker", 15, false,
            "#FFF6FB", "#FBE3F0", "#F3CFE3", "#5B3A55", "#AE8AA6", "#E8A33D", "#F0609A",
            "#FFFFFF", "#F3D8E7", "#7EE0B5",
            listOf("#FF8FB8", "#FFB86B", "#FFE36E", "#7EE0B5", "#7CC4FF", "#B79CFF", "#FF9C8A")
        ),
        Theme(
            "neon", "Neon", 20, true,
            "#15131D", "#1F1C2A", "#2A2638", "#F4F1FF", "#8F89A8", "#FFD15C", "#FF6FA8",
            "#25212F", "#0C0B11", "#4DF0B0",
            listOf("#FF6FA8", "#FFB547", "#FFE75C", "#4DF0B0", "#4FC3FF", "#A97BFF", "#FF7A6B")
        )
    )

    fun byId(id: String?): Theme = all.firstOrNull { it.id == id } ?: all[0]
}

/** Aktif temanın renkleri. */
object Palette {
    var theme: Theme = Themes.all[0]

    val background get() = theme.background
    val board get() = theme.board
    val emptyCell get() = theme.emptyCell
    val text get() = theme.text
    val textSoft get() = theme.textSoft
    val gold get() = theme.gold
    val accent get() = theme.accent
    val card get() = theme.card
    val shadow get() = theme.shadow
    val button get() = theme.button
    val dark get() = theme.dark

    fun block(index: Int): Int = blockOf(theme, index)
    fun blockOf(t: Theme, index: Int): Int = t.blocks[Math.floorMod(index, t.blocks.size)]

    /** Oyuncunun yazdığı rakamların rengi (temanın mavisinden, okunaklı). */
    val userDigit: Int get() = if (dark) lighter(block(4), 0.15f) else darker(block(4), 0.42f)
    /** Yanlış rakam rengi. */
    val errorDigit: Int get() = if (dark) lighter(block(6), 0.1f) else darker(block(6), 0.3f)
    /** Seçili hücre zemini. */
    val selectFill: Int get() = block(4)
    /** Seçili hücrenin satır/sütun/kutusu. */
    val peerFill: Int get() = if (dark) mix(emptyCell, block(4), 0.2f) else mix(emptyCell, card, 0.6f)
    /** Aynı rakamı taşıyan hücreler. */
    val sameFill: Int get() = mix(emptyCell, block(4), if (dark) 0.5f else 0.55f)

    fun darker(color: Int, f: Float): Int = Color.rgb(
        (Color.red(color) * (1f - f)).toInt(),
        (Color.green(color) * (1f - f)).toInt(),
        (Color.blue(color) * (1f - f)).toInt()
    )

    fun lighter(color: Int, f: Float): Int = Color.rgb(
        (Color.red(color) + (255 - Color.red(color)) * f).toInt(),
        (Color.green(color) + (255 - Color.green(color)) * f).toInt(),
        (Color.blue(color) + (255 - Color.blue(color)) * f).toInt()
    )

    fun mix(a: Int, b: Int, t: Float): Int = Color.rgb(
        (Color.red(a) + (Color.red(b) - Color.red(a)) * t).toInt(),
        (Color.green(a) + (Color.green(b) - Color.green(a)) * t).toInt(),
        (Color.blue(a) + (Color.blue(b) - Color.blue(a)) * t).toInt()
    )
}
