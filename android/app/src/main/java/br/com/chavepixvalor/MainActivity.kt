package br.com.chavepixvalor

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import br.com.chavepixvalor.ui.MainScreen
import br.com.chavepixvalor.ui.theme.ChavePixValorTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            ChavePixValorTheme {
                MainScreen(
                    // A Task 2.4 conectará este callback ao compartilhamento nativo.
                    onGenerateAndShare = { },
                )
            }
        }
    }
}
