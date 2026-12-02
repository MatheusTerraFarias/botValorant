package br.lojavava.atualizacao

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.core.content.FileProvider
import java.io.File

const val MSG_PERMITIR_INSTALAR = "Permita \"instalar apps\" para o HavenHub e toque na faixa de novo."
const val MSG_FALHA_ATUALIZACAO = "Não deu para baixar a atualização. Toque para tentar de novo."

/** Faixa de atualização na tela da loja. */
sealed interface EstadoAtualizacao {
    data object Nenhuma : EstadoAtualizacao

    /** [aviso]: linha extra (erro do download ou pedido de permissão). */
    data class Disponivel(val versao: Versao, val aviso: String? = null) : EstadoAtualizacao

    data class Baixando(val versao: Versao) : EstadoAtualizacao
}

/** Onde o APK baixado fica (cache do app, exposto pelo FileProvider). */
fun arquivoApk(ctx: Context): File =
    File(ctx.cacheDir, "atualizacao").apply { mkdirs() }.resolve("vitrine.apk")

fun podeInstalar(ctx: Context): Boolean = ctx.packageManager.canRequestPackageInstalls()

/** Abre a tela do Android para permitir que o HavenHub instale apps. */
fun pedirPermissaoInstalar(ctx: Context) {
    val intent = Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${ctx.packageName}"))
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    ctx.startActivity(intent)
}

/** Abre o instalador do Android com o APK baixado. */
fun abrirInstalador(ctx: Context, apk: File) {
    val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.arquivos", apk)
    val intent = Intent(Intent.ACTION_VIEW)
        .setDataAndType(uri, "application/vnd.android.package-archive")
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
    ctx.startActivity(intent)
}
