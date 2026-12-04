package br.com.chavepixvalor.ui

import androidx.compose.ui.text.AnnotatedString
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class CurrencyMaskTest {

    @Test
    fun `formata centavos progressivamente`() {
        assertEquals("", CurrencyMask.format(""))
        assertEquals("0,01", CurrencyMask.format("1"))
        assertEquals("0,12", CurrencyMask.format("12"))
        assertEquals("1,23", CurrencyMask.format("123"))
        assertEquals("1.234,56", CurrencyMask.format("123456"))
        assertEquals("1.234.567,89", CurrencyMask.format("123456789"))
        assertEquals("9.999.999.999,99", CurrencyMask.format("999999999999"))
    }

    @Test
    fun `interpreta digitacao em centavos`() {
        assertEquals(CurrencyMask.ParseResult.Valid("123456"), CurrencyMask.parse("123456"))
        assertEquals(CurrencyMask.ParseResult.Empty, CurrencyMask.parse(""))
        assertEquals(CurrencyMask.ParseResult.Empty, CurrencyMask.parse("000"))
        assertEquals("123456", CurrencyMask.sanitizeDigits("000123456"))
    }

    @Test
    fun `aceita colagem de reais bem formados`() {
        assertEquals(CurrencyMask.ParseResult.Valid("123456"), CurrencyMask.parse("R$ 1.234,56"))
        assertEquals(CurrencyMask.ParseResult.Valid("15050"), CurrencyMask.parse("150,50"))
        assertEquals(CurrencyMask.ParseResult.Valid("123456"), CurrencyMask.parse("1,234.56"))
        assertEquals(CurrencyMask.ParseResult.Valid("12300"), CurrencyMask.parse("R$ 123"))
        assertEquals(CurrencyMask.ParseResult.Valid("1"), CurrencyMask.parse("R$ 0,01"))
    }

    @Test
    fun `rejeita entrada malformada negativa ou acima do limite`() {
        val invalidInputs = listOf(
            "12a3",
            "1 5",
            "1..2,3",
            "1.234,5.6",
            "1,234,56",
            "R$ ",
            "R$ abc",
            "-1,00",
            "+1,00",
            "1,234",
            "1000000000000",
            "1234567890123",
            "R$ 10.000.000.000,00",
            "99.999.999.999,99",
        )

        for (input in invalidInputs) {
            assertThrows("Entrada deveria ser rejeitada: $input", IllegalArgumentException::class.java) {
                CurrencyMask.toCents(input)
            }
        }

        assertNull(CurrencyMask.toCentsOrNull("12a3"))
        assertNull(CurrencyMask.toCentsOrNull("-1,00"))
        assertNull(CurrencyMask.toCentsOrNull("1234567890123"))
    }

    @Test
    fun `rejeita formato invalido da mascara`() {
        assertThrows(IllegalArgumentException::class.java) {
            CurrencyMask.format("1234567890123")
        }
        assertThrows(IllegalArgumentException::class.java) {
            CurrencyMask.format("12a3")
        }
    }

    @Test
    fun `converte entradas validas em centavos`() {
        assertEquals(0L, CurrencyMask.toCents(""))
        assertEquals(1L, CurrencyMask.toCents("1"))
        assertEquals(15050L, CurrencyMask.toCents("15050"))
        assertEquals(15050L, CurrencyMask.toCents("150,50"))
        assertEquals(123456L, CurrencyMask.toCents("R$ 1.234,56"))
        assertEquals(999999999999L, CurrencyMask.toCents("R$ 9.999.999.999,99"))
    }

    @Test
    fun `mapeia os offsets ao redor de virgula e separadores`() {
        val transformed = CurrencyVisualTransformation().filter(AnnotatedString("123456"))
        val mapping = transformed.offsetMapping

        assertEquals("1.234,56", transformed.text.text)

        assertEquals(0, mapping.originalToTransformed(0))
        assertEquals(1, mapping.originalToTransformed(1))
        assertEquals(3, mapping.originalToTransformed(2))
        assertEquals(4, mapping.originalToTransformed(3))
        assertEquals(5, mapping.originalToTransformed(4))
        assertEquals(7, mapping.originalToTransformed(5))
        assertEquals(8, mapping.originalToTransformed(6))

        assertEquals(0, mapping.transformedToOriginal(0))
        assertEquals(1, mapping.transformedToOriginal(1))
        assertEquals(1, mapping.transformedToOriginal(2))
        assertEquals(2, mapping.transformedToOriginal(3))
        assertEquals(3, mapping.transformedToOriginal(4))
        assertEquals(4, mapping.transformedToOriginal(5))
        assertEquals(4, mapping.transformedToOriginal(6))
        assertEquals(5, mapping.transformedToOriginal(7))
        assertEquals(6, mapping.transformedToOriginal(8))
    }

    @Test
    fun `mapeia os zeros de preenchimento dos centavos`() {
        val transformed = CurrencyVisualTransformation().filter(AnnotatedString("1"))
        val mapping = transformed.offsetMapping

        assertEquals("0,01", transformed.text.text)
        assertEquals(0, mapping.originalToTransformed(0))
        assertEquals(4, mapping.originalToTransformed(1))
        assertEquals(0, mapping.transformedToOriginal(3))
        assertEquals(1, mapping.transformedToOriginal(4))
    }

    @Test
    fun `preserva insercao e exclusao em qualquer posicao`() {
        val inserted = "123".substring(0, 1) + "9" + "123".substring(1)
        assertEquals("19,23", CurrencyMask.format(inserted))

        val removed = "123456".removeRange(4, 5)
        assertEquals("123,46", CurrencyMask.format(removed))
    }

    @Test
    fun `mantem texto invalido sem reformatar na transformacao`() {
        val invalid = "1234567890123"
        val transformed = CurrencyVisualTransformation().filter(AnnotatedString(invalid))

        assertEquals(invalid, transformed.text.text)
        assertTrue(transformed.offsetMapping.transformedToOriginal(3) == 3)
    }
}
