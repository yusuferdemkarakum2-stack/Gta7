package com.yusufai.app

import android.app.Activity
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.inputmethod.InputMethodManager
import android.content.Context
import android.widget.*
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

class MainActivity : Activity() {
    private val client = OkHttpClient.Builder()
        .callTimeout(100, TimeUnit.SECONDS).build()
    private val history = JSONArray()
    private lateinit var transcript: TextView
    private lateinit var prompt: EditText
    private lateinit var model: Spinner
    private lateinit var send: Button
    private val models = listOf(
        "GPT-OSS 20B" to "openai/gpt-oss-20b",
        "GPT-OSS 120B" to "openai/gpt-oss-120b"
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = Color.rgb(10, 8, 18)
        window.navigationBarColor = Color.rgb(10, 8, 18)
        window.decorView.systemUiVisibility = 0
        buildUi()
        addMessage("Yusuf AI", "Merhaba! Ben Yusuf AI. Bir model seçip sohbete başlayabilirsin.")
    }

    private fun buildUi() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(18), dp(18), dp(12))
            background = GradientDrawable(GradientDrawable.Orientation.TL_BR,
                intArrayOf(Color.rgb(10, 8, 18), Color.rgb(26, 12, 43)))
        }
        val header = TextView(this).apply {
            text = "YUSUF AI"
            textSize = 25f
            setTextColor(Color.WHITE)
            typeface = Typeface.create("sans-serif-black", Typeface.BOLD)
            letterSpacing = .12f
        }
        root.addView(header)
        root.addView(TextView(this).apply {
            text = "Groq destekli yapay zekâ asistanı"
            textSize = 13f
            setTextColor(Color.rgb(185, 164, 211))
            setPadding(0, dp(4), 0, dp(16))
        })

        model = Spinner(this).apply {
            adapter = ArrayAdapter(this@MainActivity, android.R.layout.simple_spinner_dropdown_item,
                models.map { it.first })
            setPadding(dp(8), dp(8), dp(8), dp(8))
        }
        root.addView(model, LinearLayout.LayoutParams(-1, dp(48)))
        transcript = TextView(this).apply {
            textSize = 15f
            setTextColor(Color.rgb(240, 235, 248))
            setPadding(dp(12), dp(12), dp(12), dp(12))
            gravity = Gravity.TOP
            background = rounded(Color.rgb(25, 19, 37), dp(16))
        }
        val scroll = ScrollView(this).apply { addView(transcript) }
        root.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f).apply {
            topMargin = dp(14); bottomMargin = dp(12)
        })

        val composer = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER }
        prompt = EditText(this).apply {
            hint = "Mesajını yaz..."
            textSize = 15f
            setTextColor(Color.WHITE)
            setHintTextColor(Color.rgb(164, 150, 180))
            setPadding(dp(12), dp(8), dp(12), dp(8))
            background = rounded(Color.rgb(37, 27, 52), dp(14))
            minLines = 1; maxLines = 4
        }
        composer.addView(prompt, LinearLayout.LayoutParams(0, dp(54), 1f))
        send = Button(this).apply {
            text = "Gönder"
            isAllCaps = false
            setTextColor(Color.WHITE)
            background = rounded(Color.rgb(139, 72, 224), dp(14))
            setOnClickListener { sendMessage() }
        }
        composer.addView(send, LinearLayout.LayoutParams(dp(104), dp(54)).apply { leftMargin = dp(8) })
        root.addView(composer)
        setContentView(root)
    }

    private fun sendMessage() {
        val text = prompt.text.toString().trim()
        if (text.isEmpty()) return
        if (BuildConfig.API_BASE_URL.contains("YOUR-RENDER-SERVICE")) {
            addMessage("Sistem", "Önce Render'da backend'i yayınla, sonra API adresini APK yapılandırmasına ekleyip yeniden derle.")
            return
        }
        prompt.setText("")
        (getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager)
            .hideSoftInputFromWindow(prompt.windowToken, 0)
        addMessage("Sen", text)
        history.put(JSONObject().put("role", "user").put("content", text))
        send.isEnabled = false
        addMessage("Yusuf AI", "Yanıt hazırlanıyor…")
        Thread {
            try {
                val body = JSONObject()
                    .put("model", models[model.selectedItemPosition].second)
                    .put("messages", history)
                    .toString().toRequestBody("application/json; charset=utf-8".toMediaType())
                val request = Request.Builder()
                    .url(BuildConfig.API_BASE_URL.trimEnd('/') + "/api/chat")
                    .post(body).build()
                client.newCall(request).execute().use { response ->
                    val json = JSONObject(response.body?.string() ?: "{}")
                    if (!response.isSuccessful) throw IllegalStateException(json.optString("error", "Sunucu hatası"))
                    val answer = json.optString("answer", "Boş yanıt")
                    history.put(JSONObject().put("role", "assistant").put("content", answer))
                    runOnUiThread {
                        removeLastLoading()
                        addMessage("Yusuf AI", answer)
                        send.isEnabled = true
                    }
                }
            } catch (e: Exception) {
                runOnUiThread {
                    removeLastLoading()
                    addMessage("Hata", e.message ?: "Bağlantı kurulamadı.")
                    send.isEnabled = true
                }
            }
        }.start()
    }

    private fun addMessage(who: String, message: String) {
        val old = transcript.text.toString()
        transcript.text = (if (old.isEmpty()) "" else "$old\n\n") + "$who\n$message"
    }

    private fun removeLastLoading() {
        val lines = transcript.text.toString().split("\n\n").toMutableList()
        if (lines.lastOrNull()?.contains("Yanıt hazırlanıyor") == true) lines.removeAt(lines.lastIndex)
        transcript.text = lines.joinToString("\n\n")
    }

    private fun rounded(color: Int, radius: Int) = GradientDrawable().apply {
        setColor(color); cornerRadius = radius.toFloat()
    }

    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()
}
