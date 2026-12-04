package br.com.chavepixvalor.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ChargeFormDataTest {

    private val validForm = ChargeFormData(
        pixKey = "chave@pix.com",
        name = "João da Silva",
        city = "São Paulo",
        amountDigits = "15050",
        expiration = ExpirationOption.FIFTEEN_MINUTES,
    )

    @Test
    fun `bloqueia a geracao sem chave pix`() {
        assertFalse(validForm.copy(pixKey = "").canGenerate)
        assertFalse(validForm.copy(pixKey = "   ").canGenerate)
        assertNull(validForm.copy(pixKey = "").toPixChargeOrNull())
    }

    @Test
    fun `rejeita chave pix malformada como o parser web`() {
        assertFalse(validForm.copy(pixKey = "chave com espaço").canGenerate)
        assertFalse(validForm.copy(pixKey = "a".repeat(78)).canGenerate)
        assertFalse(validForm.copy(pixKey = "chave\u0000pix").canGenerate)
        assertFalse(validForm.copy(pixKey = "chave<pix>").canGenerate)
        assertNull(validForm.copy(pixKey = "chave com espaço").toPixChargeOrNull())

        assertTrue(validForm.copy(pixKey = "a".repeat(77)).canGenerate)
    }

    @Test
    fun `remove apenas espacos das extremidades da chave pix`() {
        val charge = requireNotNull(validForm.copy(pixKey = "  chave@pix.com  ").toPixChargeOrNull())
        assertEquals("chave@pix.com", charge.key)
    }

    @Test
    fun `bloqueia a geracao sem nome`() {
        assertFalse(validForm.copy(name = "").canGenerate)
        assertFalse(validForm.copy(name = "   ").canGenerate)
    }

    @Test
    fun `bloqueia a geracao com valor vazio ou zerado`() {
        assertFalse(validForm.copy(amountDigits = "").canGenerate)
        assertFalse(validForm.copy(amountDigits = "0").canGenerate)
        assertFalse(validForm.copy(amountDigits = "000").canGenerate)
        assertNull(validForm.copy(amountDigits = "").toPixChargeOrNull())
    }

    @Test
    fun `bloqueia a geracao enquanto a entrada monetaria for rejeitada`() {
        assertFalse(
            validForm.copy(
                amountDigits = "1234567890123",
                amountRejected = true,
            ).canGenerate,
        )
        assertFalse(
            validForm.copy(
                amountDigits = "12a3",
                amountRejected = true,
            ).canGenerate,
        )
        assertNull(
            validForm.copy(
                amountDigits = "12a3",
                amountRejected = true,
            ).toPixChargeOrNull(),
        )
    }

    @Test
    fun `aceita o valor maximo da mascara`() {
        val charge = requireNotNull(
            validForm.copy(amountDigits = "999999999999").toPixChargeOrNull(),
        )
        assertEquals(9_999_999_999.99, charge.amount, 0.0)
    }

    @Test
    fun `libera a geracao com dados validos`() {
        assertTrue(validForm.canGenerate)

        val charge = requireNotNull(validForm.toPixChargeOrNull())
        assertEquals("chave@pix.com", charge.key)
        assertEquals("João da Silva", charge.name)
        assertEquals("São Paulo", charge.city)
        assertEquals(150.5, charge.amount, 0.0)
        assertEquals(15, charge.expirationMinutes)
    }

    @Test
    fun `converte centavos em reais`() {
        val charge = requireNotNull(validForm.copy(amountDigits = "1").toPixChargeOrNull())
        assertEquals(0.01, charge.amount, 0.0)
    }

    @Test
    fun `sem validade omite a expiracao`() {
        val charge = requireNotNull(
            validForm.copy(expiration = ExpirationOption.NONE).toPixChargeOrNull(),
        )
        assertNull(charge.expirationMinutes)
    }

    @Test
    fun `mapeia as opcoes de validade para minutos`() {
        assertEquals(null, ExpirationOption.NONE.minutes)
        assertEquals(15, ExpirationOption.FIFTEEN_MINUTES.minutes)
        assertEquals(60, ExpirationOption.ONE_HOUR.minutes)
        assertEquals(1440, ExpirationOption.ONE_DAY.minutes)
    }
}
