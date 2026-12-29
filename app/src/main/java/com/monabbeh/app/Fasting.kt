package com.monabbeh.app

import android.app.Activity
import android.graphics.Color
import android.view.*
import android.widget.*
import java.util.Calendar
import java.util.TimeZone

fun Activity.fastingPage(): View {
    val col = column().apply { clipToPadding = false }
    col.addView(text("الصيام - طنطا", 26f).apply { setPadding(dp(24), dp(18), dp(24), dp(10)) })
    fun card(tint: Int): Pair<TextView, TextView> {
        val box = column().apply { raise(this, 28, tint); setPadding(dp(16), dp(18), dp(16), dp(18)) }
        val title = text("", 18f).apply { gravity = Gravity.CENTER }
        val time = text("", 44f).apply { gravity = Gravity.CENTER; textDirection = View.TEXT_DIRECTION_LTR }
        box.addView(title)
        box.addView(time)
        col.addView(box, cardParams())
        return title to time
    }
    val iftar = card(Color.rgb(222, 95, 20))
    val suhoor = card(Color.rgb(0, 145, 190))
    val fast = card(0)
    val bar = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply { max = 1000 }
    col.addView(bar, cardParams())
    col.everySecond {
        val now = System.currentTimeMillis()
        val day = Calendar.getInstance(TimeZone.getTimeZone("Africa/Cairo"))
        val today = prayerTimes(day)
        day.add(Calendar.DATE, 1)
        val tomorrow = prayerTimes(day)
        val fajr = if (now < today[0]) today[0] else tomorrow[0]
        val maghrib = if (now < today[4]) today[4] else tomorrow[4]
        val fasting = now >= today[0] && now < today[4]
        iftar.first.text = "فاضل على الفطار (${clockText(maghrib)})"
        iftar.second.text = duration(maghrib - now)
        suhoor.first.text = "فاضل على نهاية السحور (${clockText(fajr)})"
        suhoor.second.text = duration(fajr - now)
        fast.first.text = if (fasting) "عدى من الصيام" else "الصيام يبدأ بعد"
        fast.second.text = duration(if (fasting) now - today[0] else fajr - now)
        bar.visibility = if (fasting) View.VISIBLE else View.INVISIBLE
        if (fasting) bar.progress = ((now - today[0]) * 1000 / (today[4] - today[0])).toInt()
    }
    return ScrollView(this).apply { addView(col) }
}
