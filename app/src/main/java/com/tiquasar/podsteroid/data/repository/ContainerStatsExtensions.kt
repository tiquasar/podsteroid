package com.tiquasar.podsteroid.data.repository

import android.util.Log
import kotlinx.coroutines.CancellationException
import java.time.LocalDate
import java.time.format.DateTimeFormatter

/**
 * Returns a string with the current daily container count and date.
 * Used by the scheduled daily enhancement job.
 */
suspend fun ContainerStatsRepository.getDailyStats(): String {
    var count: Int? = null
    try {
        count = readContainerCount()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.w("ContainerStatsRepository", "Failed to read container count: ${e.message ?: \"Unknown error\"}")
    }
    val date = LocalDate.now()
    return if (count != null) {
        "Daily container count: $count on ${date.format(DateTimeFormatter.ISO_DATE)}"
    } else {
        "Daily container count: unavailable on ${date.format(DateTimeFormatter.ISO_DATE)}"
    }
}
