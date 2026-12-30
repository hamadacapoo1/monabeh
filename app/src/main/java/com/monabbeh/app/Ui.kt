package com.monabbeh.app

import android.app.Activity
import android.content.Context
import android.content.res.Configuration
import android.graphics.*
import android.graphics.drawable.GradientDrawable
import android.view.*
import android.widget.*
import java.util.Calendar
import kotlin.math.*

val Context.dark get() = resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES
val Context.bg get() = if (dark) Color.rgb(27, 28, 31) else Color.rgb(238, 240, 244)
val Context.card get() = if (dark) Color.rgb(32, 33, 36) else Color.WHITE
val Context.fg get() = if (dark) Color.WHITE else Color.rgb(20, 20, 20)
val BLUE = Color.rgb(47, 123, 246)
fun Context.dp(v: Int) = (v * resources.displayMetrics.density).toInt()
fun Context.column() = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
fun Context.text(t: String, size: Float, color: Int = fg) = TextView(this).apply {
    text = t; textSize = size; setTextColor(color)
}
fun Context.round(color: Int, r: Int = 24) = GradientDrawable().apply { setColor(color); cornerRadius = dp(r).toFloat() }
fun Context.cardParams() = LinearLayout.LayoutParams(-1, -2).apply {
    val side = maxOf(dp(20), (resources.displayMetrics.widthPixels - dp(560)) / 2)
    setMargins(side, dp(8), side, dp(8))
}
val CARD_COLORS = intArrayOf(0, 0xFFE5484D.toInt(), 0xFFF76B15.toInt(), 0xFFE2A400.toInt(), 0xFF30A46C.toInt(),
    0xFF00A2C7.toInt(), 0xFF3E63DD.toInt(), 0xFF8E4EC6.toInt(), 0xFFD6409F.toInt())

fun mix(base: Int, top: Int, part: Float): Int {
    fun m(a: Int, b: Int) = (a + (b - a) * part).toInt()
    return Color.rgb(m(Color.red(base), Color.red(top)), m(Color.green(base), Color.green(top)), m(Color.blue(base), Color.blue(top)))
}

fun Context.raise(v: View, r: Int = 26, tint: Int = 0) {
    val colors = if (dark) intArrayOf(Color.rgb(46, 48, 53), Color.rgb(32, 33, 37))
        else intArrayOf(Color.WHITE, Color.rgb(246, 247, 250))
    if (tint != 0) for (i in colors.indices) colors[i] = mix(colors[i], tint, if (dark) .5f else .32f)
    v.background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, colors).apply {
        cornerRadius = dp(r).toFloat()
        setStroke(dp(1), if (dark) Color.argb(28, 255, 255, 255) else Color.WHITE)
    }
    v.elevation = dp(8).toFloat()
}
fun Context.style(s: Switch) {
    val on = intArrayOf(android.R.attr.state_checked)
    s.trackDrawable = android.graphics.drawable.StateListDrawable().apply {
        addState(on, round(BLUE, 16).apply { setSize(dp(52), dp(28)) })
        addState(intArrayOf(), round(Color.GRAY, 16).apply { setSize(dp(52), dp(28)) })
    }
    s.thumbDrawable = android.graphics.drawable.InsetDrawable(GradientDrawable().apply {
        shape = GradientDrawable.OVAL; setColor(Color.WHITE); setSize(dp(22), dp(22))
    }, dp(3))
    s.switchMinWidth = dp(52)
}
fun Activity.setup(v: View) {
    window.decorView.layoutDirection = View.LAYOUT_DIRECTION_RTL
    window.statusBarColor = bg
    window.navigationBarColor = bg
    window.decorView.systemUiVisibility = if (dark) 0 else
        View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR
    v.setBackgroundColor(bg)
    setContentView(v)
}

class ClockView(c: Context) : View(c) {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER; strokeCap = Paint.Cap.ROUND }
    private val prefs = c.getSharedPreferences("ui", 0)
    private var digital = prefs.getBoolean("digital", false)
    private var colorIndex = prefs.getInt("color_index", 0)
    private val tick = Runnable { invalidate() }
    private var lastClickTime = 0L

    private val themeColors = intArrayOf(
        0, // الافتراضي (ذهبي/أبيض)
        0xFF2F7BF6.toInt(), // أزرق
        0xFFE5484D.toInt(), // أحمر
        0xFF30A46C.toInt(), // أخضر
        0xFF8E4EC6.toInt(), // بنفسجي
        0xFFF76B15.toInt()  // برتقالي
    )

    init {
        setOnClickListener {
            val clickTime = System.currentTimeMillis()
            if (clickTime - lastClickTime < 300) {
                // Double click detected
                digital = !digital
                prefs.edit().putBoolean("digital", digital).apply()
                invalidate()
            } else {
                // Single click
                if (!digital) {
                    colorIndex = (colorIndex + 1) % themeColors.size
                    prefs.edit().putInt("color_index", colorIndex).apply()
                    invalidate()
                }
            }
            lastClickTime = clickTime
        }
    }

    private fun drawDigital(c: Canvas) {
        val t = Calendar.getInstance()
        val h = t.get(Calendar.HOUR)
        val time = "${ar(if (h == 0) 12 else h)}:${ar(t.get(Calendar.MINUTE), 2)}:${ar(t.get(Calendar.SECOND), 2)}"
        val half = if (t.get(Calendar.AM_PM) == Calendar.AM) "ص" else "م"
        
        p.textSize = min(width / 6.5f, height * .4f)
        val w = p.measureText(time)
        val y = height / 2f + p.textSize * .35f
        val x = width / 2f

        // Draw White Stroke
        p.style = Paint.Style.STROKE
        p.strokeWidth = max(4f, p.textSize * 0.08f)
        p.color = Color.WHITE
        p.setShadowLayer(p.textSize * .2f, 0f, 0f, Color.argb(120, 255, 255, 255))
        c.drawText(time, x, y, p)
        p.textSize *= .3f
        c.drawText(half, x - w / 2 - p.textSize, y, p)
        p.clearShadowLayer()

        // Draw Red Fill
        p.style = Paint.Style.FILL
        p.color = Color.RED
        p.textSize = min(width / 6.5f, height * .4f)
        c.drawText(time, x, y, p)
        p.textSize *= .3f
        c.drawText(half, x - w / 2 - p.textSize, y, p)
    }

    override fun onDraw(c: Canvas) {
        removeCallbacks(tick)
        postDelayed(tick, 1000)
        if (digital) return drawDigital(c)
        val x = width / 2f; val y = height / 2f; val r = min(x, y) * .86f
        p.style = Paint.Style.FILL
        p.color = Color.rgb(30, 31, 34)
        p.setShadowLayer(r * .14f, -r * .04f, -r * .05f, if (context.dark) Color.argb(45, 255, 255, 255) else Color.WHITE)
        c.drawCircle(x, y, r, p)
        p.setShadowLayer(r * .16f, r * .06f, r * .09f, Color.argb(if (context.dark) 220 else 90, 0, 0, 0))
        c.drawCircle(x, y, r, p)
        p.clearShadowLayer()
        p.shader = RadialGradient(x - r * .3f, y - r * .4f, r * 1.6f, Color.rgb(48, 50, 55), Color.rgb(18, 18, 21), Shader.TileMode.CLAMP)
        c.drawCircle(x, y, r, p)
        p.shader = null
        fun line(turn: Float, from: Float, to: Float, w: Float, color: Int) {
            val a = turn * 2 * PI.toFloat()
            p.color = color; p.strokeWidth = r * w
            c.drawLine(x + sin(a) * r * from, y - cos(a) * r * from, x + sin(a) * r * to, y - cos(a) * r * to, p)
        }
        for (i in 0 until 60) line(i / 60f, if (i % 5 == 0) .86f else .9f, .96f, if (i % 5 == 0) .035f else .015f, Color.DKGRAY)
        
        val customColor = themeColors[colorIndex]
        p.color = if (customColor != 0) customColor else Color.LTGRAY
        p.textSize = r * .11f
        for (i in 1..12) {
            val a = i / 12f * 2 * PI.toFloat()
            c.drawText(ar(i), x + sin(a) * r * .73f, y - cos(a) * r * .73f + r * .04f, p)
        }
        val t = Calendar.getInstance()
        p.setShadowLayer(r * .03f, r * .02f, r * .03f, Color.argb(160, 0, 0, 0))
        val s = t.get(Calendar.SECOND); val m = t.get(Calendar.MINUTE) + s / 60f
        
        val handColor = if (customColor != 0) customColor else Color.LTGRAY
        line((t.get(Calendar.HOUR) + m / 60f) / 12f, 0f, .55f, .035f, handColor)
        line(m / 60f, 0f, .8f, .022f, handColor)
        line(s / 60f, -.08f, .92f, .01f, Color.rgb(240, 70, 20))
        c.drawCircle(x, y, r * .04f, p)
        p.clearShadowLayer()
    }
}
