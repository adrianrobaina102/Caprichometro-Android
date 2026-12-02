package com.example.caprichometro.infrastructure.ui.profile

import androidx.annotation.StringRes
import com.example.caprichometro.R
import com.example.caprichometro.domain.model.Caprice
import com.example.caprichometro.domain.model.CapriceCategory

/**
 * Categorías temáticas del perfil (alineadas con las 7 categorías de iOS).
 */
internal enum class ProfileCategory(
    val label: String,
    @param:StringRes val labelRes: Int,
    val emoji: String,
    val domainCategory: CapriceCategory
) {
    COMPRAS("Compras", R.string.category_compras, "\uD83D\uDECD\uFE0F", CapriceCategory.COMPRA),
    PLANES("Planes", R.string.category_planes, "\uD83C\uDF89", CapriceCategory.PLAN),
    ROPA("Ropa", R.string.category_ropa, "\uD83D\uDC55", CapriceCategory.ROPA),
    TECNOLOGIA("Tecnología", R.string.category_tecnologia, "\uD83D\uDCF1", CapriceCategory.TECNOLOGIA),
    COMIDA("Comida", R.string.category_comida, "\uD83C\uDF54", CapriceCategory.COMIDA),
    VIAJES("Viajes", R.string.category_viajes, "\u2708\uFE0F", CapriceCategory.VIAJES),
    OTROS("Otros", R.string.category_otros, "\u2728", CapriceCategory.OTRO);

    companion object {
        fun of(type: String): ProfileCategory {
            val mapped = CapriceCategory.fromRawType(type)
            return entries.firstOrNull { it.domainCategory == mapped } ?: OTROS
        }

        fun countsOf(caprices: List<Caprice>): Map<ProfileCategory, Int> =
            entries.associateWith { category -> caprices.count { of(it.type) == category } }
    }
}
