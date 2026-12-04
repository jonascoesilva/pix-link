package br.com.chavepixvalor.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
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
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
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
import br.com.chavepixvalor.data.PixKey
import br.com.chavepixvalor.domain.PixCharge
import br.com.chavepixvalor.ui.theme.ChavePixValorTheme

const val TAB_LINK_RAPIDO = 0
const val TAB_MINHAS_CHAVES = 1

/**
 * Tela principal do app: navega entre "Link Rápido" (formulário de cobrança) e
 * "Minhas Chaves" (CRUD local de chaves Pix). A barra de topo exibe o título da
 * aba ativa e um botão de alternância de tema claro/escuro.
 *
 * @param isDark Tema escuro atual (controlado em [MainActivity]).
 * @param onThemeToggle Inverte a preferência de tema.
 * @param onGenerateAndShare Recebe a cobrança pronta ao tocar no botão.
 */
@OptIn(ExperimentalLayoutApi::class, androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun MainScreen(
    modifier: Modifier = Modifier,
    isDark: Boolean = false,
    onThemeToggle: () -> Unit = {},
    preferences: ChargePreferences = rememberChargePreferences(),
    repository: br.com.chavepixvalor.data.PixKeyRepository = rememberPixKeyRepository(),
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

    var keys by remember { mutableStateOf(repository.list()) }

    fun onKeysChanged() {
        keys = repository.list()
    }

    fun preencherChave(key: PixKey) {
        pixKey = key.pixKey
        name = key.name
        city = key.city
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
                amountRejected = true
                amountField = newValue
            }
        }
    }

    var selectedTab by remember { mutableStateOf(TAB_LINK_RAPIDO) }

    val title = when (selectedTab) {
        TAB_LINK_RAPIDO -> "Link Rápido"
        else -> "Minhas Chaves"
    }

    Scaffold(modifier = modifier.fillMaxSize()) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .imePadding(),
        ) {
            TopAppBar(
                title = { Text(title) },
                actions = {
                    IconButton(onClick = onThemeToggle) {
                        Text(
                            text = if (isDark) "\u2600" else "\u263E",
                            style = MaterialTheme.typography.titleLarge,
                        )
                    }
                },
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                FilterChip(
                    shape = MaterialTheme.shapes.small,
                    selected = selectedTab == TAB_LINK_RAPIDO,
                    onClick = { selectedTab = TAB_LINK_RAPIDO },
                    label = { Text(text = "Link Rápido") },
                )
                FilterChip(
                    shape = MaterialTheme.shapes.small,
                    selected = selectedTab == TAB_MINHAS_CHAVES,
                    onClick = { selectedTab = TAB_MINHAS_CHAVES },
                    label = { Text(text = "Minhas Chaves") },
                )
            }

            when (selectedTab) {
                TAB_LINK_RAPIDO -> {
                    LinkRapidoContent(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding)
                            .padding(horizontal = 24.dp, vertical = 16.dp),
                        keys = keys,
                        form = form,
                        onChaveClicked = ::preencherChave,
                        pixKey = pixKey,
                        onPixKeyChange = { pixKey = it },
                        name = name,
                        onNameChange = { name = it },
                        city = city,
                        onCityChange = { city = it },
                        amountField = amountField,
                        onAmountChange = onAmountChange,
                        expiration = expiration,
                        onExpirationChange = { expiration = it },
                        onGenerateAndShare = onGenerateAndShare,
                    )
                }
                TAB_MINHAS_CHAVES -> {
                    KeyListScreen(
                        modifier = Modifier.fillMaxSize().padding(innerPadding),
                        repository = repository,
                        onKeySelected = { key ->
                            selectedTab = TAB_LINK_RAPIDO
                            preencherChave(key)
                        },
                        onClose = { selectedTab = TAB_LINK_RAPIDO },
                        onKeysChanged = ::onKeysChanged,
                    )
                }
            }
        }
    }
}

/** Conteúdo da aba Link Rápido: chips das chaves salvas + formulário de cobrança. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LinkRapidoContent(
    modifier: Modifier = Modifier,
    keys: List<PixKey>,
    form: ChargeFormData,
    onChaveClicked: (PixKey) -> Unit,
    pixKey: String,
    onPixKeyChange: (String) -> Unit,
    name: String,
    onNameChange: (String) -> Unit,
    city: String,
    onCityChange: (String) -> Unit,
    amountField: TextFieldValue,
    onAmountChange: (TextFieldValue) -> Unit,
    expiration: ExpirationOption,
    onExpirationChange: (ExpirationOption) -> Unit,
    onGenerateAndShare: (PixCharge) -> Unit,
) {
    Column(
        modifier = modifier,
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

        if (keys.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Chaves salvas",
                    style = MaterialTheme.typography.titleSmall,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    keys.forEach { key ->
                        FilterChip(
                            shape = MaterialTheme.shapes.small,
                            selected = false,
                            onClick = { onChaveClicked(key) },
                            label = { Text(key.alias) },
                        )
                    }
                }
            }
        }

        OutlinedTextField(
            value = pixKey,
            onValueChange = onPixKeyChange,
            modifier = Modifier.fillMaxWidth(),
            label = { Text("Chave Pix") },
            placeholder = { Text("CPF, e-mail, telefone ou chave aleatória") },
            singleLine = true,
        )

        OutlinedTextField(
            value = name,
            onValueChange = onNameChange,
            modifier = Modifier.fillMaxWidth(),
            label = { Text("Nome do Recebedor") },
            singleLine = true,
        )

        OutlinedTextField(
            value = city,
            onValueChange = onCityChange,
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
            isError = form.amountRejected,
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
                        shape = MaterialTheme.shapes.small,
                        selected = expiration == option,
                        onClick = { onExpirationChange(option) },
                        label = { Text(option.label) },
                    )
                }
            }
        }

        Button(
            shape = MaterialTheme.shapes.large,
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
