package com.example.dajho

import kotlinx.serialization.Serializable

@Serializable
data class GeoPoint(val latitude: Double, val longitude: Double) {
    init {
        require(latitude.isFinite() && latitude in -90.0..90.0) { "Latitud inválida" }
        require(longitude.isFinite() && longitude in -180.0..180.0) { "Longitud inválida" }
    }
    fun routeUrl(): String = "https://www.google.com/maps/dir/?api=1&destination=$latitude,$longitude"
}
