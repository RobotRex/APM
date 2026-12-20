package fr.netypareo.agenda

import android.content.Context
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKeys

interface CalendarUrlStorage {
    fun read(): String?
    fun write(url: String)
    fun clear()
}

class EncryptedCalendarUrlStorage(context: Context) : CalendarUrlStorage {
    private val masterKeyAlias = MasterKeys.getOrCreate(MasterKeys.AES256_GCM_SPEC)
    private val preferences = EncryptedSharedPreferences.create(
        PREFERENCES_NAME,
        masterKeyAlias,
        context,
        EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
        EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
    )

    override fun read(): String? = preferences.getString(KEY_URL, null)

    override fun write(url: String) {
        preferences.edit().putString(KEY_URL, url).apply()
    }

    override fun clear() {
        preferences.edit().remove(KEY_URL).apply()
    }

    private companion object {
        const val PREFERENCES_NAME = "netypareo_secure_preferences"
        const val KEY_URL = "calendar_url"
    }
}
