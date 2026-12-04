package br.com.chavepixvalor

import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import br.com.chavepixvalor.domain.LinkGeneratorUseCase
import br.com.chavepixvalor.ui.MainScreen
import br.com.chavepixvalor.ui.PixShareLauncher
import br.com.chavepixvalor.ui.theme.ChavePixValorTheme

class MainActivity : ComponentActivity() {

    private val linkGenerator = LinkGeneratorUseCase()

    override fun onCreate(savedInstanceState: Bundle?) {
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
