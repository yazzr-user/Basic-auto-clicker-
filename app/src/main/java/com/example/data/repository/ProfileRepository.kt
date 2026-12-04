package com.example.data.repository

import com.example.data.local.AutomationProfileEntity
import com.example.data.local.BenchmarkRecordEntity
import com.example.data.local.SavedClickPresetEntity
import com.example.data.local.SavedSwipePresetEntity
import com.example.data.local.SonicDao
import com.example.data.model.BasicClickConfig
import com.example.data.model.ConditionalConfig
import com.example.data.model.FullProfilePayload
import com.example.data.model.PowerMode
import com.example.data.model.ProfileBackupBundle
import com.example.data.model.SwipeConfig
import com.example.data.model.TargetAppConfig
import com.example.data.model.UiCustomizationConfig
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.util.UUID

class ProfileRepository(private val dao: SonicDao) {

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        prettyPrint = true
    }

    val allProfiles: Flow<List<FullProfilePayload>> = dao.observeAllProfiles().map { list ->
        list.map { it.toDomain() }
    }

    val activeProfile: Flow<FullProfilePayload?> = dao.observeActiveProfile().map { entity ->
        entity?.toDomain()
    }

    val clickPresets: Flow<List<Pair<String, BasicClickConfig>>> = dao.observeClickPresets().map { list ->
        list.mapNotNull { entity ->
            runCatching {
                entity.name to json.decodeFromString<BasicClickConfig>(entity.configJson)
            }.getOrNull()
        }
    }

    val swipePresets: Flow<List<Pair<String, SwipeConfig>>> = dao.observeSwipePresets().map { list ->
        list.mapNotNull { entity ->
            runCatching {
                entity.name to json.decodeFromString<SwipeConfig>(entity.configJson)
            }.getOrNull()
        }
    }

    val swipePresetEntities: Flow<List<SavedSwipePresetEntity>> = dao.observeSwipePresets()
    val clickPresetEntities: Flow<List<SavedClickPresetEntity>> = dao.observeClickPresets()
    val benchmarks: Flow<List<BenchmarkRecordEntity>> = dao.observeBenchmarks()

    suspend fun ensureDefaultProfileExists(): FullProfilePayload {
        val existing = dao.getAllProfilesSnapshot()
        if (existing.isNotEmpty()) {
            val active = existing.firstOrNull { it.isActive } ?: existing.first().also {
                dao.setActiveProfile(it.id)
            }
            return active.toDomain()
        }
        val defaultProfile = FullProfilePayload(
            id = "profile_default_coimbatore",
            name = "Coimbatore Smart Ride",
            basicClick = BasicClickConfig(),
            swipeConfig = SwipeConfig(),
            conditionalConfig = ConditionalConfig(),
            targetAppConfig = TargetAppConfig(),
            powerMode = PowerMode.BALANCED
        )
        dao.upsertProfile(defaultProfile.toEntity(isActive = true))
        return defaultProfile
    }

    suspend fun saveProfile(profile: FullProfilePayload, makeActive: Boolean = true) {
        val updated = profile.copy(updatedAt = System.currentTimeMillis())
        dao.upsertProfile(updated.toEntity(isActive = makeActive))
        if (makeActive) {
            dao.setActiveProfile(updated.id)
        }
    }

    suspend fun createProfile(name: String, base: FullProfilePayload? = null): FullProfilePayload {
        val now = System.currentTimeMillis()
        val created = (base ?: FullProfilePayload(id = "", name = name)).copy(
            id = UUID.randomUUID().toString(),
            name = name.ifBlank { "Profile ${now % 1000}" },
            createdAt = now,
            updatedAt = now
        )
        dao.upsertProfile(created.toEntity(isActive = true))
        dao.setActiveProfile(created.id)
        return created
    }

    suspend fun duplicateProfile(source: FullProfilePayload): FullProfilePayload {
        val now = System.currentTimeMillis()
        val copy = source.copy(
            id = UUID.randomUUID().toString(),
            name = "${source.name} Copy",
            createdAt = now,
            updatedAt = now
        )
        dao.upsertProfile(copy.toEntity(isActive = false))
        return copy
    }

    suspend fun renameProfile(profileId: String, newName: String) {
        val existing = dao.getProfileById(profileId) ?: return
        dao.upsertProfile(existing.copy(name = newName.trim(), updatedAt = System.currentTimeMillis()))
    }

    suspend fun activateProfile(profileId: String) {
        dao.setActiveProfile(profileId)
    }

    suspend fun deleteProfile(profileId: String) {
        val all = dao.getAllProfilesSnapshot()
        if (all.size <= 1) return
        dao.deleteProfile(profileId)
        val remaining = dao.getAllProfilesSnapshot()
        if (remaining.none { it.isActive } && remaining.isNotEmpty()) {
            dao.setActiveProfile(remaining.first().id)
        }
    }

    suspend fun saveClickPreset(name: String, config: BasicClickConfig) {
        dao.upsertClickPreset(
            SavedClickPresetEntity(
                id = UUID.randomUUID().toString(),
                name = name.trim().ifEmpty { "Click Preset" },
                configJson = json.encodeToString(config),
                updatedAt = System.currentTimeMillis()
            )
        )
    }

    suspend fun deleteClickPreset(id: String) = dao.deleteClickPreset(id)

    suspend fun saveSwipePreset(name: String, config: SwipeConfig) {
        dao.upsertSwipePreset(
            SavedSwipePresetEntity(
                id = UUID.randomUUID().toString(),
                name = name.trim().ifEmpty { "Swipe Preset" },
                configJson = json.encodeToString(config),
                updatedAt = System.currentTimeMillis()
            )
        )
    }

    suspend fun deleteSwipePreset(id: String) = dao.deleteSwipePreset(id)

    suspend fun exportProfileJson(profile: FullProfilePayload): String {
        return json.encodeToString(profile)
    }

    suspend fun exportFullBackupJson(customization: UiCustomizationConfig): String {
        val profiles = dao.getAllProfilesSnapshot().map { it.toDomain() }
        return json.encodeToString(
            ProfileBackupBundle(
                profiles = profiles,
                customization = customization
            )
        )
    }

    suspend fun importJson(rawJson: String): Result<UiCustomizationConfig?> {
        return runCatching {
            val trimmed = rawJson.trim()
            if (trimmed.contains("\"profiles\"")) {
                val bundle = json.decodeFromString<ProfileBackupBundle>(trimmed)
                bundle.profiles.forEachIndexed { idx, p ->
                    val imported = p.copy(
                        id = if (p.id.isBlank()) UUID.randomUUID().toString() else p.id,
                        updatedAt = System.currentTimeMillis()
                    )
                    dao.upsertProfile(imported.toEntity(isActive = idx == 0))
                    if (idx == 0) dao.setActiveProfile(imported.id)
                }
                bundle.customization
            } else {
                val single = json.decodeFromString<FullProfilePayload>(trimmed)
                val imported = single.copy(
                    id = UUID.randomUUID().toString(),
                    name = "${single.name} (Imported)",
                    updatedAt = System.currentTimeMillis()
                )
                dao.upsertProfile(imported.toEntity(isActive = true))
                dao.setActiveProfile(imported.id)
                null
            }
        }
    }

    suspend fun recordBenchmark(
        modeKey: String,
        avgOcrLatencyMs: Long,
        avgDetectionLatencyMs: Long,
        avgActualIntervalMs: Long,
        avgRamMb: Float,
        peakRamMb: Float
    ) {
        dao.insertBenchmark(
            BenchmarkRecordEntity(
                modeKey = modeKey,
                avgOcrLatencyMs = avgOcrLatencyMs,
                avgDetectionLatencyMs = avgDetectionLatencyMs,
                avgActualIntervalMs = avgActualIntervalMs,
                avgRamMb = avgRamMb,
                peakRamMb = peakRamMb,
                recordedAt = System.currentTimeMillis()
            )
        )
    }

    fun decodeClickPreset(raw: String): BasicClickConfig? =
        runCatching { json.decodeFromString<BasicClickConfig>(raw) }.getOrNull()

    fun decodeSwipePreset(raw: String): SwipeConfig? =
        runCatching { json.decodeFromString<SwipeConfig>(raw) }.getOrNull()

    private fun AutomationProfileEntity.toDomain(): FullProfilePayload {
        val basic = runCatching { json.decodeFromString<BasicClickConfig>(basicClickJson) }
            .getOrDefault(BasicClickConfig())
        val swipe = runCatching { json.decodeFromString<SwipeConfig>(swipeConfigJson) }
            .getOrDefault(SwipeConfig())
        val conditional = runCatching { json.decodeFromString<ConditionalConfig>(conditionalConfigJson) }
            .getOrDefault(ConditionalConfig())
        val target = runCatching { json.decodeFromString<TargetAppConfig>(targetAppJson) }
            .getOrDefault(TargetAppConfig())
        val mode = PowerMode.entries.firstOrNull { it.name == powerMode } ?: PowerMode.BALANCED
        return FullProfilePayload(
            id = id,
            name = name,
            basicClick = basic,
            swipeConfig = swipe,
            conditionalConfig = conditional,
            targetAppConfig = target,
            powerMode = mode,
            createdAt = createdAt,
            updatedAt = updatedAt
        )
    }

    private fun FullProfilePayload.toEntity(isActive: Boolean): AutomationProfileEntity {
        return AutomationProfileEntity(
            id = id,
            name = name,
            basicClickJson = json.encodeToString(basicClick),
            swipeConfigJson = json.encodeToString(swipeConfig),
            conditionalConfigJson = json.encodeToString(conditionalConfig),
            targetAppJson = json.encodeToString(targetAppConfig),
            powerMode = powerMode.name,
            isActive = isActive,
            createdAt = createdAt,
            updatedAt = updatedAt
        )
    }
}
