package br.com.chavepixvalor.domain

import java.util.Base64
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class ShareMessageTest {

    private val useCase = LinkGeneratorUseCase(
        nowMillis = { 1_760_000_000_000L },
        base64UrlEncode = { bytes ->
            Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)
        },
    )

    @Test
    fun `formata valor no padrao brasileiro`() {
        assertEquals("R$ 50,00", ShareMessage.formatAmount(50.0))
        assertEquals("R$ 0,01", ShareMessage.formatAmount(0.01))
        assertEquals("R$ 1.234,56", ShareMessage.formatAmount(1234.56))
        assertEquals("R$ 1.234.567,89", ShareMessage.formatAmount(1_234_567.89))
        assertEquals("R$ 10.000.000,00", ShareMessage.formatAmount(10_000_000.0))
    }

    @Test
    fun `monta a mensagem com valor e link da cobranca`() {
        val charge = PixCharge(
            key = "chave@pix.com",
            name = "João da Silva",
            city = "São Paulo",
            amount = 150.5,
            expirationMinutes = 15,
        )

        val url = useCase.generate(charge)
        val message = ShareMessage.forCharge(charge, url)

        assertEquals(
            "Olá! Segue o link para pagamento Pix no valor de R$ 150,50: $url",
            message,
        )
        assertTrue(message.startsWith("Olá! Segue o link para pagamento Pix"))
        assertTrue(message.endsWith(url))
    }

    @Test
    fun `mensagem usa o valor arredondado do link`() {
        val charge = PixCharge(
            key = "11999998888",
            name = "Maria Souza",
            city = "Rio de Janeiro",
            amount = 42.0,
        )

        val message = ShareMessage.forCharge(charge, useCase.generate(charge))

        assertTrue(message.contains("no valor de R$ 42,00: "))
    }

    @Test
    fun `recusa quantias invalidas antes de montar a mensagem`() {
        val invalidAmounts = listOf(
            0.0,
            0.001,
            -1.0,
            10_000_000_000.0,
            Double.NaN,
            Double.POSITIVE_INFINITY,
        )

        for (amount in invalidAmounts) {
            assertThrows(IllegalArgumentException::class.java) {
                ShareMessage.formatAmount(amount)
            }
        }
    }
}
