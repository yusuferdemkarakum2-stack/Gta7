package com.gta7.mobile

import android.app.Activity
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Color
import android.opengl.GLES20
import android.opengl.GLSurfaceView
import android.opengl.Matrix
import android.os.Bundle
import android.view.MotionEvent
import android.view.View
import android.widget.FrameLayout
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.max
import kotlin.math.sqrt

class MainActivity : Activity() {
    private lateinit var game: GameView
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.decorView.systemUiVisibility = (View.SYSTEM_UI_FLAG_FULLSCREEN or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY)
        game = GameView(this)
        setContentView(game)
    }
    override fun onPause() { super.onPause(); game.pauseGame() }
    override fun onResume() { super.onResume(); game.resumeGame() }
}

private class GameView(context: Context) : FrameLayout(context) {
    private val glView = GLSurfaceView(context)
    private val scene = CityRenderer()
    private val hud = JoystickHud(context) { x, y -> scene.setJoystick(x, y) }
    init {
        glView.setEGLContextClientVersion(2)
        glView.setRenderer(scene)
        glView.renderMode = GLSurfaceView.RENDERMODE_CONTINUOUSLY
        addView(glView, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        addView(hud, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
    }
    fun pauseGame() = glView.onPause()
    fun resumeGame() = glView.onResume()
}

private class JoystickHud(context: Context, private val onMove: (Float, Float) -> Unit) : View(context) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val density = resources.displayMetrics.density
    private val radius get() =  sixtyFive * density
    private val sixtyFive = 65f
    private var stickX = 0f
    private var stickY = 0f
    private var active = false
    private val centerX get() = 100f * density
    private val centerY get() = height - 105f * density

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        paint.color = Color.argb(85, 15, 20, 28)
        canvas.drawCircle(centerX, centerY, radius, paint)
        paint.color = Color.argb(145, 220, 230, 240)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 2.5f * density
        canvas.drawCircle(centerX, centerY, radius, paint)
        paint.style = Paint.Style.FILL
        paint.color = Color.argb(185, 235, 240, 245)
        canvas.drawCircle(centerX + stickX * radius * 0.62f, centerY + stickY * radius * 0.62f, radius * 0.38f, paint)
        paint.color = Color.WHITE
        paint.textSize = 12f * density
        canvas.drawText("HAREKET", centerX - 28f * density, centerY + radius + 20f * density, paint)
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        val dx = event.x - centerX
        val dy = event.y - centerY
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_MOVE -> {
                if (event.actionMasked == MotionEvent.ACTION_DOWN && (dx * dx + dy * dy) > radius * radius * 2.2f) return false
                active = true
                val length = sqrt(dx * dx + dy * dy).coerceAtLeast(1f)
                val scale = (length / radius).coerceAtMost(1f)
                stickX = dx / length * scale
                stickY = dy / length * scale
                onMove(stickX, stickY)
                invalidate()
                return true
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                active = false
                stickX = 0f; stickY = 0f
                onMove(0f, 0f)
                invalidate()
                return true
            }
        }
        return active
    }
}

private class CityRenderer : GLSurfaceView.Renderer {
    @Volatile private var playerX = 0f
    @Volatile private var playerZ = 1f
    @Volatile private var joystickX = 0f
    @Volatile private var joystickY = 0f
    private var program = 0
    private var positionHandle = 0
    private var colorHandle = 0
    private var matrixHandle = 0
    private val projection = FloatArray(16)
    private val view = FloatArray(16)
    private val vp = FloatArray(16)
    private val model = FloatArray(16)
    private val mvp = FloatArray(16)
    private val vertices = floatArrayOf(
        -0.5f,-0.5f,0.5f, 0.5f,-0.5f,0.5f, 0.5f,0.5f,0.5f, -0.5f,-0.5f,0.5f, 0.5f,0.5f,0.5f, -0.5f,0.5f,0.5f,
        0.5f,-0.5f,-0.5f, -0.5f,-0.5f,-0.5f, -0.5f,0.5f,-0.5f, 0.5f,-0.5f,-0.5f, -0.5f,0.5f,-0.5f, 0.5f,0.5f,-0.5f,
        -0.5f,-0.5f,-0.5f, -0.5f,-0.5f,0.5f, -0.5f,0.5f,0.5f, -0.5f,-0.5f,-0.5f, -0.5f,0.5f,0.5f, -0.5f,0.5f,-0.5f,
        0.5f,-0.5f,0.5f, 0.5f,-0.5f,-0.5f, 0.5f,0.5f,-0.5f, 0.5f,-0.5f,0.5f, 0.5f,0.5f,-0.5f, 0.5f,0.5f,0.5f,
        -0.5f,0.5f,0.5f, 0.5f,0.5f,0.5f, 0.5f,0.5f,-0.5f, -0.5f,0.5f,0.5f, 0.5f,0.5f,-0.5f, -0.5f,0.5f,-0.5f,
        -0.5f,-0.5f,-0.5f, 0.5f,-0.5f,-0.5f, 0.5f,-0.5f,0.5f, -0.5f,-0.5f,-0.5f, 0.5f,-0.5f,0.5f, -0.5f,-0.5f,0.5f
    )
    private val vertexBuffer: FloatBuffer = ByteBuffer.allocateDirect(vertices.size * 4).order(ByteOrder.nativeOrder()).asFloatBuffer().apply { put(vertices); position(0) }

    fun setJoystick(x: Float, y: Float) { joystickX = x; joystickY = y }

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        GLES20.glClearColor(0.48f, 0.72f, 0.88f, 1f)
        GLES20.glEnable(GLES20.GL_DEPTH_TEST)
        val vs = "uniform mat4 uMVP; attribute vec3 aPosition; attribute vec4 aColor; varying vec4 vColor; void main(){ gl_Position=uMVP*vec4(aPosition,1.0); vColor=aColor; }"
        val fs = "precision mediump float; varying vec4 vColor; void main(){ gl_FragColor=vColor; }"
        val v = shader(GLES20.GL_VERTEX_SHADER, vs)
        val f = shader(GLES20.GL_FRAGMENT_SHADER, fs)
        program = GLES20.glCreateProgram()
        GLES20.glAttachShader(program, v); GLES20.glAttachShader(program, f); GLES20.glLinkProgram(program)
        positionHandle = GLES20.glGetAttribLocation(program, "aPosition")
        colorHandle = GLES20.glGetAttribLocation(program, "aColor")
        matrixHandle = GLES20.glGetUniformLocation(program, "uMVP")
    }

    override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
        GLES20.glViewport(0, 0, width, height)
        Matrix.perspectiveM(projection, 0, 58f, width.toFloat() / max(1, height), 0.1f, 100f)
    }

    override fun onDrawFrame(gl: GL10?) {
        playerX = (playerX + joystickX * 0.075f).coerceIn(-10f, 10f)
        playerZ = (playerZ + joystickY * 0.075f).coerceIn(-8f, 18f)
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT or GLES20.GL_DEPTH_BUFFER_BIT)
        val x = playerX; val z = playerZ
        // Third-person follow camera, similar in feel to classic open-world mobile games.
        Matrix.setLookAtM(view, 0, x, 7.5f, z + 11f, x, 0.5f, z - 5f, 0f, 1f, 0f)
        Matrix.multiplyMM(vp, 0, projection, 0, view, 0)
        GLES20.glUseProgram(program)
        vertexBuffer.position(0)
        GLES20.glVertexAttribPointer(positionHandle, 3, GLES20.GL_FLOAT, false, 0, vertexBuffer)
        GLES20.glEnableVertexAttribArray(positionHandle)
        GLES20.glEnableVertexAttribArray(colorHandle)
        cube(0f,-0.35f,0f,32f,0.5f,42f,0.25f,0.29f,0.32f)
        cube(0f,-0.08f,0f,5.8f,0.08f,42f,0.12f,0.13f,0.15f)
        for (i in -2..2) cube(i*2.7f,0.01f,0f,0.07f,0.025f,42f,0.92f,0.83f,0.42f)
        for (side in listOf(-1f,1f)) for (i in 0..8) {
            val bz = -17f + i*4.5f
            val h = 2.5f + ((i*7)%5)*0.8f
            val bx = side*(5.2f+(i%3)*1.4f)
            cube(bx,h/2f,bz,2.8f,h,3.2f,if(i%2==0)0.62f else 0.48f,if(i%3==0)0.57f else 0.53f,0.48f)
            cube(bx,h+0.04f,bz,2.85f,0.12f,3.25f,0.28f,0.31f,0.34f)
            for (floor in 0 until (h/0.8f).toInt()) cube(bx,0.5f+floor*0.8f,bz+1.615f,0.42f,0.34f,0.035f,0.22f,0.72f,0.88f)
        }
        // Original placeholder player model; not a GTA character or copied asset.
        cube(x,0.58f,z,0.62f,1.05f,0.42f,0.12f,0.22f,0.82f)
        cube(x,1.28f,z,0.42f,0.42f,0.42f,0.88f,0.65f,0.48f)
    }

    private fun cube(x: Float,y: Float,z: Float,sx: Float,sy: Float,sz: Float,r: Float,g: Float,b: Float) {
        Matrix.setIdentityM(model,0)
        Matrix.translateM(model,0,x,y,z); Matrix.scaleM(model,0,sx,sy,sz)
        Matrix.multiplyMM(mvp,0,vp,0,model,0)
        GLES20.glUniformMatrix4fv(matrixHandle,1,false,mvp,0)
        val colors=FloatArray(36*4)
        for(i in 0 until 36) {
            val shade=if(i/6==4)1.18f else if(i/6==5)0.62f else 0.86f
            colors[i*4]=(r*shade).coerceAtMost(1f); colors[i*4+1]=(g*shade).coerceAtMost(1f)
            colors[i*4+2]=(b*shade).coerceAtMost(1f); colors[i*4+3]=1f
        }
        val cb=ByteBuffer.allocateDirect(colors.size*4).order(ByteOrder.nativeOrder()).asFloatBuffer()
        cb.put(colors).position(0)
        GLES20.glVertexAttribPointer(colorHandle,4,GLES20.GL_FLOAT,false,0,cb)
        GLES20.glDrawArrays(GLES20.GL_TRIANGLES,0,36)
    }

    private fun shader(type:Int,source:String):Int {
        val s=GLES20.glCreateShader(type)
        GLES20.glShaderSource(s,source); GLES20.glCompileShader(s)
        return s
    }
}
