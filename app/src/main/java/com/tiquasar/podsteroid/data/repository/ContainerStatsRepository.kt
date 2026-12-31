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
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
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
            ?: Environment.getExternalStorageDirectory()
        return File(File(downloads, ContainerBackupRepository.BACKUP_SUBDIR), "container-count")
    }

    suspend fun readContainerCount(): Int? {
        val downloads = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
        val file = if (downloads != null && downloads.exists()) statsFile() else null
        return withContext(Dispatchers.IO) {
            suspend fun cached(): Int? = settingsRepository.getLastContainerCount()
            if (file != null && file.exists() && file.isFile) {
                try {
                    val text = file.readText().trim()
                    val parsed = text.toIntOrNull()
                    if (parsed == null || parsed < 0) {
                        Log.w("ContainerStatsRepository", "Invalid container count in $file: '$text'")
                        return@withContext cached()
                    }
                    settingsRepository.setLastContainerCount(parsed)
                    parsed
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.w("ContainerStatsRepository", "Failed to read container count from $file: ${e.message}")
                    return@withContext cached()
                }
            } else {
                cached()
            }
        }
    }
}
