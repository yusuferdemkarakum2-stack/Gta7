package com.gta7.mobile

import android.app.Activity
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.opengl.Matrix
import android.os.Bundle
import android.view.Choreographer
import android.view.MotionEvent
import android.view.SurfaceView
import android.view.SurfaceHolder
import android.view.View
import android.widget.FrameLayout
import android.widget.ScrollView
import android.widget.TextView
import com.google.android.filament.Filament
import com.google.android.filament.LightManager
import com.google.android.filament.EntityManager
import com.google.android.filament.View as FilamentView
import com.google.android.filament.utils.Manipulator
import com.google.android.filament.utils.ModelViewer
import com.google.android.filament.utils.Utils
import java.nio.ByteBuffer
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin
import kotlin.math.sqrt

class MainActivity : Activity() {
    private lateinit var game: LuciaGameView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.decorView.systemUiVisibility =
            View.SYSTEM_UI_FLAG_FULLSCREEN or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or
            View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
        try {
            Filament.init()
            Utils.init()
            game = LuciaGameView(this)
            setContentView(game)
        } catch (error: Throwable) {
            showFatalError(error)
        }
    }

    private fun showFatalError(error: Throwable) {
        val details = buildString {
            appendLine("GTA 6 FAN - BASLATMA HATASI")
            appendLine()
            appendLine(error.javaClass.name + ": " + (error.message ?: "(mesaj yok)"))
            appendLine()
            error.stackTraceToString().lines().take(45).forEach { appendLine(it) }
            appendLine()
            appendLine("Hata metnini secip kopyalayarak gelistiriciye gonderebilirsin.")
        }
        val scroll = ScrollView(this)
        scroll.setBackgroundColor(Color.rgb(18, 20, 25))
        val text = TextView(this).apply {
            setTextColor(Color.WHITE)
            textSize = 13f
            setPadding(20, 24, 20, 24)
            setTextIsSelectable(true)
            text = details
        }
        scroll.addView(text)
        setContentView(scroll)
        android.util.Log.e("GTA6_FATAL", details, error)
    }

    override fun onPause() {
        if (::game.isInitialized) game.stopLoop()
        super.onPause()
    }

    override fun onResume() {
        super.onResume()
        if (::game.isInitialized) game.startLoop()
    }
}

private class LuciaGameView(context: Context) : FrameLayout(context), Choreographer.FrameCallback {
    private val surface = SurfaceView(context)
    // Free-look manipulator kept only for initial setup; we drive camera manually for third-person follow.
    private val cameraManipulator = Manipulator.Builder()
        .targetPosition(0f, 0.9f, 0f)
        .orbitHomePosition(0f, 2.4f, 4.5f)
        .viewport(max(1, surface.width), max(1, surface.height))
        .build(Manipulator.Mode.ORBIT)
    private val viewer = ModelViewer(surface, manipulator = cameraManipulator)
    private val hud = LuciaHud(context) { x, y, run ->
        inputX = x
        inputY = y
        running = run
    }

    @Volatile private var inputX = 0f
    @Volatile private var inputY = 0f
    @Volatile private var running = false

    private var playerX = 0f
    private var playerZ = 0f
    private var facing = 0f
    private var gait = 0f
    private var lastFrame = 0L
    private var loopStarted = false
    private var modelReady = false
    @Volatile private var surfaceReady = false

    private val rootBase = FloatArray(16)
    private var rootInstance = 0
    private val lightEntities = mutableListOf<Int>()
    private val boneBases = mutableMapOf<String, Pair<Int, FloatArray>>()
    private val rotation = FloatArray(16)
    private val rotated = FloatArray(16)
    private val swayRotation = FloatArray(16)
    private val translation = FloatArray(16)
    private val rootMatrix = FloatArray(16)

    // Smooth camera follow
    private var camX = 0f
    private var camY = 2.4f
    private var camZ = 4.5f
    private var lookX = 0f
    private var lookY = 0.9f
    private var lookZ = 0f

    init {
        surface.setZOrderOnTop(false)
        surface.holder.addCallback(object : SurfaceHolder.Callback {
            override fun surfaceCreated(holder: SurfaceHolder) {
                surfaceReady = holder.surface.isValid
            }
            override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {
                surfaceReady = holder.surface.isValid && width > 0 && height > 0
                if (surfaceReady) cameraManipulator.setViewport(width, height)
            }
            override fun surfaceDestroyed(holder: SurfaceHolder) {
                surfaceReady = false
            }
        })
        addView(surface, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        addView(hud, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))

        viewer.view.setBlendMode(FilamentView.BlendMode.OPAQUE)
        addLighting()
        viewer.view.setPostProcessingEnabled(false)
        val clearOptions = viewer.renderer.getClearOptions()
        clearOptions.clear = true
        // Slightly more GTA-like sky
        clearOptions.clearColor = floatArrayOf(0.42f, 0.58f, 0.72f, 1.0f)
        viewer.renderer.setClearOptions(clearOptions)
        loadLucia()
    }

    private fun addLighting() {
        val engine = viewer.engine
        val scene = viewer.scene
        fun addDirectional(r: Float, g: Float, b: Float, lux: Float, dx: Float, dy: Float, dz: Float) {
            val entity = EntityManager.get().create()
            LightManager.Builder(LightManager.Type.DIRECTIONAL)
                .color(r, g, b)
                .intensity(lux)
                .direction(dx, dy, dz)
                .castShadows(true)
                .build(engine, entity)
            scene.addEntity(entity)
            lightEntities.add(entity)
        }
        // Warm key light + cooler fill
        addDirectional(1.0f, 0.94f, 0.84f, 95000f, -0.45f, -1.0f, -0.35f)
        addDirectional(0.72f, 0.82f, 1.0f, 28000f, 0.55f, -0.35f, 0.65f)
    }

    private fun loadLucia() {
        Thread {
            try {
                val bytes = context.assets.open("models/gta_6_lucia.glb").use { it.readBytes() }
                post {
                    try {
                        viewer.loadModelGlb(ByteBuffer.wrap(bytes))
                        val asset = viewer.asset ?: error("Filament model loader could not read Lucia GLB")
                        viewer.transformToUnitCube()
                        val tm = viewer.engine.transformManager
                        rootInstance = tm.getInstance(asset.root)
                        require(rootInstance != 0) { "Lucia model root transform is missing" }
                        val base = tm.getTransform(rootInstance, FloatArray(16))
                        System.arraycopy(base, 0, rootBase, 0, 16)

                        // Lucia skeleton joints used for procedural walk cycle
                        val jointNames = listOf(
                            "root hips_239", "pelvis_33",
                            "spine lower_238", "spine upper_237",
                            "chest lower_236", "chest upper_233",
                            "leg left thigh_16", "leg left thigh twist_15",
                            "leg left knee_14", "leg left ankle_13",
                            "leg left metatarsals_12", "leg left toes_11",
                            "leg right thigh_32", "leg right thigh twist_31",
                            "leg right knee_30", "leg right ankle_29",
                            "leg right metatarsals_28", "leg right toes_27",
                            "arm left shoulder 1_60", "arm left shoulder 2_57",
                            "arm left shoulder twist_56", "arm left elbow_55",
                            "arm left wrist_53",
                            "arm right shoulder 1_94", "arm right shoulder 2_91",
                            "arm right shoulder twist_90", "arm right elbow_89",
                            "arm right wrist_87",
                            "head neck lower_232", "head neck middle_231",
                            "head neck upper_230"
                        )
                        for (name in jointNames) {
                            val entity = asset.getFirstEntityByName(name)
                            if (entity != 0) {
                                val instance = tm.getInstance(entity)
                                if (instance != 0) boneBases[name] = instance to tm.getTransform(instance, FloatArray(16))
                            }
                        }
                        require(boneBases.size >= 4) { "Lucia skeleton joints were not found" }
                        modelReady = true
                        hud.setStatus("FAN GTA 6 - LUCIA HAZIR")
                    } catch (error: Throwable) {
                        showDiagnostic("MODEL YUKLEME HATASI", error)
                    }
                }
            } catch (error: Throwable) {
                post { showDiagnostic("MODEL DOSYASI OKUNAMADI", error) }
            }
        }.start()
    }

    override fun doFrame(frameTimeNanos: Long) {
        if (!loopStarted) return
        val dt = if (lastFrame == 0L) 1f / 60f
            else ((frameTimeNanos - lastFrame) / 1_000_000_000f).coerceIn(0f, 0.05f)
        lastFrame = frameTimeNanos

        if (modelReady) {
            val ix = inputX
            val iy = inputY
            val power = sqrt(ix * ix + iy * iy).coerceAtMost(1f)
            val moving = power > 0.08f
            if (moving) {
                val speed = if (running) 3.1f else 1.65f
                val moveX = ix * speed * dt
                val moveZ = iy * speed * dt
                playerX = (playerX + moveX).coerceIn(-30f, 30f)
                playerZ = (playerZ + moveZ).coerceIn(-30f, 30f)
                facing = atan2(moveX, -moveZ)
                gait += dt * if (running) 11.2f else 7.6f
            } else {
                // Slowly settle gait so idle pose is clean
                gait *= 0.92f
            }

            updateLuciaTransform()
            updateLuciaWalk(moving)
            updateFollowCamera(dt)
        }

        if (surfaceReady && surface.holder.surface.isValid) {
            try {
                viewer.render(frameTimeNanos)
            } catch (error: Throwable) {
                showDiagnostic("GRAFIK / RENDER HATASI", error)
                stopLoop()
                android.util.Log.e("GTA6", "Filament render failed", error)
                return
            }
        }
        Choreographer.getInstance().postFrameCallback(this)
    }

    private fun updateFollowCamera(dt: Float) {
        // Third-person camera behind and slightly above Lucia
        val back = 4.2f
        val height = 2.15f
        val lookHeight = 1.05f
        val targetCamX = playerX - sin(facing) * back
        val targetCamZ = playerZ + cos(facing) * back
        val targetCamY = height
        val targetLookX = playerX
        val targetLookY = lookHeight
        val targetLookZ = playerZ

        val smooth = (1f - Math.exp((-8.0 * dt).toDouble())).toFloat()
        camX += (targetCamX - camX) * smooth
        camY += (targetCamY - camY) * smooth
        camZ += (targetCamZ - camZ) * smooth
        lookX += (targetLookX - lookX) * smooth
        lookY += (targetLookY - lookY) * smooth
        lookZ += (targetLookZ - lookZ) * smooth

        // Drive the manipulator look-at so Filament camera follows
        cameraManipulator.lookAt(camX, camY, camZ, lookX, lookY, lookZ, 0f, 1f, 0f)
        cameraManipulator.update(dt)
    }

    private fun showDiagnostic(title: String, error: Throwable) {
        val details = buildString {
            appendLine("GTA 6 FAN - " + title)
            appendLine()
            appendLine(error.javaClass.name + ": " + (error.message ?: "(mesaj yok)"))
            appendLine()
            error.stackTraceToString().lines().take(55).forEach { appendLine(it) }
            appendLine()
            appendLine("Hata metnini secip kopyalayarak sohbet ekranina gonderebilirsin.")
        }
        post {
            hud.setStatus(title)
            val scroll = ScrollView(context).apply {
                setBackgroundColor(Color.argb(245, 12, 16, 23))
                isFillViewport = true
            }
            val text = TextView(context).apply {
                setTextColor(Color.WHITE)
                textSize = 12f
                setPadding(18, 24, 18, 24)
                setTextIsSelectable(true)
                this.text = details
            }
            scroll.addView(text)
            if (childCount > 2) removeViewAt(2)
            addView(scroll, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        }
        android.util.Log.e("GTA6_DIAGNOSTIC", details, error)
    }

    private fun updateLuciaTransform() {
        if (rootInstance == 0) return
        val moving = sqrt(inputX * inputX + inputY * inputY) > 0.08f
        val bodyBob = if (moving) kotlin.math.abs(sin(gait * 2f)) * 0.018f else 0f
        val bodyRoll = if (moving) -sin(gait) * 0.55f else 0f

        Matrix.setIdentityM(translation, 0)
        Matrix.translateM(translation, 0, playerX, bodyBob, playerZ)
        Matrix.setRotateM(rotation, 0, facing * 180f / PI.toFloat(), 0f, 1f, 0f)
        Matrix.setRotateM(swayRotation, 0, bodyRoll, 0f, 0f, 1f)
        Matrix.multiplyMM(rotated, 0, rotation, 0, swayRotation, 0)
        Matrix.multiplyMM(rootMatrix, 0, rotated, 0, rootBase, 0)
        Matrix.multiplyMM(rotated, 0, translation, 0, rootMatrix, 0)
        viewer.engine.transformManager.setTransform(rootInstance, rotated)
    }

    private fun updateLuciaWalk(moving: Boolean) {
        // Full-body procedural walk / run cycle on Lucia's real skeleton
        val phase = if (moving) gait else 0f
        val wave = sin(phase)
        val opposite = sin(phase + PI.toFloat())
        val stride = if (running) 34f else 24f
        val kneeAmount = if (running) 48f else 32f
        val armAmount = if (running) 28f else 18f

        val leftThigh = wave * stride
        val rightThigh = opposite * stride
        val leftKnee = max(0f, sin(phase - 0.55f)) * kneeAmount
        val rightKnee = max(0f, sin(phase + PI.toFloat() - 0.55f)) * kneeAmount

        // Legs
        setJointRotation("leg left thigh_16", leftThigh)
        setJointRotation("leg left thigh twist_15", wave * 2.2f)
        setJointRotation("leg left knee_14", leftKnee)
        setJointRotation("leg left ankle_13", -leftKnee * 0.40f - max(0f, -wave) * 6f)
        setJointRotation("leg left metatarsals_12", max(0f, -wave) * 10f)
        setJointRotation("leg left toes_11", max(0f, -wave) * 5f)

        setJointRotation("leg right thigh_32", rightThigh)
        setJointRotation("leg right thigh twist_31", opposite * 2.2f)
        setJointRotation("leg right knee_30", rightKnee)
        setJointRotation("leg right ankle_29", -rightKnee * 0.40f - max(0f, -opposite) * 6f)
        setJointRotation("leg right metatarsals_28", max(0f, -opposite) * 10f)
        setJointRotation("leg right toes_27", max(0f, -opposite) * 5f)

        // Arms (counter swing)
        setJointRotation("arm left shoulder 1_60", -wave * armAmount)
        setJointRotation("arm left shoulder 2_57", -wave * armAmount * 0.32f)
        setJointRotation("arm left shoulder twist_56", -wave * 2.8f)
        setJointRotation("arm left elbow_55", 10f + max(0f, wave) * 10f)
        setJointRotation("arm left wrist_53", -wave * 2.5f)

        setJointRotation("arm right shoulder 1_94", -opposite * armAmount)
        setJointRotation("arm right shoulder 2_91", -opposite * armAmount * 0.32f)
        setJointRotation("arm right shoulder twist_90", -opposite * 2.8f)
        setJointRotation("arm right elbow_89", 10f + max(0f, opposite) * 10f)
        setJointRotation("arm right wrist_87", -opposite * 2.5f)

        // Torso / head subtle counter motion
        setJointRotation("pelvis_33", wave * 1.6f, 0f, 1f, 0f)
        setJointRotation("spine lower_238", -wave * 1.1f, 0f, 0f, 1f)
        setJointRotation("spine upper_237", wave * 0.70f, 0f, 0f, 1f)
        setJointRotation("chest lower_236", -wave * 0.50f, 0f, 0f, 1f)
        setJointRotation("chest upper_233", wave * 0.40f, 0f, 0f, 1f)
        setJointRotation("head neck lower_232", -wave * 0.30f, 0f, 0f, 1f)
        setJointRotation("head neck middle_231", wave * 0.18f, 0f, 0f, 1f)

        viewer.animator?.updateBoneMatrices()
    }

    private fun setJointRotation(
        name: String,
        degrees: Float,
        axisX: Float = 1f,
        axisY: Float = 0f,
        axisZ: Float = 0f
    ) {
        val joint = boneBases[name] ?: return
        Matrix.setRotateM(rotation, 0, degrees, axisX, axisY, axisZ)
        Matrix.multiplyMM(rotated, 0, joint.second, 0, rotation, 0)
        viewer.engine.transformManager.setTransform(joint.first, rotated)
    }

    fun startLoop() {
        if (loopStarted) return
        loopStarted = true
        lastFrame = 0L
        Choreographer.getInstance().postFrameCallback(this)
    }

    fun stopLoop() {
        loopStarted = false
        Choreographer.getInstance().removeFrameCallback(this)
        lastFrame = 0L
    }
}

private class LuciaHud(context: Context, private val onMove: (Float, Float, Boolean) -> Unit) : View(context) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val density = resources.displayMetrics.density
    private val radius = 64f * density
    private val centerX = 98f * density
    private val centerY get() = height - 102f * density
    private val runX get() = width - 88f * density
    private val runY get() = height - 100f * density
    private var stickX = 0f
    private var stickY = 0f
    private var active = false
    private var runHeld = false
    private var isRunning = false
    private var status = "LUCIA YUKLENIYOR..."

    fun setStatus(value: String) {
        status = value
        postInvalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        paint.style = Paint.Style.FILL
        paint.color = Color.argb(90, 8, 14, 22)
        canvas.drawRoundRect(14f * density, 10f * density, 220f * density, 42f * density, 12f, 12f, paint)
        paint.color = Color.WHITE
        paint.textSize = 12f * density
        paint.textAlign = Paint.Align.CENTER
        canvas.drawText(status, 117f * density, 30f * density, paint)

        // Virtual stick
        paint.color = Color.argb(90, 12, 18, 28)
        canvas.drawCircle(centerX, centerY, radius, paint)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 2.2f * density
        paint.color = Color.argb(180, 235, 242, 248)
        canvas.drawCircle(centerX, centerY, radius, paint)
        paint.style = Paint.Style.FILL
        paint.color = Color.argb(200, 235, 240, 246)
        canvas.drawCircle(centerX + stickX * radius * 0.62f, centerY + stickY * radius * 0.62f, radius * 0.36f, paint)

        // Run button
        paint.color = Color.argb(if (isRunning) 230 else 150, 20, 28, 40)
        canvas.drawCircle(runX, runY, 46f * density, paint)
        paint.color = Color.WHITE
        paint.textSize = 14f * density
        canvas.drawText("KOS", runX, runY + 5f * density, paint)
        paint.textAlign = Paint.Align.LEFT
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        val dx = event.x - centerX
        val dy = event.y - centerY
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                if (event.x > width * 0.68f && event.y > height * 0.58f) {
                    runHeld = true
                    isRunning = !isRunning
                    onMove(stickX, stickY, isRunning)
                    invalidate()
                    return true
                }
                if (dx * dx + dy * dy > radius * radius * 2.3f) return false
                active = true
                updateStick(dx, dy)
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                if (runHeld) return true
                if (!active) return false
                updateStick(dx, dy)
                return true
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                runHeld = false
                if (active) {
                    active = false
                    stickX = 0f
                    stickY = 0f
                }
                onMove(stickX, stickY, isRunning)
                invalidate()
                return true
            }
        }
        return active || runHeld
    }

    private fun updateStick(dx: Float, dy: Float) {
        val length = sqrt(dx * dx + dy * dy).coerceAtLeast(1f)
        val scale = (length / radius).coerceAtMost(1f)
        stickX = dx / length * scale
        stickY = dy / length * scale
        onMove(stickX, stickY, isRunning)
        invalidate()
    }
}
