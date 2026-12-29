package com.monabbeh.app

import android.app.*
import android.content.*
import android.media.RingtoneManager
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
        Prayers.NAMES.indices.forEach { Prayers.schedule(this, it) }
        tab = b?.getInt("tab") ?: 0
        if (Build.VERSION.SDK_INT >= 33) requestPermissions(arrayOf("android.permission.POST_NOTIFICATIONS"), 1)
    }
    private var checked = 0L

    override fun onResume() {
        super.onResume()
        draw()
        if (Updater.running || System.currentTimeMillis() - checked < 15 * 60000) return
        checked = System.currentTimeMillis()
        val had = Updater.newer(this)
        Updater.check(applicationContext) { error ->
            if (error != null) checked = 0
            if (!isDestroyed && had != Updater.newer(this)) draw()
        }
    }

    private fun draw() {
        val list = Store.all(this).sortedBy { it.h * 60 + it.m }
        selected?.let { return drawSelection(list, it) }
        if (tab != 0) {
            val page: View = when (tab) {
                1 -> prayerPage()
                2 -> CompassView(this)
                3 -> timerPage()
                4 -> imsakiyaPage()
                5 -> hijriPage { draw() }
                6 -> fastingPage()
                else -> quranPage()
            }
            return setup(withTabs(page, tab, ::openTab))
        }
        val col = column().apply { setPadding(0, dp(16), 0, dp(100)) }
        col.addView(text("منبه رمضان", 28f).apply { setPadding(dp(24), 0, dp(24), dp(16)) })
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
                gravity = Gravity.CENTER_VERTICAL; raise(this, tint = a.color)
                setPadding(dp(20), dp(14), dp(20), dp(14))
                setOnClickListener { edit(a.id) }
                setOnLongClickListener { selected = mutableSetOf(a.id); draw(); true }
            }
            val t = column()
            t.addView(text(timeText(a.h, a.m), 26f))
            t.addView(text("${a.label}، ${daysText(a.days)}", 14f, if (a.color == 0) android.graphics.Color.GRAY else fg))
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
        }, FrameLayout.LayoutParams(dp(64), dp(64), Gravity.BOTTOM or Gravity.LEFT).apply { setMargins(dp(24), 0, 0, dp(24)) })
        val button: View = if (Updater.ready(this)) text("تثبيت", 16f, BLUE).apply { gravity = Gravity.CENTER }
            else ImageView(this).apply { setImageResource(R.drawable.update); contentDescription = "تحديث" }
        raise(button, 27)
        button.setPadding(dp(14), dp(14), dp(14), dp(14))
        button.setOnClickListener { update() }
        @Suppress("RtlHardcoded")
        root.addView(button, FrameLayout.LayoutParams(if (Updater.ready(this)) dp(84) else dp(54), dp(54), Gravity.TOP or Gravity.LEFT)
            .apply { setMargins(dp(20), dp(14), 0, 0) })
        @Suppress("RtlHardcoded")
        if (Updater.newer(this)) root.addView(View(this).apply {
            background = round(android.graphics.Color.RED, 8); elevation = dp(12).toFloat()
            startAnimation(android.view.animation.AlphaAnimation(1f, 0f).apply {
                duration = 600
                repeatMode = android.view.animation.Animation.REVERSE
                repeatCount = android.view.animation.Animation.INFINITE
            })
        }, FrameLayout.LayoutParams(dp(14), dp(14), Gravity.TOP or Gravity.LEFT).apply { setMargins(dp(60), dp(14), 0, 0) })
        setup(withTabs(root, tab, ::openTab))
    }

    private var selected: MutableSet<Int>? = null
    private var tab = 0

    private fun openTab(i: Int) {
        tab = i
        draw()
        if (i == 2 && checkSelfPermission("android.permission.ACCESS_FINE_LOCATION") != android.content.pm.PackageManager.PERMISSION_GRANTED)
            requestPermissions(arrayOf("android.permission.ACCESS_FINE_LOCATION", "android.permission.ACCESS_COARSE_LOCATION"), 2)
    }

    override fun onRequestPermissionsResult(code: Int, permissions: Array<out String>, results: IntArray) {
        if (code == 2) draw()
    }

    override fun onSaveInstanceState(out: Bundle) { out.putInt("tab", tab); super.onSaveInstanceState(out) }

    private fun drawSelection(list: List<Alarm>, chosen: MutableSet<Int>) {
        chosen.retainAll(list.map { it.id }.toSet())
        val page = column()
        val top = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL; setPadding(dp(24), dp(18), dp(24), dp(14)) }
        top.addView(text("✕", 26f).apply { setPadding(0, 0, dp(20), 0); setOnClickListener { selected = null; draw() } })
        val head = text("", 24f)
        top.addView(head)
        page.addView(top)

        fun tool(name: String, icon: Int, click: () -> Unit) = column().apply {
            gravity = Gravity.CENTER; setPadding(0, dp(10), 0, dp(10))
            addView(ImageView(context).apply { setImageResource(icon); setColorFilter(fg) })
            addView(text(name, 13f).apply { gravity = Gravity.CENTER })
            setOnClickListener { click() }
        }
        val boxes = mutableListOf<Pair<Int, CheckBox>>()
        lateinit var delete: View
        fun refresh() {
            head.text = if (chosen.isEmpty()) "لم تحدد أي عنصر" else "تم تحديد ${ar(chosen.size)}"
            boxes.forEach { (id, box) -> box.isChecked = id in chosen }
            delete.isEnabled = chosen.isNotEmpty()
            delete.alpha = if (chosen.isEmpty()) .35f else 1f
        }

        val col = column().apply { clipToPadding = false }
        for (a in list) {
            val row = LinearLayout(this).apply {
                gravity = Gravity.CENTER_VERTICAL; raise(this, tint = a.color)
                setPadding(dp(20), dp(14), dp(20), dp(14))
                setOnClickListener { if (!chosen.remove(a.id)) chosen.add(a.id); refresh() }
            }
            val t = column().apply { alpha = if (a.on) 1f else .4f }
            t.addView(text(timeText(a.h, a.m), 26f))
            t.addView(text("${a.label}، ${daysText(a.days)}", 14f, if (a.color == 0) android.graphics.Color.GRAY else fg))
            row.addView(t, LinearLayout.LayoutParams(0, -2, 1f))
            val box = CheckBox(this).apply { isClickable = false }
            boxes.add(a.id to box)
            row.addView(box)
            col.addView(row, cardParams())
        }
        page.addView(ScrollView(this).apply { addView(col) }, LinearLayout.LayoutParams(-1, 0, 1f))

        val bar = LinearLayout(this)
        delete = tool("حذف", R.drawable.trash) {
            AlertDialog.Builder(this).setTitle("حذف المنبهات المحددة؟")
                .setPositiveButton("حذف") { _, _ ->
                    chosen.forEach { Store.delete(this, it) }
                    selected = null; draw()
                }
                .setNegativeButton("إلغاء", null).show()
        }
        bar.addView(delete, LinearLayout.LayoutParams(0, -2, 1f))
        bar.addView(tool("تحديد الكل", R.drawable.all) {
            if (chosen.size == list.size) chosen.clear() else chosen.addAll(list.map { it.id })
            refresh()
        }, LinearLayout.LayoutParams(0, -2, 1f))
        page.addView(bar)
        refresh()
        setup(page)
    }

    @Deprecated("Deprecated in Java")
    @Suppress("DEPRECATION")
    override fun onBackPressed() {
        if (selected != null) { selected = null; draw() } else super.onBackPressed()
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

    override fun onActivityResult(req: Int, res: Int, data: Intent?) {
        val i = req - 300
        if (i !in Prayers.NAMES.indices || res != RESULT_OK) return
        @Suppress("DEPRECATION")
        val uri: Uri? = data?.getParcelableExtra(RingtoneManager.EXTRA_RINGTONE_PICKED_URI)
        Prayers.setTone(this, i, uri?.toString() ?: "")
    }

    override fun onDestroy() {
        sheet?.dismiss()
        super.onDestroy()
    }
}
