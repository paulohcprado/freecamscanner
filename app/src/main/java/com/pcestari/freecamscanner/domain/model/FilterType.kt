package com.pcestari.freecamscanner.domain.model

/** Modos do Estúdio Mágico. */
enum class FilterType(val label: String) {
    ORIGINAL("Original"),
    MAGIC_COLOR("Cor Mágica"),
    CLEAR_DOC("Doc Limpo"),
    BW_HIGH_CONTRAST("P&B Nítido"),
    GRAYSCALE("Tons de Cinza");

    companion object {
        val DEFAULT = MAGIC_COLOR
        fun fromName(name: String?): FilterType =
            entries.firstOrNull { it.name == name } ?: ORIGINAL
    }
}
