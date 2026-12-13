package com.example.claudeterm

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey

/**
 * تخزين مفتاح Claude API بشكل مشفّر محليًا على الجهاز.
 * المفتاح لا يُرسل لأي مكان سوى إلى api.anthropic.com مباشرة من جهازك.
 */
object SecurePrefs {
    private const val FILE_NAME = "claudeterm_secure_prefs"
    private const val KEY_API_KEY = "api_key"

    private fun prefs(context: Context): SharedPreferences {
        val masterKey = MasterKey.Builder(context)
            .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
            .build()

        return EncryptedSharedPreferences.create(
            context,
            FILE_NAME,
            masterKey,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
        )
    }

    fun saveApiKey(context: Context, key: String) {
        prefs(context).edit().putString(KEY_API_KEY, key).apply()
    }

    fun getApiKey(context: Context): String? {
        return prefs(context).getString(KEY_API_KEY, null)
    }

    fun hasApiKey(context: Context): Boolean {
        return !getApiKey(context).isNullOrBlank()
    }
}
