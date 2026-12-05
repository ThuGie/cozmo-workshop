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
    private var notificationBuilder: Notification.Builder? = null
    private val updateStatus = object: Runnable {
        override fun run() {
            notificationBuilder?.let { builder ->
                val robot=session.robot
                val title=when { robot.connecting -> "Connecting to Cozmo";robot.connected -> "Cozmo is awake";else -> "Cozmo needs help connecting" }
                getSystemService(NotificationManager::class.java).notify(21,builder.setContentTitle(title)
                    .setContentText(if(robot.connected && !robot.connecting) session.activity else robot.status)
                    .setStyle(Notification.BigTextStyle().bigText(robot.status)).build())
                handler.postDelayed(this,1000)
            }
        }
    }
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
        val builder = Notification.Builder(this, "robot-session")
            .setSmallIcon(android.R.drawable.ic_media_play).setContentTitle("Connecting to Cozmo")
            .setContentText("Waiting for a reply from Cozmo…")
            .setContentIntent(open).setOngoing(true)
            .addAction(Notification.Action.Builder(null, "Stop", action("stop", 1)).build())
            .addAction(Notification.Action.Builder(null, "Disconnect", action("disconnect", 2)).build())
        notificationBuilder=builder
        val notification=builder.build()
        if (Build.VERSION.SDK_INT >= 29) startForeground(21, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE)
        else startForeground(21, notification)
        if (intent.action == "stop") session.pause("Stopped from notification") else session.start()
        handler.removeCallbacks(updateStatus)
        handler.post(updateStatus)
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
        notificationBuilder=null
        wake?.let { if (it.isHeld) it.release() }; wake = null
        wifi?.let { if (it.isHeld) it.release() }; wifi = null
        super.onDestroy()
    }
}
