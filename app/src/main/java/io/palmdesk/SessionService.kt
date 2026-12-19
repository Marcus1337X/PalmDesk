package io.palmdesk

import android.app.*
import android.content.Context
import android.content.Intent
import android.os.Build
import android.widget.Toast
import android.os.IBinder

class PalmDeskApp : Application() {
    val session by lazy { Session(this) }
}

// Android can reject either the launch or promotion under background restrictions.
internal inline fun Context.startSessionService(start: () -> Unit): Boolean {
    try {
        start()
        return true
    } catch (e: IllegalStateException) {
        if (Build.VERSION.SDK_INT < 31 || e !is ForegroundServiceStartNotAllowedException) throw e
        Toast.makeText(this,"系统限制后台运行，切换应用可能中断连接",Toast.LENGTH_LONG).show()
        return false
    }
}

class SessionService : Service() {
    private val session get() = (application as PalmDeskApp).session

    override fun onCreate() {
        super.onCreate()
        val channel = NotificationChannel("session","远程桌面会话",NotificationManager.IMPORTANCE_LOW)
        getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        val open = Intent(this,MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        val disconnect = Intent(this,SessionService::class.java).setAction(DISCONNECT)
        val notification = Notification.Builder(this,channel.id)
            .setSmallIcon(R.drawable.ic_desktop)
            .setContentTitle("PalmDesk 远程会话")
            .setContentText("点按返回远程桌面")
            .setContentIntent(PendingIntent.getActivity(this,0,open,PendingIntent.FLAG_IMMUTABLE))
            .addAction(Notification.Action.Builder(null,"断开",
                PendingIntent.getService(this,0,disconnect,PendingIntent.FLAG_IMMUTABLE)).build())
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .build()
        if (!startSessionService { startForeground(1,notification) }) stopSelf()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == DISCONNECT && session.running) session.close()
        if (!session.running) stopSelf(startId)
        return START_NOT_STICKY
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        session.close()
        stopSelf()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private companion object {
        const val DISCONNECT = "io.palmdesk.DISCONNECT"
    }
}
