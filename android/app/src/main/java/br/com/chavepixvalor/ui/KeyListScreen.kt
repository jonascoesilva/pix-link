package br.com.chavepixvalor.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import br.com.chavepixvalor.data.PixKey
import br.com.chavepixvalor.data.PixKeyRepository

@Composable
fun KeyListScreen(
    modifier: Modifier = Modifier,
    repository: PixKeyRepository = rememberPixKeyRepository(),
    onKeySelected: (PixKey) -> Unit = {},
    onClose: () -> Unit = {},
    onKeysChanged: () -> Unit = {},
) {
    var keys by remember { mutableStateOf(repository.list()) }
    var showEditor by remember { mutableStateOf(false) }
    var editingKey by remember { mutableStateOf<PixKey?>(null) }
    var deleteConfirmation by remember { mutableStateOf<PixKey?>(null) }

    fun refresh() {
        keys = repository.list()
        onKeysChanged()
    }

    Column(
        modifier = modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(
            text = "Minhas Chaves",
            style = MaterialTheme.typography.headlineMedium,
            color = MaterialTheme.colorScheme.primary,
        )

        Button(
            onClick = { editingKey = null; showEditor = true },
        ) {
            Text(text = "Adicionar")
        }

        if (keys.isEmpty()) {
            Text(
                text = "Nenhuma chave cadastrada.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                keys.forEach { key ->
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                text = key.alias,
                                style = MaterialTheme.typography.titleMedium,
                            )
                            Text(
                                text = key.pixKey,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Row(
                            modifier = Modifier.padding(horizontal = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            TextButton(onClick = { onKeySelected(key) }) {
                                Text(text = "Selecionar")
                            }
                            TextButton(
                                onClick = { editingKey = key; showEditor = true },
                            ) {
                                Text(text = "\u270E")
                            }
                            TextButton(onClick = { deleteConfirmation = key }) {
                                Text(text = "Excluir")
                            }
                        }
                    }
                }
            }
        }

        deleteConfirmation?.let { key ->
            AlertDialog(
                onDismissRequest = { deleteConfirmation = null },
                title = { Text(text = "Excluir chave") },
                text = {
                    Text(
                        text = "Tem certeza que deseja excluir \"${key.alias}\"?",
                    )
                },
                confirmButton = {
                    Button(
                        onClick = {
                            repository.delete(key.id)
                            refresh()
                            deleteConfirmation = null
                        },
                    ) {
                        Text(text = "Excluir")
                    }
                },
                dismissButton = {
                    TextButton(onClick = { deleteConfirmation = null }) {
                        Text(text = "Cancelar")
                    }
                },
            )
        }

        if (showEditor) {
            KeyEditorDialog(
                initialKey = editingKey,
                onDismiss = { showEditor = false; refresh() },
                onSave = { saved ->
                    repository.save(saved)
                    showEditor = false
                    refresh()
                },
            )
        }
    }
}
