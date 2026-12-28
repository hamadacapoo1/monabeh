package com.monabbeh.app

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.media.RingtoneManager
import android.net.Uri
import android.graphics.*
import android.hardware.*
import android.view.*
import android.widget.*
import java.util.Calendar
import java.util.TimeZone
import kotlin.math.*

private const val LAT = 30.7865
private const val LON = 31.0004
const val TIMER_ID = -100
private val YELLOW = Color.rgb(230, 170, 0)

fun Activity.withTabs(content: View, tab: Int, pick: (Int) -> Unit): View {
    val root = column()
    root.addView(content, LinearLayout.LayoutParams(-1, 0, 1f))
    val bar = LinearLayout(this).apply { setPadding(0, dp(8), 0, dp(8)) }
    val names = listOf("المنبه", "مواقيت الصلاة", "البوصلة", "المؤقت", "الإمساكية", "الهجري")
    val icons = listOf(R.drawable.t_alarm, R.drawable.t_pray, R.drawable.t_compass, R.drawable.t_timer,
        R.drawable.t_imsak, R.drawable.t_hijri)
    for (i in names.indices) {
        // each tab lights up in its own color
        val own = listOf(BLUE, 0xFF30A46C.toInt(), 0xFFF76B15.toInt(), 0xFFE5484D.toInt(), 0xFF8E4EC6.toInt(), 0xFFD69E00.toInt())[i]
        val color = if (i == tab) own else Color.GRAY
        val item = column().apply { gravity = Gravity.CENTER; setOnClickListener { pick(i) } }
        item.addView(ImageView(this).apply { setImageResource(icons[i]); setColorFilter(color) })
        item.addView(text(names[i], 11f, color).apply { gravity = Gravity.CENTER })
        if (i == tab) item.background = round(Color.argb(45, Color.red(own), Color.green(own), Color.blue(own)), 20)
        item.setPadding(0, dp(6), 0, dp(6))
        bar.addView(item, LinearLayout.LayoutParams(0, -2, 1f).apply { setMargins(dp(3), 0, dp(3), 0) })
    }
    root.addView(bar)
    return root
}

// Egyptian General Authority of Survey method (Fajr 19.5°, Isha 17.5°); returns epoch millis
fun prayerTimes(day: Calendar): List<Long> {
    val utc = Calendar.getInstance(TimeZone.getTimeZone("UTC"))
    utc.clear()
    utc.set(day.get(Calendar.YEAR), day.get(Calendar.MONTH), day.get(Calendar.DAY_OF_MONTH))
    val midnight = utc.timeInMillis
    val d = (midnight / 86400000L - 10957) - LON / 360
    val g = Math.toRadians((357.529 + 0.98560028 * d) % 360)
    val q = (280.459 + 0.98564736 * d) % 360
    val l = Math.toRadians(q + 1.915 * sin(g) + 0.020 * sin(2 * g))
    val e = Math.toRadians(23.439 - 0.00000036 * d)
    val ra = Math.toDegrees(atan2(cos(e) * sin(l), cos(l))) / 15
    val eqt = (q / 15 - ra + 36) % 24 - 12
    val decl = asin(sin(e) * sin(l))
    val lat = Math.toRadians(LAT)
    val noon = 12 - LON / 15 - eqt
    fun span(a: Double) = Math.toDegrees(acos((-sin(a) - sin(lat) * sin(decl)) / (cos(lat) * cos(decl)))) / 15
    fun angle(x: Double) = Math.toRadians(x)
    val asr = -atan(1 / (1 + tan(abs(lat - decl))))
    return listOf(noon - span(angle(19.5)), noon - span(angle(0.833)), noon, noon + span(asr),
        noon + span(angle(0.833)), noon + span(angle(17.5))).map { midnight + (it * 60).roundToLong() * 60000 }
}

fun clockText(at: Long): String {
    val c = Calendar.getInstance(TimeZone.getTimeZone("Africa/Cairo"))
    c.timeInMillis = at
    return timeText(c.get(Calendar.HOUR_OF_DAY), c.get(Calendar.MINUTE))
}

fun duration(ms: Long): String {
    val s = (ms + 999) / 1000
    return "${ar((s / 3600).toInt(), 2)}:${ar((s / 60 % 60).toInt(), 2)}:${ar((s % 60).toInt(), 2)}"
}

fun View.everySecond(block: () -> Unit) {
    val tick = object : Runnable {
        override fun run() { block(); postDelayed(this, 1000) }
    }
    addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
        override fun onViewAttachedToWindow(v: View) { post(tick) }
        override fun onViewDetachedFromWindow(v: View) { removeCallbacks(tick) }
    })
}

fun Activity.prayerPage(): View {
    val col = column().apply { clipToPadding = false }
    col.addView(text("مواقيت الصلاة - طنطا", 26f).apply { setPadding(dp(24), dp(18), dp(24), dp(10)) })
    val next = text("", 18f, YELLOW).apply { gravity = Gravity.CENTER; setPadding(0, dp(8), 0, dp(12)) }
    col.addView(next)
    val names = listOf("الفجر", "الشروق", "الظهر", "العصر", "المغرب", "العشاء")
    val rows = names.map { name ->
        val row = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL; setPadding(dp(20), dp(14), dp(20), dp(14)) }
        val time = text("", 22f)
        row.addView(text(name, 20f), LinearLayout.LayoutParams(0, -2, 1f))
        row.addView(time)
        val i = names.indexOf(name)
        val sound = text("♪", 26f, BLUE).apply {
            gravity = Gravity.CENTER; contentDescription = "صوت منبه $name"
            setOnClickListener { pickPrayerTone(i) }
        }
        val toggle = Switch(this).apply {
            style(this); isChecked = Prayers.on(context, i)
            setOnCheckedChangeListener { _, v -> Prayers.set(context, i, v) }
        }
        // sunrise is not a prayer: keep the space so the columns line up
        if (i == 1) { sound.visibility = View.INVISIBLE; toggle.visibility = View.INVISIBLE }
        row.addView(sound, LinearLayout.LayoutParams(dp(56), dp(40)).apply { marginStart = dp(12) })
        row.addView(toggle)
        col.addView(row, cardParams())
        row to time
    }
    var shown = -1L
    col.everySecond {
        val now = System.currentTimeMillis()
        val today = Calendar.getInstance(TimeZone.getTimeZone("Africa/Cairo"))
        var list = prayerTimes(today)
        var index = list.indices.firstOrNull { it != 1 && list[it] > now } ?: -1
        if (index < 0) {
            today.add(Calendar.DATE, 1)
            list = prayerTimes(today)
            index = 0
        }
        next.text = "${names[index]} بعد ${duration(list[index] - now)}"
        if (shown != list[index]) {
            shown = list[index]
            rows.forEachIndexed { i, (row, time) ->
                time.text = clockText(list[i])
                raise(row, tint = if (i == index) BLUE else 0)
            }
        }
    }
    return ScrollView(this).apply { addView(col) }
}

class CompassView(context: Context) : View(context), SensorEventListener {
    private val sensors = context.getSystemService(SensorManager::class.java)
    private val sensor: Sensor? = sensors.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
    private val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER }
    private var heading: Float? = null
    private var weak = false
    private val declination = GeomagneticField(LAT.toFloat(), LON.toFloat(), 0f, System.currentTimeMillis()).declination
    private val qibla: Float

    init {
        val a = Math.toRadians(LAT)
        val b = Math.toRadians(21.4225)
        val diff = Math.toRadians(39.8262 - LON)
        qibla = ((Math.toDegrees(atan2(sin(diff), cos(a) * tan(b) - sin(a) * cos(diff))) + 360) % 360).toFloat()
    }

    override fun onWindowVisibilityChanged(visibility: Int) {
        super.onWindowVisibilityChanged(visibility)
        sensors.unregisterListener(this)
        if (visibility == VISIBLE && sensor != null) sensors.registerListener(this, sensor, SensorManager.SENSOR_DELAY_UI)
    }
    override fun onDetachedFromWindow() { sensors.unregisterListener(this); super.onDetachedFromWindow() }
    override fun onAccuracyChanged(s: Sensor?, accuracy: Int) { weak = accuracy <= SensorManager.SENSOR_STATUS_ACCURACY_LOW }

    override fun onSensorChanged(event: SensorEvent) {
        val m = FloatArray(9)
        val out = FloatArray(9)
        SensorManager.getRotationMatrixFromVector(m, event.values)
        val (x, y) = when (display?.rotation) {
            Surface.ROTATION_90 -> SensorManager.AXIS_Y to SensorManager.AXIS_MINUS_X
            Surface.ROTATION_180 -> SensorManager.AXIS_MINUS_X to SensorManager.AXIS_MINUS_Y
            Surface.ROTATION_270 -> SensorManager.AXIS_MINUS_Y to SensorManager.AXIS_X
            else -> SensorManager.AXIS_X to SensorManager.AXIS_Y
        }
        SensorManager.remapCoordinateSystem(m, x, y, out)
        val values = SensorManager.getOrientation(out, FloatArray(3))
        heading = (Math.toDegrees(values[0].toDouble()).toFloat() + declination + 360) % 360
        invalidate()
    }

    override fun onDraw(c: Canvas) {
        val cx = width / 2f
        val cy = height / 2f
        val r = min(cx, cy * .7f) * .85f
        val h = heading ?: 0f
        val off = ((qibla - h + 540) % 360) - 180
        val aligned = heading != null && abs(off) < 4
        p.style = Paint.Style.FILL
        p.color = Color.rgb(30, 31, 34)
        p.setShadowLayer(r * .12f, 0f, r * .05f, Color.argb(150, 0, 0, 0))
        c.drawCircle(cx, cy, r, p)
        p.clearShadowLayer()
        c.save()
        c.rotate(-h, cx, cy)
        p.strokeWidth = r * .012f
        for (i in 0 until 72) {
            p.color = Color.GRAY
            c.drawLine(cx, cy - r * .95f, cx, cy - r * if (i % 18 == 0) .84f else .9f, p)
            c.rotate(5f, cx, cy)
        }
        p.textSize = r * .12f
        listOf("ش", "ق", "ج", "غ").forEachIndexed { i, s ->
            p.color = if (i == 0) Color.rgb(240, 70, 20) else Color.WHITE
            c.save(); c.rotate(i * 90f, cx, cy); c.drawText(s, cx, cy - r * .68f, p); c.restore()
        }
        c.rotate(qibla, cx, cy)
        p.color = if (aligned) Color.rgb(48, 200, 110) else YELLOW
        p.strokeWidth = r * .03f
        c.drawLine(cx, cy, cx, cy - r * .5f, p)
        // Kaaba marker
        c.drawRect(cx - r * .08f, cy - r * .66f, cx + r * .08f, cy - r * .5f, p)
        p.color = Color.BLACK
        c.drawRect(cx - r * .065f, cy - r * .645f, cx + r * .065f, cy - r * .515f, p)
        c.restore()
        // fixed pointer: top of the device
        p.color = BLUE
        val tip = Path().apply {
            moveTo(cx, cy - r * 1.02f); lineTo(cx - r * .07f, cy - r * 1.16f); lineTo(cx + r * .07f, cy - r * 1.16f); close()
        }
        c.drawPath(tip, p)
        c.drawCircle(cx, cy, r * .04f, p)
        p.color = if (aligned) Color.rgb(48, 180, 100) else context.fg
        p.textSize = r * .1f
        val message = when {
            sensor == null -> "الجهاز لا يحتوي على حساس بوصلة"
            heading == null -> "جار قراءة البوصلة…"
            aligned -> "أنت في اتجاه القبلة"
            off > 0 -> "لف يمين ${ar(off.roundToInt())}°"
            else -> "لف شمال ${ar((-off).roundToInt())}°"
        }
        c.drawText(message, cx, cy + r * 1.22f, p)
        p.textSize = r * .075f
        c.drawText("القبلة من طنطا: ${ar(qibla.roundToInt())}° من الشمال", cx, cy + r * 1.38f, p)
        if (weak) c.drawText("حرك الجهاز على شكل رقم ٨ للمعايرة", cx, cy + r * 1.52f, p)
    }
}

fun Activity.timerPage(): View {
    val prefs = getSharedPreferences("timer", 0)
    val page = column().apply { gravity = Gravity.CENTER }
    val face = text("", 56f).apply { gravity = Gravity.CENTER; textDirection = View.TEXT_DIRECTION_LTR }
    val wheels = LinearLayout(this).apply { gravity = Gravity.CENTER; layoutDirection = View.LAYOUT_DIRECTION_LTR }
    val pickers = listOf(23, 59, 59).map { limit ->
        NumberPicker(this).apply {
            minValue = 0; maxValue = limit; displayedValues = Array(limit + 1) { ar(it, 2) }
            descendantFocusability = ViewGroup.FOCUS_BLOCK_DESCENDANTS
            wheels.addView(this, LinearLayout.LayoutParams(dp(90), -2))
        }
    }
    pickers[1].value = 5
    val labels = text("ساعة : دقيقة : ثانية", 14f, Color.GRAY).apply { gravity = Gravity.CENTER }
    val start = text("", 20f, Color.WHITE).apply { gravity = Gravity.CENTER; background = round(BLUE, 32) }
    val reset = text("إلغاء", 20f).apply { gravity = Gravity.CENTER; raise(this, 32) }
    fun end() = prefs.getLong("end", 0)
    fun left() = prefs.getLong("left", 0)
    fun render() {
        val now = System.currentTimeMillis()
        if (end() in 1..now) prefs.edit().clear().apply()
        val running = end() > now
        val idle = !running && left() == 0L
        wheels.visibility = if (idle) View.VISIBLE else View.GONE
        labels.visibility = wheels.visibility
        face.visibility = if (idle) View.GONE else View.VISIBLE
        reset.visibility = face.visibility
        face.text = duration(if (running) end() - now else left())
        start.text = if (running) "إيقاف مؤقت" else if (idle) "بدء" else "استمرار"
    }
    start.setOnClickListener {
        val now = System.currentTimeMillis()
        if (end() > now) {
            Store.cancel(this, TIMER_ID)
            prefs.edit().clear().putLong("left", end() - now).apply()
        } else {
            var ms = left()
            if (ms == 0L) ms = (pickers[0].value * 3600 + pickers[1].value * 60 + pickers[2].value) * 1000L
            if (ms > 0) {
                prefs.edit().clear().putLong("end", now + ms).apply()
                Store.schedule(this, TIMER_ID, now + ms, 0)
            }
        }
        render()
    }
    reset.setOnClickListener { Store.cancel(this, TIMER_ID); prefs.edit().clear().apply(); render() }
    page.addView(face)
    page.addView(wheels)
    page.addView(labels)
    listOf(start, reset).forEach {
        page.addView(it, LinearLayout.LayoutParams(dp(220), dp(60)).apply { topMargin = dp(24); gravity = Gravity.CENTER_HORIZONTAL })
    }
    render()
    page.everySecond { render() }
    return page
}

fun Activity.pickPrayerTone(i: Int) {
    val pick = Intent(RingtoneManager.ACTION_RINGTONE_PICKER)
        .putExtra(RingtoneManager.EXTRA_RINGTONE_TYPE, RingtoneManager.TYPE_ALL)
        .putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_SILENT, false)
        .putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_DEFAULT, true)
        .putExtra(RingtoneManager.EXTRA_RINGTONE_DEFAULT_URI, Uri.parse(Prayers.defaultTone(this)))
    val old = Prayers.tone(this, i)
    if (old.isNotEmpty()) pick.putExtra(RingtoneManager.EXTRA_RINGTONE_EXISTING_URI, Uri.parse(old))
    startActivityForResult(pick, 300 + i)
}
