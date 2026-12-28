package com.voipit.smsgateway

import android.content.Context

object Config {
    private const val PREFS = "sms_gateway_prefs"
    private const val KEY_SERVER_URL = "server_url"
    private const val KEY_TOKEN = "device_token"

    fun getServerUrl(context: Context): String =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY_SERVER_URL, "") ?: ""

    fun getToken(context: Context): String =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY_TOKEN, "") ?: ""

    fun save(context: Context, serverUrl: String, token: String) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_SERVER_URL, serverUrl.trim())
            .putString(KEY_TOKEN, token.trim())
            .apply()
    }

    fun isConfigured(context: Context): Boolean =
        getServerUrl(context).isNotBlank() && getToken(context).isNotBlank()
}
