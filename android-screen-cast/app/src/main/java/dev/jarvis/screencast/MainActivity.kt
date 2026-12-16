package dev.jarvis.screencast

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import android.graphics.drawable.GradientDrawable
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast

class MainActivity : Activity() {
    private val projectionRequest = 7021
    private val audioPermissionRequest = 7022
    private val statusHandler = Handler(Looper.getMainLooper())
    private var pendingAudioStart: Runnable? = null
    private lateinit var sessionStatus: TextView
    private lateinit var sessionDetail: TextView
    private lateinit var orb: SignalOrb
    private lateinit var voiceButton: Button
    private lateinit var castButton: Button
    private lateinit var castStatus: TextView

    private fun sessionState(): String =
        getSharedPreferences("friday_voice_session", MODE_PRIVATE)
            .getString("state", "IDLE") ?: "IDLE"

    private fun writeSessionState(state: String, detail: String) {
        getSharedPreferences("friday_voice_session", MODE_PRIVATE).edit()
            .putString("state", state)
            .putString("detail", detail)
            .putLong("updated_at", System.currentTimeMillis())
            .apply()
    }

    private fun refreshSessionStatus() {
        val prefs = getSharedPreferences("friday_voice_session", MODE_PRIVATE)
        val state = prefs.getString("state", "IDLE") ?: "IDLE"
        val detail = prefs.getString("detail", "Start FRIDAY in Termux, then connect.") ?: ""
        sessionStatus.text = state.replace('_', ' ')
        sessionDetail.text = detail
        val connected = state == "CONNECTED"
        orb.setActive(connected || state == "CONNECTING")
        voiceButton.text = if (connected || state == "CONNECTING") "END VOICE SESSION" else "START VOICE SESSION"
        sessionStatus.setTextColor(getColorCompat(
            when (state) {
                "CONNECTED" -> 0xFF65E6C4.toInt()
                "CONNECTING" -> 0xFFFFD166.toInt()
                "FAILED" -> 0xFFFF7777.toInt()
                else -> 0xFF9BAEC7.toInt()
            }
        ))
        if (state == "CONNECTING" || state == "CONNECTED") {
            statusHandler.postDelayed(statusPoll, 1000L)
        }
    }

    private val statusPoll = object : Runnable {
        override fun run() = refreshSessionStatus()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = 0xFF070D18.toInt()
        window.navigationBarColor = 0xFF070D18.toInt()
        if (Build.VERSION.SDK_INT >= 23) {
            window.decorView.systemUiVisibility = 0
        }

        val page = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(22), dp(20), dp(22), dp(28))
            background = solid(0xFF070D18.toInt())
        }

        val top = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val brand = TextView(this).apply {
            text = "F R I D A Y"
            textSize = 13f
            letterSpacing = 0.24f
            setTextColor(0xFF69D9F4.toInt())
            typeface = android.graphics.Typeface.DEFAULT_BOLD
        }
        top.addView(brand, LinearLayout.LayoutParams(0, -2, 1f))
        top.addView(pill("ANDROID COMPANION"))
        page.addView(top)
        page.addView(space(26))

        page.addView(label("YOUR PERSONAL AI", 11f, 0xFF7187A4.toInt(), true))
        page.addView(space(5))
        page.addView(label("Hello, Captain.", 30f, 0xFFF2F7FF.toInt(), true))
        page.addView(space(4))
        page.addView(label("I'm ready when you are.", 15f, 0xFF9BAEC7.toInt()))
        page.addView(space(10))

        val orbFrame = FrameLayout(this).apply {
            layoutParams = LinearLayout.LayoutParams(-1, dp(206))
        }
        orb = SignalOrb(this)
        orbFrame.addView(orb, FrameLayout.LayoutParams(dp(190), dp(190), Gravity.CENTER))
        page.addView(orbFrame)

        val voiceCard = card()
        val voiceHeader = row()
        voiceHeader.addView(label("VOICE LINK", 12f, 0xFF69D9F4.toInt(), true),
            LinearLayout.LayoutParams(0, -2, 1f))
        sessionStatus = label("IDLE", 12f, 0xFF9BAEC7.toInt(), true)
        voiceHeader.addView(sessionStatus)
        voiceCard.addView(voiceHeader)
        voiceCard.addView(space(10))
        sessionDetail = label("Start FRIDAY in Termux, then connect your microphone and speaker.", 14f, 0xFFB8C7DA.toInt())
        voiceCard.addView(sessionDetail)
        voiceCard.addView(space(15))
        voiceButton = actionButton("START VOICE SESSION", true) {
            if (sessionState() == "CONNECTED" || sessionState() == "CONNECTING") stopVoiceSession()
            else startVoiceSession()
        }
        voiceCard.addView(voiceButton, LinearLayout.LayoutParams(-1, dp(52)))
        page.addView(voiceCard)

        page.addView(space(14))
        page.addView(label("DEVICE CAPABILITIES", 11f, 0xFF7187A4.toInt(), true))
        page.addView(space(9))

        val controlCard = card()
        controlCard.addView(label("SCREEN CONTROL", 16f, 0xFFF2F7FF.toInt(), true))
        controlCard.addView(space(4))
        controlCard.addView(label("Allow FRIDAY to interact with apps only when you enable the Android accessibility service.", 13f, 0xFF9BAEC7.toInt()))
        controlCard.addView(space(12))
        controlCard.addView(actionButton("OPEN SCREEN CONTROL SETTINGS", false) {
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        })
        page.addView(controlCard)

        page.addView(space(12))
        val castCard = card()
        val castHeader = row()
        castHeader.addView(label("LIVE SCREEN CAST", 16f, 0xFFF2F7FF.toInt()),
            LinearLayout.LayoutParams(0, -2, 1f))
        castStatus = label("OFF", 11f, 0xFF9BAEC7.toInt(), true)
        castHeader.addView(castStatus)
        castCard.addView(castHeader)
        castCard.addView(space(4))
        castCard.addView(label("Share your screen with FRIDAY after Android permission is granted.", 13f, 0xFF9BAEC7.toInt()))
        castCard.addView(space(12))
        castButton = actionButton("START LIVE CAST", false) { if (castButton.text.toString().startsWith("STOP")) stopLiveCast() else requestLiveCast() }
        castCard.addView(castButton)
        page.addView(castCard)

        page.addView(space(18))
        page.addView(label("LOCAL CONNECTION", 11f, 0xFF7187A4.toInt(), true))
        page.addView(space(7))
        val connection = card()
        connection.addView(label("Termux audio bridge     127.0.0.1:21344", 12f, 0xFF9BAEC7.toInt()))
        connection.addView(space(7))
        connection.addView(label("Device control              127.0.0.1:21345", 12f, 0xFF9BAEC7.toInt()))
        page.addView(connection)
        page.addView(space(18))
        page.addView(label("FRIDAY  •  PRIVATE LOCAL DEVICE LINK", 10f, 0xFF536982.toInt(), true).apply {
            gravity = Gravity.CENTER
        })

        val scroll = ScrollView(this).apply {
            isFillViewport = true
            clipToPadding = false
            setBackgroundColor(0xFF070D18.toInt())
            addView(page)
        }
        setContentView(scroll)
        refreshSessionStatus()
    }

    private fun card(): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(16), dp(15), dp(16), dp(16))
        background = rounded(0xFF101B2B.toInt(), dp(18), 0xFF20334A.toInt())
    }

    private fun row() = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
    }

    private fun label(textValue: String, size: Float, color: Int, bold: Boolean = false) =
        TextView(this).apply {
            text = textValue
            textSize = size
            setTextColor(color)
            if (bold) typeface = android.graphics.Typeface.DEFAULT_BOLD
        }

    private fun pill(textValue: String) = TextView(this).apply {
        text = textValue
        textSize = 9f
        letterSpacing = 0.08f
        setTextColor(0xFF69D9F4.toInt())
        setPadding(dp(10), dp(7), dp(10), dp(7))
        background = rounded(0xFF112A3A.toInt(), dp(20), 0xFF24516A.toInt())
    }

    private fun actionButton(textValue: String, primary: Boolean, action: () -> Unit) =
        Button(this).apply {
            text = textValue
            textSize = 12f
            letterSpacing = 0.04f
            isAllCaps = false
            typeface = android.graphics.Typeface.DEFAULT_BOLD
            setTextColor(if (primary) 0xFF06121D.toInt() else 0xFF75DFF5.toInt())
            background = rounded(
                if (primary) 0xFF69D9F4.toInt() else 0xFF14283A.toInt(),
                dp(13),
                if (primary) 0xFF69D9F4.toInt() else 0xFF31516A.toInt()
            )
            stateListAnimator = null
            setOnClickListener { action() }
        }

    private fun space(height: Int) = View(this).apply {
        layoutParams = LinearLayout.LayoutParams(1, dp(height))
    }

    private fun solid(color: Int) = GradientDrawable().apply { setColor(color) }
    private fun rounded(color: Int, radius: Int, stroke: Int) = GradientDrawable().apply {
        setColor(color)
        cornerRadius = radius.toFloat()
        setStroke(dp(1), stroke)
    }
    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()
    private fun getColorCompat(color: Int) = color

    private fun startVoiceSession() {
        if (checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(android.Manifest.permission.RECORD_AUDIO), audioPermissionRequest)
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
            if (Build.VERSION.SDK_INT >= 26) startForegroundService(bridge) else startService(bridge)
            pendingAudioStart?.let { statusHandler.removeCallbacks(it) }
            val task = Runnable {
                try {
                    OwnerCallAudioService.start(this, "Hello, Captain. FRIDAY is online. How can I help?")
                    writeSessionState("CONNECTING", "Connecting to the Termux FRIDAY audio bridge...")
                    refreshSessionStatus()
                } catch (error: Exception) {
                    writeSessionState("FAILED", "Could not start voice session: ${error.javaClass.simpleName}")
                    refreshSessionStatus()
                }
            }
            pendingAudioStart = task
            statusHandler.postDelayed(task, 1000L)
        } catch (error: Exception) {
            writeSessionState("FAILED", "Could not start FRIDAY services: ${error.javaClass.simpleName}")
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

    private fun requestLiveCast() {
        val manager = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        startActivityForResult(manager.createScreenCaptureIntent(), projectionRequest)
    }

    private fun stopLiveCast() {
        stopService(Intent(this, ScreenCastService::class.java))
        castStatus.text = "OFF"
        castButton.text = "START LIVE CAST"
        Toast.makeText(this, "Live cast stopped.", Toast.LENGTH_SHORT).show()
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

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == audioPermissionRequest) {
            if (grantResults.isNotEmpty() && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                startVoiceSessionServices()
            } else {
                writeSessionState("FAILED", "Microphone permission is required for voice conversations.")
                refreshSessionStatus()
            }
        }
    }

    @Deprecated("Activity result API retained for Android 10 compatibility")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode != projectionRequest) return
        if (resultCode != RESULT_OK || data == null) {
            Toast.makeText(this, "Screen-capture permission was not granted.", Toast.LENGTH_SHORT).show()
            return
        }
        val service = Intent(this, ScreenCastService::class.java).apply {
            action = ScreenCastService.ACTION_START
            putExtra(ScreenCastService.EXTRA_RESULT_CODE, resultCode)
            putExtra(ScreenCastService.EXTRA_RESULT_DATA, data)
        }
        if (Build.VERSION.SDK_INT >= 26) startForegroundService(service) else startService(service)
        castStatus.text = "REQUESTED"
        castButton.text = "STOP LIVE CAST"
        Toast.makeText(this, "Live cast starting.", Toast.LENGTH_SHORT).show()
    }

    private inner class SignalOrb(context: Context) : View(context) {
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        private var active = false
        fun setActive(value: Boolean) {
            active = value
            invalidate()
        }
        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val cx = width / 2f
            val cy = height / 2f
            val scale = resources.displayMetrics.density
            val radius = 54f * scale
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = 1.2f * scale
            paint.color = if (active) 0x8869D9F4.toInt() else 0x444E7898
            canvas.drawCircle(cx, cy, radius + 28f * scale, paint)
            paint.color = if (active) 0x5578E8FF.toInt() else 0x223F7090
            canvas.drawCircle(cx, cy, radius + 16f * scale, paint)
            paint.style = Paint.Style.FILL
            paint.shader = RadialGradient(
                cx, cy, radius,
                intArrayOf(0xFFB8F5FF.toInt(), 0xFF43B9E5.toInt(), 0xFF123A5A.toInt(), 0xFF0B1728.toInt()),
                floatArrayOf(0f, 0.38f, 0.78f, 1f),
                Shader.TileMode.CLAMP
            )
            canvas.drawCircle(cx, cy, radius, paint)
            paint.shader = null
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = 2f * scale
            paint.color = if (active) 0xFFB7F4FF.toInt() else 0xFF4B91B2.toInt()
            canvas.drawCircle(cx, cy, radius + 4f * scale, paint)
            paint.style = Paint.Style.FILL
            paint.color = 0xFFEAFBFF.toInt()
            paint.textAlign = Paint.Align.CENTER
            paint.textSize = 10f * scale
            paint.typeface = android.graphics.Typeface.DEFAULT_BOLD
            canvas.drawText("F R I D A Y", cx, cy + 4f * scale, paint)
            paint.textSize = 8f * scale
            paint.color = 0xFF9DC9DD.toInt()
            canvas.drawText(if (active) "LISTENING" else "STANDBY", cx, cy + 20f * scale, paint)
        }
    }
}
