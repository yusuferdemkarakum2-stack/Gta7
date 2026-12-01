package com.gta7.mobile

import android.app.Activity
import android.os.Bundle
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.view.MotionEvent
import android.view.View
import kotlin.math.min

class MainActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.decorView.systemUiVisibility = (View.SYSTEM_UI_FLAG_FULLSCREEN or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or View.SYSTEM_UI_FLAG immersiveSticky())
        setContentView(CityView())
    }
    private fun View.SYSTEM_UI_FLAG immersiveSticky(): Int = 0
}

private class CityView : View() {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private var px = 0.5f
    private var py = 0.72f
    private var downX = 0f
    private var downY = 0f
    private var moving = false

    override fun onDraw(c: Canvas) {
        super.onDraw(c)
        val w = width.toFloat(); val h = height.toFloat()
        c.drawColor(Color.rgb(105, 170, 205))
        p.color = Color.rgb(75, 135, 95); c.drawRect(0f, h*.55f, w, h, p)
        p.color = Color.rgb(75, 75, 82); c.drawRect(w*.39f, h*.35f, w*.62f, h, p)
        p.color = Color.WHITE
        for (i in 0..5) c.drawRect(w*.495f, h*(.42f+i*.1f), w*.505f, h*(.46f+i*.1f), p)
        for (i in 0..5) {
            val x = i*w/5f
            p.color = if (i%2==0) Color.rgb(165,145,125) else Color.rgb(125,135,145)
            c.drawRect(x, h*.32f, x+w*.09f, h*.57f, p)
            p.color = Color.rgb(55,65,75)
            for (j in 0..2) c.drawRect(x+8+j*18, h*.36f, x+18+j*18, h*.42f, p)
        }
        val cx = px*w; val cy = py*h
        p.color = Color.rgb(30,35,45); c.drawCircle(cx, cy, min(w,h)*.025f, p)
        p.color = Color.rgb(235,175,125); c.drawCircle(cx, cy-min(w,h)*.045f, min(w,h)*.018f, p)
        p.color = Color.WHITE; p.textSize = 28f
        c.drawText("GTA 7 • PROTOTİP", 24f, 42f, p)
        c.drawText("Ekrana dokunup karakteri hareket ettir", 24f, 76f, p)
    }
    override fun onTouchEvent(e: MotionEvent): Boolean {
        when(e.action) {
            MotionEvent.ACTION_DOWN -> { downX=e.x; downY=e.y; moving=true; return true }
            MotionEvent.ACTION_MOVE -> if(moving) {
                px=(px+(e.x-downX)/width).coerceIn(.08f,.92f)
                py=(py+(e.y-downY)/height).coerceIn(.48f,.9f)
                downX=e.x; downY=e.y; invalidate()
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> moving=false
        }
        return true
    }
}
