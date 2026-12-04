package br.com.chavepixvalor.data

import android.content.Context

/**
 * Preferências locais da última cobrança. Chave Pix, nome e cidade são salvos
 * automaticamente para que o usuário não precise redigitá-los.
 */
class ChargePreferences(context: Context) {

    private val preferences = context.applicationContext
        .getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE)

    fun load(): SavedCharge = SavedCharge(
        key = preferences.getString(KEY_PIX_KEY, "").orEmpty(),
        name = preferences.getString(KEY_NAME, "").orEmpty(),
        city = preferences.getString(KEY_CITY, "").orEmpty(),
    )

    fun save(key: String, name: String, city: String) {
        preferences.edit()
            .putString(KEY_PIX_KEY, key)
            .putString(KEY_NAME, name)
            .putString(KEY_CITY, city)
            .apply()
    }

    private companion object {
        const val PREFERENCES_NAME = "pix_charge"
        const val KEY_PIX_KEY = "pix_key"
        const val KEY_NAME = "name"
        const val KEY_CITY = "city"
    }
}

/** Dados persistidos entre sessões. */
data class SavedCharge(
    val key: String = "",
    val name: String = "",
    val city: String = "",
)
