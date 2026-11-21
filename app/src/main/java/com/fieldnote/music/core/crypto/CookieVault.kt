package com.fieldnote.music.core.crypto

import android.content.Context
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import com.fieldnote.music.domain.model.SourceType

class CookieVault(context: Context) {
    private val masterKey = MasterKey.Builder(context)
        .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
        .build()

    private val prefs = EncryptedSharedPreferences.create(
        context,
        "fieldnote_cookie_vault",
        masterKey,
        EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
        EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
    )

    fun saveCookie(source: SourceType, cookie: String) {
        prefs.edit().putString(source.name, cookie).apply()
    }

    fun getCookie(source: SourceType): String? = prefs.getString(source.name, null)

    fun clearCookie(source: SourceType) {
        prefs.edit().remove(source.name).apply()
    }
}
