package com.tassiolima.regavaranda.util

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

object DateUtils {
    /** Hora do lembrete principal do dia (ver ReminderScheduler). */
    const val MORNING_HOUR = 7

    fun morningOf(epochDay: Long): Long =
        LocalDate.ofEpochDay(epochDay).atTime(MORNING_HOUR, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()

    fun epochDayOf(millis: Long): Long =
        Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()).toLocalDate().toEpochDay()

    fun todayEpochDay(): Long =
        Instant.now().atZone(ZoneId.systemDefault()).toLocalDate().toEpochDay()
}
