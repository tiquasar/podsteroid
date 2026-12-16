package com.tiquasar.podsteroid.data.repository

import java.time.LocalDate
import java.time.format.DateTimeFormatter

/**
 * Returns a string with the current daily container count and date.
 * Used by the scheduled daily enhancement job.
 */
fun ContainerStatsRepository.getDailyStats(): String {
    val count = settingsRepository.getLastContainerCount() ?: 0
    val date = LocalDate.now()
    return "Daily container count: $count on ${date.format(DateTimeFormatter.ISO_DATE)}"
}