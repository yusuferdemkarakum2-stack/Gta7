package com.gta7.chat

import android.app.Activity
import android.graphics.Color
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONObject
import java.util.concurrent.TimeUnit

class ChatActivity : Activity() {
    private val serverUrl = "wss://gta-chat-server.onrender.com/ws"
    private val client by lazy {
        OkHttpClient.Builder()
            .pingInterval(25, TimeUnit.SECONDS)
            .build()
    }

    private var socket: WebSocket? = null
    private lateinit var status: TextView
    private lateinit var username: EditText
    private lateinit var messageInput: EditText
    private lateinit var messages: LinearLayout
    private lateinit var scroll: ScrollView
    private lateinit var connectButton: Button
    private var connected = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        buildScreen()
        addMessage("GTA Chat'e hoş geldin. Bir kullanıcı adı yazıp Bağlan'a dokun.")
    }

    private fun buildScreen() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(14), dp(16), dp(10))
            setBackgroundColor(Color.rgb(242, 245, 250))
        }

        val title = TextView(this).apply {
            text = "GTA Chat"
            textSize = 27f
            setTextColor(Color.rgb(24, 37, 60))
            setTypeface(null, android.graphics.Typeface.BOLD)
        }
        root.addView(title)

        status = TextView(this).apply {
            text = "Bağlı değil"
            textSize = 13f
            setTextColor(Color.DKGRAY)
            setPadding(0, dp(3), 0, dp(10))
        }
        root.addView(status)

        val accountRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        username = EditText(this).apply {
            hint = "Kullanıcı adın"
            setSingleLine(true)
            textSize = 15f
            setTextColor(Color.BLACK)
            setPadding(dp(10), 0, dp(10), 0)
        }
        accountRow.addView(username, LinearLayout.LayoutParams(0, dp(48), 1f))
        connectButton = Button(this).apply {
            text = "Bağlan"
            setOnClickListener { connect() }
        }
        accountRow.addView(connectButton)
        root.addView(accountRow)

        scroll = ScrollView(this).apply {
            isFillViewport = true
            setBackgroundColor(Color.WHITE)
            clipToPadding = false
            setPadding(dp(10), dp(8), dp(10), dp(8))
        }
        messages = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }
        scroll.addView(messages)
        root.addView(scroll, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f
        ))

        val composer = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(8), 0, 0)
        }
        messageInput = EditText(this).apply {
            hint = "Mesaj yaz..."
            textSize = 15f
            setSingleLine(true)
            imeOptions = EditorInfo.IME_ACTION_SEND
            setTextColor(Color.BLACK)
            setPadding(dp(12), 0, dp(12), 0)
            setOnEditorActionListener { _, actionId, _ ->
                if (actionId == EditorInfo.IME_ACTION_SEND) {
                    sendMessage()
                    true
                } else false
            }
        }
        composer.addView(messageInput, LinearLayout.LayoutParams(0, dp(50), 1f))
        val send = Button(this).apply {
            text = "Gönder"
            setOnClickListener { sendMessage() }
        }
        composer.addView(send)
        root.addView(composer)

        setContentView(root)
    }

    private fun connect() {
        val name = username.text.toString().trim()
        if (name.isBlank()) {
            status.text = "Önce kullanıcı adı yaz."
            return
        }
        if (connected) {
            socket?.close(1000, "User disconnected")
            socket = null
            connected = false
            connectButton.text = "Bağlan"
            status.text = "Bağlantı kapatıldı"
            return
        }

        status.text = "Sunucuya bağlanıyor..."
        connectButton.isEnabled = false
        val request = Request.Builder().url(serverUrl).build()
        socket = client.newWebSocket(request, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                runOnUiThread {
                    connected = true
                    connectButton.isEnabled = true
                    connectButton.text = "Bağlantıyı kes"
                    status.text = "Sunucuya bağlı • @$name"
                    webSocket.send(JSONObject().put("type", "join").put("username", name).toString())
                    addMessage("Bağlantı kuruldu. Mesajların bu sunucuya bağlı kullanıcılara yayınlanır.")
                }
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                runOnUiThread { handleIncoming(text) }
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                runOnUiThread {
                    connected = false
                    connectButton.isEnabled = true
                    connectButton.text = "Bağlan"
                    status.text = "Bağlantı hatası: ${t.localizedMessage ?: "Sunucuya ulaşılamıyor"}"
                    addMessage("Bağlantı kurulamadı. Sunucu uyuyor olabilir; tekrar dene.")
                }
            }

            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                runOnUiThread {
                    connected = false
                    connectButton.isEnabled = true
                    connectButton.text = "Bağlan"
                    status.text = "Bağlantı kapandı"
                }
            }
        })
    }

    private fun sendMessage() {
        val text = messageInput.text.toString().trim()
        val name = username.text.toString().trim()
        if (text.isBlank()) return
        if (!connected) {
            status.text = "Mesaj göndermek için önce bağlan."
            return
        }
        val payload = JSONObject()
            .put("type", "chat")
            .put("username", name)
            .put("text", text)
        if (socket?.send(payload.toString()) == true) {
            messageInput.text.clear()
        } else {
            status.text = "Mesaj gönderilemedi."
        }
    }

    private fun handleIncoming(raw: String) {
        try {
            val data = JSONObject(raw)
            when (data.optString("type")) {
                "chat" -> {
                    val name = data.optString("username", "Misafir")
                    val text = data.optString("text", "")
                    val time = data.optString("sentAt", "")
                    addMessage("$name: $text\n$time")
                }
                "presence" -> {
                    val count = data.optInt("count", 0)
                    val users = data.optJSONArray("users")
                    val names = if (users == null) "" else (0 until users.length())
                        .joinToString(", ") { users.optString(it) }
                    status.text = "Çevrimiçi: $count" + if (names.isNotBlank()) " • $names" else ""
                }
                "system" -> addMessage(data.optString("text", "Sunucu mesajı"))
                "error" -> addMessage("Hata: ${data.optString("text")}")
            }
        } catch (_: Exception) {
            addMessage(raw)
        }
    }

    private fun addMessage(text: String) {
        val line = TextView(this).apply {
            this.text = text
            textSize = 15f
            setTextColor(Color.rgb(35, 45, 60))
            setPadding(dp(8), dp(7), dp(8), dp(7))
        }
        messages.addView(line)
        scroll.post { scroll.fullScroll(View.FOCUS_DOWN) }
    }

    override fun onDestroy() {
        socket?.close(1000, "App closed")
        client.dispatcher.executorService.shutdown()
        super.onDestroy()
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()
}
