package com.example.foodorder.model

import kotlin.math.*

/** A pickup location. Sample data for the MVP; a real app would fetch these by the car's location. */
data class Store(
    val id: String,
    val name: String,
    val address: String,
    val lat: Double,
    val lng: Double,
    val hours: String,
    val phone: String,
) {
    /** Great-circle distance from [SAMPLE_USER_LOCATION], in km. */
    val distanceKm: Double get() = haversineKm(SAMPLE_USER_LAT, SAMPLE_USER_LNG, lat, lng)
}

/** Fixed "current location" (Koramangala, Bengaluru) so distances work without location permission. */
const val SAMPLE_USER_LAT = 12.9352
const val SAMPLE_USER_LNG = 77.6245

/** Sample stores, nearest first. */
val SAMPLE_STORES: List<Store> = listOf(
    Store("kor", "DriveBite Koramangala", "80 Feet Rd, Koramangala 4th Block", 12.9340, 77.6260, "Open · 10 AM – 11 PM", "+918041234501"),
    Store("hsr", "DriveBite HSR Layout", "27th Main Rd, HSR Sector 1", 12.9116, 77.6474, "Open · 10 AM – 11 PM", "+918041234502"),
    Store("jay", "DriveBite Jayanagar", "11th Main Rd, Jayanagar 4th Block", 12.9250, 77.5938, "Open · 9 AM – 10 PM", "+918041234503"),
    Store("ind", "DriveBite Indiranagar", "100 Feet Rd, Indiranagar", 12.9719, 77.6412, "Open 24 hours", "+918041234504"),
    Store("mgr", "DriveBite MG Road", "MG Road Metro, Shanthala Nagar", 12.9756, 77.6066, "Open · 11 AM – 12 AM", "+918041234505"),
    Store("wtf", "DriveBite Whitefield", "ITPL Main Rd, Whitefield", 12.9698, 77.7500, "Open · 10 AM – 10 PM", "+918041234506"),
).sortedBy { it.distanceKm }

fun storeById(id: String?): Store? = SAMPLE_STORES.firstOrNull { it.id == id }

fun Double.km(): String = if (this < 1) "${(this * 1000).roundToInt()} m" else String.format(java.util.Locale.US, "%.1f km", this)

private fun haversineKm(lat1: Double, lng1: Double, lat2: Double, lng2: Double): Double {
    val dLat = Math.toRadians(lat2 - lat1)
    val dLng = Math.toRadians(lng2 - lng1)
    val a = sin(dLat / 2).pow(2) + cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) * sin(dLng / 2).pow(2)
    return 6371.0 * 2 * atan2(sqrt(a), sqrt(1 - a))
}
