package com.nexus.jarvis

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.speech.RecognizerIntent
import android.speech.tts.TextToSpeech
import android.widget.Button
import android.widget.EditText
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import okhttp3.Call
import okhttp3.Callback
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.util.Locale
import java.util.concurrent.TimeUnit

class MainActivity : AppCompatActivity() {
    private lateinit var chatContainer: LinearLayout
    private lateinit var etMessage: EditText
    private lateinit var btnSend: Button
    private lateinit var btnMic: ImageButton
    private lateinit var tts: TextToSpeech
    private val client = OkHttpClient.Builder().callTimeout(120, TimeUnit.SECONDS).build()

    private val speechLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == RESULT_OK) {
            val matches = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
            if (!matches.isNullOrEmpty()) {
                val text = matches[0]
                addMessageToChat(text, true)
                sendToAssistant(text)
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        chatContainer = findViewById(R.id.chatContainer)
        etMessage = findViewById(R.id.etMessage)
        btnSend = findViewById(R.id.btnSend)
        btnMic = findViewById(R.id.btnMic)
        findViewById<Button>(R.id.btnSettings).setOnClickListener {
            startActivity(Intent(this, SettingsActivity::class.java))
        }
        tts = TextToSpeech(this) { status ->
            if (status == TextToSpeech.SUCCESS) tts.language = Locale("ar")
        }
        addMessageToChat("مرحباً! أنا JARVIS. اختر Gemini أو Qwen من الإعدادات وابدأ المحادثة.", false)
        btnSend.setOnClickListener {
            val text = etMessage.text.toString().trim()
            if (text.isNotEmpty()) {
                addMessageToChat(text, true)
                etMessage.text.clear()
                sendToAssistant(text)
            }
        }
        btnMic.setOnClickListener {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
                startVoiceRecognition()
            } else {
                ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.RECORD_AUDIO), 101)
            }
        }
    }

    private fun startVoiceRecognition() {
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "ar")
            putExtra(RecognizerIntent.EXTRA_PROMPT, "تحدث الآن...")
        }
        try {
            speechLauncher.launch(intent)
        } catch (_: Exception) {
            addMessageToChat("خدمة التعرف على الصوت غير متاحة على هذا الجهاز.", false)
        }
    }

    private fun addMessageToChat(message: String, isUser: Boolean) {
        val textView = TextView(this).apply {
            text = message
            textSize = 16f
            setPadding(24, 20, 24, 20)
            setTextColor(if (isUser) 0xFFFFFFFF.toInt() else 0xFFE2E8F0.toInt())
            setBackgroundColor(if (isUser) 0xFF245A91.toInt() else 0xFF252A34.toInt())
            val params = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
            params.setMargins(8, 8, 8, 12)
            params.gravity = if (isUser) android.view.Gravity.END else android.view.Gravity.START
            layoutParams = params
        }
        chatContainer.addView(textView)
        findViewById<android.widget.ScrollView>(R.id.chatScroll).post {
            findViewById<android.widget.ScrollView>(R.id.chatScroll).fullScroll(android.view.View.FOCUS_DOWN)
        }
    }

    private fun sendToAssistant(prompt: String) {
        val prefs = SecurePrefs.get(this)
        val provider = prefs.getString("provider", "gemini") ?: "gemini"
        if (provider == "ollama") sendToOllama(prompt, prefs) else sendToGemini(prompt, prefs)
    }

    private fun sendToGemini(prompt: String, prefs: android.content.SharedPreferences) {
        val apiKey = prefs.getString("gemini_api_key", "").orEmpty()
        if (apiKey.isBlank()) {
            addMessageToChat("أدخل Gemini API Key من زر الإعدادات أولاً.", false)
            return
        }
        val systemInstruction = """
            أنت JARVIS، مساعد ذكي ومبرمج خبير، وتتحدث العربية بوضوح.
            إذا طلب المستخدم إضافة أمر جديد لفتح تطبيق، استخدم الصيغة:
            [ACTION:ADD_CMD:الكلمة_المفتاحية:اسم_الحزمة]
            لا تدّعِ تنفيذ أي شيء خارج الهاتف ما لم تكن لديك أداة فعلية لذلك.
        """.trimIndent()
        val payload = JSONObject().apply {
            put("system_instruction", JSONObject().put("parts", JSONArray().put(JSONObject().put("text", systemInstruction))))
            put("contents", JSONArray().put(JSONObject().put("parts", JSONArray().put(JSONObject().put("text", prompt)))))
        }
        val request = Request.Builder()
            .url("https://generativelanguage.googleapis.com/v1beta/models/gemini-2.5-flash:generateContent")
            .header("x-goog-api-key", apiKey)
            .post(payload.toString().toRequestBody("application/json".toMediaType()))
            .build()
        executeChatRequest(request, "Gemini") { body ->
            val data = JSONObject(body)
            data.getJSONArray("candidates").getJSONObject(0)
                .getJSONObject("content").getJSONArray("parts").getJSONObject(0).getString("text")
        }
    }

    private fun sendToOllama(prompt: String, prefs: android.content.SharedPreferences) {
        val baseUrl = prefs.getString("ollama_url", "http://127.0.0.1:11434").orEmpty().trimEnd('/')
        val model = prefs.getString("ollama_model", "qwen2.5-coder:1.5b-instruct").orEmpty()
        if (baseUrl.isBlank()) {
            addMessageToChat("أدخل عنوان Ollama الخاص باللابتوب من الإعدادات.", false)
            return
        }
        val payload = JSONObject().apply {
            put("model", model)
            put("stream", false)
            put("messages", JSONArray()
                .put(JSONObject().put("role", "system").put("content", "أنت JARVIS، مساعد عربي وخبير برمجة."))
                .put(JSONObject().put("role", "user").put("content", prompt)))
        }
        val request = Request.Builder()
            .url("$baseUrl/api/chat")
            .post(payload.toString().toRequestBody("application/json".toMediaType()))
            .build()
        executeChatRequest(request, "Qwen / Ollama") { body ->
            JSONObject(body).getJSONObject("message").getString("content")
        }
    }

    private fun executeChatRequest(request: Request, providerName: String, extract: (String) -> String) {
        runOnUiThread { btnSend.isEnabled = false }
        client.newCall(request).enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                runOnUiThread {
                    btnSend.isEnabled = true
                    addMessageToChat("تعذّر الاتصال بـ " + providerName + ": " + (e.message ?: "تحقق من الشبكة والإعدادات"), false)
                }
            }
            override fun onResponse(call: Call, response: Response) {
                response.use {
                    val raw = response.body?.string().orEmpty()
                    if (!response.isSuccessful) {
                        runOnUiThread {
                            btnSend.isEnabled = true
                            addMessageToChat("فشل " + providerName + " (HTTP " + response.code + "). راجع المفتاح أو عنوان الخادم.", false)
                        }
                        return
                    }
                    try {
                        val reply = extract(raw)
                        runOnUiThread {
                            btnSend.isEnabled = true
                            handleAiResponse(reply)
                        }
                    } catch (_: Exception) {
                        runOnUiThread {
                            btnSend.isEnabled = true
                            addMessageToChat("وصل رد غير مفهوم من " + providerName + ".", false)
                        }
                    }
                }
            }
        })
    }

    private fun handleAiResponse(aiText: String) {
        if (aiText.contains("[ACTION:ADD_CMD:")) {
            val parts = aiText.substringAfter("[ACTION:ADD_CMD:").substringBefore("]").split(":")
            if (parts.size == 2) {
                val trigger = parts[0].trim()
                val packageName = parts[1].trim()
                getSharedPreferences("JarvisPrefs", MODE_PRIVATE).edit()
                    .putString("cmd_$trigger", packageName).apply()
                addMessageToChat("تمت إضافة الأمر بنجاح! يمكنك الآن قول: " + trigger, false)
                tts.speak("تمت إضافة الأمر بنجاح", TextToSpeech.QUEUE_FLUSH, null, "TTS")
                return
            }
        }
        addMessageToChat(aiText, false)
        tts.speak(aiText.replace(Regex("[*#_]"), ""), TextToSpeech.QUEUE_FLUSH, null, "TTS")
    }

    override fun onDestroy() {
        super.onDestroy()
        tts.stop()
        tts.shutdown()
    }
}
