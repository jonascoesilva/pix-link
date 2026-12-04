package br.com.chavepixvalor.data

interface PixKeyStorage {
    val allIds: List<Long>
    fun get(id: Long): PixKey?
    fun save(pixKey: PixKey): Long
    fun delete(id: Long)
}
