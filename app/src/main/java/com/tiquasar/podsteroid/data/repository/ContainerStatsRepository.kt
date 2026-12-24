/*
 * Podsteroid - Rootless Podman for Android
 * Copyright (C) 2024-2026 Podsteroid contributors
 *
 * Reads the container count written by the guest `podsteroid-update-stats` tool
 * into Downloads/Podsteroid/container-count when sharing is enabled.
 */
package com.tiquasar.podsteroid.data.repository

import android.os.Environment
import android.util.Log
import kotlinx.coroutines.Dispatchers
import java.io.File
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ContainerStatsRepository @Inject constructor(
    private val settingsRepository: SettingsRepository,
) {
    fun statsFile(): File {
        val downloads = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
        if (downloads == null) {
            return File.createFile("container-count")
        }
        val backupDir = File(downloads, ContainerBackupRepository.BACKUP_SUBDIR).absolutePath
        return File(backupDir + "/container-count")
    }

    suspend fun readContainerCount(): Int? {
        val downloads = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
        val file: File? = if (downloads != null && downloads.exists()) File(downloads, ContainerBackupRepository.BACKUP_SUBDIR, "container-count") else null
        return withContext(Dispatchers.IO) {
            if (file != null && file.exists() && file.isFile) {
                try {
                    val text = file.readText()
                    val parsed = text?.trim().toIntOrNull() ?: return null
                    settingsRepository.setLastContainerCount(parsed)
                    parsed
                } catch (e: Exception) {
                    Log.w("ContainerStatsRepository", "Failed to read container count from ${file}: ${e.message}")
                    return null
                }
            } else {
                settingsRepository.getLastContainerCount()
            }
        }
    }
}
