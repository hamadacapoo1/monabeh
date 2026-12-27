package com.monabbeh.app

import android.app.*
import android.content.Intent
import android.media.RingtoneManager
import android.net.Uri
import android.os.*
import android.view.*
import android.widget.*

class EditActivity : Activity() {
    private lateinit var a: Alarm
    private var isNew = false
    private lateinit var pickers: List<NumberPicker>

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        val old = Store.get(this, intent.getIntExtra("id", -1))
        isNew = old == null
        a = old ?: Alarm(((Store.all(this).maxOfOrNull { it.id } ?: 0) + 1))
        fun picker(min: Int, max: Int, start: Int, names: Array<String>) = NumberPicker(this).apply {
            minValue = min; maxValue = max; displayedValues = names; this.value = start
            descendantFocusability = ViewGroup.FOCUS_BLOCK_DESCENDANTS
        }
        pickers = listOf(
            picker(0, 1, a.h / 12, arrayOf("ص", "م")),
            picker(1, 12, if (a.h % 12 == 0) 12 else a.h % 12, Array(12) { ar(it + 1) }),
            picker(0, 59, a.m, Array(60) { ar(it, 2) }))
        draw()
    }

    private fun readTime() {
        a.h = pickers[1].value % 12 + pickers[0].value * 12
        a.m = pickers[2].value
    }

    private fun draw() {
        val col = column()
        val top = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL; setPadding(dp(20), dp(16), dp(20), dp(16)) }
        top.addView(text("✕", 26f).apply { setPadding(0, 0, dp(20), 0); setOnClickListener { finish() } })
        top.addView(text(if (isNew) "إضافة منبه" else "تعديل المنبه", 24f), LinearLayout.LayoutParams(0, -2, 1f))
        top.addView(text("✓", 32f, BLUE).apply { setOnClickListener {
            readTime(); a.on = true; Store.save(context, a); finish()
        } })
        col.addView(top)
        val wheels = LinearLayout(this).apply { layoutDirection = View.LAYOUT_DIRECTION_LTR; gravity = Gravity.CENTER }
        pickers.forEach {
            (it.parent as? ViewGroup)?.removeView(it)
            wheels.addView(it, LinearLayout.LayoutParams(dp(90), -2))
        }
        col.addView(wheels)
        fun row(title: String, value: String, click: () -> Unit) {
            val r = LinearLayout(this).apply {
                raise(this); setPadding(dp(20), dp(18), dp(20), dp(18))
                setOnClickListener { click() }
            }
            r.addView(text(title, 17f), LinearLayout.LayoutParams(0, -2, 1f))
            r.addView(text("$value ‹", 14f, android.graphics.Color.GRAY))
            col.addView(r, cardParams())
        }
        row("التكرار", daysText(a.days)) { repeat() }
        row("النغمة", toneName()) {
            val i = Intent(RingtoneManager.ACTION_RINGTONE_PICKER)
                .putExtra(RingtoneManager.EXTRA_RINGTONE_TYPE, RingtoneManager.TYPE_ALARM)
                .putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_SILENT, false)
            if (a.tone.isNotEmpty()) i.putExtra(RingtoneManager.EXTRA_RINGTONE_EXISTING_URI, Uri.parse(a.tone))
            startActivityForResult(i, 2)
        }
        row("تسمية", a.label) {
            val e = EditText(this).apply { setText(a.label) }
            dialog("تسمية", e) { a.label = e.text.toString().ifBlank { "المنبه" } }
        }
        colorRow(col)
        row("مدة الرنين", ringText(a.ring)) {
            val values = intArrayOf(0, 1, 2, 3, 5, 10, 15, 20, 30, 45, 60)
            AlertDialog.Builder(this).setTitle("مدة الرنين")
                .setItems(values.map { ringText(it) }.toTypedArray()) { _, i -> a.ring = values[i]; draw() }.show()
        }
        row("مدة الغفوة", "${ar(a.snooze)} دقيقة، ${ar(a.count)} مرات") { snooze() }
        if (!isNew) col.addView(Button(this).apply {
            text = "حذف"; setTextColor(android.graphics.Color.RED)
            setOnClickListener { Store.delete(context, a.id); finish() }
        }, cardParams())
        setup(ScrollView(this).apply { addView(col) })
    }

    private fun colorRow(col: LinearLayout) {
        val box = column().apply { raise(this, tint = a.color); setPadding(dp(16), dp(14), dp(16), dp(14)) }
        box.addView(text("لون المنبه", 17f))
        val dots = LinearLayout(this).apply { setPadding(0, dp(12), 0, 0) }
        for (color in CARD_COLORS) {
            val dot = text(if (color == a.color) "✓" else "", 16f, if (color == 0) fg else android.graphics.Color.WHITE)
            dot.gravity = Gravity.CENTER
            dot.background = round(if (color == 0) android.graphics.Color.TRANSPARENT else color, 18).apply { setStroke(dp(2), if (color == a.color) fg else android.graphics.Color.GRAY) }
            dot.contentDescription = if (color == 0) "بدون لون" else "لون"
            dot.setOnClickListener { a.color = color; readTime(); draw() }
            val cell = FrameLayout(this)
            cell.addView(dot, FrameLayout.LayoutParams(dp(32), dp(32), Gravity.CENTER))
            dots.addView(cell, LinearLayout.LayoutParams(0, dp(40), 1f))
        }
        box.addView(dots)
        col.addView(box, cardParams())
    }

    private fun toneName() = if (a.tone.isEmpty()) "الافتراضية" else
        try { RingtoneManager.getRingtone(this, Uri.parse(a.tone))?.getTitle(this) ?: "مخصصة" } catch (e: Exception) { "مخصصة" }

    private fun dialog(title: String, view: View, ok: () -> Unit) {
        AlertDialog.Builder(this).setTitle(title).setView(view)
            .setPositiveButton("موافق") { _, _ -> ok(); draw() }.setNegativeButton("إلغاء", null).show()
    }

    private fun repeat() {
        var d = a.days
        AlertDialog.Builder(this).setTitle("التكرار")
            .setMultiChoiceItems(DAY_NAMES, BooleanArray(7) { d and (1 shl DAY_IDS[it]) != 0 }) { _, i, v ->
                d = if (v) d or (1 shl DAY_IDS[i]) else d and (1 shl DAY_IDS[i]).inv()
            }
            .setPositiveButton("موافق") { _, _ -> a.days = d; draw() }.setNegativeButton("إلغاء", null).show()
    }

    private fun snooze() {
        val box = column().apply { setPadding(dp(24), dp(12), dp(24), 0) }
        fun slider(title: String, values: List<Int>, current: Int): () -> Int {
            val label = text("$title: ${ar(current)}", 15f)
            val s = SeekBar(this).apply { max = values.size - 1; progress = values.indexOf(current).coerceAtLeast(0) }
            s.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(x: SeekBar, p: Int, u: Boolean) { label.text = "$title: ${ar(values[p])}" }
                override fun onStartTrackingTouch(x: SeekBar) {}
                override fun onStopTrackingTouch(x: SeekBar) {}
            })
            box.addView(label); box.addView(s, LinearLayout.LayoutParams(-1, dp(56)))
            return { values[s.progress] }
        }
        val minutes = slider("مدة الغفوة (دقائق)", (5..60 step 5).toList(), a.snooze)
        val count = slider("عدد مرات الغفوة", listOf(0, 1, 3, 5, 10), a.count)
        dialog("مدة الغفوة", box) { a.snooze = minutes(); a.count = count() }
    }

    override fun onActivityResult(req: Int, res: Int, data: Intent?) {
        if (req != 2 || res != RESULT_OK) return
        @Suppress("DEPRECATION")
        val u: Uri? = data?.getParcelableExtra(RingtoneManager.EXTRA_RINGTONE_PICKED_URI)
        a.tone = u?.toString() ?: ""
        readTime(); draw()
    }
}
