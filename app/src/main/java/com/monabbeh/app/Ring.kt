package com.monabbeh.app

import android.app.*
import android.content.*
import android.graphics.Color
import android.media.*
import android.net.Uri
import android.os.*
import android.view.*
import android.widget.*

class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        val a = Store.get(c, i.getIntExtra("id", -1)) ?: return
        val used = i.getIntExtra("used", 0)
        if (Prayers.isPrayer(a.id)) Prayers.schedule(c, Prayers.index(a.id))
        else if (used == 0 && a.id != TIMER_ID) {
            if (a.days == 0) { a.on = false; Store.save(c, a) } else Store.schedule(c, a.id, a.next(), 0)
        }
        c.startForegroundService(Intent(c, RingService::class.java).putExtra("id", a.id).putExtra("used", used))
    }
}

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) { 
        Store.all(c).filter { it.on }.forEach { Store.save(c, it) }
        Prayers.NAMES.indices.forEach { Prayers.schedule(c, it) }
    }
}

class RingService : Service() {
    companion object {
        var current: Alarm? = null
        var used = 0
        var onStop: (() -> Unit)? = null
    }
    private var player: MediaPlayer? = null
    private var lock: PowerManager.WakeLock? = null
    private val handler = Handler(Looper.getMainLooper())
    override fun onBind(i: Intent?): IBinder? = null

    override fun onStartCommand(i: Intent?, flags: Int, startId: Int): Int {
        when (i?.action) {
            "stop" -> stopSelf()
            "snooze" -> { snooze(); stopSelf() }
            else -> {
                val a = Store.get(this, i?.getIntExtra("id", -1) ?: -1)
                if (a == null) { stopSelf(); return START_NOT_STICKY }
                if (current?.id != a.id) snooze()
                release()
                current = a
                used = i!!.getIntExtra("used", 0)
                startForeground(1, notification(a))
                ring(a)
            }
        }
        return START_NOT_STICKY
    }

    private fun snooze() {
        val a = current ?: return
        if (used < a.count) Store.schedule(this, a.id, System.currentTimeMillis() + a.snooze * 60000L, used + 1)
    }

    private fun notification(a: Alarm): Notification {
        val ch = NotificationChannel("ring", "رنين المنبه", NotificationManager.IMPORTANCE_HIGH)
        ch.setSound(null, null)
        getSystemService(NotificationManager::class.java).createNotificationChannel(ch)
        val f = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        val open = PendingIntent.getActivity(this, 1, Intent(this, RingActivity::class.java), f)
        fun action(name: String, act: String) = Notification.Action.Builder(null, name,
            PendingIntent.getService(this, act.hashCode(), Intent(this, RingService::class.java).setAction(act), f)).build()
        val b = Notification.Builder(this, "ring").setSmallIcon(R.drawable.ic).setContentTitle(a.label)
            .setContentText(timeText(a.h, a.m)).setCategory(Notification.CATEGORY_ALARM)
            .setContentIntent(open).setFullScreenIntent(open, true).addAction(action("إيقاف", "stop"))
        if (used < a.count) b.addAction(action("غفوة", "snooze"))
        return b.build()
    }

    private fun ring(a: Alarm) {
        lock = getSystemService(PowerManager::class.java)
            .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "monabbeh:ring").apply { acquire(ringMs(a.ring) + 5000) }
        val fallback = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
        fun play(u: Uri) = MediaPlayer().apply {
            setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).build())
            setDataSource(this@RingService, u); isLooping = true; prepare(); start()
        }
        player = try { play(if (a.tone.isEmpty()) fallback else Uri.parse(a.tone)) }
            catch (e: Exception) { try { play(fallback) } catch (x: Exception) { null } }
        getSystemService(Vibrator::class.java).vibrate(VibrationEffect.createWaveform(longArrayOf(0, 700, 700), 0),
            AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).build())
        handler.postDelayed({ snooze(); stopSelf() }, ringMs(a.ring))
    }

    private fun release() {
        handler.removeCallbacksAndMessages(null)
        player?.release(); player = null
        getSystemService(Vibrator::class.java).cancel()
        lock?.let { if (it.isHeld) it.release() }
    }

    override fun onDestroy() { release(); current = null; onStop?.invoke() }
}

class RingActivity : Activity() {
    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        val a = RingService.current ?: return finish()
        val box = column().apply { gravity = Gravity.CENTER; setBackgroundColor(Color.rgb(16, 18, 24)) }
        box.addView(text(timeText(a.h, a.m), 56f, Color.WHITE))
        box.addView(text(a.label, 22f, Color.LTGRAY))
        fun button(t: String, act: String) = box.addView(Button(this).apply {
            text = t; textSize = 24f
            setOnClickListener { startService(Intent(context, RingService::class.java).setAction(act)) }
        }, LinearLayout.LayoutParams(dp(260), dp(80)).apply { topMargin = dp(32) })
        if (RingService.used < a.count) button("غفوة ${ar(a.snooze)} دقيقة", "snooze")
        button("إيقاف", "stop")
        setContentView(box)
        RingService.onStop = { finish() }
    }
    override fun onResume() { super.onResume(); if (RingService.current == null) finish() }
}
