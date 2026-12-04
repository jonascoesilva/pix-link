package br.com.chavepixvalor

import android.graphics.Color
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import br.com.chavepixvalor.domain.LinkGeneratorUseCase
import br.com.chavepixvalor.ui.MainScreen
import br.com.chavepixvalor.ui.PixShareLauncher
import br.com.chavepixvalor.ui.theme.ChavePixValorTheme

class MainActivity : ComponentActivity() {

    private val linkGenerator = LinkGeneratorUseCase()

    override fun onCreate(savedInstanceState: Bundle?) {
        // Edge-to-edge com barras transparentes: o SystemBarStyle.auto escolhe
        // ícones escuros no tema claro e claros no tema escuro. Os insets são
        // consumidos pelo Scaffold do Material 3 em MainScreen.
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.auto(
                lightScrim = Color.TRANSPARENT,
                darkScrim = Color.TRANSPARENT,
            ),
        )
        super.onCreate(savedInstanceState)
        setContent {
            ChavePixValorTheme {
                MainScreen(
                    onGenerateAndShare = { charge ->
                        runCatching { linkGenerator.generate(charge) }
                            .onSuccess { checkoutUrl ->
                                PixShareLauncher.launch(this, charge, checkoutUrl)
                            }
                            .onFailure {
                                Toast.makeText(
                                    this,
                                    "Não foi possível gerar o link. Confira os dados da cobrança.",
                                    Toast.LENGTH_LONG,
                                ).show()
                            }
                    },
                )
            }
        }
    }
}
