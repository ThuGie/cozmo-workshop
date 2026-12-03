package workshop.cozmo.arcade

import android.app.*
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.*

/** User-started, non-sticky session; never restarts motors following process death. */
class RobotSessionService : Service() {
    private val session get() = (application as WorkshopApplication).session
    private var wake: PowerManager.WakeLock? = null
    private var wifi: android.net.wifi.WifiManager.WifiLock? = null
    private val handler = Handler(Looper.getMainLooper())
    private val renew = object: Runnable {
        override fun run() {
            wake?.let { if (it.isHeld) it.release(); it.acquire(60 * 60 * 1000L) }
            handler.postDelayed(this, 30 * 60 * 1000L)
        }
    }
    override fun onBind(intent: Intent?) = null
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent == null) { stopSelf(); return START_NOT_STICKY }
        if (intent.action == "disconnect") { session.close(); stopSelf(); return START_NOT_STICKY }
        val manager = getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(NotificationChannel("robot-session", "Cozmo session", NotificationManager.IMPORTANCE_LOW))
        fun action(name: String, request: Int) = PendingIntent.getService(this, request,
            Intent(this, RobotSessionService::class.java).setAction(name), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val open = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        val notification = Notification.Builder(this, "robot-session")
            .setSmallIcon(android.R.drawable.ic_media_play).setContentTitle("Cozmo session active")
            .setContentText("Freeplay can continue with the screen locked. Open Workshop for activity status.")
            .setContentIntent(open).setOngoing(true)
            .addAction(Notification.Action.Builder(null, "Stop", action("stop", 1)).build())
            .addAction(Notification.Action.Builder(null, "Disconnect", action("disconnect", 2)).build()).build()
        if (Build.VERSION.SDK_INT >= 29) startForeground(21, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE)
        else startForeground(21, notification)
        if (intent.action == "stop") session.pause("Stopped from notification") else session.start()
        if (wake == null) {
            wake = getSystemService(PowerManager::class.java).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "workshop:robot-session").apply { acquire(60 * 60 * 1000L) }
        }
        if (wifi == null) {
            wifi = (applicationContext.getSystemService(WIFI_SERVICE) as android.net.wifi.WifiManager)
                .createWifiLock(android.net.wifi.WifiManager.WIFI_MODE_FULL_HIGH_PERF, "workshop:robot-wifi").apply { acquire() }
            handler.postDelayed(renew, 30 * 60 * 1000L)
        }
        return START_NOT_STICKY
    }
    override fun onDestroy() {
        session.close()
        handler.removeCallbacksAndMessages(null)
        wake?.let { if (it.isHeld) it.release() }; wake = null
        wifi?.let { if (it.isHeld) it.release() }; wifi = null
        super.onDestroy()
    }
}
