package com.monabbeh.app

import android.app.Activity
import android.content.Context
import android.graphics.Color
import android.icu.util.IslamicCalendar
import android.view.*
import android.widget.*
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.TimeZone

private val CAIRO: TimeZone get() = TimeZone.getTimeZone("Africa/Cairo")
private val MONTHS = listOf("محرم", "صفر", "ربيع الأول", "ربيع الآخر", "جمادى الأولى", "جمادى الآخرة",
    "رجب", "شعبان", "رمضان", "شوال", "ذو القعدة", "ذو الحجة")
private val GOLD = Color.rgb(214, 158, 0)

private class Hijri(val year: Int, val month: Int, val day: Int)

// offset lets the user match the official moon sighting
private fun Context.offset() = getSharedPreferences("hijri", 0).getInt("offset", 0)

private fun Context.hijri(date: Calendar): Hijri {
    val h = IslamicCalendar(android.icu.util.TimeZone.getTimeZone("Africa/Cairo"))
    h.calculationType = IslamicCalendar.CalculationType.ISLAMIC_UMALQURA
    h.timeInMillis = date.timeInMillis + offset() * 86400000L
    return Hijri(h.get(android.icu.util.Calendar.YEAR), h.get(android.icu.util.Calendar.MONTH),
        h.get(android.icu.util.Calendar.DAY_OF_MONTH))
}

private fun today() = Calendar.getInstance(CAIRO).apply { set(Calendar.HOUR_OF_DAY, 12) }
private fun Calendar.plus(days: Int) = (clone() as Calendar).apply { add(Calendar.DATE, days) }
private fun format(c: Calendar, pattern: String) =
    SimpleDateFormat(pattern, AR).apply { timeZone = CAIRO }.format(Date(c.timeInMillis))

// first day of the current Ramadan, or of the next one
private fun Context.ramadanStart(): Calendar {
    var d = today()
    val now = hijri(d)
    if (now.month == 8) return d.plus(1 - now.day)
    for (i in 1..400) {
        d = d.plus(1)
        if (hijri(d).month == 8) return d
    }
    return d
}

private fun Activity.heading(t: String) = text(t, 26f).apply { setPadding(dp(24), dp(18), dp(24), dp(10)) }
private fun Activity.center(t: String, size: Float, color: Int = fg) =
    text(t, size, color).apply { gravity = Gravity.CENTER; setPadding(dp(12), dp(8), dp(12), dp(8)) }

fun Activity.imsakiyaPage(): View {
    val start = ramadanStart()
    val year = hijri(start).year
    val col = column().apply { clipToPadding = false }
    col.addView(heading("إمساكية رمضان ${ar(year)} - طنطا"))
    col.addView(center("الإمساك مع أذان الفجر. البداية والنهاية حسب رؤية الهلال.", 13f, Color.GRAY))
    fun row(cells: List<String>, color: Int, tint: Int = 0) {
        val line = LinearLayout(this).apply { setPadding(dp(8), dp(12), dp(8), dp(12)); raise(this, 16, tint) }
        cells.forEachIndexed { i, s ->
            // Fajr (column 2) and Maghrib (column 5) mark the start and end of the fast
            val mark = when (i) { 2 -> Color.rgb(0, 145, 190); 5 -> Color.rgb(222, 95, 20); else -> 0 }
            val cell = text(s, if (mark != 0) 15f else 13f, if (mark != 0) Color.WHITE else color)
            cell.gravity = Gravity.CENTER
            if (mark != 0) {
                cell.background = round(mark, 10)
                cell.setTypeface(null, android.graphics.Typeface.BOLD)
                cell.setPadding(0, dp(3), 0, dp(3))
            }
            line.addView(cell, LinearLayout.LayoutParams(0, -2, if (i == 1) 1.6f else 1f).apply { setMargins(dp(2), 0, dp(2), 0) })
        }
        col.addView(line, LinearLayout.LayoutParams(-1, -2).apply { setMargins(dp(10), dp(4), dp(10), dp(4)) })
    }
    row(listOf("رمضان", "التاريخ", "الفجر", "الظهر", "العصر", "المغرب", "العشاء"), GOLD)
    val now = today()
    var day = start
    var n = 1
    while (n <= 30 && hijri(day).month == 8) {
        val times = prayerTimes(day).map { clockText(it).substringBefore(' ') }
        val isToday = day.get(Calendar.DAY_OF_YEAR) == now.get(Calendar.DAY_OF_YEAR) && day.get(Calendar.YEAR) == now.get(Calendar.YEAR)
        row(listOf(ar(n), format(day, "EEEE d/M"), times[0], times[2], times[3], times[4], times[5]),
            fg, if (isToday) BLUE else 0)
        day = day.plus(1)
        n++
    }
    return ScrollView(this).apply { addView(col) }
}

fun Activity.hijriPage(refresh: () -> Unit): View {
    val col = column().apply { clipToPadding = false }
    col.addView(heading("التاريخ الهجري"))
    val now = today()
    val h = hijri(now)
    col.addView(center(ar(h.day), 72f, GOLD))
    col.addView(center("${MONTHS[h.month]} ${ar(h.year)} هـ", 30f))
    col.addView(center(format(now, "EEEE d MMMM yyyy"), 18f, Color.GRAY))
    col.addView(countdown(), cardParams())
    col.addView(ward(), cardParams())
    col.addView(center("لو التاريخ مختلف عن رؤية دار الإفتاء، عدله من هنا:", 14f, Color.GRAY).apply { setPadding(0, dp(32), 0, dp(8)) })
    val buttons = LinearLayout(this).apply { gravity = Gravity.CENTER }
    for ((label, step) in listOf("يوم -" to -1, "يوم +" to 1)) {
        val b = center(label, 17f).apply {
            raise(this, 24)
            setOnClickListener {
                getSharedPreferences("hijri", 0).edit().putInt("offset", (offset() + step).coerceIn(-2, 2)).apply()
                refresh()
            }
        }
        buttons.addView(b, LinearLayout.LayoutParams(dp(110), -2).apply { setMargins(dp(8), 0, dp(8), 0) })
    }
    col.addView(buttons)
    return ScrollView(this).apply { addView(col) }
}

private fun Activity.countdown(): View {
    val col = column()
    val head = center("", 26f, GOLD)
    val big = center("", 56f)
    val unit = center("", 24f)
    val clock = center("", 36f).apply { textDirection = View.TEXT_DIRECTION_LTR }
    val date = center("", 16f, Color.GRAY)
    listOf(head, big, unit, clock, date).forEach { col.addView(it) }
    col.everySecond {
        val now = today()
        val h = hijri(now)
        val inRamadan = h.month == 8
        val start = ramadanStart().apply {
            set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
        }
        val left = (start.timeInMillis - System.currentTimeMillis()).coerceAtLeast(0)
        head.text = if (inRamadan) "رمضان كريم 🌙" else "باقي على ١ رمضان"
        big.text = ar(if (inRamadan) h.day else (left / 86400000).toInt())
        unit.text = if (inRamadan) "رمضان" else "يوم"
        clock.text = if (inRamadan) "" else duration(left % 86400000)
        date.text = "أول رمضان: ${format(start, "EEEE d MMMM yyyy")} (تقديري)"
    }
    return col
}

// surah and ayah where each juz starts
private val JUZ = ("الفاتحة 1,البقرة 142,البقرة 253,آل عمران 93,النساء 24,النساء 148,المائدة 82,الأنعام 111,الأعراف 88,الأنفال 41," +
    "التوبة 93,هود 6,يوسف 53,الحجر 1,الإسراء 1,الكهف 75,الأنبياء 1,المؤمنون 1,الفرقان 21,النمل 56," +
    "العنكبوت 46,الأحزاب 31,يس 28,الزمر 32,فصلت 47,الأحقاف 1,الذاريات 31,المجادلة 1,الملك 1,النبأ 1").split(",")
private val TASKS = listOf("أذكار الصباح", "أذكار المساء", "صلاة التراويح", "قيام الليل", "صدقة اليوم")

private fun juzStart(i: Int) = JUZ[i].substringBeforeLast(' ') + " (آية " + ar(JUZ[i].substringAfterLast(' ').toInt()) + ")"

private fun Activity.ward(): View {
    val prefs = getSharedPreferences("ward", 0)
    val box = column().apply { raise(this); setPadding(dp(16), dp(14), dp(16), dp(14)) }
    val h = hijri(today())
    val year = hijri(ramadanStart()).year
    var day = if (h.month == 8) h.day else 1
    fun render() {
        box.removeAllViews()
        box.addView(center("الورد اليومي - رمضان", 22f, GOLD))
        val nav = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
        fun arrow(t: String, step: Int) = center(t, 30f, BLUE).apply {
            setOnClickListener { day = (day - 1 + step + 30) % 30 + 1; render() }
        }
        nav.addView(arrow("›", -1))
        nav.addView(center("يوم ${ar(day)} رمضان", 18f), LinearLayout.LayoutParams(0, -2, 1f))
        nav.addView(arrow("‹", 1))
        box.addView(nav)
        val end = if (day < 30) "إلى ما قبل ${juzStart(day)}" else "إلى آخر سورة الناس"
        val items = listOf("قراءة الجزء ${ar(day)}: من ${juzStart(day - 1)} $end") + TASKS
        items.forEachIndexed { i, name ->
            val key = "$year-$day-$i"
            box.addView(CheckBox(this).apply {
                text = name; textSize = 16f; setTextColor(fg)
                setPadding(dp(8), dp(10), dp(8), dp(10))
                isChecked = prefs.getBoolean(key, false)
                setOnCheckedChangeListener { _, v -> prefs.edit().putBoolean(key, v).apply() }
            })
        }
    }
    render()
    return box
}
