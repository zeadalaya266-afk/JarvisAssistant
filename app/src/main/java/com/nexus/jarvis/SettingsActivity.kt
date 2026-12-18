package com.nexus.jarvis

import android.os.Bundle
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.EditText
import android.widget.Spinner
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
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
import java.util.concurrent.TimeUnit

class SettingsActivity : AppCompatActivity() {
    private lateinit var etApiKey: EditText
    private lateinit var etTrigger: EditText
    private lateinit var etAction: EditText
    private lateinit var etOllamaUrl: EditText
    private lateinit var etModelName: EditText
    private lateinit var spProvider: Spinner
    private val client = OkHttpClient.Builder().callTimeout(20, TimeUnit.SECONDS).build()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_settings)
        etApiKey = findViewById(R.id.etApiKey)
        etTrigger = findViewById(R.id.etTrigger)
        etAction = findViewById(R.id.etAction)
        etOllamaUrl = findViewById(R.id.etOllamaUrl)
        etModelName = findViewById(R.id.etModelName)
        spProvider = findViewById(R.id.spProvider)

        spProvider.adapter = ArrayAdapter(
            this, android.R.layout.simple_spinner_dropdown_item,
            listOf("Gemini السحابي", "Qwen المحلي على Ollama")
        )
        val prefs = SecurePrefs.get(this)
        etApiKey.setText(prefs.getString("gemini_api_key", ""))
        etOllamaUrl.setText(prefs.getString("ollama_url", "http://127.0.0.1:11434"))
        etModelName.setText(prefs.getString("ollama_model", "qwen2.5-coder:1.5b-instruct"))
        spProvider.setSelection(if (prefs.getString("provider", "gemini") == "ollama") 1 else 0)

        findViewById<Button>(R.id.btnSaveKey).setOnClickListener {
            saveSettings()
            Toast.makeText(this, "تم حفظ الإعدادات بشكل مشفّر", Toast.LENGTH_SHORT).show()
        }
        findViewById<Button>(R.id.btnTestGemini).setOnClickListener {
            saveSettings()
            testGemini()
        }
        findViewById<Button>(R.id.btnTestOllama).setOnClickListener {
            saveSettings()
            testOllama()
        }
        findViewById<Button>(R.id.btnAddCommand).setOnClickListener {
            val trigger = etTrigger.text.toString().trim()
            val action = etAction.text.toString().trim()
            if (trigger.isNotEmpty() && action.isNotEmpty()) {
                getSharedPreferences("JarvisPrefs", MODE_PRIVATE).edit()
                    .putString("cmd_$trigger", action).apply()
                etTrigger.text.clear()
                etAction.text.clear()
                Toast.makeText(this, "تمت إضافة الأمر", Toast.LENGTH_SHORT).show()
            } else {
                Toast.makeText(this, "أدخل الكلمة المفتاحية واسم الحزمة", Toast.LENGTH_SHORT).show()
            }
        }
        findViewById<Button>(R.id.btnBack).setOnClickListener {
            saveSettings()
            finish()
        }
    }

    private fun saveSettings() {
        SecurePrefs.get(this).edit()
            .putString("gemini_api_key", etApiKey.text.toString().trim())
            .putString("ollama_url", etOllamaUrl.text.toString().trim().trimEnd('/'))
            .putString("ollama_model", etModelName.text.toString().trim().ifBlank { "qwen2.5-coder:1.5b-instruct" })
            .putString("provider", if (spProvider.selectedItemPosition == 1) "ollama" else "gemini")
            .apply()
    }

    private fun testGemini() {
        val key = etApiKey.text.toString().trim()
        if (key.isBlank()) {
            Toast.makeText(this, "أدخل Gemini API Key أولاً", Toast.LENGTH_LONG).show()
            return
        }
        val payload = JSONObject().apply {
            put("contents", JSONArray().put(
                JSONObject().put("parts", JSONArray().put(JSONObject().put("text", "Reply with OK")))
            ))
        }
        val request = Request.Builder()
            .url("https://generativelanguage.googleapis.com/v1beta/models/gemini-2.5-flash:generateContent")
            .header("x-goog-api-key", key)
            .post(payload.toString().toRequestBody("application/json".toMediaType()))
            .build()
        client.newCall(request).enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                runOnUiThread {
                    Toast.makeText(this@SettingsActivity, "تعذّر الاتصال بـ Gemini: " + (e.message ?: "خطأ شبكة"), Toast.LENGTH_LONG).show()
                }
            }
            override fun onResponse(call: Call, response: Response) {
                response.use {
                    val message = if (response.isSuccessful) "اتصال Gemini ناجح ✓"
                        else "فشل Gemini (HTTP " + response.code + ") — تحقق من المفتاح والصلاحيات"
                    runOnUiThread { Toast.makeText(this@SettingsActivity, message, Toast.LENGTH_LONG).show() }
                }
            }
        })
    }

    private fun testOllama() {
        val baseUrl = etOllamaUrl.text.toString().trim().trimEnd('/')
        if (!baseUrl.startsWith("http://") && !baseUrl.startsWith("https://")) {
            Toast.makeText(this, "أدخل عنواناً يبدأ بـ http:// أو https://", Toast.LENGTH_LONG).show()
            return
        }
        val request = Request.Builder().url("$baseUrl/api/tags").get().build()
        client.newCall(request).enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                runOnUiThread {
                    Toast.makeText(this@SettingsActivity, "تعذّر الوصول إلى Ollama: " + (e.message ?: "خطأ شبكة"), Toast.LENGTH_LONG).show()
                }
            }
            override fun onResponse(call: Call, response: Response) {
                response.use {
                    val message = if (response.isSuccessful) "Ollama متصل ✓ — تأكد أن نموذج Qwen محمّل"
                        else "فشل Ollama (HTTP " + response.code + ")"
                    runOnUiThread { Toast.makeText(this@SettingsActivity, message, Toast.LENGTH_LONG).show() }
                }
            }
        })
    }
}
