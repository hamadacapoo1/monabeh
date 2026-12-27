package com.monabbeh.app

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.os.Handler
import android.os.Looper
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL

object Updater {
    var ver = 0L
    var total = 0L
    var done = 0L
    var speed = 0L
    @Volatile var running = false
    var listener: (() -> Unit)? = null
    private var url = ""
    private val main = Handler(Looper.getMainLooper())

    private fun prefs(c: Context) = c.getSharedPreferences("update", 0)
    private fun file(c: Context) = File(c.filesDir, "update-$ver.apk")
    private fun mine(c: Context) = c.packageManager.getPackageInfo(c.packageName, 0).longVersionCode
    fun newer(c: Context) = ver > mine(c)
    fun ready(c: Context) = !running && newer(c) && total > 0 && file(c).length() == total

    fun load(c: Context) {
        if (running) return
        val p = prefs(c)
        ver = p.getLong("ver", 0); url = p.getString("url", "") ?: ""; total = p.getLong("total", 0)
        done = file(c).length()
    }

    fun check(c: Context, result: (String?) -> Unit) {
        Thread {
            var error: String? = null
            try {
                val o = JSONObject(URL("https://api.github.com/repos/${c.getString(R.string.repo)}/releases/latest").readText())
                val asset = o.getJSONArray("assets").getJSONObject(0)
                val latest = o.getString("tag_name").removePrefix("v").toLong()
                prefs(c).edit().putLong("ver", latest).putString("url", asset.getString("browser_download_url"))
                    .putLong("total", asset.getLong("size")).apply()
                c.filesDir.listFiles()?.filter { it.name.startsWith("update-") && it.name != "update-$latest.apk" }
                    ?.forEach { it.delete() }
            } catch (e: Exception) { error = "تعذر البحث عن تحديث، تأكد من الإنترنت" }
            main.post { load(c); result(error) }
        }.start()
    }

    private fun changed() { main.post { listener?.invoke() } }

    fun start(c: Context) {
        if (running) return
        running = true
        val f = file(c)
        Thread {
            var failures = 0
            while (f.length() != total && failures < 20) {
                var con: HttpURLConnection? = null
                val before = f.length()
                try {
                    if (before > total) f.delete()
                    val have = f.length()
                    val link = URL(url).openConnection() as HttpURLConnection
                    con = link
                    link.connectTimeout = 15000; link.readTimeout = 15000
                    if (have > 0) link.setRequestProperty("Range", "bytes=$have-")
                    val code = link.responseCode
                    if (code != 200 && code != 206) throw Exception("HTTP $code")
                    done = if (code == 206) have else 0
                    FileOutputStream(f, code == 206).use { out ->
                        link.inputStream.use { input ->
                            val buf = ByteArray(16384)
                            var mark = System.currentTimeMillis()
                            var bytes = 0L
                            while (true) {
                                val n = input.read(buf)
                                if (n < 0) break
                                out.write(buf, 0, n)
                                done += n; bytes += n
                                val span = System.currentTimeMillis() - mark
                                if (span >= 500) {
                                    speed = bytes * 1000 / span; bytes = 0; mark += span
                                    changed()
                                }
                            }
                        }
                    }
                } catch (e: Exception) {
                } finally { con?.disconnect() }
                if (f.length() != total) {
                    failures = if (f.length() > before) 0 else failures + 1
                    speed = 0; changed()
                    Thread.sleep(3000)
                }
            }
            done = f.length(); speed = 0; running = false
            changed()
        }.start()
    }

    fun install(c: Context) {
        val f = file(c)
        val installer = c.packageManager.packageInstaller
        val id = installer.createSession(PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL))
        installer.openSession(id).use { s ->
            s.openWrite("apk", 0, f.length()).use { out ->
                f.inputStream().use { it.copyTo(out) }
                s.fsync(out)
            }
            val back = Intent(c, MainActivity::class.java).setAction("install").addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP)
            s.commit(PendingIntent.getActivity(c, 9, back,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE).intentSender)
        }
    }
}
