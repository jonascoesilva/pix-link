package br.com.chavepixvalor.domain

/**
 * Texto compartilhado ao gerar uma cobrança Pix.
 *
 * O valor é formatado no padrão brasileiro (`R$ 1.234,56`) e reaproveita a
 * validação de [LinkGeneratorUseCase], garantindo que o texto compartilhado e o
 * payload do link usem exatamente a mesma quantia.
 */
object ShareMessage {

    private const val CURRENCY_PREFIX = "R$ "
    private const val THOUSANDS_SEPARATOR = '.'

    /** Monta a mensagem com o valor da cobrança e a URL recém-gerada. */
    fun forCharge(charge: PixCharge, checkoutUrl: String): String {
        return "Olá! Segue o link para pagamento Pix no valor de " +
            "${formatAmount(charge.amount)}: $checkoutUrl"
    }

    /**
     * Formata [amount] como reais, com duas casas decimais e separador de
     * milhares. Exemplos: `50.0` -> `R$ 50,00`; `1234.5` -> `R$ 1.234,50`.
     *
     * Lança [IllegalArgumentException] para quantias inválidas, conforme as
     * regras de [LinkGeneratorUseCase.validateAmount].
     */
    fun formatAmount(amount: Double): String {
        val plain = LinkGeneratorUseCase.validateAmount(amount)
        val integerPart = plain.substringBefore('.')
        val centsPart = plain.substringAfter('.')
        val groupedInteger = groupThousands(integerPart)
        return "$CURRENCY_PREFIX$groupedInteger,$centsPart"
    }

    private fun groupThousands(digits: String): String {
        if (digits.length <= 3) return digits

        val builder = StringBuilder(digits.length + digits.length / 3)
        val firstGroup = digits.length % 3
        if (firstGroup > 0) {
            builder.append(digits, 0, firstGroup)
        }
        var index = firstGroup
        while (index < digits.length) {
            if (builder.isNotEmpty()) builder.append(THOUSANDS_SEPARATOR)
            builder.append(digits, index, index + 3)
            index += 3
        }
        return builder.toString()
    }
}
