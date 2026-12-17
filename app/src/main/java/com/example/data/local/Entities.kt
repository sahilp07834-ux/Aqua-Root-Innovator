package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "activity_logs")
data class ActivityLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val detail: String,
    val eventType: String, // "PUMP_ON", "PUMP_OFF", "AUTO_TRIGGER", "LOW_WATER", "CLOUD_SYNC"
    val timestampMs: Long = System.currentTimeMillis()
)

@Entity(tableName = "orders")
data class OrderEntity(
    @PrimaryKey val orderId: String, // e.g., #ARI-4821
    val customerName: String,
    val phone: String,
    val deliveryAddress: String,
    val paymentMethod: String,
    val itemsSummary: String,
    val totalInr: Int,
    val status: String,
    val createdAtMs: Long = System.currentTimeMillis()
)
