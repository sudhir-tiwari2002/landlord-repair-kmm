package app.landlordrepair.data

import android.content.Context
import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.engine.okhttp.OkHttp

private lateinit var appContext: Context

fun initLandlordPlatform(context: Context) {
    appContext = context.applicationContext
}

actual fun platformSettings(): AppSettings {
    check(::appContext.isInitialized) { "Start the app before calling the API." }
    return AndroidSettings(appContext)
}

actual fun platformEngine(): HttpClientEngine = OkHttp.create()

private class AndroidSettings(context: Context) : AppSettings {
    private val prefs = context.getSharedPreferences("landlord_repair", Context.MODE_PRIVATE)

    override fun apiBaseUrl(): String? = prefs.getString(KEY_BASE, null)

    override fun setApiBaseUrl(url: String) {
        prefs.edit().putString(KEY_BASE, url).commit()
    }

    override fun token(): String? = prefs.getString(KEY_TOKEN, null)

    override fun landlordName(): String? = prefs.getString(KEY_NAME, null)

    override fun setSession(token: String, name: String) {
        prefs.edit().putString(KEY_TOKEN, token).putString(KEY_NAME, name).commit()
    }

    override fun clearSession() {
        prefs.edit().remove(KEY_TOKEN).remove(KEY_NAME).commit()
    }
}

private const val KEY_BASE = "apiBaseUrl"
private const val KEY_TOKEN = "token"
private const val KEY_NAME = "landlordName"
