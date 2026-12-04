package br.com.chavepixvalor.domain

import android.util.Base64
import br.com.chavepixvalor.BASE_CHECKOUT_URL
import java.math.BigDecimal
import java.math.RoundingMode
import java.nio.charset.StandardCharsets

/**
 * Dados de uma cobrança Pix usados para gerar o link de checkout.
 *
 * [amount] é o valor em reais. [expirationMinutes] é a validade escolhida no
 * app (por exemplo, 15 minutos) ou `null` para um link sem expiração.
 */
data class PixCharge(
    val key: String,
    val name: String,
    val city: String,
    val amount: Double,
    val expirationMinutes: Int? = null,
)

/**
 * Gera o link de checkout a partir de uma [PixCharge].
 *
 * O payload é o JSON compacto `{"k","n","c","v","exp"}` codificado em Base64
 * URL-Safe sem padding, no mesmo formato lido por `web/url-parser.js`:
 *
 * ```
 * https://SEU-USUARIO.github.io/pix-link/#p=<BASE64URL>
 * ```
 *
 * O campo `exp` é um instante absoluto em milissegundos Unix (agora +
 * [PixCharge.expirationMinutes]), pois o parser web rejeita durações pequenas
 * por serem ambíguas. Quando a validade é `null`, o campo é omitido.
 *
 * @param baseCheckoutUrl base do link (padrão: [BASE_CHECKOUT_URL]).
 * @param nowMillis relógio usado para calcular `exp` (injetável em testes).
 * @param base64UrlEncode codificador Base64 URL-Safe sem padding. O padrão usa
 *   `android.util.Base64`; testes JVM podem injetar `java.util.Base64`.
 */
class LinkGeneratorUseCase(
    private val baseCheckoutUrl: String = BASE_CHECKOUT_URL,
    private val nowMillis: () -> Long = System::currentTimeMillis,
    private val base64UrlEncode: (ByteArray) -> String = Companion::androidBase64UrlEncode,
) {

    /**
     * Serializa [charge] e devolve a URL completa do checkout.
     */
    fun generate(charge: PixCharge): String {
        val payload = buildPayload(charge, nowMillis())
        val encoded = base64UrlEncode(payload.toByteArray(StandardCharsets.UTF_8))
        return "$baseCheckoutUrl#p=$encoded"
    }

    private fun buildPayload(charge: PixCharge, now: Long): String {
        val amount = validateAmount(charge.amount)
        val expiration = charge.expirationMinutes?.let { minutes ->
            require(minutes > 0) { "Validade da cobrança deve ser positiva." }
            now + minutes.toLong() * MILLIS_PER_MINUTE
        }

        return buildString {
            append("{\"k\":").append(jsonString(charge.key))
            append(",\"n\":").append(jsonString(charge.name))
            append(",\"c\":").append(jsonString(charge.city))
            append(",\"v\":").append(amount)
            if (expiration != null) {
                append(",\"exp\":").append(expiration)
            }
            append('}')
        }
    }

    companion object {
        private const val MILLIS_PER_MINUTE = 60_000L
        private val MAX_AMOUNT = BigDecimal("9999999999.99")
        private val ONE_CENT = BigDecimal("0.01")

        /**
         * Codifica [bytes] em Base64 URL-Safe sem padding usando a API nativa do
         * Android, conforme a Task 2.2.
         */
        fun androidBase64UrlEncode(bytes: ByteArray): String {
            return Base64.encodeToString(
                bytes,
                Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING,
            )
        }

        /**
         * Valida e formata o valor como número JSON com duas casas e sem notação
         * científica. Recusa valores inválidos antes da geração do link, inclusive
         * frações de centavo.
         */
        internal fun validateAmount(amount: Double): String {
            require(amount.isFinite()) { "Valor da cobrança inválido." }
            val decimal = BigDecimal.valueOf(amount)
            require(decimal > BigDecimal.ZERO) { "Valor da cobrança inválido." }
            require(decimal <= MAX_AMOUNT) { "Valor da cobrança inválido." }

            val cents = decimal.divide(ONE_CENT)
            require(cents.stripTrailingZeros().scale() <= 0) {
                "Valor da cobrança inválido."
            }

            return decimal.setScale(2, RoundingMode.UNNECESSARY).toPlainString()
        }

        /**
         * Escapa uma string para JSON (aspas, barras e caracteres de controle),
         * preservando os demais caracteres Unicode.
         */
        internal fun jsonString(value: String): String = buildString(value.length + 2) {
            append('"')
            for (char in value) {
                when (char) {
                    '"' -> append("\\\"")
                    '\\' -> append("\\\\")
                    '\b' -> append("\\b")
                    '\u000C' -> append("\\f")
                    '\n' -> append("\\n")
                    '\r' -> append("\\r")
                    '\t' -> append("\\t")
                    else -> if (char < ' ') {
                        append("\\u")
                        append(char.code.toString(16).padStart(4, '0'))
                    } else {
                        append(char)
                    }
                }
            }
            append('"')
        }
    }
}
