package br.com.chavepixvalor.ui

import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import br.com.chavepixvalor.domain.PixCharge
import java.nio.charset.StandardCharsets

/**
 * Opções de validade oferecidas na tela principal. O valor em minutos alimenta
 * [PixCharge.expirationMinutes]; `null` gera um link sem expiração.
 */
enum class ExpirationOption(val label: String, val minutes: Int?) {
    NONE("Sem validade", null),
    FIFTEEN_MINUTES("15 min", 15),
    ONE_HOUR("1 hora", 60),
    ONE_DAY("24 horas", 24 * 60),
}

/**
 * Regras mínimas de uma chave Pix, alinhadas com `web/url-parser.js`: nenhum
 * caractere de controle, espaço ou delimitador HTML e no máximo 77 bytes UTF-8.
 * A chave retornada por [normalize] preserva o conteúdo, removendo apenas os
 * espaços das extremidades.
 */
object PixKeyValidator {

    const val MAX_UTF8_BYTES = 77

    fun normalize(raw: String): String = raw.trim()

    fun isValid(raw: String): Boolean {
        val key = normalize(raw)
        if (key.isEmpty()) return false

        for (char in key) {
            val invalid = char.isWhitespace() ||
                Character.isSpaceChar(char) ||
                char < ' ' ||
                char in '\u007F'..'\u009F' ||
                char == '\uFEFF' ||
                char == '<' ||
                char == '>'

            if (invalid) return false
        }

        return key.toByteArray(StandardCharsets.UTF_8).size <= MAX_UTF8_BYTES
    }
}

/**
 * Máscara monetária baseada em dígitos (centavos), sem dependências.
 *
 * O usuário digita `15050` e vê `150,50`; o estado guarda somente os dígitos
 * para que inserção e exclusão em qualquer posição funcionem. A colagem de um
 * valor em reais bem formado (por exemplo `R$ 1.234,56`) também é aceita.
 *
 * Entradas malformadas, negativas ou acima de R$ 9.999.999.999,99 são
 * rejeitadas em vez de convertidas silenciosamente em outra quantia.
 */
object CurrencyMask {

    /** Doze dígitos = R$ 9.999.999.999,99, o maior valor aceito pelo parser web. */
    const val MAX_DIGITS = 12

    /** Maior valor aceito, em centavos. */
    const val MAX_CENTS = 999_999_999_999L

    private const val MAX_REAIS_DIGITS = 10

    sealed interface ParseResult {
        data class Valid(val digits: String) : ParseResult
        data object Empty : ParseResult
        data class Invalid(val reason: String) : ParseResult
    }

    /**
     * Interpreta a entrada do campo monetário. Uma sequência apenas de dígitos
     * é tratada como centavos (digitação progressiva). Valores com prefixo
     * `R$` ou com separadores são interpretados como reais formatados.
     */
    fun parse(input: String): ParseResult {
        var text = input.trim()
        if (text.isEmpty()) return ParseResult.Empty

        var hasCurrencyPrefix = false
        if (text.startsWith("R$", ignoreCase = true)) {
            hasCurrencyPrefix = true
            text = text.substring(2).trimStart()
            if (text.isEmpty()) return invalid("Informe um valor depois de R$.")
        }

        if (text.any { it.isWhitespace() || Character.isSpaceChar(it) || it == '\uFEFF' }) {
            return invalid("O valor não pode conter espaços.")
        }
        if (text.any { it == '-' || it == '+' }) {
            return invalid("O valor deve ser positivo.")
        }

        if (text.all(::isAsciiDigit)) {
            return if (hasCurrencyPrefix) {
                parseReaisInteger(text)
            } else {
                parseCentavos(text)
            }
        }

        return parseFormattedReais(text)
    }

    /**
     * Mantém apenas os dígitos significativos da entrada, rejeitando qualquer
     * valor que não represente uma quantia válida.
     */
    fun sanitizeDigits(input: String): String = when (val result = parse(input)) {
        is ParseResult.Valid -> result.digits
        ParseResult.Empty -> ""
        is ParseResult.Invalid -> throw IllegalArgumentException(result.reason)
    }

    /**
     * Formata dígitos de centavos como valor em reais, sem o prefixo `R$`.
     * Exemplos: `"1"` -> `"0,01"`, `"123456"` -> `"1.234,56"`.
     *
     * Lança [IllegalArgumentException] quando a entrada não é composta apenas
     * por dígitos ou excede o limite de [MAX_DIGITS].
     */
    fun format(digits: String): String {
        if (digits.isEmpty()) return ""
        require(digits.all(::isAsciiDigit)) {
            "A máscara monetária aceita apenas dígitos."
        }

        val sanitized = digits.trimStart('0')
        if (sanitized.isEmpty()) return ""
        require(sanitized.length <= MAX_DIGITS) {
            "O valor excede o limite de R$ 9.999.999.999,99."
        }

        val padded = sanitized.padStart(3, '0')
        val cents = padded.takeLast(2)
        val units = groupThousands(padded.dropLast(2))
        return "$units,$cents"
    }

    /** Variante de [format] que devolve `null` para entradas inválidas. */
    fun formatOrNull(digits: String): String? = runCatching { format(digits) }.getOrNull()

    /** Converte a entrada em centavos, lançando erro quando ela é inválida. */
    fun toCents(input: String): Long = when (val result = parse(input)) {
        is ParseResult.Valid -> result.digits.toLong()
        ParseResult.Empty -> 0L
        is ParseResult.Invalid -> throw IllegalArgumentException(result.reason)
    }

    /** Converte a entrada em centavos ou devolve `null` quando ela é inválida. */
    fun toCentsOrNull(input: String): Long? = when (val result = parse(input)) {
        is ParseResult.Valid -> result.digits.toLong()
        ParseResult.Empty -> 0L
        is ParseResult.Invalid -> null
    }

    private fun parseCentavos(text: String): ParseResult {
        val digits = text.trimStart('0')
        if (digits.isEmpty()) return ParseResult.Empty
        if (digits.length > MAX_DIGITS) {
            return invalid("O valor excede o limite de R$ 9.999.999.999,99.")
        }
        return ParseResult.Valid(digits)
    }

    private fun parseReaisInteger(text: String): ParseResult {
        val digits = text.trimStart('0')
        if (digits.isEmpty()) return ParseResult.Empty
        if (digits.length > MAX_REAIS_DIGITS) {
            return invalid("O valor excede o limite de R$ 9.999.999.999,99.")
        }

        val reais = digits.toLongOrNull() ?: return invalid("Valor inválido.")
        val cents = reais * 100L
        if (cents > MAX_CENTS) {
            return invalid("O valor excede o limite de R$ 9.999.999.999,99.")
        }
        return if (cents == 0L) ParseResult.Empty else ParseResult.Valid(cents.toString())
    }

    private fun parseFormattedReais(text: String): ParseResult {
        if (!text.all { isAsciiDigit(it) || it == '.' || it == ',' }) {
            return invalid("Formato de valor inválido.")
        }
        if (text.first() == '.' || text.first() == ',') {
            return invalid("Formato de valor inválido.")
        }

        val lastDot = text.lastIndexOf('.')
        val lastComma = text.lastIndexOf(',')
        val decimalSeparator: Char
        val thousandsSeparator: Char?

        when {
            lastDot >= 0 && lastComma >= 0 -> {
                if (lastDot > lastComma) {
                    decimalSeparator = '.'
                    thousandsSeparator = ','
                } else {
                    decimalSeparator = ','
                    thousandsSeparator = '.'
                }
            }
            lastComma >= 0 -> {
                decimalSeparator = ','
                thousandsSeparator = null
            }
            lastDot >= 0 -> {
                decimalSeparator = '.'
                thousandsSeparator = null
            }
            else -> return invalid("Formato de valor inválido.")
        }

        val decimalIndex = text.lastIndexOf(decimalSeparator)
        val integerPart = text.substring(0, decimalIndex)
        val fractionPart = text.substring(decimalIndex + 1)

        if (integerPart.isEmpty() || fractionPart.isEmpty()) {
            return invalid("Formato de valor inválido.")
        }
        if (fractionPart.length > 2 || !fractionPart.all(::isAsciiDigit)) {
            return invalid("Use no máximo duas casas decimais.")
        }

        val integerDigits = if (thousandsSeparator == null) {
            if (!integerPart.all(::isAsciiDigit)) {
                return invalid("Formato de valor inválido.")
            }
            integerPart
        } else {
            val groups = integerPart.split(thousandsSeparator)
            if (groups.size < 2 ||
                groups.first().isEmpty() ||
                groups.first().length > 3 ||
                !groups.first().all(::isAsciiDigit)
            ) {
                return invalid("Agrupamento de milhares inválido.")
            }
            if (groups.drop(1).any { it.length != 3 || !it.all(::isAsciiDigit) }) {
                return invalid("Agrupamento de milhares inválido.")
            }
            groups.joinToString("")
        }

        val normalizedInteger = integerDigits.trimStart('0').ifEmpty { "0" }
        if (normalizedInteger.length > MAX_REAIS_DIGITS) {
            return invalid("O valor excede o limite de R$ 9.999.999.999,99.")
        }

        val reais = normalizedInteger.toLongOrNull() ?: return invalid("Valor inválido.")
        val fraction = (fractionPart + "0").take(2).toLong()
        val cents = reais * 100L + fraction

        if (cents > MAX_CENTS) {
            return invalid("O valor excede o limite de R$ 9.999.999.999,99.")
        }
        return if (cents == 0L) ParseResult.Empty else ParseResult.Valid(cents.toString())
    }

    private fun invalid(reason: String): ParseResult = ParseResult.Invalid(reason)

    private fun isAsciiDigit(char: Char): Boolean = char in '0'..'9'

    private fun groupThousands(digits: String): String {
        if (digits.length <= 3) return digits

        val builder = StringBuilder()
        val firstGroup = digits.length % 3
        if (firstGroup > 0) {
            builder.append(digits, 0, firstGroup)
        }
        var index = firstGroup
        while (index < digits.length) {
            if (builder.isNotEmpty()) builder.append('.')
            builder.append(digits, index, index + 3)
            index += 3
        }
        return builder.toString()
    }
}

/**
 * Aplica a máscara monetária apenas na exibição. O estado do campo continua
 * sendo a sequência de dígitos, e [OffsetMapping] converte as posições do
 * cursor entre dígitos e o texto com vírgula e separadores de milhares.
 */
class CurrencyVisualTransformation : VisualTransformation {

    override fun filter(text: AnnotatedString): TransformedText {
        val digits = text.text
        val formatted = CurrencyMask.formatOrNull(digits)
        if (formatted == null || (formatted.isEmpty() && digits.isNotEmpty())) {
            return TransformedText(text, OffsetMapping.Identity)
        }

        return TransformedText(
            AnnotatedString(formatted),
            CurrencyOffsetMapping(digits, formatted),
        )
    }
}

private class CurrencyOffsetMapping(
    private val digits: String,
    private val formatted: String,
) : OffsetMapping {

    // Posições dos dígitos originais no texto formatado. Os zeros à esquerda
    // usados para completar os centavos não fazem parte do estado, por isso
    // apenas os últimos `digits.length` dígitos são considerados.
    private val digitOffsets: IntArray = buildList {
        formatted.forEachIndexed { index, char ->
            if (char in '0'..'9') add(index)
        }
    }.takeLast(digits.length).toIntArray()

    override fun originalToTransformed(offset: Int): Int {
        if (digits.isEmpty()) return 0
        if (offset <= 0) return 0
        if (offset >= digits.length) return formatted.length

        // Posição logo após o dígito anterior. Quando há vírgula ou ponto de
        // milhar nessa fronteira, o cursor fica antes do separador, o que evita
        // saltos ao inserir ou apagar números no meio do valor.
        return digitOffsets[offset - 1] + 1
    }

    override fun transformedToOriginal(offset: Int): Int {
        return digitOffsets.count { it < offset }
    }
}

/**
 * Estado do formulário da tela principal. Centraliza as regras de validação
 * usadas para habilitar (ou bloquear) a geração do link.
 */
data class ChargeFormData(
    val pixKey: String = "",
    val name: String = "",
    val city: String = "",
    val amountDigits: String = "",
    val expiration: ExpirationOption = ExpirationOption.NONE,
    val amountRejected: Boolean = false,
) {
    val amountCents: Long
        get() = if (amountRejected) 0L else CurrencyMask.toCentsOrNull(amountDigits) ?: 0L

    val normalizedPixKey: String get() = PixKeyValidator.normalize(pixKey)

    val hasPixKey: Boolean get() = PixKeyValidator.isValid(pixKey)

    val hasName: Boolean get() = name.isNotBlank()

    val hasAmount: Boolean get() = !amountRejected && amountCents > 0L

    /** Só libera a geração com chave válida, nome e valor positivo aceito. */
    val canGenerate: Boolean get() = hasPixKey && hasName && hasAmount

    /** Converte o formulário em [PixCharge] ou `null` quando inválido. */
    fun toPixChargeOrNull(): PixCharge? {
        if (!canGenerate) return null

        return PixCharge(
            key = normalizedPixKey,
            name = name.trim(),
            city = city.trim(),
            amount = amountCents / CENTS_PER_REAL,
            expirationMinutes = expiration.minutes,
        )
    }

    private companion object {
        const val CENTS_PER_REAL = 100.0
    }
}
