package br.com.chavepixvalor

import android.graphics.Color
import android.os.Bundle
import android.view.View
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import br.com.chavepixvalor.data.ThemePreferences
import br.com.chavepixvalor.domain.LinkGeneratorUseCase
import br.com.chavepixvalor.ui.MainScreen
import br.com.chavepixvalor.ui.PixShareLauncher
import br.com.chavepixvalor.ui.theme.ChavePixValorTheme

class MainActivity : ComponentActivity() {

    private val linkGenerator = LinkGeneratorUseCase()

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.auto(
                lightScrim = Color.TRANSPARENT,
                darkScrim = Color.TRANSPARENT,
            ),
        )
        super.onCreate(savedInstanceState)

        val themePreferences = ThemePreferences(this)

        setContent {
            var isDark by remember { mutableStateOf(themePreferences.isDark) }

            applyStatusBar(isDark)

            ChavePixValorTheme(darkTheme = isDark) {
                MainScreen(
                    isDark = isDark,
                    onThemeToggle = {
                        val novo = !isDark
                        themePreferences.setDark(novo)
                        isDark = novo
                        applyStatusBar(novo)
                    },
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

    private fun applyStatusBar(isDark: Boolean) {
        window.addFlags(WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS)
        window.statusBarColor = if (isDark) Color.BLACK else Color.WHITE
        val uiFlags = window.decorView.systemUiVisibility
        window.decorView.systemUiVisibility = if (isDark) {
            uiFlags and View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR.inv()
        } else {
            uiFlags or View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR
        }
    }
}
