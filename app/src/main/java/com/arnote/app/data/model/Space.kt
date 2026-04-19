package com.arnote.app.data.model

import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.GeoPoint

/**
 * Physical work site / room where AR memos can be placed.
 */
data class Space(
    @DocumentId val id: String = "",
    val name: String = "",
    val location: GeoPoint? = null,
    val createdBy: String = "",
    val memberCount: Int = 0,
    val createdAt: Timestamp = Timestamp.now(),
) {
    /** Approximate distance in meters (great-circle / spherical law of cosines). */
    fun distanceMetersFrom(lat: Double, lng: Double): Double {
        val loc = location ?: return Double.MAX_VALUE
        val r = 6_371_000.0 // earth radius (m)
        val dLat = Math.toRadians(loc.latitude - lat)
        val dLng = Math.toRadians(loc.longitude - lng)
        val a = Math.sin(dLat / 2).let { it * it } +
            Math.cos(Math.toRadians(lat)) * Math.cos(Math.toRadians(loc.latitude)) *
            Math.sin(dLng / 2).let { it * it }
        val c = 2 * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a))
        return r * c
    }
}
