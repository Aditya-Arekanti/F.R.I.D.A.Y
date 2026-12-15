package dev.jarvis.screencast

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast

class MainActivity : Activity() {
    private val projectionRequest = 7021
    private val audioPermissionRequest = 7022

    private lateinit var sessionStatus: TextView
    private val statusHandler = Handler(Looper.getMainLooper())
    private var pendingAudioStart: Runnable? = null

    private fun sessionState(): String =
        getSharedPreferences("friday_voice_session", MODE_PRIVATE)
            .getString("state", "IDLE") ?: "IDLE"

    private fun writeSessionState(state: String, detail: String) {
        getSharedPreferences("friday_voice_session", MODE_PRIVATE)
            .edit()
            .putString("state", state)
            .putString("detail", detail)
            .putLong("updated_at", System.currentTimeMillis())
            .apply()
    }

    private fun refreshSessionStatus() {
        val prefs = getSharedPreferences("friday_voice_session", MODE_PRIVATE)
        val state = prefs.getString("state", "IDLE") ?: "IDLE"
        val detail = prefs.getString(
            "detail",
            "Start the FRIDAY process in Termux, then start a voice session."
        ) ?: ""

        sessionStatus.text = "Voice session: $state\n$detail"
    }

    private val statusPoll = object : Runnable {
        override fun run() {
            refreshSessionStatus()
            if (sessionState() == "CONNECTING" ||
                sessionState() == "CONNECTED") {
                statusHandler.postDelayed(this, 1000L)
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.TOP
            setPadding(32, 32, 32, 32)
        }

        val heading = TextView(this).apply {
            text = "F.R.I.D.A.Y.\nAndroid Companion"
            textSize = 25f
            setPadding(0, 0, 0, 18)
        }
        layout.addView(heading)

        val description = TextView(this).apply {
            text = "Direct on-device voice assistant.\n\n" +
                "Start FRIDAY in Termux first. Then start a voice session here. " +
                "FRIDAY uses your microphone and speaker directly. " +
                "No fake phone number, SIM selection, or Phone app is needed.\n\n" +
                "Audio bridge: 127.0.0.1:21344\n" +
                "Local control: 127.0.0.1:21345"
            textSize = 16f
            setPadding(0, 0, 0, 20)
        }
        layout.addView(description)

        sessionStatus = TextView(this).apply {
            textSize = 17f
            setPadding(0, 12, 0, 22)
        }
        layout.addView(sessionStatus)

        layout.addView(button("START FRIDAY VOICE SESSION") {
            startVoiceSession()
        })

        layout.addView(button("END FRIDAY VOICE SESSION") {
            stopVoiceSession()
        })

        layout.addView(button("ENABLE SCREEN CONTROL") {
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        })

        layout.addView(button("START LIVE CAST") {
            val manager = getSystemService(
                Context.MEDIA_PROJECTION_SERVICE
            ) as MediaProjectionManager

            startActivityForResult(
                manager.createScreenCaptureIntent(),
                projectionRequest
            )
        })

        layout.addView(button("STOP LIVE CAST") {
            stopService(Intent(this, ScreenCastService::class.java))
            Toast.makeText(this, "Live cast stopped.", Toast.LENGTH_SHORT).show()
        })

        val scroll = ScrollView(this)
        scroll.addView(layout)
        setContentView(scroll)

        refreshSessionStatus()
    }

    private fun button(label: String, action: () -> Unit): Button =
        Button(this).apply {
            text = label
            setOnClickListener { action() }
        }

    private fun startVoiceSession() {
        if (checkSelfPermission(android.Manifest.permission.RECORD_AUDIO)
            != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(
                arrayOf(android.Manifest.permission.RECORD_AUDIO),
                audioPermissionRequest
            )
            return
        }
        startVoiceSessionServices()
    }

    private fun startVoiceSessionServices() {
        try {
            writeSessionState("CONNECTING", "Starting FRIDAY local services...")
            refreshSessionStatus()

            val bridge = Intent(this, OwnerCallBridgeService::class.java).apply {
                action = OwnerCallBridgeService.ACTION_START
            }

            if (Build.VERSION.SDK_INT >= 26) {
                startForegroundService(bridge)
            } else {
                startService(bridge)
            }

            pendingAudioStart?.let { statusHandler.removeCallbacks(it) }

            val task = Runnable {
                try {
                    OwnerCallAudioService.start(
                        this,
                        "Hello, Captain. FRIDAY is online. How can I help?"
                    )
                    writeSessionState(
                        "CONNECTING",
                        "Connecting to the Termux FRIDAY audio bridge..."
                    )
                    refreshSessionStatus()
                    statusHandler.removeCallbacks(statusPoll)
                    statusHandler.post(statusPoll)
                } catch (error: Exception) {
                    writeSessionState(
                        "FAILED",
                        "Could not start voice session: ${error.javaClass.simpleName}"
                    )
                    refreshSessionStatus()
                }
            }

            pendingAudioStart = task
            statusHandler.postDelayed(task, 1000L)

        } catch (error: Exception) {
            writeSessionState(
                "FAILED",
                "Could not start FRIDAY services: ${error.javaClass.simpleName}"
            )
            refreshSessionStatus()
        }
    }

    private fun stopVoiceSession() {
        pendingAudioStart?.let { statusHandler.removeCallbacks(it) }
        pendingAudioStart = null
        statusHandler.removeCallbacks(statusPoll)

        stopService(Intent(this, OwnerCallAudioService::class.java))
        stopService(Intent(this, OwnerCallBridgeService::class.java))

        writeSessionState("STOPPED", "Voice session stopped.")
        refreshSessionStatus()
    }

    override fun onResume() {
        super.onResume()
        statusHandler.removeCallbacks(statusPoll)
        statusHandler.post(statusPoll)
    }

    override fun onPause() {
        statusHandler.removeCallbacks(statusPoll)
        super.onPause()
    }

    override fun onDestroy() {
        statusHandler.removeCallbacksAndMessages(null)
        super.onDestroy()
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)

        if (requestCode == audioPermissionRequest) {
            if (grantResults.isNotEmpty() &&
                grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                startVoiceSessionServices()
            } else {
                writeSessionState(
                    "FAILED",
                    "Microphone permission is required for voice conversations."
                )
                refreshSessionStatus()
            }
        }
    }

    @Deprecated("Activity result API retained for Android 10 compatibility")
    override fun onActivityResult(
        requestCode: Int,
        resultCode: Int,
        data: Intent?
    ) {
        super.onActivityResult(requestCode, resultCode, data)

        if (requestCode != projectionRequest) return

        if (resultCode != RESULT_OK || data == null) {
            Toast.makeText(
                this,
                "Screen-capture permission was not granted.",
                Toast.LENGTH_SHORT
            ).show()
            return
        }

        val service = Intent(this, ScreenCastService::class.java).apply {
            action = ScreenCastService.ACTION_START
            putExtra(ScreenCastService.EXTRA_RESULT_CODE, resultCode)
            putExtra(ScreenCastService.EXTRA_RESULT_DATA, data)
        }

        if (Build.VERSION.SDK_INT >= 26) {
            startForegroundService(service)
        } else {
            startService(service)
        }

        Toast.makeText(
            this,
            "Live cast starting.",
            Toast.LENGTH_SHORT
        ).show()
    }
}
