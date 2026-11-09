package com.example.dajho

import android.content.Context
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.decodeFromString

@Serializable
data class ProviderLocation(val providerId: Long, val address: String, val point: GeoPoint)

/** Device-local positions. Callers resolve an active membership before opening this store. */
class ProviderLocationStore(context: Context, business: Long) {
    init { require(business > 0) }
    private val prefs = context.applicationContext.getSharedPreferences("provider_locations_$business", Context.MODE_PRIVATE)
    fun all(): List<ProviderLocation> = prefs.all.values.mapNotNull { raw ->
        (raw as? String)?.let { runCatching { ScreenArgs.json.decodeFromString<ProviderLocation>(it) }.getOrNull() }
    }
    fun save(location: ProviderLocation) {
        require(location.providerId > 0 && location.address.isNotBlank()) { "Selecciona proveedor y dirección" }
        check(prefs.edit().putString(location.providerId.toString(), ScreenArgs.json.encodeToString(location)).commit()) {
            "No se pudo guardar la ubicación"
        }
    }
    fun remove(providerId: Long) {
        check(prefs.edit().remove(providerId.toString()).commit()) { "No se pudo quitar la ubicación" }
    }
}
