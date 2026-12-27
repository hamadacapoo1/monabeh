package com.monabbeh.app

import android.app.*
import android.content.*
import android.content.pm.PackageInstaller
import android.provider.Settings
import android.net.Uri
import android.os.*
import android.view.*
import android.widget.*

class MainActivity : Activity() {
    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        Updater.load(this)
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
        val button: View = if (Updater.ready(this)) text("تثبيت", 16f, BLUE).apply { gravity = Gravity.CENTER }
            else ImageView(this).apply { setImageResource(R.drawable.update); contentDescription = "تحديث" }
        raise(button, 27)
        button.setPadding(dp(14), dp(14), dp(14), dp(14))
        button.setOnClickListener { update() }
        @Suppress("RtlHardcoded")
        root.addView(button, FrameLayout.LayoutParams(if (Updater.ready(this)) dp(84) else dp(54), dp(54), Gravity.TOP or Gravity.LEFT)
            .apply { setMargins(dp(20), dp(14), 0, 0) })
        setup(root)
    }

    private fun edit(id: Int) = startActivity(Intent(this, EditActivity::class.java).putExtra("id", id))

    private fun toast(s: String) = Toast.makeText(this, s, Toast.LENGTH_LONG).show()

    private var sheet: AlertDialog? = null

    private fun update() {
        if (Updater.running || Updater.ready(this)) return showUpdate()
        toast("جار البحث عن تحديث…")
        Updater.check(applicationContext) { error ->
            if (isFinishing || isDestroyed) return@check
            when {
                error != null -> if (Updater.newer(this)) showUpdate() else toast(error)
                Updater.newer(this) -> showUpdate()
                else -> toast("عندك أحدث إصدار")
            }
        }
    }

    private fun mb(b: Long) = String.format(AR, "%.2f م.ب", b / 1048576.0)

    private fun showUpdate() {
        sheet?.dismiss()
        val box = column().apply { setPadding(dp(24), dp(12), dp(24), dp(8)) }
        val bar = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply { max = 100 }
        val info = text("", 16f)
        val action = Button(this)
        box.addView(bar, LinearLayout.LayoutParams(-1, dp(32)))
        box.addView(info)
        box.addView(action, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(16) })
        var downloading = Updater.running
        fun render() {
            val percent = if (Updater.total > 0) (Updater.done * 100 / Updater.total).toInt() else 0
            bar.progress = percent
            val rate = if (Updater.speed >= 1048576) "${mb(Updater.speed)}/ث" else "${ar((Updater.speed / 1024).toInt())} ك.ب/ث"
            info.text = "${ar(percent)}٪\nنزل ${mb(Updater.done)} من ${mb(Updater.total)}" +
                if (Updater.running) "\nالسرعة: $rate" + (if (Updater.speed == 0L) " (في انتظار الاتصال)" else "") else ""
            action.isEnabled = !Updater.running
            action.text = when {
                Updater.running -> "جار التحميل…"
                Updater.ready(this) -> "تثبيت"
                else -> "متابعة التحميل"
            }
        }
        action.setOnClickListener {
            if (Updater.ready(this)) install()
            else { downloading = true; Updater.start(applicationContext); render() }
        }
        Updater.listener = {
            render()
            if (downloading && Updater.ready(this)) { downloading = false; draw(); install() }
        }
        sheet = AlertDialog.Builder(this).setTitle("تحديث المنبه").setView(box).setNegativeButton("إغلاق", null)
            .setOnDismissListener { Updater.listener = null }.create()
        sheet?.show()
        if (!Updater.ready(this) && !Updater.running) { downloading = true; Updater.start(applicationContext) }
        render()
    }

    private fun install() {
        if (!packageManager.canRequestPackageInstalls()) {
            toast("فعّل السماح بتثبيت التطبيقات للمنبه، وارجع دوس تثبيت")
            startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:$packageName")))
            return
        }
        try { Updater.install(this) } catch (e: Exception) { toast("تعذر التثبيت: ${e.message}") }
    }

    override fun onNewIntent(i: Intent) {
        super.onNewIntent(i)
        if (i.action != "install") return
        when (i.getIntExtra(PackageInstaller.EXTRA_STATUS, -1)) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                @Suppress("DEPRECATION")
                val confirm = i.getParcelableExtra<Intent>(Intent.EXTRA_INTENT)
                if (confirm != null) startActivity(confirm)
            }
            PackageInstaller.STATUS_SUCCESS -> {}
            else -> toast("لم يتم التثبيت، دوس تثبيت مرة تانية")
        }
    }

    override fun onDestroy() {
        sheet?.dismiss()
        super.onDestroy()
    }
}
