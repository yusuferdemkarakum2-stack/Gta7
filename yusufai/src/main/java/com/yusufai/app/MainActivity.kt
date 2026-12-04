package com.yusufai.app

import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.content.ClipData
import android.content.ClipboardManager
import android.speech.RecognizerIntent
import android.graphics.Color
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Base64
import java.io.ByteArrayOutputStream
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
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
    private var pendingCodeSave: String? = null
    private var attachmentPopup: PopupWindow? = null
    private var pendingImageBase64: String? = null
    private var pendingImageMime: String = "image/jpeg"
    private val requestFile = 4101
    private val requestSpeech = 4102
    private val requestSaveCode = 4103
    private val requestPhoto = 4104
    private val requestCamera = 4105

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
        val add = TextView(this).apply {
            text = "+"; textSize = 29f; gravity = Gravity.CENTER
            setTextColor(Color.WHITE); setOnClickListener { showAttachmentMenu() }
        }
        composer.addView(add, LinearLayout.LayoutParams(dp(38), dp(46)))
        prompt = EditText(this).apply {
            hint = "Yusuf AI'ye mesaj yaz..."
            textSize = 15f; setTextColor(Color.WHITE); setHintTextColor(Color.GRAY)
            setPadding(dp(8), dp(8), dp(6), dp(8))
            background = rounded(Color.TRANSPARENT, dp(10))
            minLines = 1; maxLines = 5
        }
        composer.addView(prompt, LinearLayout.LayoutParams(0, -2, 1f))
        val mic = TextView(this).apply {
            text = "🎙"; textSize = 20f; gravity = Gravity.CENTER
            setTextColor(Color.WHITE); setOnClickListener { startVoiceInput() }
        }
        composer.addView(mic, LinearLayout.LayoutParams(dp(40), dp(46)))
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
        val codeMatch = Regex("```(?:[\\w+#.-]+)?\\s*([\\s\\S]*?)```").find(message)
        val displayText = if (codeMatch != null) message.replace(codeMatch.value, "[Kod bloğu aşağıda]") else message
        val bubble = TextView(this).apply {
            text = displayText; textSize = 15.5f; setTextColor(Color.WHITE)
            setPadding(dp(15), dp(11), dp(15), dp(11))
            maxWidth = (resources.displayMetrics.widthPixels * 0.78f).toInt()
            background = rounded(if (isUser) Color.rgb(48,48,48) else Color.rgb(17,17,17), dp(18))
            setTextIsSelectable(true)
        }
        row.addView(bubble, LinearLayout.LayoutParams(-2, -2))
        messageList.addView(row, LinearLayout.LayoutParams(-1, -2))
        if (!isUser && codeMatch != null) {
            val code = codeMatch.groupValues[1].trim()
            val panel = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(12), dp(10), dp(12), dp(10))
                background = rounded(Color.rgb(24,24,24), dp(14))
            }
            val codeText = TextView(this).apply {
                text = code; textSize = 13f; typeface = Typeface.MONOSPACE
                setTextColor(Color.WHITE); setTextIsSelectable(true)
            }
            panel.addView(codeText)
            val actions = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.END }
            val copy = TextView(this).apply {
                text = "Kopyala"; setTextColor(Color.WHITE); setPadding(dp(12), dp(10), dp(12), dp(8))
                setOnClickListener {
                    (getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager)
                        .setPrimaryClip(ClipData.newPlainText("Yusuf AI kodu", code))
                    Toast.makeText(this@MainActivity, "Kod kopyalandı", Toast.LENGTH_SHORT).show()
                }
            }
            val download = TextView(this).apply {
                text = "Dosya olarak indir"; setTextColor(Color.WHITE); setPadding(dp(12), dp(10), dp(4), dp(8))
                setOnClickListener {
                    pendingCodeSave = code
                    val intent = Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
                        addCategory(Intent.CATEGORY_OPENABLE); type = "text/plain"
                        putExtra(Intent.EXTRA_TITLE, "yusuf-ai-code.txt")
                    }
                    startActivityForResult(intent, requestSaveCode)
                }
            }
            actions.addView(copy); actions.addView(download); panel.addView(actions)
            val codeRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.START; setPadding(dp(2), dp(3), dp(2), dp(8)) }
            codeRow.addView(panel, LinearLayout.LayoutParams(-1, -2))
            messageList.addView(codeRow, LinearLayout.LayoutParams(-1, -2))
        }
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
        val imageToAnalyze = pendingImageBase64
        val imageMime = pendingImageMime
        pendingImageBase64 = null
        Thread {
            try {
                val payload = if (imageToAnalyze != null) {
                    JSONObject().put("imageBase64", imageToAnalyze).put("mimeType", imageMime)
                        .put("prompt", text.ifBlank { "Bu görseli açıkla." })
                } else {
                    JSONObject().put("model", models[model.selectedItemPosition].second)
                        .put("messages", requestMessages)
                }
                val body = payload.toString().toRequestBody("application/json; charset=utf-8".toMediaType())
                val endpoint = if (imageToAnalyze != null) "/api/vision" else "/api/chat"
                val request = Request.Builder()
                    .url(BuildConfig.API_BASE_URL.trimEnd('/') + endpoint)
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

    private fun showAttachmentMenu() {
        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), dp(12), dp(14), dp(12))
            background = rounded(Color.WHITE, dp(28))
            elevation = dp(18).toFloat()
        }
        fun menuItem(icon: String, label: String, action: () -> Unit) {
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(4), dp(5), dp(8), dp(5))
                isClickable = true
                isFocusable = true
                background = android.util.TypedValue().let {
                    val out = android.util.TypedValue()
                    theme.resolveAttribute(android.R.attr.selectableItemBackground, out, true)
                    getDrawable(out.resourceId)
                }
                setOnClickListener {
                    attachmentPopup?.dismiss()
                    action()
                }
            }
            val iconHolder = FrameLayout(this).apply {
                background = rounded(Color.rgb(238, 238, 238), dp(28))
                addView(drawIcon(icon, Color.BLACK), FrameLayout.LayoutParams(dp(25), dp(25), Gravity.CENTER))
            }
            row.addView(iconHolder, LinearLayout.LayoutParams(dp(48), dp(48)))
            val title = TextView(this).apply {
                text = label
                textSize = 16f
                setTextColor(Color.BLACK)
                setPadding(dp(16), 0, 0, 0)
            }
            row.addView(title, LinearLayout.LayoutParams(0, -2, 1f))
            panel.addView(row, LinearLayout.LayoutParams(-1, dp(58)))
        }

        menuItem("camera", "Kamera") {
            try {
                startActivityForResult(Intent(android.provider.MediaStore.ACTION_IMAGE_CAPTURE), requestCamera)
            } catch (_: Exception) {
                Toast.makeText(this, "Kamera açılamadı.", Toast.LENGTH_SHORT).show()
            }
        }
        menuItem("image", "Fotoğraflar") {
            val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                addCategory(Intent.CATEGORY_OPENABLE)
                type = "image/*"
            }
            startActivityForResult(intent, requestPhoto)
        }
        menuItem("paperclip", "Dosyalar") {
            val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                addCategory(Intent.CATEGORY_OPENABLE)
                type = "*/*"
            }
            startActivityForResult(intent, requestFile)
        }
        menuItem("puzzle", "Eklentiler") {
            AlertDialog.Builder(this)
                .setTitle("Eklentiler")
                .setItems(arrayOf("Görsel oluşturma", "PDF ve belge analizi")) { _, which ->
                    val feature = if (which == 0) "Görsel oluşturma" else "PDF ve belge analizi"
                    AlertDialog.Builder(this)
                        .setMessage("$feature henüz Yusuf AI sunucusuna bağlanmadı.")
                        .setPositiveButton("Tamam", null).show()
                }.show()
        }
        menuItem("brain", "Daha çok düşün") {
            model.setSelection(1)
            Toast.makeText(this, "GPT-OSS 120B seçildi.", Toast.LENGTH_SHORT).show()
        }

        attachmentPopup?.dismiss()
        attachmentPopup = PopupWindow(panel, dp(300), -2, true).apply {
            setBackgroundDrawable(rounded(Color.TRANSPARENT, dp(28)))
            isOutsideTouchable = true
            elevation = dp(20).toFloat()
            showAtLocation(window.decorView, Gravity.BOTTOM or Gravity.START, dp(18), dp(104))
        }
    }

    private fun drawIcon(name: String, color: Int): View = object : View(this) {
        private val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = color
            style = Paint.Style.STROKE
            strokeWidth = dp(2).toFloat()
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            canvas.save()
            canvas.scale(width / 24f, height / 24f)
            val path = Path()
            when (name) {
                "camera" -> {
                    path.moveTo(3f, 8f); path.lineTo(7f, 8f); path.lineTo(9f, 5f); path.lineTo(15f, 5f); path.lineTo(17f, 8f); path.lineTo(21f, 8f); path.quadTo(22f, 8f, 22f, 10f); path.lineTo(22f, 18f); path.quadTo(22f, 20f, 20f, 20f); path.lineTo(4f, 20f); path.quadTo(2f, 20f, 2f, 18f); path.lineTo(2f, 10f); path.quadTo(2f, 8f, 3f, 8f)
                    canvas.drawPath(path, p); canvas.drawCircle(12f, 14f, 3.5f, p)
                }
                "image" -> {
                    canvas.drawRoundRect(RectF(2.5f, 3f, 21.5f, 21f), 3f, 3f, p)
                    canvas.drawCircle(8f, 9f, 1.5f, p)
                    path.moveTo(4f, 18f); path.lineTo(9f, 13f); path.lineTo(12f, 16f); path.lineTo(15f, 12f); path.lineTo(20f, 18f); canvas.drawPath(path, p)
                }
                "paperclip" -> {
                    path.moveTo(8f, 12f); path.lineTo(14.5f, 5.5f); path.quadTo(18f, 2f, 21f, 5f); path.quadTo(24f, 8f, 20.5f, 11.5f); path.lineTo(11f, 21f); path.quadTo(6f, 25f, 2.5f, 20.5f); path.quadTo(-1f, 17f, 3f, 13f); path.lineTo(13f, 3f); canvas.drawPath(path, p)
                }
                "puzzle" -> {
                    path.moveTo(4f, 4f); path.lineTo(9f, 4f); path.cubicTo(8f, 1f, 14f, 1f, 13f, 4f); path.lineTo(20f, 4f); path.lineTo(20f, 10f); path.cubicTo(23f, 9f, 23f, 15f, 20f, 14f); path.lineTo(20f, 20f); path.lineTo(13f, 20f); path.cubicTo(14f, 23f, 8f, 23f, 9f, 20f); path.lineTo(4f, 20f); path.close(); canvas.drawPath(path, p)
                }
                "brain" -> {
                    path.moveTo(12f, 4f); path.cubicTo(8f, 1f, 4f, 4f, 5f, 8f); path.cubicTo(1f, 10f, 3f, 16f, 6f, 17f); path.cubicTo(5f, 21f, 10f, 22f, 12f, 19f); path.moveTo(12f, 4f); path.cubicTo(16f, 1f, 20f, 4f, 19f, 8f); path.cubicTo(23f, 10f, 21f, 16f, 18f, 17f); path.cubicTo(19f, 21f, 14f, 22f, 12f, 19f); path.moveTo(12f, 4f); path.lineTo(12f, 20f); canvas.drawPath(path, p)
                    canvas.drawLine(6f, 11f, 9f, 12f, p); canvas.drawLine(18f, 11f, 15f, 12f, p)
                }
            }
            canvas.restore()
        }
    }

    private fun startVoiceInput() {
        try {
            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, "tr-TR")
                putExtra(RecognizerIntent.EXTRA_PROMPT, "Yusuf AI'ye konuş")
            }
            startActivityForResult(intent, requestSpeech)
        } catch (_: Exception) {
            Toast.makeText(this, "Bu cihazda sesle yazma kullanılamıyor.", Toast.LENGTH_LONG).show()
        }
    }

    @Deprecated("Deprecated in Android, retained for broad device compatibility")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (resultCode != RESULT_OK || data == null) return
        when (requestCode) {
            requestSpeech -> {
                val spoken = data.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull().orEmpty()
                if (spoken.isNotBlank()) prompt.append(if (prompt.text.isNullOrBlank()) spoken else " $spoken")
            }
            requestPhoto -> {
                val uri = data.data ?: return
                try {
                    val bitmap = contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it) }
                    if (bitmap != null) attachImage(bitmap)
                    else Toast.makeText(this, "Fotoğraf okunamadı.", Toast.LENGTH_LONG).show()
                } catch (e: Exception) {
                    Toast.makeText(this, "Fotoğraf açılamadı: ${e.message}", Toast.LENGTH_LONG).show()
                }
            }
            requestCamera -> {
                val bitmap = data.extras?.get("data") as? Bitmap
                if (bitmap != null) attachImage(bitmap)
                else Toast.makeText(this, "Kameradan fotoğraf alınamadı.", Toast.LENGTH_LONG).show()
            }
            requestFile -> {
                val uri: Uri = data.data ?: return
                try {
                    val name = queryDisplayName(uri)
                    val mime = contentResolver.getType(uri).orEmpty()
                    if (name.endsWith(".pdf", true) || mime == "application/pdf") {
                        uploadPdf(uri, name)
                    } else if (mime.startsWith("text/") || name.endsWith(".txt", true) || name.endsWith(".md", true) ||
                        name.endsWith(".json", true) || name.endsWith(".kt", true) || name.endsWith(".py", true) ||
                        name.endsWith(".js", true) || name.endsWith(".java", true) || name.endsWith(".xml", true)) {
                        val content = contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText().take(30000) }.orEmpty()
                        prompt.append("\n\n[Ekli dosya: $name]\n$content")
                    } else {
                        Toast.makeText(this, "Bu dosya türü desteklenmiyor. PDF, metin ve kod dosyası seçebilirsin.", Toast.LENGTH_LONG).show()
                    }
                } catch (e: Exception) {
                    Toast.makeText(this, "Dosya okunamadı: ${e.message}", Toast.LENGTH_LONG).show()
                }
            }
            requestSaveCode -> {
                val uri = data.data ?: return
                try {
                    contentResolver.openOutputStream(uri)?.bufferedWriter()?.use { it.write(pendingCodeSave.orEmpty()) }
                    Toast.makeText(this, "Kod dosyası kaydedildi.", Toast.LENGTH_SHORT).show()
                } catch (e: Exception) {
                    Toast.makeText(this, "Dosya kaydedilemedi: ${e.message}", Toast.LENGTH_LONG).show()
                } finally { pendingCodeSave = null }
            }
        }
    }

    private fun attachImage(source: Bitmap) {
        try {
            val maxSide = 1600
            val scale = minOf(1f, maxSide.toFloat() / maxOf(source.width, source.height))
            val bitmap = if (scale < 1f) Bitmap.createScaledBitmap(source, (source.width * scale).toInt(), (source.height * scale).toInt(), true) else source
            val output = ByteArrayOutputStream()
            bitmap.compress(Bitmap.CompressFormat.JPEG, 82, output)
            val bytes = output.toByteArray()
            if (bytes.size > 7 * 1024 * 1024) {
                Toast.makeText(this, "Görsel çok büyük. Daha küçük bir fotoğraf seç.", Toast.LENGTH_LONG).show()
                return
            }
            pendingImageBase64 = Base64.encodeToString(bytes, Base64.NO_WRAP)
            pendingImageMime = "image/jpeg"
            if (prompt.text.isNullOrBlank()) prompt.setText("Bu fotoğrafı analiz et.")
            Toast.makeText(this, "Fotoğraf eklendi. Analiz için gönder tuşuna bas.", Toast.LENGTH_LONG).show()
        } catch (e: Exception) {
            Toast.makeText(this, "Fotoğraf hazırlanamadı: ${e.message}", Toast.LENGTH_LONG).show()
        }
    }

    private fun uploadPdf(uri: Uri, name: String) {
        send.isEnabled = false
        Toast.makeText(this, "PDF sunucuya gönderiliyor…", Toast.LENGTH_SHORT).show()
        Thread {
            try {
                val bytes = contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: throw IllegalStateException("PDF okunamadı.")
                if (bytes.size > 8 * 1024 * 1024) throw IllegalStateException("PDF en fazla 8 MB olabilir.")
                val payload = JSONObject().put("fileName", name).put("mimeType", "application/pdf")
                    .put("fileBase64", Base64.encodeToString(bytes, Base64.NO_WRAP))
                    .toString().toRequestBody("application/json; charset=utf-8".toMediaType())
                val request = Request.Builder().url(BuildConfig.API_BASE_URL.trimEnd('/') + "/api/document").post(payload).build()
                client.newCall(request).execute().use { response ->
                    val json = JSONObject(response.body?.string() ?: "{}")
                    if (!response.isSuccessful) throw IllegalStateException(json.optString("error", "PDF işlenemedi."))
                    val extracted = json.optString("text")
                    runOnUiThread {
                        prompt.append("\n\n[PDF: $name | ${json.optInt("pages")} sayfa]\n$extracted\n\nBu PDF'yi incele ve sorularıma cevap ver.")
                        send.isEnabled = true
                        Toast.makeText(this, "PDF okundu. Mesajını yazıp gönderebilirsin.", Toast.LENGTH_LONG).show()
                    }
                }
            } catch (e: Exception) {
                runOnUiThread {
                    send.isEnabled = true
                    Toast.makeText(this, "PDF hatası: ${e.message}", Toast.LENGTH_LONG).show()
                }
            }
        }.start()
    }

    private fun queryDisplayName(uri: Uri): String {
        var name = "ekli-dosya"
        contentResolver.query(uri, null, null, null, null)?.use { cursor ->
            val index = cursor.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME)
            if (index >= 0 && cursor.moveToFirst()) name = cursor.getString(index) ?: name
        }
        return name
    }

    private fun rounded(color: Int, radius: Int) = GradientDrawable().apply {
        setColor(color); cornerRadius = radius.toFloat()
    }

    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()
}
