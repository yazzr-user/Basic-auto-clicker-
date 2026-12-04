package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "automation_profiles")
data class AutomationProfileEntity(
    @PrimaryKey val id: String,
    val name: String,
    val basicClickJson: String,
    val swipeConfigJson: String,
    val conditionalConfigJson: String,
    val targetAppJson: String,
    val powerMode: String,
    val isActive: Boolean,
    val createdAt: Long,
    val updatedAt: Long
)

@Entity(tableName = "saved_click_presets")
data class SavedClickPresetEntity(
    @PrimaryKey val id: String,
    val name: String,
    val configJson: String,
    val updatedAt: Long
)

@Entity(tableName = "saved_swipe_presets")
data class SavedSwipePresetEntity(
    @PrimaryKey val id: String,
    val name: String,
    val configJson: String,
    val updatedAt: Long
)

@Entity(tableName = "benchmark_records")
data class BenchmarkRecordEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val modeKey: String,
    val avgOcrLatencyMs: Long,
    val avgDetectionLatencyMs: Long,
    val avgActualIntervalMs: Long,
    val avgRamMb: Float,
    val peakRamMb: Float,
    val recordedAt: Long
)
