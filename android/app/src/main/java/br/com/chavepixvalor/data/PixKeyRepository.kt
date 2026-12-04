package br.com.chavepixvalor.data

import br.com.chavepixvalor.ui.PixKeyValidator

class PixKeyRepository(private val storage: PixKeyStorage) {

    fun list(): List<PixKey> = storage.allIds.mapNotNull { storage.get(it) }

    fun save(pixKey: PixKey): Long {
        require(pixKey.alias.isNotBlank()) { "Apelido é obrigatório." }
        require(PixKeyValidator.isValid(pixKey.pixKey)) { "Chave Pix inválida." }
        return storage.save(pixKey)
    }

    fun delete(id: Long) {
        storage.delete(id)
    }

    fun findById(id: Long): PixKey? = storage.get(id)

    fun isValid(pixKey: PixKey): Boolean =
        pixKey.alias.isNotBlank() && PixKeyValidator.isValid(pixKey.pixKey)
}
