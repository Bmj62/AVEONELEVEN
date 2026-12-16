package com.example.save

import com.example.model.CareerSave
import com.example.model.GameSettings
import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import java.io.File

sealed class SaveLoadResult {
    data class Success(val save: CareerSave, val recoveredFromBackup: Boolean = false) : SaveLoadResult()
    data object NotFound : SaveLoadResult()
    data class Corrupted(val reason: String) : SaveLoadResult()
}

data class SaveValidationResult(
    val isValid: Boolean,
    val errors: List<String> = emptyList()
)

/**
 * Offline-first versioned JSON save manager with:
 * - Atomic temp-file write + rename
 * - Automatic .bak backup and corruption recovery
 * - Schema migration (v1 -> v2)
 * - Integrity & transaction validation
 */
class SaveManager(private val saveDirectory: File) {

    companion object {
        const val CURRENT_SCHEMA_VERSION = 2
        private const val CAREER_FILE = "career_save.json"
        private const val CAREER_BACKUP = "career_save.bak"
        private const val CAREER_TEMP = "career_save.tmp"
        private const val SETTINGS_FILE = "game_settings.json"
        private const val SETTINGS_TEMP = "game_settings.tmp"
    }

    private val moshi: Moshi = Moshi.Builder()
        .addLast(KotlinJsonAdapterFactory())
        .build()

    private val careerAdapter = moshi.adapter(CareerSave::class.java)
    private val settingsAdapter = moshi.adapter(GameSettings::class.java)
    private val mapAdapter = moshi.adapter<Map<String, Any?>>(
        Types.newParameterizedType(Map::class.java, String::class.java, Any::class.java)
    )
    private val lock = Any()

    init {
        if (!saveDirectory.exists()) {
            saveDirectory.mkdirs()
        }
    }

    fun hasCareerSave(): Boolean =
        File(saveDirectory, CAREER_FILE).exists() || File(saveDirectory, CAREER_BACKUP).exists()

    fun saveCareer(save: CareerSave): Boolean = synchronized(lock) {
        val sanitized = sanitizeSave(save.copy(
            schemaVersion = CURRENT_SCHEMA_VERSION,
            lastSavedTimestamp = System.currentTimeMillis()
        ))
        val validation = validateSave(sanitized)
        if (!validation.isValid) return false

        val primary = File(saveDirectory, CAREER_FILE)
        val backup = File(saveDirectory, CAREER_BACKUP)
        val temp = File(saveDirectory, CAREER_TEMP)

        return try {
            val json = careerAdapter.toJson(sanitized)
            temp.writeText(json, Charsets.UTF_8)

            // Validate written temp file can be parsed back cleanly
            val verify = careerAdapter.fromJson(temp.readText(Charsets.UTF_8))
                ?: return false

            if (primary.exists()) {
                primary.copyTo(backup, overwrite = true)
            }
            if (!temp.renameTo(primary)) {
                temp.copyTo(primary, overwrite = true)
                temp.delete()
            }
            verify.careerId == sanitized.careerId
        } catch (_: Throwable) {
            temp.delete()
            false
        }
    }

    fun loadCareer(): SaveLoadResult = synchronized(lock) {
        val primary = File(saveDirectory, CAREER_FILE)
        val backup = File(saveDirectory, CAREER_BACKUP)

        if (!primary.exists() && !backup.exists()) {
            return SaveLoadResult.NotFound
        }

        if (primary.exists()) {
            try {
                val parsed = parseAndMigrateCareer(primary.readText(Charsets.UTF_8))
                if (parsed != null && validateSave(parsed).isValid) {
                    return SaveLoadResult.Success(parsed, recoveredFromBackup = false)
                }
            } catch (_: Throwable) {
                // Fall through to backup recovery
            }
        }

        if (backup.exists()) {
            try {
                val recovered = parseAndMigrateCareer(backup.readText(Charsets.UTF_8))
                if (recovered != null && validateSave(recovered).isValid) {
                    // Restore primary from backup
                    saveCareer(recovered)
                    return SaveLoadResult.Success(recovered, recoveredFromBackup = true)
                }
            } catch (_: Throwable) {
                // Backup also corrupted
            }
        }

        return SaveLoadResult.Corrupted("Primary and backup save files failed integrity checks.")
    }

    fun deleteCareerSave() = synchronized(lock) {
        File(saveDirectory, CAREER_FILE).delete()
        File(saveDirectory, CAREER_BACKUP).delete()
        File(saveDirectory, CAREER_TEMP).delete()
    }

    fun saveSettings(settings: GameSettings): Boolean = synchronized(lock) {
        val file = File(saveDirectory, SETTINGS_FILE)
        val temp = File(saveDirectory, SETTINGS_TEMP)
        return try {
            val clamped = settings.copy(
                joystickSensitivity = settings.joystickSensitivity.coerceIn(0.5f, 1.8f),
                buttonScale = settings.buttonScale.coerceIn(0.75f, 1.35f),
                matchHalfMinutes = settings.matchHalfMinutes.coerceIn(1, 5)
            )
            temp.writeText(settingsAdapter.toJson(clamped), Charsets.UTF_8)
            if (!temp.renameTo(file)) {
                temp.copyTo(file, overwrite = true)
                temp.delete()
            }
            true
        } catch (_: Throwable) {
            temp.delete()
            false
        }
    }

    fun loadSettings(): GameSettings = synchronized(lock) {
        val file = File(saveDirectory, SETTINGS_FILE)
        if (!file.exists()) return GameSettings()
        return try {
            settingsAdapter.fromJson(file.readText(Charsets.UTF_8)) ?: GameSettings()
        } catch (_: Throwable) {
            GameSettings()
        }
    }

    /**
     * Migrates v1 JSON payloads to v2 schema seamlessly before deserialization.
     */
    fun parseAndMigrateCareer(rawJson: String): CareerSave? {
        if (rawJson.isBlank()) return null
        val rawMap = mapAdapter.fromJson(rawJson)?.toMutableMap() ?: return null
        val version = (rawMap["schemaVersion"] as? Number)?.toInt() ?: 1
        if (version < 2) {
            rawMap["schemaVersion"] = 2
            rawMap.putIfAbsent("trophies", emptyList<Any>())
            rawMap.putIfAbsent("matchesPlayed", 0)
            val econ = (rawMap["economy"] as? Map<*, *>)?.entries
                ?.associate { it.key.toString() to it.value }
                ?.toMutableMap()
            if (econ != null) {
                econ.putIfAbsent("processedRewardIds", emptyList<String>())
                rawMap["economy"] = econ
            }
        }
        val migratedJson = mapAdapter.toJson(rawMap)
        val parsed = careerAdapter.fromJson(migratedJson) ?: return null
        return sanitizeSave(parsed)
    }

    fun validateSave(save: CareerSave): SaveValidationResult {
        val errors = mutableListOf<String>()
        if (save.careerId.isBlank()) errors.add("Missing careerId")
        if (save.playerClub.identity.clubName.isBlank()) errors.add("Missing clubName")
        if (save.playerClub.squad.size < 11) errors.add("Squad must have at least 11 players")
        if (save.economy.coins < 0) errors.add("Negative coins balance")
        if (save.stadium.northStandLevel < 0 || save.stadium.southStandLevel < 0) {
            errors.add("Invalid stadium level")
        }
        return SaveValidationResult(isValid = errors.isEmpty(), errors = errors)
    }

    private fun sanitizeSave(save: CareerSave): CareerSave {
        val cleanSquad = save.playerClub.squad.map { it.validated() }
        val cleanIdentity = save.playerClub.identity.validated()
        return save.copy(
            schemaVersion = CURRENT_SCHEMA_VERSION,
            playerClub = save.playerClub.copy(
                identity = cleanIdentity,
                squad = cleanSquad
            ),
            economy = save.economy.copy(
                coins = save.economy.coins.coerceAtLeast(0),
                gems = save.economy.gems.coerceAtLeast(0)
            )
        )
    }
}
