package com.chenai.data

data class ParkRecord(
    val latitude: Double,
    val longitude: Double,
    val timestamp: Long,
    val note: String = ""
)
