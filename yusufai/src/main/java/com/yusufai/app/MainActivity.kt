package com.yusufai.app

import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.view.inputmethod.InputMethodManager
import android.widget.*
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

class MainActivity : Activity() {
    private val client = OkHttpClient.Builder().callTimeout(100, TimeUnit.SECONDS).build()
    private val models = listOf(
        "GPT-OSS 20B" to "openai/gpt-oss-20b",
        "GPT-OSS 120B" to "openai/gpt-oss-120b"
    )
    private val prefs by lazy { getSharedPreferences("yusuf_ai_chats", Context.MODE_PRIVATE) }
    private var conversations = JSONArray()
    private var currentIndex = 0
    private lateinit var messageList: LinearLayout
    private lateinit var scroll: ScrollView
    private lateinit var prompt: EditText
    private lateinit var send: Button
    private lateinit var model: Spinner
    private lateinit var chatTitle: TextView
    private lateinit var drawerPanel: LinearLayout
    private lateinit var drawerScrim: View

    private val currentMessages: JSONArray
        get() = conversations.optJSONObject(currentIndex)?.optJSONArray("messages") ?: JSONArray()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = Color.BLACK
        window.navigationBarColor = Color.BLACK
        window.decorView.systemUiVisibility = 0
        loadChats()
        buildUi()
        renderMessages()
    }

    private fun buildUi() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), dp(8), dp(14), dp(10))
            setBackgroundColor(Color.BLACK)
        }
        val top = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL; orientation = LinearLayout.HORIZONTAL }
        val menu = TextView(this).apply {
            text = "☰"; textSize = 27f; gravity = Gravity.CENTER
            setTextColor(Color.WHITE); background = rounded(Color.rgb(28,28,28), dp(13))
            setOnClickListener { showChatsMenu() }
        }
        top.addView(menu, LinearLayout.LayoutParams(dp(48), dp(46)))
        chatTitle = TextView(this).apply {
            text = "Yusuf AI"; textSize = 19f; setTextColor(Color.WHITE)
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            setPadding(dp(14), 0, 0, 0); maxLines = 1
        }
        top.addView(chatTitle, LinearLayout.LayoutParams(0, -2, 1f))
        val newChat = TextView(this).apply {
            text = "+"; textSize = 30f; gravity = Gravity.CENTER
            setTextColor(Color.WHITE); background = rounded(Color.rgb(28,28,28), dp(13))
            setOnClickListener { createChat() }
        }
        top.addView(newChat, LinearLayout.LayoutParams(dp(46), dp(46)))
        root.addView(top)

        model = Spinner(this).apply {
            adapter = ArrayAdapter(this@MainActivity, android.R.layout.simple_spinner_dropdown_item, models.map { it.first })
            setPadding(dp(6), dp(2), dp(6), dp(2))
        }
        root.addView(model, LinearLayout.LayoutParams(-1, dp(42)).apply { topMargin = dp(8) })

        scroll = ScrollView(this).apply { isFillViewport = true }
        messageList = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(2), dp(14), dp(2), dp(14))
        }
        scroll.addView(messageList)
        root.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f).apply {
            topMargin = dp(8); bottomMargin = dp(10)
        })

        val composer = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(8), dp(5), dp(5), dp(5))
            background = rounded(Color.rgb(25,25,25), dp(24))
        }
        prompt = EditText(this).apply {
            hint = "Yusuf AI'ye mesaj yaz..."
            textSize = 15f; setTextColor(Color.WHITE); setHintTextColor(Color.GRAY)
            setPadding(dp(10), dp(8), dp(8), dp(8))
            background = rounded(Color.TRANSPARENT, dp(10))
            minLines = 1; maxLines = 5
        }
        composer.addView(prompt, LinearLayout.LayoutParams(0, -2, 1f))
        send = Button(this).apply {
            text = "↑"; textSize = 23f; isAllCaps = false
            setTextColor(Color.BLACK); background = rounded(Color.WHITE, dp(20))
            setOnClickListener { sendMessage() }
        }
        composer.addView(send, LinearLayout.LayoutParams(dp(48), dp(46)))
        root.addView(composer)
        val frame = FrameLayout(this)
        frame.addView(root, FrameLayout.LayoutParams(-1, -1))
        drawerScrim = View(this).apply {
            setBackgroundColor(0x99000000.toInt())
            visibility = View.GONE
            setOnClickListener { closeChatsDrawer() }
        }
        frame.addView(drawerScrim, FrameLayout.LayoutParams(-1, -1))
        drawerPanel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(24), dp(14), dp(16))
            setBackgroundColor(Color.WHITE)
            visibility = View.GONE
            elevation = dp(16).toFloat()
        }
        frame.addView(drawerPanel, FrameLayout.LayoutParams(dp(300), -1, Gravity.START))
        setContentView(frame)
    }

    private fun loadChats() {
        conversations = try { JSONArray(prefs.getString("conversations", "[]")) } catch (_: Exception) { JSONArray() }
        if (conversations.length() == 0) addConversation()
        currentIndex = prefs.getInt("current_index", 0).coerceIn(0, conversations.length() - 1)
    }

    private fun addConversation() {
        conversations.put(JSONObject().put("title", "Yeni sohbet").put("messages", JSONArray()))
        currentIndex = conversations.length() - 1
        saveChats()
    }

    private fun createChat() {
        addConversation()
        renderMessages()
    }

    private fun saveChats() {
        prefs.edit().putString("conversations", conversations.toString())
            .putInt("current_index", currentIndex).apply()
    }

    private fun showChatsMenu() {
        drawerPanel.removeAllViews()
        drawerPanel.setBackgroundColor(Color.WHITE)

        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(8), dp(8), dp(4), dp(24))
        }
        val brand = TextView(this).apply {
            text = "Yusuf AI"
            textSize = 26f
            typeface = Typeface.create("sans-serif", Typeface.BOLD)
            setTextColor(Color.BLACK)
        }
        header.addView(brand, LinearLayout.LayoutParams(0, -2, 1f))
        val search = TextView(this).apply {
            text = "⌕"
            textSize = 32f
            gravity = Gravity.CENTER
            setTextColor(Color.BLACK)
            background = rounded(Color.rgb(245, 245, 245), dp(28))
            setOnClickListener { showChatSearch() }
        }
        header.addView(search, LinearLayout.LayoutParams(dp(48), dp(48)))
        drawerPanel.addView(header)

        val modelRow = TextView(this).apply {
            text = "⚙   Model seçimi"
            textSize = 16f
            setTextColor(Color.BLACK)
            setPadding(dp(12), dp(14), dp(12), dp(14))
            setOnClickListener {
                closeChatsDrawer()
                AlertDialog.Builder(this@MainActivity)
                    .setTitle("Yapay zeka modeli")
                    .setSingleChoiceItems(models.map { it.first }.toTypedArray(), model.selectedItemPosition) { dialog, which ->
                        model.setSelection(which)
                        dialog.dismiss()
                    }
                    .setNegativeButton("Kapat", null)
                    .show()
            }
        }
        drawerPanel.addView(modelRow, LinearLayout.LayoutParams(-1, -2))

        val divider = View(this).apply { setBackgroundColor(Color.rgb(225, 225, 225)) }
        drawerPanel.addView(divider, LinearLayout.LayoutParams(-1, dp(1)).apply {
            topMargin = dp(16); bottomMargin = dp(18)
        })

        val historyTitle = TextView(this).apply {
            text = "Sohbet geçmişi"
            textSize = 15f
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            setTextColor(Color.rgb(90, 90, 90))
            setPadding(dp(8), dp(4), dp(8), dp(12))
        }
        drawerPanel.addView(historyTitle)

        val history = ScrollView(this)
        val list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        for (i in conversations.length() - 1 downTo 0) {
            val c = conversations.optJSONObject(i) ?: continue
            val index = i
            val label = TextView(this).apply {
                text = c.optString("title", "Yeni sohbet")
                textSize = 15.5f
                setTextColor(Color.BLACK)
                maxLines = 2
                setPadding(dp(12), dp(14), dp(10), dp(14))
                background = if (index == currentIndex) rounded(Color.rgb(235, 235, 235), dp(10))
                    else rounded(Color.TRANSPARENT, dp(10))
                setOnClickListener {
                    currentIndex = index
                    saveChats()
                    closeChatsDrawer()
                    renderMessages()
                }
            }
            list.addView(label, LinearLayout.LayoutParams(-1, -2).apply {
                bottomMargin = dp(2)
            })
        }
        history.addView(list)
        drawerPanel.addView(history, LinearLayout.LayoutParams(-1, 0, 1f))

        val bottomDivider = View(this).apply { setBackgroundColor(Color.rgb(225, 225, 225)) }
        drawerPanel.addView(bottomDivider, LinearLayout.LayoutParams(-1, dp(1)).apply {
            topMargin = dp(12); bottomMargin = dp(12)
        })
        val footer = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val newChat = TextView(this).apply {
            text = "✎   Sohbet"
            textSize = 16f
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            setPadding(dp(12), dp(14), dp(12), dp(14))
            background = rounded(Color.BLACK, dp(28))
            setOnClickListener {
                closeChatsDrawer()
                createChat()
            }
        }
        footer.addView(newChat, LinearLayout.LayoutParams(0, dp(54), 1f))
        val settings = TextView(this).apply {
            text = "⚙"
            textSize = 24f
            gravity = Gravity.CENTER
            setTextColor(Color.BLACK)
            background = rounded(Color.rgb(245, 245, 245), dp(28))
            setOnClickListener {
                closeChatsDrawer()
                AlertDialog.Builder(this@MainActivity)
                    .setTitle("Yusuf AI ayarları")
                    .setItems(arrayOf("GPT-OSS 20B", "GPT-OSS 120B")) { _, which -> model.setSelection(which) }
                    .setNegativeButton("Kapat", null)
                    .show()
            }
        }
        footer.addView(settings, LinearLayout.LayoutParams(dp(54), dp(54)).apply {
            leftMargin = dp(12)
        })
        drawerPanel.addView(footer)
        drawerScrim.visibility = View.VISIBLE
        drawerPanel.visibility = View.VISIBLE
        drawerPanel.translationX = -dp(310).toFloat()
        drawerPanel.animate().translationX(0f).setDuration(200).start()
    }

    private fun showChatSearch() {
        val field = EditText(this).apply {
            hint = "Sohbetlerde ara"
            setSingleLine(true)
        }
        AlertDialog.Builder(this)
            .setTitle("Sohbet ara")
            .setView(field)
            .setNegativeButton("Kapat", null)
            .setPositiveButton("Ara") { _, _ ->
                val query = field.text.toString().trim()
                if (query.isNotEmpty()) {
                    val matches = ArrayList<Int>()
                    val labels = ArrayList<String>()
                    for (i in conversations.length() - 1 downTo 0) {
                        val title = conversations.optJSONObject(i)?.optString("title", "Yeni sohbet") ?: continue
                        if (title.contains(query, ignoreCase = true)) {
                            matches.add(i)
                            labels.add(title)
                        }
                    }
                    AlertDialog.Builder(this)
                        .setTitle("Arama sonuçları")
                        .setItems(labels.toTypedArray()) { _, which ->
                            currentIndex = matches[which]
                            saveChats()
                            closeChatsDrawer()
                            renderMessages()
                        }
                        .setNegativeButton("Kapat", null)
                        .show()
                }
            }
            .show()
    }

    private fun closeChatsDrawer() {
        if (!::drawerPanel.isInitialized) return
        drawerPanel.animate().translationX(-dp(300).toFloat()).setDuration(150).withEndAction {
            drawerPanel.visibility = View.GONE
            drawerScrim.visibility = View.GONE
        }.start()
    }

    private fun renderMessages() {
        messageList.removeAllViews()
        val c = conversations.optJSONObject(currentIndex)
        chatTitle.text = c?.optString("title", "Yusuf AI") ?: "Yusuf AI"
        val messages = currentMessages
        if (messages.length() == 0) {
            val welcome = TextView(this).apply {
                text = "Yusuf AI\n\nMerhaba! Sana nasıl yardımcı olabilirim?"
                textSize = 20f; gravity = Gravity.CENTER
                setTextColor(Color.WHITE); setPadding(dp(22), dp(70), dp(22), dp(70))
            }
            messageList.addView(welcome, LinearLayout.LayoutParams(-1, -2))
        } else {
            for (i in 0 until messages.length()) {
                val item = messages.optJSONObject(i) ?: continue
                addBubble(item.optString("role"), item.optString("content"))
            }
        }
        scroll.post { scroll.fullScroll(ScrollView.FOCUS_DOWN) }
    }

    private fun addBubble(role: String, message: String) {
        val isUser = role == "user"
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = if (isUser) Gravity.END else Gravity.START
            setPadding(dp(2), dp(5), dp(2), dp(5))
        }
        val bubble = TextView(this).apply {
            text = message; textSize = 15.5f; setTextColor(Color.WHITE)
            setPadding(dp(15), dp(11), dp(15), dp(11))
            maxWidth = (resources.displayMetrics.widthPixels * 0.78f).toInt()
            background = rounded(if (isUser) Color.rgb(48,48,48) else Color.rgb(17,17,17), dp(18))
            setTextIsSelectable(true)
        }
        row.addView(bubble, LinearLayout.LayoutParams(-2, -2))
        messageList.addView(row, LinearLayout.LayoutParams(-1, -2))
    }

    private fun sendMessage() {
        val text = prompt.text.toString().trim()
        if (text.isEmpty() || !send.isEnabled) return
        prompt.setText("")
        (getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager)
            .hideSoftInputFromWindow(prompt.windowToken, 0)
        val messages = currentMessages
        messages.put(JSONObject().put("role", "user").put("content", text))
        val c = conversations.optJSONObject(currentIndex)
        if (messages.length() == 1 && c != null) {
            c.put("title", text.take(32))
            chatTitle.text = text.take(32)
        }
        saveChats()
        renderMessages()
        val loading = TextView(this).apply {
            this.text = "Yusuf AI düşünüyor…"; textSize = 14f; setTextColor(Color.LTGRAY)
            setPadding(dp(14), dp(12), dp(14), dp(12))
        }
        messageList.addView(loading)
        scroll.post { scroll.fullScroll(ScrollView.FOCUS_DOWN) }
        send.isEnabled = false
        val requestMessages = JSONArray(messages.toString())
        Thread {
            try {
                val body = JSONObject()
                    .put("model", models[model.selectedItemPosition].second)
                    .put("messages", requestMessages)
                    .toString().toRequestBody("application/json; charset=utf-8".toMediaType())
                val request = Request.Builder()
                    .url(BuildConfig.API_BASE_URL.trimEnd('/') + "/api/chat")
                    .post(body).build()
                client.newCall(request).execute().use { response ->
                    val json = JSONObject(response.body?.string() ?: "{}")
                    if (!response.isSuccessful) throw IllegalStateException(json.optString("error", "Sunucu hatası"))
                    val answer = json.optString("answer", "Boş yanıt")
                    runOnUiThread {
                        messages.put(JSONObject().put("role", "assistant").put("content", answer))
                        saveChats()
                        renderMessages()
                        send.isEnabled = true
                    }
                }
            } catch (e: Exception) {
                runOnUiThread {
                    messages.put(JSONObject().put("role", "assistant").put("content", "Bağlantı hatası: " + (e.message ?: "Tekrar dene.")))
                    saveChats()
                    renderMessages()
                    send.isEnabled = true
                }
            }
        }.start()
    }

    private fun rounded(color: Int, radius: Int) = GradientDrawable().apply {
        setColor(color); cornerRadius = radius.toFloat()
    }

    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()
}
