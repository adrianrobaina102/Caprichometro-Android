package com.example.caprichometro.domain.model

/**
 * Permite invalidar la caché de ubicación aproximada tras un refresco manual o cierre de sesión,
 * forzando una lectura activa de los proveedores del dispositivo en lugar de reutilizar cachés previas.
 */
interface LocationCacheControl {
    fun invalidateAll()
}
