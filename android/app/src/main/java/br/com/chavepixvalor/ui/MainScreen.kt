package br.com.chavepixvalor.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import br.com.chavepixvalor.data.ChargePreferences
import br.com.chavepixvalor.domain.PixCharge
import br.com.chavepixvalor.ui.theme.ChavePixValorTheme

/**
 * Tela principal do app: coleta os dados da cobrança, salva chave/nome/cidade
 * localmente e entrega uma [PixCharge] válida ao callback de geração.
 *
 * @param onGenerateAndShare Recebe a cobrança pronta ao tocar no botão. A Task
 *   2.4 conecta este callback à geração do link e ao compartilhamento nativo.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MainScreen(
    modifier: Modifier = Modifier,
    preferences: ChargePreferences = rememberChargePreferences(),
    onGenerateAndShare: (PixCharge) -> Unit = {},
) {
    val saved = remember(preferences) { preferences.load() }

    var pixKey by rememberSaveable { mutableStateOf(saved.key) }
    var name by rememberSaveable { mutableStateOf(saved.name) }
    var city by rememberSaveable { mutableStateOf(saved.city) }
    var amountField by rememberSaveable(stateSaver = TextFieldValue.Saver) {
        mutableStateOf(TextFieldValue(""))
    }
    var amountRejected by rememberSaveable { mutableStateOf(false) }
    var expiration by rememberSaveable { mutableStateOf(ExpirationOption.NONE) }

    LaunchedEffect(pixKey, name, city) {
        preferences.save(pixKey, name, city)
    }

    val form = ChargeFormData(
        pixKey = pixKey,
        name = name,
        city = city,
        amountDigits = amountField.text,
        expiration = expiration,
        amountRejected = amountRejected,
    )

    val onAmountChange: (TextFieldValue) -> Unit = { newValue ->
        when (val parsed = CurrencyMask.parse(newValue.text)) {
            is CurrencyMask.ParseResult.Valid -> {
                amountRejected = false
                val digits = parsed.digits
                val selection = if (newValue.text == digits) {
                    newValue.selection
                } else {
                    TextRange(digits.length)
                }
                amountField = TextFieldValue(digits, selection)
            }

            CurrencyMask.ParseResult.Empty -> {
                amountRejected = false
                amountField = TextFieldValue("")
            }

            is CurrencyMask.ParseResult.Invalid -> {
                // Mantém o texto rejeitado visível (sem reformatá-lo) e desabilita
                // a geração até que a entrada volte a ser uma quantia válida.
                amountRejected = true
                amountField = newValue
            }
        }
    }

    Scaffold(modifier = modifier.fillMaxSize()) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .imePadding()
                .padding(horizontal = 24.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "Nova cobrança Pix",
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
                Text(
                    text = "Chave, nome e cidade ficam salvos para as próximas cobranças.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            OutlinedTextField(
                value = pixKey,
                onValueChange = { pixKey = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Chave Pix") },
                placeholder = { Text("CPF, e-mail, telefone ou chave aleatória") },
                singleLine = true,
            )

            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Nome do Recebedor") },
                singleLine = true,
            )

            OutlinedTextField(
                value = city,
                onValueChange = { city = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Cidade") },
                singleLine = true,
            )

            OutlinedTextField(
                value = amountField,
                onValueChange = onAmountChange,
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Valor") },
                prefix = { Text("R$ ") },
                placeholder = { Text("0,00") },
                singleLine = true,
                isError = amountRejected,
                supportingText = if (amountRejected) {
                    {
                        Text("Valor inválido. Use até R$ 9.999.999.999,99.")
                    }
                } else {
                    null
                },
                visualTransformation = CurrencyVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            )

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Validade do link",
                    style = MaterialTheme.typography.titleSmall,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    ExpirationOption.entries.forEach { option ->
                        FilterChip(
                            selected = expiration == option,
                            onClick = { expiration = option },
                            label = { Text(option.label) },
                        )
                    }
                }
            }

            Button(
                onClick = { form.toPixChargeOrNull()?.let(onGenerateAndShare) },
                enabled = form.canGenerate,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp),
            ) {
                Text(
                    text = "Gerar e Compartilhar Link",
                    style = MaterialTheme.typography.titleMedium,
                )
            }
        }
    }
}

@Composable
private fun rememberChargePreferences(): ChargePreferences {
    val context = LocalContext.current
    return remember(context) { ChargePreferences(context) }
}

@Preview(showBackground = true)
@Composable
private fun MainScreenPreview() {
    ChavePixValorTheme {
        MainScreen()
    }
}
