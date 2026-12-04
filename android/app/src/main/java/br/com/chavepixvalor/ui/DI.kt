package br.com.chavepixvalor.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import br.com.chavepixvalor.data.PixKeyRepository
import br.com.chavepixvalor.data.SharedPreferencesPixKeyStorage

@Composable
fun rememberPixKeyRepository(): PixKeyRepository {
    val context = LocalContext.current
    return remember(context) {
        PixKeyRepository(SharedPreferencesPixKeyStorage(context))
    }
}
