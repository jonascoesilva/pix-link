package br.com.chavepixvalor.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test

class PixKeyRepositoryTest {

    private lateinit var repository: PixKeyRepository

    @Before
    fun setUp() {
        repository = PixKeyRepository(InMemoryPixKeyStorage())
    }

    @Test
    fun `lista inicia vazia`() {
        assertTrue(repository.list().isEmpty())
    }

    @Test
    fun `salva e lista uma chave`() {
        val id = repository.save(PixKey(0, "Meu CPF", "cpf@exemplo.com", "Fulano", "São Paulo"))
        assertNotNull(id)
        assertEquals(1, repository.list().size)
        val salvo = repository.findById(id)
        assertNotNull(salvo)
        assertEquals("Meu CPF", salvo!!.alias)
        assertEquals("cpf@exemplo.com", salvo.pixKey)
        assertEquals("Fulano", salvo.name)
        assertEquals("São Paulo", salvo.city)
    }

    @Test
    fun `edita chave existente pelo mesmo id`() {
        val id = repository.save(PixKey(0, "Apelido", "chave@pix.com", "Nome", "Cidade"))
        repository.save(PixKey(id, "Novo Apelido", "outra@pix.com", "Nome 2", "Cidade 2"))
        val atualizado = repository.findById(id)
        assertNotNull(atualizado)
        assertEquals("Novo Apelido", atualizado!!.alias)
        assertEquals("outra@pix.com", atualizado.pixKey)
        assertEquals(1, repository.list().size)
    }

    @Test
    fun `exclui chave`() {
        val id = repository.save(PixKey(0, "Apelido", "chave@pix.com", "Nome", "Cidade"))
        repository.delete(id)
        assertNull(repository.findById(id))
        assertTrue(repository.list().isEmpty())
    }

    @Test
    fun `rejeita apelido em branco`() {
        try {
            repository.save(PixKey(0, "   ", "chave@pix.com", "Nome", "Cidade"))
            fail("Esperava IllegalArgumentException")
        } catch (e: IllegalArgumentException) {
            // esperado
        }
    }

    @Test
    fun `rejeita chave pix invalida`() {
        try {
            repository.save(PixKey(0, "Apelido", "chave com espaco", "Nome", "Cidade"))
            fail("Esperava IllegalArgumentException")
        } catch (e: IllegalArgumentException) {
            // esperado
        }
        try {
            repository.save(PixKey(0, "Apelido", "", "Nome", "Cidade"))
            fail("Esperava IllegalArgumentException")
        } catch (e: IllegalArgumentException) {
            // esperado
        }
    }

    @Test
    fun `aceita chave pix valida`() {
        assertTrue(repository.isValid(PixKey(0, "Apelido", "chave@pix.com", "Nome", "Cidade")))
        assertTrue(repository.isValid(PixKey(0, "A", "a".repeat(77), "", "")))
    }

    @Test
    fun `nao aceita chave pix acima do limite`() {
        assertFalse(repository.isValid(PixKey(0, "Apelido", "a".repeat(78), "", "")))
    }
}
