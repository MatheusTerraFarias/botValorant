package br.lojavava.widget

import android.content.Context
import android.graphics.Bitmap
import androidx.core.graphics.drawable.toBitmap
import br.lojavava.loja.Item
import br.lojavava.loja.Loja
import br.lojavava.ui.nomeSkin
import br.lojavava.ui.precoVp
import coil.ImageLoader
import coil.request.ImageRequest
import coil.request.SuccessResult
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File

/** Uma linha do widget. [imagemArquivo] é o nome do PNG em `filesDir/widget/` (ou null). */
@Serializable
data class ItemWidget(val nome: String, val preco: String, val imagemArquivo: String?)

/**
 * A última loja vista, para o widget. Só nome da conta, itens e a hora da virada
 * ([viraEm], epoch em segundos) — nunca ssid, chave ou token.
 */
@Serializable
data class UltimaLoja(val nome: String, val itens: List<ItemWidget>, val viraEm: Long)

private val formato = Json { ignoreUnknownKeys = true }

private const val ARQUIVO = "ultima_loja.json"
private const val PASTA_MINIATURAS = "widget"
private const val MAX_ITENS = 4

fun paraJson(u: UltimaLoja): String = formato.encodeToString(UltimaLoja.serializer(), u)

/** null se o texto não for uma [UltimaLoja] válida. */
fun deJson(texto: String): UltimaLoja? = try {
    formato.decodeFromString(UltimaLoja.serializer(), texto)
} catch (_: Exception) {
    null
}

/** Grava de forma atômica (escreve num .tmp e renomeia). */
fun gravarUltimaLoja(arquivo: File, u: UltimaLoja) {
    val tmp = File(arquivo.parentFile, arquivo.name + ".tmp")
    tmp.writeText(paraJson(u))
    if (!tmp.renameTo(arquivo)) {
        arquivo.delete()
        if (!tmp.renameTo(arquivo)) {
            tmp.delete()
            error("não deu para gravar a última loja")
        }
    }
}

/** null se não houver arquivo ou ele estiver corrompido. */
fun lerUltimaLoja(arquivo: File): UltimaLoja? = try {
    if (arquivo.exists()) deJson(arquivo.readText()) else null
} catch (_: Exception) {
    null
}

fun salvar(ctx: Context, u: UltimaLoja) = gravarUltimaLoja(File(ctx.filesDir, ARQUIVO), u)

fun ler(ctx: Context): UltimaLoja? = lerUltimaLoja(File(ctx.filesDir, ARQUIVO))

fun pastaMiniaturas(ctx: Context): File = File(ctx.filesDir, PASTA_MINIATURAS)

/** Apaga a última loja e as miniaturas guardadas em [filesDir] (ao esquecer a conta). */
fun apagarUltimaLoja(filesDir: File) {
    File(filesDir, ARQUIVO).delete()
    File(filesDir, "$ARQUIVO.tmp").delete()
    File(filesDir, PASTA_MINIATURAS).deleteRecursively()
}

/** Esquece a loja do widget e redesenha (o widget volta a "Abra o HavenHub uma vez"). */
suspend fun esquecerWidget(ctx: Context) {
    val app = ctx.applicationContext
    withContext(Dispatchers.IO) { apagarUltimaLoja(app.filesDir) }
    atualizarWidget(app)
    esquecerEloWidget(app)
}

/** As 4 ofertas diárias com nome e preço; [miniatura] devolve o arquivo da imagem do item. */
fun montarUltimaLoja(
    nome: String,
    loja: Loja,
    skins: Map<String, Item>,
    agoraSegundos: Long,
    miniatura: (String) -> String?,
): UltimaLoja = UltimaLoja(
    nome = nome,
    itens = loja.diaria.take(MAX_ITENS).map { o ->
        ItemWidget(nomeSkin(skins[o.id]), precoVp(o.preco), miniatura(o.id))
    },
    viraEm = agoraSegundos + loja.diariaSegundos,
)

fun tituloWidget(nome: String): String = if (nome.isBlank()) "Sua loja" else "Loja de $nome"

fun textoViraEm(viraEm: Long, agoraSegundos: Long): String {
    val resta = viraEm - agoraSegundos
    return when {
        resta <= 0 -> "Loja já virou — abra o HavenHub"
        resta < 3600 -> "Vira em menos de 1h"
        else -> "Vira em ${(resta + 3599) / 3600}h"
    }
}

/**
 * Baixa as miniaturas (Coil) para `filesDir/widget/`, grava a [UltimaLoja] e
 * atualiza o widget. Miniatura que falhar só fica sem imagem.
 */
suspend fun guardarParaWidget(ctx: Context, nome: String, loja: Loja, skins: Map<String, Item>) {
    val app = ctx.applicationContext
    withContext(Dispatchers.IO) {
        val pasta = pastaMiniaturas(app).apply { mkdirs() }
        val loader = ImageLoader(app)
        val baixadas = mutableMapOf<String, String>()
        for (o in loja.diaria.take(MAX_ITENS)) {
            val url = skins[o.id]?.imagem ?: continue
            val arquivo = "${o.id.filter { it.isLetterOrDigit() || it == '-' }}.png"
            if (baixarMiniatura(app, loader, url, File(pasta, arquivo))) baixadas[o.id] = arquivo
        }
        // Apaga miniaturas de lojas antigas.
        pasta.listFiles()?.filter { it.name !in baixadas.values }?.forEach { it.delete() }
        salvar(app, montarUltimaLoja(nome, loja, skins, System.currentTimeMillis() / 1000) { baixadas[it] })
    }
    atualizarWidget(app)
}

private suspend fun baixarMiniatura(ctx: Context, loader: ImageLoader, url: String, destino: File): Boolean = try {
    val r = loader.execute(
        ImageRequest.Builder(ctx).data(url).size(320, 160).allowHardware(false).build(),
    )
    val bmp = (r as? SuccessResult)?.drawable?.toBitmap() ?: return false
    val tmp = File(destino.parentFile, destino.name + ".tmp")
    tmp.outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    tmp.renameTo(destino) || run { destino.delete(); tmp.renameTo(destino) }
} catch (e: CancellationException) {
    throw e
} catch (_: Exception) {
    false
}
