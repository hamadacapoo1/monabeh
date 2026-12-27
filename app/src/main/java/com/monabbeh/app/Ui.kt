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
val Context.bg get() = if (dark) Color.BLACK else Color.rgb(242, 243, 245)
val Context.card get() = if (dark) Color.rgb(32, 33, 36) else Color.WHITE
val Context.fg get() = if (dark) Color.WHITE else Color.rgb(20, 20, 20)
val BLUE = Color.rgb(10, 89, 247)
fun Context.dp(v: Int) = (v * resources.displayMetrics.density).toInt()
fun Context.column() = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
fun Context.text(t: String, size: Float, color: Int = fg) = TextView(this).apply {
    text = t; textSize = size; setTextColor(color)
}
fun Context.round(color: Int, r: Int = 24) = GradientDrawable().apply { setColor(color); cornerRadius = dp(r).toFloat() }
fun Context.cardParams() = LinearLayout.LayoutParams(-1, -2).apply { setMargins(dp(20), dp(6), dp(20), dp(6)) }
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
    override fun onDraw(c: Canvas) {
        val x = width / 2f; val y = height / 2f; val r = min(x, y) * .95f
        p.color = Color.rgb(36, 37, 39); c.drawCircle(x, y, r, p)
        fun line(turn: Float, from: Float, to: Float, w: Float, color: Int) {
            val a = turn * 2 * PI.toFloat()
            p.color = color; p.strokeWidth = r * w
            c.drawLine(x + sin(a) * r * from, y - cos(a) * r * from, x + sin(a) * r * to, y - cos(a) * r * to, p)
        }
        for (i in 0 until 60) line(i / 60f, if (i % 5 == 0) .86f else .9f, .96f, if (i % 5 == 0) .035f else .015f, Color.DKGRAY)
        p.color = Color.LTGRAY; p.textSize = r * .11f
        for (i in 1..12) {
            val a = i / 12f * 2 * PI.toFloat()
            c.drawText(ar(i), x + sin(a) * r * .73f, y - cos(a) * r * .73f + r * .04f, p)
        }
        val t = Calendar.getInstance()
        val s = t.get(Calendar.SECOND); val m = t.get(Calendar.MINUTE) + s / 60f
        line((t.get(Calendar.HOUR) + m / 60f) / 12f, 0f, .55f, .035f, Color.LTGRAY)
        line(m / 60f, 0f, .8f, .022f, Color.LTGRAY)
        line(s / 60f, -.08f, .92f, .01f, Color.rgb(240, 70, 20))
        c.drawCircle(x, y, r * .03f, p)
        postInvalidateDelayed(1000)
    }
}
