package com.monabbeh.app

import android.content.Context
import java.util.Calendar
import java.util.TimeZone

object Prayers {
    val NAMES = listOf("الفجر", "الشروق", "الظهر", "العصر", "المغرب", "العشاء")
    private fun prefs(c: Context) = c.getSharedPreferences("prayer", 0)

    fun id(i: Int) = -200 - i
    fun index(id: Int) = -200 - id
    fun isPrayer(id: Int) = index(id) in NAMES.indices
    fun on(c: Context, i: Int) = prefs(c).getBoolean("on$i", i != 1)
    fun defaultTone(c: Context) = "android.resource://${c.packageName}/${R.raw.prayer}"
    fun tone(c: Context, i: Int) = (prefs(c).getString("tone$i", "") ?: "").ifEmpty { defaultTone(c) }
    fun setTone(c: Context, i: Int, tone: String) = prefs(c).edit().putString("tone$i", tone).apply()

    fun alarm(c: Context, id: Int): Alarm {
        val i = index(id)
        val now = Calendar.getInstance()
        return Alarm(id, now.get(Calendar.HOUR_OF_DAY), now.get(Calendar.MINUTE), 0, true,
            "حان الآن وقت صلاة ${NAMES[i]}", tone(c, i), 3, 5, 0)
    }

    fun set(c: Context, i: Int, on: Boolean) {
        prefs(c).edit().putBoolean("on$i", on).apply()
        schedule(c, i)
    }

    // always schedules the next occurrence, so the alarm repeats every day
    fun schedule(c: Context, i: Int) {
        Store.cancel(c, id(i))
        if (!on(c, i)) return
        val day = Calendar.getInstance(TimeZone.getTimeZone("Africa/Cairo"))
        for (n in 0..2) {
            val at = prayerTimes(day)[i]
            if (at > System.currentTimeMillis() + 60000) {
                Store.schedule(c, id(i), at, 0)
                return
            }
            day.add(Calendar.DATE, 1)
        }
    }
}
