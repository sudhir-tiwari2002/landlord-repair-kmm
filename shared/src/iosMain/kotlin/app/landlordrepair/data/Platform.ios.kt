package app.landlordrepair.data

import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.engine.darwin.Darwin
import platform.Foundation.NSUserDefaults

actual fun platformEngine(): HttpClientEngine = Darwin.create()

actual fun platformSettings(): AppSettings = IosSettings

private object IosSettings : AppSettings {
    private val defaults = NSUserDefaults.standardUserDefaults

    override fun apiBaseUrl(): String? = defaults.stringForKey(KEY_BASE)

    override fun setApiBaseUrl(url: String) {
        defaults.setObject(url, forKey = KEY_BASE)
    }

    override fun token(): String? = defaults.stringForKey(KEY_TOKEN)

    override fun landlordName(): String? = defaults.stringForKey(KEY_NAME)

    override fun setSession(token: String, name: String) {
        defaults.setObject(token, forKey = KEY_TOKEN)
        defaults.setObject(name, forKey = KEY_NAME)
    }

    override fun clearSession() {
        defaults.removeObjectForKey(KEY_TOKEN)
        defaults.removeObjectForKey(KEY_NAME)
    }
}

private const val KEY_BASE = "apiBaseUrl"
private const val KEY_TOKEN = "token"
private const val KEY_NAME = "landlordName"
