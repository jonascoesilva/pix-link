package br.com.chavepixvalor.domain

import br.com.chavepixvalor.BASE_CHECKOUT_URL
import java.nio.charset.StandardCharsets
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.Paths
import java.util.Base64
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class LinkGeneratorUseCaseTest {

    private val fixedNow = 1_760_000_000_000L
    private val jvmBase64UrlEncode: (ByteArray) -> String = { bytes ->
        Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)
    }

    private val useCase = LinkGeneratorUseCase(
        nowMillis = { fixedNow },
        base64UrlEncode = jvmBase64UrlEncode,
    )

    private fun decodePayload(url: String): String {
        val encoded = url.substringAfter("#p=")
        return String(Base64.getUrlDecoder().decode(encoded), StandardCharsets.UTF_8)
    }

    private fun findProjectRoot(): Path {
        var current: Path? = Paths.get("").toAbsolutePath().normalize()
        while (current != null) {
            val parser = current.resolve("web/url-parser.js")
            if (Files.exists(parser)) return current
            current = current.parent
        }
        error("Raiz do projeto não encontrada a partir de ${Paths.get("").toAbsolutePath()}")
    }

    private fun parseWithWebParser(
        url: String,
        now: Long,
        expectedKey: String,
        expectedName: String,
        expectedCity: String,
        expectedAmount: Double,
        expectedExpiration: Long?,
    ) {
        val projectRoot = findProjectRoot().toFile()
        val script = """
            'use strict';
            const assert = require('node:assert/strict');
            const parser = require('./web/url-parser.js');
            const [url, now, key, name, city, amount, expiration] = process.argv.slice(1);
            const result = parser.parseHash(new URL(url).hash, { now: Number(now) });
            assert.equal(result.ok, true, result.error);
            const data = result.data;
            assert.equal(data.k, key);
            assert.equal(data.n, name);
            assert.equal(data.c, city);
            assert.equal(data.v, Number(amount));
            assert.equal(data.exp, expiration === 'none' ? null : Number(expiration));
            process.stdout.write('ok');
        """.trimIndent()

        val process = ProcessBuilder(
            "node",
            "-e",
            script,
            url,
            now.toString(),
            expectedKey,
            expectedName,
            expectedCity,
            expectedAmount.toString(),
            expectedExpiration?.toString() ?: "none",
        )
            .directory(projectRoot)
            .redirectErrorStream(true)
            .start()

        val output = process.inputStream.bufferedReader().use { it.readText() }
        val exitCode = process.waitFor()
        assertEquals("Parser web rejeitou o link: $output", 0, exitCode)
        assertEquals("ok", output.trim())
    }

    @Test
    fun `gera URL cujo payload e aceito pelo parser web`() {
        val charge = PixCharge(
            key = "chave@pix.com",
            name = "João da Silva",
            city = "São Paulo",
            amount = 150.5,
            expirationMinutes = 15,
        )

        val url = useCase.generate(charge)
        val encoded = url.substringAfter("#p=")

        assertTrue(url.startsWith("$BASE_CHECKOUT_URL#p="))
        assertTrue(encoded.matches(Regex("^[A-Za-z0-9_-]+$")))
        assertFalse(encoded.contains('='))

        parseWithWebParser(
            url = url,
            now = fixedNow,
            expectedKey = "chave@pix.com",
            expectedName = "João da Silva",
            expectedCity = "São Paulo",
            expectedAmount = 150.5,
            expectedExpiration = fixedNow + 15 * 60_000L,
        )
    }

    @Test
    fun `codifica em Base64 URL-safe sem padding`() {
        val encoded = useCase
            .generate(PixCharge("chave@pix.com", "João da Silva", "São Paulo", 150.5, 15))
            .substringAfter("#p=")

        assertTrue(encoded.matches(Regex("^[A-Za-z0-9_-]+$")))
        assertFalse(encoded.contains('='))
        assertFalse(encoded.contains('+'))
        assertFalse(encoded.contains('/'))
    }

    @Test
    fun `omite exp quando a validade e nula`() {
        val charge = PixCharge(
            key = "11999998888",
            name = "Maria Souza",
            city = "Rio de Janeiro",
            amount = 42.75,
            expirationMinutes = null,
        )

        val url = useCase.generate(charge)
        parseWithWebParser(
            url = url,
            now = fixedNow,
            expectedKey = "11999998888",
            expectedName = "Maria Souza",
            expectedCity = "Rio de Janeiro",
            expectedAmount = 42.75,
            expectedExpiration = null,
        )
        assertFalse(decodePayload(url).contains("\"exp\""))
    }

    @Test
    fun `converte validade em instante absoluto em milissegundos`() {
        val url = useCase.generate(
            PixCharge("chave@pix.com", "João da Silva", "São Paulo", 150.5, 15),
        )

        val expiration = decodePayload(url)
            .substringAfter("\"exp\":")
            .substringBefore('}')
            .toLong()

        assertEquals(fixedNow + 15 * 60_000L, expiration)
    }

    @Test
    fun `escapa caracteres especiais do JSON`() {
        val url = useCase.generate(
            PixCharge(
                key = "chave@pix.com",
                name = "A \"B\" \\ C\nD\u0001",
                city = "São Paulo",
                amount = 42.0,
            ),
        )

        val json = decodePayload(url)

        assertTrue(json.contains("\"n\":\"A \\\"B\\\" \\\\ C\\nD\\u0001\""))
        assertTrue(json.contains("\"v\":42.00"))
    }

    @Test
    fun `formata valor sem notacao cientifica`() {
        val url = useCase.generate(
            PixCharge("chave@pix.com", "João da Silva", "São Paulo", 10_000_000.0),
        )

        assertTrue(decodePayload(url).contains("\"v\":10000000.00"))
    }

    @Test
    fun `recusa valores invalidos antes de gerar o link`() {
        val invalidAmounts = listOf(0.0, 0.001, -1.0, 10_000_000_000.0, Double.NaN, Double.POSITIVE_INFINITY)
        for (amount in invalidAmounts) {
            assertThrows(IllegalArgumentException::class.java) {
                useCase.generate(PixCharge("chave@pix.com", "Nome", "Cidade", amount))
            }
        }
    }

    @Test
    fun `recusa validade explicita nao positiva`() {
        assertThrows(IllegalArgumentException::class.java) {
            useCase.generate(PixCharge("chave@pix.com", "Nome", "Cidade", 10.0, 0))
        }
        assertThrows(IllegalArgumentException::class.java) {
            useCase.generate(PixCharge("chave@pix.com", "Nome", "Cidade", 10.0, -5))
        }
    }

    @Test
    fun `codificador Base64 URL-safe segue os vetores da RFC 4648`() {
        fun encode(text: String) = jvmBase64UrlEncode(text.toByteArray(StandardCharsets.UTF_8))

        assertEquals("", encode(""))
        assertEquals("Zg", encode("f"))
        assertEquals("Zm8", encode("fo"))
        assertEquals("Zm9v", encode("foo"))
        assertEquals("Zm9vYg", encode("foob"))
        assertEquals("Zm9vYmE", encode("fooba"))
        assertEquals("Zm9vYmFy", encode("foobar"))
        assertEquals("-_8", jvmBase64UrlEncode(byteArrayOf(0xFB.toByte(), 0xFF.toByte())))
    }
}
