package com.gta7.mobile

import android.app.Activity
import android.opengl.GLES20
import android.opengl.GLSurfaceView
import android.opengl.Matrix
import android.os.Bundle
import android.view.MotionEvent
import android.view.View
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.max

class MainActivity : Activity() {
    private lateinit var game: GameView
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.decorView.systemUiVisibility = (View.SYSTEM_UI_FLAG_FULLSCREEN or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY)
        game = GameView(this)
        setContentView(game)
    }
    override fun onPause() { super.onPause(); game.onPause() }
    override fun onResume() { super.onResume(); game.onResume() }
}

private class GameView : GLSurfaceView {
    private val scene: CityRenderer
    private var lastX = 0f
    private var lastY = 0f
    constructor(context: android.content.Context) : super(context)
    init {
        setEGLContextClientVersion(2)
        scene = CityRenderer()
        setRenderer(scene)
        renderMode = RENDERMODE_CONTINUOUSLY
    }
    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.action) {
            MotionEvent.ACTION_DOWN -> { lastX = event.x; lastY = event.y; return true }
            MotionEvent.ACTION_MOVE -> {
                val dx = (event.x - lastX) / max(1f, width.toFloat())
                val dy = (event.y - lastY) / max(1f, height.toFloat())
                scene.move(dx * 15f, dy * 15f)
                lastX = event.x; lastY = event.y
                return true
            }
        }
        return true
    }
}

// A real OpenGL ES 2.0 scene: perspective camera, 3D buildings, road and a movable player.
private class CityRenderer : GLSurfaceView.Renderer {
    @Volatile private var playerX = 0f
    @Volatile private var playerZ = 1f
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
        -0.5f,-0.5f, 0.5f,  0.5f,-0.5f, 0.5f,  0.5f,0.5f,0.5f,  -0.5f,-0.5f,0.5f, 0.5f,0.5f,0.5f, -0.5f,0.5f,0.5f,
        0.5f,-0.5f,-0.5f, -0.5f,-0.5f,-0.5f, -0.5f,0.5f,-0.5f, 0.5f,-0.5f,-0.5f, -0.5f,0.5f,-0.5f, 0.5f,0.5f,-0.5f,
        -0.5f,-0.5f,-0.5f, -0.5f,-0.5f,0.5f, -0.5f,0.5f,0.5f, -0.5f,-0.5f,-0.5f, -0.5f,0.5f,0.5f, -0.5f,0.5f,-0.5f,
        0.5f,-0.5f,0.5f, 0.5f,-0.5f,-0.5f, 0.5f,0.5f,-0.5f, 0.5f,-0.5f,0.5f, 0.5f,0.5f,-0.5f, 0.5f,0.5f,0.5f,
        -0.5f,0.5f,0.5f, 0.5f,0.5f,0.5f, 0.5f,0.5f,-0.5f, -0.5f,0.5f,0.5f, 0.5f,0.5f,-0.5f, -0.5f,0.5f,-0.5f,
        -0.5f,-0.5f,-0.5f, 0.5f,-0.5f,-0.5f, 0.5f,-0.5f,0.5f, -0.5f,-0.5f,-0.5f, 0.5f,-0.5f,0.5f, -0.5f,-0.5f,0.5f
    )
    private val vertexBuffer: FloatBuffer = ByteBuffer.allocateDirect(vertices.size * 4).order(ByteOrder.nativeOrder()).asFloatBuffer().apply { put(vertices); position(0) }

    fun move(dx: Float, dz: Float) {
        playerX = (playerX + dx).coerceIn(-10f, 10f)
        playerZ = (playerZ + dz).coerceIn(-8f, 18f)
    }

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
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT or GLES20.GL_DEPTH_BUFFER_BIT)
        val x = playerX; val z = playerZ
        Matrix.setLookAtM(view, 0, x, 7.5f, z + 11f, x, 0.5f, z - 5f, 0f, 1f, 0f)
        Matrix.multiplyMM(vp, 0, projection, 0, view, 0)
        GLES20.glUseProgram(program)
        vertexBuffer.position(0)
        GLES20.glVertexAttribPointer(positionHandle, 3, GLES20.GL_FLOAT, false, 0, vertexBuffer)
        GLES20.glEnableVertexAttribArray(positionHandle)
        GLES20.glEnableVertexAttribArray(colorHandle)
        cube(0f, -0.35f, 0f, 32f, 0.5f, 42f, 0.25f, 0.29f, 0.32f)
        cube(0f, -0.08f, 0f, 5.8f, 0.08f, 42f, 0.12f, 0.13f, 0.15f)
        for (i in -2..2) {
            cube(i * 2.7f, 0.01f, 0f, 0.07f, 0.025f, 42f, 0.92f, 0.83f, 0.42f)
        }
        for (side in listOf(-1f, 1f)) {
            for (i in 0..8) {
                val bz = -17f + i * 4.5f
                val height = 2.5f + ((i * 7) % 5) * 0.8f
                val bx = side * (5.2f + (i % 3) * 1.4f)
                cube(bx, height / 2f, bz, 2.8f, height, 3.2f,
                    if (i % 2 == 0) 0.62f else 0.48f, if (i % 3 == 0) 0.57f else 0.53f, 0.48f)
                cube(bx, height + 0.04f, bz, 2.85f, 0.12f, 3.25f, 0.28f, 0.31f, 0.34f)
                for (floor in 0 until (height / 0.8f).toInt()) {
                    cube(bx, 0.5f + floor * 0.8f, bz + 1.615f, 0.42f, 0.34f, 0.035f, 0.22f, 0.72f, 0.88f)
                }
            }
        }
        // Player body and head
        cube(x, 0.58f, z, 0.62f, 1.05f, 0.42f, 0.12f, 0.22f, 0.82f)
        cube(x, 1.28f, z, 0.42f, 0.42f, 0.42f, 0.88f, 0.65f, 0.48f)
    }

    private fun cube(x: Float, y: Float, z: Float, sx: Float, sy: Float, sz: Float, r: Float, g: Float, b: Float) {
        Matrix.setIdentityM(model, 0)
        Matrix.translateM(model, 0, x, y, z)
        Matrix.scaleM(model, 0, sx, sy, sz)
        Matrix.multiplyMM(mvp, 0, vp, 0, model, 0)
        GLES20.glUniformMatrix4fv(matrixHandle, 1, false, mvp, 0)
        val colors = FloatArray(36 * 4)
        for (i in 0 until 36) {
            val shade = if (i / 6 == 4) 1.18f else if (i / 6 == 5) 0.62f else 0.86f
            colors[i * 4] = (r * shade).coerceAtMost(1f)
            colors[i * 4 + 1] = (g * shade).coerceAtMost(1f)
            colors[i * 4 + 2] = (b * shade).coerceAtMost(1f)
            colors[i * 4 + 3] = 1f
        }
        val cb = ByteBuffer.allocateDirect(colors.size * 4).order(ByteOrder.nativeOrder()).asFloatBuffer()
        cb.put(colors).position(0)
        GLES20.glVertexAttribPointer(colorHandle, 4, GLES20.GL_FLOAT, false, 0, cb)
        GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, 36)
    }

    private fun shader(type: Int, source: String): Int {
        val s = GLES20.glCreateShader(type)
        GLES20.glShaderSource(s, source); GLES20.glCompileShader(s)
        return s
    }
}
