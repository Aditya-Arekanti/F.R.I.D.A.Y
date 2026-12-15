package dev.jarvis.screencast

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.IBinder
import org.json.JSONObject
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.Executors

class OwnerCallBridgeService : Service() {
    companion object {
        const val ACTION_START = "dev.jarvis.screencast.owner.START"
        const val EXTRA_MESSAGE = "dev.jarvis.screencast.owner.MESSAGE"
        private const val CHANNEL = "friday_owner_bridge"
        private const val FOREGROUND_ID = 21343
        private const val PORT = 21345
    }

    @Volatile private var running = false
    @Volatile private var server: ServerSocket? = null
    private val workers = Executors.newSingleThreadExecutor()

    override fun onCreate() {
        super.onCreate()

        if (Build.VERSION.SDK_INT >= 26) {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.createNotificationChannel(
                NotificationChannel(
                    CHANNEL,
                    "FRIDAY local audio bridge",
                    NotificationManager.IMPORTANCE_LOW
                )
            )
        }

        val builder = if (Build.VERSION.SDK_INT >= 26) {
            Notification.Builder(this, CHANNEL)
        } else {
            Notification.Builder(this)
        }

        startForeground(
            FOREGROUND_ID,
            builder.setSmallIcon(android.R.drawable.ic_lock_idle_lock)
                .setContentTitle("FRIDAY audio bridge")
                .setContentText("Local voice-session control is active")
                .setOngoing(true)
                .build()
        )

        // Bind before returning from service creation so the socket is ready
        // before Termux asks for the audio token.
        try {
            server = ServerSocket(
                PORT,
                8,
                InetAddress.getByName("127.0.0.1")
            )
            running = true
            workers.execute { listen() }
        } catch (error: Exception) {
            android.util.Log.e("FRIDAY-BRIDGE", "Could not bind local control socket", error)
            stopSelf()
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        return START_STICKY
    }

    private fun listen() {
        try {
            while (running) {
                val socket = server?.accept() ?: break
                handle(socket)
            }
        } catch (error: Exception) {
            if (running) {
                android.util.Log.e("FRIDAY-BRIDGE", "Local control socket stopped", error)
            }
        }
    }

    private fun handle(socket: Socket) {
        socket.use { client ->
            client.soTimeout = 3000
            val line = client.getInputStream()
                .bufferedReader(Charsets.UTF_8)
                .readLine()

            val request = JSONObject(line ?: "{}")
            val response = when (request.optString("action")) {
                // Keep the Python API compatible, but deliver a real notification.
                "call" -> {
                    val message = request.optString("message", "FRIDAY has an update.")
                    OwnerAlertNotifications.show(this, message, "FRIDAY alert")
                    JSONObject().put("ok", true).put("accepted", true)
                }
                "schedule_wakeup" -> scheduleWakeup(request)
                "cancel_wakeup" -> cancelWakeup(request.optString("event_id"))
                "audio_token" -> JSONObject()
                    .put("ok", true)
                    .put("audio_token", OwnerAudioToken.get(this))
                "status" -> JSONObject()
                    .put("ok", true)
                    .put("available", true)
                else -> JSONObject()
                    .put("ok", false)
                    .put("error", "unknown_action")
            }

            val writer = client.getOutputStream().bufferedWriter(Charsets.UTF_8)
            writer.write(response.toString())
            writer.write("\n")
            writer.flush()
        }
    }

    private fun wakeIntent(eventId: String, message: String): PendingIntent {
        val intent = Intent(this, OwnerCallAlarmReceiver::class.java).apply {
            action = "dev.jarvis.screencast.owner.WAKE"
            putExtra(EXTRA_MESSAGE, message)
        }
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or
            (if (Build.VERSION.SDK_INT >= 23) PendingIntent.FLAG_IMMUTABLE else 0)
        return PendingIntent.getBroadcast(this, eventId.hashCode(), intent, flags)
    }

    private fun scheduleWakeup(request: JSONObject): JSONObject {
        val at = (request.optDouble("at_epoch", 0.0) * 1000.0).toLong()
        if (at <= System.currentTimeMillis()) {
            return JSONObject().put("ok", false).put("error", "time_must_be_future")
        }

        val id = request.optString("event_id", "friday-wakeup")
        val message = request.optString("message", "Your scheduled FRIDAY reminder.")
        val alarm = getSystemService(Context.ALARM_SERVICE) as AlarmManager

        return try {
            alarm.setExactAndAllowWhileIdle(
                AlarmManager.RTC_WAKEUP,
                at,
                wakeIntent(id, message)
            )
            JSONObject()
                .put("ok", true)
                .put("scheduled", true)
                .put("at_epoch", at / 1000)
        } catch (error: Exception) {
            JSONObject().put("ok", false).put("error", error.javaClass.simpleName)
        }
    }

    private fun cancelWakeup(id: String): JSONObject {
        val alarm = getSystemService(Context.ALARM_SERVICE) as AlarmManager
        alarm.cancel(wakeIntent(id, ""))
        return JSONObject().put("ok", true).put("cancelled", true)
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        running = false
        try {
            server?.close()
        } catch (_: Exception) {
        }
        workers.shutdownNow()
        stopForeground(true)
        super.onDestroy()
    }
}
