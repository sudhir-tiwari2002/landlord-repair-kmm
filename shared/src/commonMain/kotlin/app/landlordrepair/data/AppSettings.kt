package app.landlordrepair.data

interface AppSettings {
    fun apiBaseUrl(): String?
    fun setApiBaseUrl(url: String)
    fun token(): String?
    fun landlordName(): String?
    fun setSession(token: String, name: String)
    fun clearSession()
}
