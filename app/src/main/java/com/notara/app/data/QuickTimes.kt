package com.notara.app.data

import java.util.Calendar

/** v2.9: pilihan waktu cepat saat membuat pengingat, supaya roda jam jarang perlu dibuka. */
object QuickTimes {
    data class Choice(val label: String, val at: Long)

    fun choices(now: Long): List<Choice> {
        val cal = Calendar.getInstance().apply { timeInMillis = now }
        val hour = cal.get(Calendar.HOUR_OF_DAY)
        val weekday = cal.get(Calendar.DAY_OF_WEEK)
        fun at(days: Int, h: Int): Long = Calendar.getInstance().apply {
            timeInMillis = now
            add(Calendar.DAY_OF_MONTH, days)
            set(Calendar.HOUR_OF_DAY, h); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        val step = 5 * 60_000L
        return buildList {
            add(Choice("1 jam lagi", (now + 60 * 60_000L + step - 1) / step * step))
            when {
                hour < 5 -> add(Choice("Nanti pagi", at(0, 7)))
                hour < 14 -> add(Choice("Nanti sore", at(0, 16)))
            }
            if (hour < 18) add(Choice("Nanti malam", at(0, 19)))
            if (hour >= 5) add(Choice("Besok pagi", at(1, 7)))
            // Hari berikutnya yang berguna: Senin depan, kecuali besok sudah Senin.
            val toMonday = ((Calendar.MONDAY - weekday + 7) % 7).let { if (it == 0) 7 else it }
            if (toMonday > 1) add(Choice("Senin pagi", at(toMonday, 7)))
        }
    }
}
