package com.monabbeh.app

import android.app.*
import android.content.*
import org.json.*
import java.util.*

val AR = Locale("ar", "EG")
fun ar(n: Int, pad: Int = 1) = String.format(AR, "%0${pad}d", n)
fun timeText(h: Int, m: Int) = "${ar(if (h % 12 == 0) 12 else h % 12)}:${ar(m, 2)} ${if (h < 12) "ص" else "م"}"
val DAY_NAMES = arrayOf("السبت", "الأحد", "الإثنين", "الثلاثاء", "الأربعاء", "الخميس", "الجمعة")
val DAY_IDS = intArrayOf(7, 1, 2, 3, 4, 5, 6)
fun daysText(d: Int) = when (d) {
    0 -> "مرة واحدة"
    254 -> "كل يوم"
    else -> DAY_NAMES.filterIndexed { i, _ -> d and (1 shl DAY_IDS[i]) != 0 }.joinToString("، ")
}

// ring == 0 means 30 seconds, otherwise minutes
fun ringMs(r: Int) = if (r == 0) 30000L else r * 60000L
fun ringText(r: Int) = when (r) {
    0 -> "${ar(30)} ثانية"
    1 -> "دقيقة واحدة"
    2 -> "دقيقتين"
    in 3..10 -> "${ar(r)} دقائق"
    else -> "${ar(r)} دقيقة"
}

data class Alarm(var id: Int, var h: Int = 7, var m: Int = 0, var days: Int = 254, var on: Boolean = true,
    var label: String = "المنبه", var tone: String = "", var ring: Int = 5, var snooze: Int = 10, var count: Int = 3, var color: Int = 0) {
    fun json() = JSONObject().put("id", id).put("h", h).put("m", m).put("days", days).put("on", on)
        .put("label", label).put("tone", tone).put("ring", ring).put("snooze", snooze).put("count", count).put("color", color)

    fun next(): Long {
        for (i in 0..7) {
            val c = Calendar.getInstance()
            c.add(Calendar.DATE, i)
            c.set(Calendar.HOUR_OF_DAY, h); c.set(Calendar.MINUTE, m)
            c.set(Calendar.SECOND, 0); c.set(Calendar.MILLISECOND, 0)
            if (c.timeInMillis > System.currentTimeMillis() && (days == 0 || days and (1 shl c.get(Calendar.DAY_OF_WEEK)) != 0))
                return c.timeInMillis
        }
        return 0
    }
}

object Store {
    private fun p(c: Context) = c.getSharedPreferences("alarms", 0)
    fun all(c: Context): MutableList<Alarm> {
        val a = JSONArray(p(c).getString("list", "[]"))
        return MutableList(a.length()) {
            val o = a.getJSONObject(it)
            Alarm(o.getInt("id"), o.getInt("h"), o.getInt("m"), o.getInt("days"), o.getBoolean("on"),
                o.getString("label"), o.getString("tone"), o.getInt("ring"), o.getInt("snooze"), o.getInt("count"), o.optInt("color"))
        }
    }
    fun get(c: Context, id: Int): Alarm? {
        if (Prayers.isPrayer(id)) return Prayers.alarm(c, id)
        if (id != TIMER_ID) return all(c).find { it.id == id }
        val now = Calendar.getInstance()
        return Alarm(id, now.get(Calendar.HOUR_OF_DAY), now.get(Calendar.MINUTE), 0, true, "انتهى المؤقت", "", 1, 5, 0)
    }
    private fun write(c: Context, l: List<Alarm>) = p(c).edit().putString("list", JSONArray(l.map { it.json() }).toString()).apply()
    fun save(c: Context, a: Alarm) {
        write(c, all(c).filter { it.id != a.id } + a)
        cancel(c, a.id)
        if (a.on) schedule(c, a.id, a.next(), 0)
    }
    fun delete(c: Context, id: Int) { cancel(c, id); write(c, all(c).filter { it.id != id }) }

    private fun pending(c: Context, id: Int, used: Int, snoozed: Boolean) = PendingIntent.getBroadcast(
        c, if (snoozed) id + 1000000 else id,
        Intent(c, AlarmReceiver::class.java).putExtra("id", id).putExtra("used", used),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)

    fun schedule(c: Context, id: Int, at: Long, used: Int) {
        val show = PendingIntent.getActivity(c, 0, Intent(c, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        c.getSystemService(AlarmManager::class.java)
            .setAlarmClock(AlarmManager.AlarmClockInfo(at, show), pending(c, id, used, used > 0))
    }
    fun cancel(c: Context, id: Int) {
        val m = c.getSystemService(AlarmManager::class.java)
        m.cancel(pending(c, id, 0, false)); m.cancel(pending(c, id, 0, true))
    }
}
