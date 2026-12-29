package com.monabbeh.app

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.os.Bundle
import android.view.*
import android.widget.*
import org.json.JSONArray

private var cache: JSONArray? = null
private fun Context.quran() = cache ?: JSONArray(assets.open("quran.json").bufferedReader().use { it.readText() }).also { cache = it }
private fun Context.saved() = getSharedPreferences("quran", 0)
private fun Context.open(surah: Int) = startActivity(Intent(this, ReaderActivity::class.java).putExtra("surah", surah))

fun Activity.quranPage(): View {
    val surahs = quran()
    val col = column().apply { clipToPadding = false }
    col.addView(text("المصحف الشريف", 26f).apply { setPadding(dp(24), dp(18), dp(24), dp(10)) })
    fun card(title: String, info: String, surah: Int, tint: Int = 0) {
        val row = LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL; setPadding(dp(20), dp(14), dp(20), dp(14))
            raise(this, 20, tint); setOnClickListener { open(surah) }
        }
        row.addView(text(title, 20f), LinearLayout.LayoutParams(0, -2, 1f))
        row.addView(text(info, 13f, if (tint == 0) Color.GRAY else fg))
        col.addView(row, cardParams())
    }
    val last = saved().getInt("last", -1)
    if (last >= 0) card("متابعة القراءة", "سورة ${surahs.getJSONObject(last).getString("name")}", last, BLUE)
    for (i in 0 until surahs.length()) {
        val s = surahs.getJSONObject(i)
        card("${ar(i + 1)}. سورة ${s.getString("name")}", "${ar(s.getJSONArray("verses").length())} آية", i)
    }
    col.addView(text("النص من The Noble Qur'an Encyclopedia (quranenc.com) عبر quran-json. الخط: Amiri Quran.", 12f, Color.GRAY)
        .apply { gravity = Gravity.CENTER; setPadding(dp(16), dp(16), dp(16), dp(16)) })
    return ScrollView(this).apply { addView(col) }
}

class ReaderActivity : Activity() {
    private var surah = 0
    private lateinit var scroll: ScrollView

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        surah = b?.getInt("surah") ?: intent.getIntExtra("surah", 0)
        show()
    }

    private fun show() {
        val all = quran()
        val s = all.getJSONObject(surah)
        val verses = s.getJSONArray("verses")
        val font = Typeface.createFromAsset(assets, "amiri.ttf")
        val size = saved().getFloat("size", 26f)
        val page = column()
        val top = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL; setPadding(dp(16), dp(10), dp(16), dp(10)) }
        fun button(t: String, click: () -> Unit) = text(t, 20f, BLUE).apply {
            setPadding(dp(14), dp(8), dp(14), dp(8)); setOnClickListener { click() }
        }
        top.addView(button("✕") { finish() })
        top.addView(text("سورة ${s.getString("name")}", 22f), LinearLayout.LayoutParams(0, -2, 1f))
        fun resize(step: Float) {
            keep()
            saved().edit().putFloat("size", (size + step).coerceIn(18f, 46f)).apply()
            show()
        }
        top.addView(button("أ-") { resize(-2f) })
        top.addView(button("أ+") { resize(2f) })
        page.addView(top)

        val col = column().apply { setPadding(dp(20), dp(8), dp(20), dp(32)) }
        fun quranText(t: String) = text(t, size).apply { typeface = font; textDirection = View.TEXT_DIRECTION_RTL }
        // Al-Fatiha has the basmala as its first ayah, and At-Tawba has none
        if (surah != 0 && surah != 8) col.addView(quranText(all.getJSONObject(0).getJSONArray("verses").getString(0))
            .apply { gravity = Gravity.CENTER })
        val body = StringBuilder()
        for (i in 0 until verses.length()) body.append(verses.getString(i)).append(" \u06DD").append(ar(i + 1)).append(' ')
        col.addView(quranText(body.toString()).apply { setLineSpacing(0f, 1.15f) })
        val nav = LinearLayout(this).apply { gravity = Gravity.CENTER }
        fun go(to: Int) {
            surah = to
            saved().edit().putInt("y$to", 0).apply()
            show()
        }
        if (surah > 0) nav.addView(button("السورة السابقة") { go(surah - 1) })
        if (surah < all.length() - 1) nav.addView(button("السورة التالية") { go(surah + 1) })
        col.addView(nav)
        scroll = ScrollView(this).apply { addView(col) }
        page.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))
        setup(page)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        val y = saved().getInt("y$surah", 0)
        scroll.post { scroll.scrollTo(0, y) }
    }

    private fun keep() = saved().edit().putInt("last", surah).putInt("y$surah", scroll.scrollY).apply()

    override fun onPause() { super.onPause(); keep() }
    override fun onSaveInstanceState(out: Bundle) { out.putInt("surah", surah); super.onSaveInstanceState(out) }
}
