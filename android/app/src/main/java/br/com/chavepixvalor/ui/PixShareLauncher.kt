package br.com.chavepixvalor.ui

import android.app.Activity
import android.content.Context
import android.content.Intent
import br.com.chavepixvalor.domain.PixCharge
import br.com.chavepixvalor.domain.ShareMessage

/**
 * Abre o menu nativo de compartilhamento com o link de pagamento Pix.
 *
 * O texto é o mesmo para todos os aplicativos escolhidos pelo usuário:
 * "Olá! Segue o link para pagamento Pix no valor de R$ ...: <url>".
 */
object PixShareLauncher {

    const val CHOOSER_TITLE = "Compartilhar link Pix"
    const val SUBJECT = "Cobrança Pix"
    const val MIME_TYPE = "text/plain"

    /**
     * Dispara [Intent.createChooser] com [Intent.ACTION_SEND].
     *
     * Fora de uma [Activity] (por exemplo, em um `Context` de aplicação) o
     * chooser recebe `FLAG_ACTIVITY_NEW_TASK`, exigido pelo Android.
     */
    fun launch(context: Context, charge: PixCharge, checkoutUrl: String) {
        val chooser = Intent.createChooser(
            createSendIntent(ShareMessage.forCharge(charge, checkoutUrl)),
            CHOOSER_TITLE,
        )
        if (context !is Activity) {
            chooser.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(chooser)
    }

    internal fun createSendIntent(message: String): Intent {
        return Intent(Intent.ACTION_SEND).apply {
            type = MIME_TYPE
            putExtra(Intent.EXTRA_SUBJECT, SUBJECT)
            putExtra(Intent.EXTRA_TEXT, message)
        }
    }
}
