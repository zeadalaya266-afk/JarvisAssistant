package com.nexus.jarvis

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey

object SecurePrefs {
    fun get(context: Context): SharedPreferences {
        val masterKey = MasterKey.Builder(context)
            .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
            .build()
        val secure = EncryptedSharedPreferences.create(
            context,
            "jarvis_secure_settings",
            masterKey,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
        )
        val legacy = context.getSharedPreferences("JarvisPrefs", Context.MODE_PRIVATE)
        if (!secure.contains("gemini_api_key")) {
            val oldKey = legacy.getString("apiKey", null)
            if (!oldKey.isNullOrBlank()) secure.edit().putString("gemini_api_key", oldKey).apply()
            legacy.edit().remove("apiKey").apply()
        }
        return secure
    }
}
