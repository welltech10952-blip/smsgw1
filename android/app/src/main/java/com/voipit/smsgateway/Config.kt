package com.voipit.smsgateway

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey

object Config {
    private const val PREFS = "sms_gateway_prefs"
    private const val KEY_SERVER_URL = "server_url"
    private const val KEY_TOKEN = "device_token"

    /**
     * The auth token authenticates every /api/android/* call this phone
     * makes, so it's kept in EncryptedSharedPreferences (AES-256, key held
     * in the Android Keystore) rather than plain prefs — anyone who pulled
     * it off the device could otherwise read group traffic or send SMS as
     * this number.
     */
    private fun prefs(context: Context): SharedPreferences {
        val masterKey = MasterKey.Builder(context)
            .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
            .build()

        return EncryptedSharedPreferences.create(
            context,
            PREFS,
            masterKey,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
        )
    }

    fun getServerUrl(context: Context): String =
        prefs(context).getString(KEY_SERVER_URL, "") ?: ""

    fun getToken(context: Context): String =
        prefs(context).getString(KEY_TOKEN, "") ?: ""

    fun save(context: Context, serverUrl: String, token: String) {
        prefs(context).edit()
            .putString(KEY_SERVER_URL, serverUrl.trim())
            .putString(KEY_TOKEN, token.trim())
            .apply()
    }

    fun isConfigured(context: Context): Boolean =
        getServerUrl(context).isNotBlank() && getToken(context).isNotBlank()
}
