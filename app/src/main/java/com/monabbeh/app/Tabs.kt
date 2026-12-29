package com.monabbeh.app

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.location.*
import android.os.Bundle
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
    val names = listOf("المنبه", "الصلاة", "البوصلة", "المؤقت", "الإمساكية", "الهجري", "الصيام", "المصحف")
    val icons = listOf(R.drawable.t_alarm, R.drawable.t_pray, R.drawable.t_compass, R.drawable.t_timer,
        R.drawable.t_imsak, R.drawable.t_hijri, R.drawable.t_fast, R.drawable.t_quran)
    for (i in names.indices) {
        // each tab lights up in its own color
        val own = listOf(BLUE, 0xFF30A46C.toInt(), 0xFFF76B15.toInt(), 0xFFE5484D.toInt(), 0xFF8E4EC6.toInt(), 0xFFD69E00.toInt(),
            0xFF00A2C7.toInt(), 0xFFD6409F.toInt())[i]
        val color = if (i == tab) own else Color.GRAY
        val item = column().apply { gravity = Gravity.CENTER; setOnClickListener { pick(i) } }
        item.addView(ImageView(this).apply { setImageResource(icons[i]); setColorFilter(color) })
        item.addView(text(names[i], 11f, color).apply { gravity = Gravity.CENTER })
        if (i == tab) item.background = round(Color.argb(45, Color.red(own), Color.green(own), Color.blue(own)), 20)
        item.setPadding(0, dp(6), 0, dp(6))
        bar.addView(item, LinearLayout.LayoutParams(0, -2, 1f).apply { setMargins(dp(1), 0, dp(1), 0) })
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

class CompassView(context: Context) : View(context), SensorEventListener, LocationListener {
    private val sensors = context.getSystemService(SensorManager::class.java)
    private val magnetic = sensors.getDefaultSensor(Sensor.TYPE_MAGNETIC_FIELD) != null
    // without a magnetometer the gyroscope (if any) only tracks turning after the user aligns the dial
    private val sensor: Sensor? = sensors.getDefaultSensor(
        if (magnetic) Sensor.TYPE_ROTATION_VECTOR else Sensor.TYPE_GAME_ROTATION_VECTOR)
    private var yaw = 0f
    private var offset = 0f
    private var lastTouch = 0f
    private var dragged = 0f
    private val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER }
    private var heading: Float? = null
    private var weak = false
    // Tanta until the device reports its own position
    private var myLat = LAT
    private var myLon = LON
    private var located = false
    private var walking = false
    private var declination = 0f
    private var qibla = 0f
    private val locations = context.getSystemService(LocationManager::class.java)

    init { place(LAT, LON) }

    private fun place(latitude: Double, longitude: Double) {
        myLat = latitude
        myLon = longitude
        declination = GeomagneticField(latitude.toFloat(), longitude.toFloat(), 0f, System.currentTimeMillis()).declination
        val a = Math.toRadians(latitude)
        val b = Math.toRadians(21.4225)
        val diff = Math.toRadians(39.8262 - longitude)
        qibla = ((Math.toDegrees(atan2(sin(diff), cos(a) * tan(b) - sin(a) * cos(diff))) + 360) % 360).toFloat()
    }

    override fun onLocationChanged(location: Location) {
        located = true
        place(location.latitude, location.longitude)
        // GPS knows the direction only while moving: the top of the device must face forward
        walking = location.provider == LocationManager.GPS_PROVIDER && location.hasBearing() && location.speed > 0.8f
        if (!magnetic && walking) setHeading(location.bearing)
        invalidate()
    }
    @Deprecated("Deprecated in Java")
    override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) {}
    override fun onProviderEnabled(provider: String) {}
    override fun onProviderDisabled(provider: String) {}

    private fun gps(start: Boolean) {
        locations.removeUpdates(this)
        if (!start || context.checkSelfPermission("android.permission.ACCESS_FINE_LOCATION") != PackageManager.PERMISSION_GRANTED) return
        for (name in listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER)) {
            if (name in locations.allProviders) locations.requestLocationUpdates(name, 1000L, 0f, this)
        }
    }

    override fun onWindowVisibilityChanged(visibility: Int) {
        super.onWindowVisibilityChanged(visibility)
        gps(visibility == VISIBLE)
        sensors.unregisterListener(this)
        if (visibility == VISIBLE && sensor != null) sensors.registerListener(this, sensor, SensorManager.SENSOR_DELAY_UI)
    }
    override fun onDetachedFromWindow() { gps(false); sensors.unregisterListener(this); super.onDetachedFromWindow() }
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
        yaw = Math.toDegrees(values[0].toDouble()).toFloat()
        if (magnetic) heading = (yaw + declination + 360) % 360
        else if (heading != null) heading = (yaw + offset + 720) % 360
        invalidate()
    }

    // sun azimuth (degrees from north) and elevation over Tanta right now
    private fun sun(): Pair<Float, Float> {
        val d = System.currentTimeMillis() / 86400000.0 - 10957.5
        val g = Math.toRadians((357.529 + 0.98560028 * d) % 360)
        val q = (280.459 + 0.98564736 * d) % 360
        val l = Math.toRadians(q + 1.915 * sin(g) + 0.020 * sin(2 * g))
        val e = Math.toRadians(23.439 - 0.00000036 * d)
        val decl = asin(sin(e) * sin(l))
        val eqt = (q / 15 - Math.toDegrees(atan2(cos(e) * sin(l), cos(l))) / 15 + 36) % 24 - 12
        val hours = (System.currentTimeMillis() % 86400000L) / 3600000.0
        val angle = Math.toRadians((hours + myLon / 15 + eqt - 12) * 15)
        val lat = Math.toRadians(myLat)
        val azimuth = Math.toDegrees(atan2(sin(angle), cos(angle) * sin(lat) - tan(decl) * cos(lat))) + 180
        val height = Math.toDegrees(asin(sin(lat) * sin(decl) + cos(lat) * cos(decl) * cos(angle)))
        return ((azimuth + 360) % 360).toFloat() to height.toFloat()
    }

    private fun setHeading(value: Float) {
        heading = (value + 720) % 360
        offset = value - yaw
        invalidate()
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (magnetic) return false
        val a = Math.toDegrees(atan2(event.x - width / 2f, height / 2f - event.y).toDouble()).toFloat()
        val delta = ((a - lastTouch + 540) % 360) - 180
        lastTouch = a
        when (event.action) {
            MotionEvent.ACTION_DOWN -> dragged = 0f
            MotionEvent.ACTION_MOVE -> {
                dragged += abs(delta)
                if (dragged > 4) setHeading((heading ?: 0f) - delta)
            }
            MotionEvent.ACTION_UP -> {
                val (azimuth, height) = sun()
                if (dragged <= 4 && height > 0) setHeading(azimuth)
            }
        }
        return true
    }

    private fun kaaba(c: Canvas, x: Float, y: Float, s: Float) {
        fun face(color: Int, vararg v: Float) {
            val path = Path()
            path.moveTo(x + v[0] * s, y + v[1] * s)
            for (i in 2 until v.size step 2) path.lineTo(x + v[i] * s, y + v[i + 1] * s)
            path.close()
            p.color = color
            c.drawPath(path, p)
        }
        val gold = Color.rgb(212, 175, 55)
        face(Color.rgb(18, 18, 18), -1f, -.6f, .35f, -.6f, .35f, 1f, -1f, 1f)   // front
        face(Color.rgb(45, 45, 45), .35f, -.6f, 1f, -.95f, 1f, .65f, .35f, 1f)  // side
        face(Color.rgb(70, 70, 70), -1f, -.6f, -.35f, -.95f, 1f, -.95f, .35f, -.6f) // roof
        face(gold, -1f, -.3f, .35f, -.3f, .35f, -.08f, -1f, -.08f)              // kiswa band
        face(gold, .35f, -.3f, 1f, -.65f, 1f, -.43f, .35f, -.08f)
        face(gold, -.2f, .3f, .15f, .3f, .15f, .93f, -.2f, .93f)                // door
    }

    override fun onDraw(c: Canvas) {
        val cx = width / 2f
        val cy = height / 2f
        val r = min(cx, cy * .7f) * .75f
        val h = heading ?: 0f
        val off = ((qibla - h + 540) % 360) - 180
        val aligned = heading != null && abs(off) < 4
        val (sunAt, sunHeight) = sun()
        p.style = Paint.Style.FILL
        // raised body: drop shadow, metal bezel, dark band and sunken face
        p.color = Color.rgb(90, 92, 98)
        p.setShadowLayer(r * .16f, r * .04f, r * .1f, Color.argb(190, 0, 0, 0))
        c.drawCircle(cx, cy, r, p)
        p.clearShadowLayer()
        fun disc(radius: Float, from: Int, to: Int) {
            p.shader = LinearGradient(cx - radius * .7f, cy - radius * .7f, cx + radius * .7f, cy + radius * .7f, from, to, Shader.TileMode.CLAMP)
            c.drawCircle(cx, cy, radius, p)
            p.shader = null
        }
        disc(r, Color.rgb(235, 238, 244), Color.rgb(70, 72, 80))
        disc(r * .96f, Color.rgb(34, 36, 42), Color.rgb(62, 66, 76))
        disc(r * .77f, Color.rgb(150, 154, 164), Color.rgb(230, 232, 238))
        p.shader = RadialGradient(cx - r * .2f, cy - r * .25f, r, Color.rgb(56, 60, 70), Color.rgb(14, 15, 18), Shader.TileMode.CLAMP)
        c.drawCircle(cx, cy, r * .75f, p)
        p.shader = null
        c.save()
        c.rotate(-h, cx, cy)
        p.strokeWidth = r * .01f
        for (i in 0 until 72) {
            p.color = Color.GRAY
            c.drawLine(cx, cy - r * .73f, cx, cy - r * if (i % 18 == 0) .63f else .69f, p)
            c.rotate(5f, cx, cy)
        }
        // names on the band
        fun label(text: String, angle: Float, color: Int, size: Float) {
            p.color = color
            p.textSize = r * size
            p.isFakeBoldText = true
            c.save()
            c.rotate(angle, cx, cy)
            c.drawText(text, cx, cy - r * .825f, p)
            c.restore()
            p.isFakeBoldText = false
        }
        listOf("شمال", "شرق", "جنوب", "غرب").forEachIndexed { i, name ->
            label(name, i * 90f, if (i == 0) Color.rgb(255, 90, 60) else Color.WHITE, .12f)
        }
        label("القبلة", qibla, Color.rgb(255, 205, 40), .12f)
        c.rotate(qibla, cx, cy)
        p.color = if (aligned) Color.rgb(48, 200, 110) else YELLOW
        p.strokeWidth = r * .03f
        c.drawLine(cx, cy, cx, cy - r * .42f, p)
        c.save()
        c.rotate(h - qibla, cx, cy - r * .55f) // keep the Kaaba upright
        kaaba(c, cx, cy - r * .55f, r * .13f)
        c.restore()
        c.rotate(-qibla, cx, cy)
        if (!magnetic && sunHeight > 0) {
            c.rotate(sunAt, cx, cy)
            p.color = Color.rgb(255, 200, 0)
            c.drawCircle(cx, cy - r * 1.03f, r * .06f, p)
        }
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
            !magnetic && heading == null && sunHeight > 0 -> "وجّه أعلى الجهاز ناحية الشمس واضغط هنا"
            !magnetic && heading == null -> "لف القرص بصباعك لحد ما كلمة شمال تبقى ناحية الشمال"
            heading == null -> "جار قراءة البوصلة…"
            aligned -> "أنت في اتجاه القبلة"
            off > 0 -> "لف يمين ${ar(off.roundToInt())}°"
            else -> "لف شمال ${ar((-off).roundToInt())}°"
        }
        c.drawText(message, cx, cy + r * 1.22f, p)
        p.textSize = r * .075f
        c.drawText("القبلة من ${if (located) "موقعك" else "طنطا"}: ${ar(qibla.roundToInt())}° من الشمال", cx, cy + r * 1.38f, p)
        if (!magnetic) {
            c.drawText(if (sensor == null) "لو لفيت الجهاز، اضبط الاتجاه تاني" else "بدون حساس بوصلة: اضبط مرة ولف الجهاز",
                cx, cy + r * 1.52f, p)
            c.drawText(if (walking) "الاتجاه من الـ GPS" else "امشي كام خطوة وأعلى الجهاز لقدام عشان الـ GPS يظبط", cx, cy + r * 1.8f, p)
            c.drawText("الظل بيبقى عكس الشمس. ما تبصش للشمس مباشرة", cx, cy + r * 1.66f, p)
        }
        if (magnetic && weak) c.drawText("حرك الجهاز على شكل رقم ٨ للمعايرة", cx, cy + r * 1.52f, p)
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
