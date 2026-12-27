package com.monabbeh.app

import android.app.*
import android.content.*
import android.net.Uri
import android.os.*
import android.view.*
import android.widget.*
import org.json.JSONObject
import java.net.URL

class MainActivity : Activity() {
    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        if (Build.VERSION.SDK_INT >= 33) requestPermissions(arrayOf("android.permission.POST_NOTIFICATIONS"), 1)
    }
    override fun onResume() { super.onResume(); draw() }

    private fun draw() {
        val list = Store.all(this).sortedBy { it.h * 60 + it.m }
        val col = column().apply { setPadding(0, dp(16), 0, dp(100)) }
        col.addView(text("المنبه", 28f).apply { setPadding(dp(24), 0, dp(24), dp(16)) })
        col.addView(ClockView(this), LinearLayout.LayoutParams(-1, dp(340)))
        val next = list.filter { it.on }.minOfOrNull { it.next() }
        val info = if (next == null) "لا توجد منبهات مفعلة" else {
            val min = ((next - System.currentTimeMillis() + 59999) / 60000).toInt()
            val d = min / 1440
            "سيرن بعد " + (if (d > 0) "${ar(d)} يوم و" else "") + (if (min / 60 % 24 > 0) "${ar(min / 60 % 24)} ساعة و" else "") + "${ar(min % 60)} دقيقة"
        }
        col.addView(text(info, 16f).apply { gravity = Gravity.CENTER; setPadding(0, dp(16), 0, dp(16)) })
        for (a in list) {
            val row = LinearLayout(this).apply {
                gravity = Gravity.CENTER_VERTICAL; raise(this)
                setPadding(dp(20), dp(14), dp(20), dp(14))
                setOnClickListener { edit(a.id) }
            }
            val t = column()
            t.addView(text(timeText(a.h, a.m), 26f))
            t.addView(text("${a.label}، ${daysText(a.days)}", 14f, android.graphics.Color.GRAY))
            row.addView(t, LinearLayout.LayoutParams(0, -2, 1f))
            row.addView(Switch(this).apply {
                style(this)
                isChecked = a.on
                setOnCheckedChangeListener { _, v -> a.on = v; Store.save(context, a); draw() }
            })
            col.addView(row, cardParams())
        }
        col.clipToPadding = false
        val root = FrameLayout(this)
        root.addView(ScrollView(this).apply { addView(col) })
        root.addView(text("+", 34f, android.graphics.Color.WHITE).apply {
            gravity = Gravity.CENTER; background = round(BLUE, 32); setOnClickListener { edit(-1) }
            elevation = dp(12).toFloat(); outlineSpotShadowColor = BLUE; outlineAmbientShadowColor = BLUE
        }, FrameLayout.LayoutParams(dp(64), dp(64), Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL).apply { bottomMargin = dp(20) })
        @Suppress("RtlHardcoded")
        root.addView(text("تحديث ⟳", 15f).apply {
            raise(this, 22); setPadding(dp(18), dp(10), dp(18), dp(10)); setOnClickListener { update() }
        },
            FrameLayout.LayoutParams(-2, -2, Gravity.TOP or Gravity.LEFT).apply { setMargins(dp(20), dp(18), 0, 0) })
        setup(root)
    }

    private fun edit(id: Int) = startActivity(Intent(this, EditActivity::class.java).putExtra("id", id))

    private fun toast(s: String) = Toast.makeText(this, s, Toast.LENGTH_LONG).show()

    private fun update() {
        val repo = getString(R.string.repo)
        toast("جار البحث عن تحديث…")
        Thread {
            try {
                val o = JSONObject(URL("https://api.github.com/repos/$repo/releases/latest").readText())
                val latest = o.getString("tag_name").removePrefix("v").toLong()
                val url = o.getJSONArray("assets").getJSONObject(0).getString("browser_download_url")
                val mine = packageManager.getPackageInfo(packageName, 0).longVersionCode
                runOnUiThread {
                    if (isFinishing) return@runOnUiThread
                    if (latest <= mine) toast("عندك أحدث إصدار")
                    else AlertDialog.Builder(this).setTitle("يوجد تحديث جديد")
                        .setPositiveButton("تنزيل") { _, _ -> startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
                        .setNegativeButton("إلغاء", null).show()
                }
            } catch (e: Exception) { runOnUiThread { toast("تعذر البحث. تأكد من الإنترنت وأن المستودع Public") } }
        }.start()
    }
}
