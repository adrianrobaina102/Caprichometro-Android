package com.example.caprichometro.domain.model

import java.text.Normalizer

/**
 * Categorías oficiales compartidas entre Android e iOS.
 */
enum class CapriceCategory(val firestoreValue: String) {
    COMPRA("Compra"),
    PLAN("Plan"),
    ROPA("Ropa"),
    TECNOLOGIA("Tecnología"),
    COMIDA("Comida"),
    VIAJES("Viajes"),
    OTRO("Otro");

    companion object {
        fun fromRawType(rawType: String): CapriceCategory {
            val normalized = Normalizer.normalize(rawType.trim().lowercase(), Normalizer.Form.NFD)
                .replace(Regex("\\p{InCombiningDiacriticalMarks}+"), "")
            return when {
                normalized.contains("compra") || normalized.contains("purchase") || normalized.contains("shop") -> COMPRA
                normalized.contains("plan") -> PLAN
                normalized.contains("ropa") || normalized.contains("cloth") -> ROPA
                normalized.contains("tecnolog") || normalized.contains("tech") -> TECNOLOGIA
                normalized.contains("comida") || normalized.contains("food") -> COMIDA
                normalized.contains("viaje") || normalized.contains("travel") -> VIAJES
                else -> OTRO
            }
        }
    }
}
