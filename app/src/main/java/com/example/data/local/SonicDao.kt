package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface SonicDao {
    @Query("SELECT * FROM automation_profiles ORDER BY updatedAt DESC")
    fun observeAllProfiles(): Flow<List<AutomationProfileEntity>>

    @Query("SELECT * FROM automation_profiles WHERE isActive = 1 LIMIT 1")
    fun observeActiveProfile(): Flow<AutomationProfileEntity?>

    @Query("SELECT * FROM automation_profiles WHERE id = :id LIMIT 1")
    suspend fun getProfileById(id: String): AutomationProfileEntity?

    @Query("SELECT * FROM automation_profiles ORDER BY updatedAt DESC")
    suspend fun getAllProfilesSnapshot(): List<AutomationProfileEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertProfile(profile: AutomationProfileEntity)

    @Query("UPDATE automation_profiles SET isActive = CASE WHEN id = :profileId THEN 1 ELSE 0 END")
    suspend fun setActiveProfile(profileId: String)

    @Query("DELETE FROM automation_profiles WHERE id = :id")
    suspend fun deleteProfile(id: String)

    @Query("SELECT * FROM saved_click_presets ORDER BY updatedAt DESC")
    fun observeClickPresets(): Flow<List<SavedClickPresetEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertClickPreset(preset: SavedClickPresetEntity)

    @Query("DELETE FROM saved_click_presets WHERE id = :id")
    suspend fun deleteClickPreset(id: String)

    @Query("SELECT * FROM saved_swipe_presets ORDER BY updatedAt DESC")
    fun observeSwipePresets(): Flow<List<SavedSwipePresetEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSwipePreset(preset: SavedSwipePresetEntity)

    @Query("DELETE FROM saved_swipe_presets WHERE id = :id")
    suspend fun deleteSwipePreset(id: String)

    @Query("SELECT * FROM benchmark_records ORDER BY recordedAt DESC LIMIT 50")
    fun observeBenchmarks(): Flow<List<BenchmarkRecordEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertBenchmark(record: BenchmarkRecordEntity)
}
