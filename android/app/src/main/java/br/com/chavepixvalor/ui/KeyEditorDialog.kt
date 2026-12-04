package br.com.chavepixvalor.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import br.com.chavepixvalor.data.PixKey

@Composable
fun KeyEditorDialog(
    initialKey: PixKey?,
    onDismiss: () -> Unit,
    onSave: (PixKey) -> Unit,
) {
    val isEditing = initialKey != null

    var alias by remember { mutableStateOf(initialKey?.alias.orEmpty()) }
    var pixKey by remember { mutableStateOf(initialKey?.pixKey.orEmpty()) }
    var name by remember { mutableStateOf(initialKey?.name.orEmpty()) }
    var city by remember { mutableStateOf(initialKey?.city.orEmpty()) }

    val formValid = alias.isNotBlank() && PixKeyValidator.isValid(pixKey)

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = MaterialTheme.shapes.extraLarge,
        title = { Text(text = if (isEditing) "Editar chave" else "Nova chave") },
        text = {
            Column(
                modifier = Modifier.width(280.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedTextField(
                    value = alias,
                    onValueChange = { alias = it },
                    label = { Text("Apelido") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                )
                OutlinedTextField(
                    value = pixKey,
                    onValueChange = { pixKey = it },
                    label = { Text("Chave Pix") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                )
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Nome do Recebedor") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                )
                OutlinedTextField(
                    value = city,
                    onValueChange = { city = it },
                    label = { Text("Cidade") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                )
            }
        },
        confirmButton = {
            Button(
                shape = MaterialTheme.shapes.large,
                onClick = { onSave(PixKey(initialKey?.id ?: 0L, alias, pixKey, name, city)) },
                enabled = formValid,
            ) {
                Text(text = if (isEditing) "Salvar" else "Criar")
            }
        },
        dismissButton = {
            TextButton(onClick = { onDismiss() }) {
                Text(text = "Cancelar")
            }
        },
    )
}
