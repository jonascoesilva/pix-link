package br.com.chavepixvalor.data

import android.content.Context

class SharedPreferencesPixKeyStorage(context: Context) : PixKeyStorage {

    private val preferences = context.applicationContext
        .getSharedPreferences("pix_keys", Context.MODE_PRIVATE)

    private companion object {
        const val NEXT_ID = "next_id"
        const val PREFIX = "pk_"
        const val SUFFIX_ALIAS = "_alias"
        const val SUFFIX_PIX_KEY = "_pix_key"
        const val SUFFIX_NAME = "_name"
        const val SUFFIX_CITY = "_city"
    }

    override val allIds: List<Long>
        get() {
            val nextId = preferences.getLong(NEXT_ID, 1L)
            return (1L until nextId).filter { id ->
                preferences.contains("${PREFIX}${id}${SUFFIX_ALIAS}")
            }.toList()
        }

    override fun get(id: Long): PixKey? {
        val alias = preferences.getString("${PREFIX}${id}${SUFFIX_ALIAS}", null) ?: return null
        return PixKey(
            id = id,
            alias = alias,
            pixKey = preferences.getString("${PREFIX}${id}${SUFFIX_PIX_KEY}", "").orEmpty(),
            name = preferences.getString("${PREFIX}${id}${SUFFIX_NAME}", "").orEmpty(),
            city = preferences.getString("${PREFIX}${id}${SUFFIX_CITY}", "").orEmpty(),
        )
    }

    override fun save(pixKey: PixKey): Long {
        val id = if (pixKey.id == 0L) {
            preferences.getLong(NEXT_ID, 1L).also { newId ->
                preferences.edit().putLong(NEXT_ID, newId + 1).apply()
            }
        } else {
            pixKey.id
        }
        preferences.edit()
            .putString("${PREFIX}${id}${SUFFIX_ALIAS}", pixKey.alias)
            .putString("${PREFIX}${id}${SUFFIX_PIX_KEY}", pixKey.pixKey)
            .putString("${PREFIX}${id}${SUFFIX_NAME}", pixKey.name)
            .putString("${PREFIX}${id}${SUFFIX_CITY}", pixKey.city)
            .apply()
        return id
    }

    override fun delete(id: Long) {
        preferences.edit()
            .remove("${PREFIX}${id}${SUFFIX_ALIAS}")
            .remove("${PREFIX}${id}${SUFFIX_PIX_KEY}")
            .remove("${PREFIX}${id}${SUFFIX_NAME}")
            .remove("${PREFIX}${id}${SUFFIX_CITY}")
            .apply()
    }
}
