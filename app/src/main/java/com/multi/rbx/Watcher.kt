package com.multi.rbx

import android.app.*
import android.content.Intent
import android.os.IBinder
import kotlin.concurrent.thread

/** Every 10 s: restart dead or over-limit sessions, at most one launch per round. */
class Watcher : Service() {
    @Volatile private var alive = false
    override fun onBind(i: Intent?): IBinder? = null

    override fun onStartCommand(i: Intent?, f: Int, id: Int): Int {
        getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel("w", "Watcher", NotificationManager.IMPORTANCE_LOW))
        startForeground(1, Notification.Builder(this, "w").setContentTitle("Watching sessions")
            .setSmallIcon(android.R.drawable.ic_popup_sync).build())
        if (!alive) { alive = true; thread { loop() } }
        return START_STICKY
    }

    private fun loop() {
        val launched = HashSet<String>()
        while (alive) {
            var started = false
            for (s in Store.load(this).filter { it.running }) {
                val key = "${s.pkg}:${s.user}"
                val pid = Root.pid(s)
                val ram = if (pid != null) Root.ramMb(pid) else 0
                val info = getSharedPreferences("live", 0)
                val since = info.getLong("t_$key", 0L)
                info.edit().putInt("r_$key", ram)
                    .putLong("t_$key", if (pid == null) 0L else if (since == 0L) System.currentTimeMillis() else since).apply()
                val over = s.ramMb > 0 && ram > s.ramMb
                if (over) Root.stop(s)
                if ((pid == null || over) && !started) {
                    // re-read so a session the user just stopped is not reopened
                    val still = Store.load(this).any { it.running && it.pkg == s.pkg && it.user == s.user }
                    if (still && (s.rejoin || key !in launched)) { Root.launch(s); launched.add(key); started = true }
                }
            }
            launched.retainAll(Store.load(this).filter { it.running }.map { "${it.pkg}:${it.user}" }.toSet())
            Thread.sleep(10_000)
        }
    }
    override fun onDestroy() { alive = false }
}
