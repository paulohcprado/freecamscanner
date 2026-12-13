package com.freecamscanner.domain.model

/** Modos do EstÃºdio MÃ¡gico. */
enum class FilterType(val label: String) {
    ORIGINAL("Original"),
    MAGIC_COLOR("Cor MÃ¡gica"),
    CLEAR_DOC("Doc Limpo"),
    BW_HIGH_CONTRAST("P&B NÃ­tido"),
    GRAYSCALE("Tons de Cinza");

    companion object {
        val DEFAULT = MAGIC_COLOR
        fun fromName(name: String?): FilterType =
            entries.firstOrNull { it.name == name } ?: ORIGINAL
    }
}
