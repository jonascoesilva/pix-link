package br.com.chavepixvalor.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import br.com.chavepixvalor.R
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
            shape = MaterialTheme.shapes.large,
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
                    OutlinedCard(
                        modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.large,
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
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
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                TextButton(onClick = { onKeySelected(key) }) {
                                    Text(text = "Selecionar")
                                }
                                TextButton(onClick = { editingKey = key; showEditor = true }) {
                                    Text(text = "Editar")
                                }
                                IconButton(onClick = { deleteConfirmation = key }) {
                                    Icon(
                                        painter = painterResource(R.drawable.ic_delete_outline_24),
                                        contentDescription = "Excluir chave ${key.alias}",
                                        tint = MaterialTheme.colorScheme.error,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        deleteConfirmation?.let { key ->
            AlertDialog(
                onDismissRequest = { deleteConfirmation = null },
                shape = MaterialTheme.shapes.extraLarge,
                title = { Text(text = "Excluir chave") },
                text = {
                    Text(
                        text = "Tem certeza que deseja excluir \"${key.alias}\"?",
                    )
                },
                confirmButton = {
                    Button(
                        shape = MaterialTheme.shapes.large,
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
