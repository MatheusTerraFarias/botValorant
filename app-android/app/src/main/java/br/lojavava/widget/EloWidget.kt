package br.lojavava.widget

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.updateAll
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Column
import androidx.glance.layout.ContentScale
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import br.lojavava.MainActivity
import br.lojavava.perfil.Elo
import br.lojavava.perfil.Tier
import br.lojavava.perfil.nomeTier
import br.lojavava.perfil.textoRr
import coil.ImageLoader
import coil.request.ImageRequest
import coil.request.SuccessResult
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File

private val FundoElo = Color(0xFF0F1923)
private val DestaqueElo = Color(0xFF2EE6C5)
private val TextoElo = Color(0xFFECE8E1)
private val TextoFracoElo = Color(0x99ECE8E1)

/** Elo para o widget: só nome do tier, RR e a última variação; [icone] é o PNG em `filesDir`. */
@Serializable
data class EloWidgetDados(val tier: String, val rr: Int, val ultimoRr: Int?, val icone: String?)

private val formatoElo = Json { ignoreUnknownKeys = true }
private const val ARQUIVO_ELO = "elo_widget.json"
private const val ICONE_ELO = "elo_widget.png"

fun montarEloWidget(elo: Elo, tiers: Map<Int, Tier>, ultimoRr: Int?, icone: String?): EloWidgetDados =
    EloWidgetDados(
        tier = tiers[elo.tier]?.nome?.takeIf { it.isNotBlank() }?.let(::nomeTier) ?: "Sem rank",
        rr = elo.rr,
        ultimoRr = ultimoRr,
        icone = icone,
    )

fun eloParaJson(d: EloWidgetDados): String = formatoElo.encodeToString(EloWidgetDados.serializer(), d)

fun eloDeJson(texto: String): EloWidgetDados? = try {
    formatoElo.decodeFromString(EloWidgetDados.serializer(), texto)
} catch (_: Exception) {
    null
}

fun lerEloWidget(arquivo: File): EloWidgetDados? = try {
    if (arquivo.exists()) eloDeJson(arquivo.readText()) else null
} catch (_: Exception) {
    null
}

/** Apaga os dados e o ícone do widget de elo (ao esquecer a conta). */
fun apagarEloWidget(filesDir: File) {
    File(filesDir, ARQUIVO_ELO).delete()
    File(filesDir, "$ARQUIVO_ELO.tmp").delete()
    File(filesDir, ICONE_ELO).delete()
}

/** Guarda o elo (e baixa o ícone do tier) para o widget e o redesenha. Falha de ícone só tira a imagem. */
suspend fun guardarEloParaWidget(ctx: Context, elo: Elo, tiers: Map<Int, Tier>, ultimoRr: Int?) {
    val app = ctx.applicationContext
    withContext(Dispatchers.IO) {
        val destino = File(app.filesDir, ICONE_ELO)
        val url = tiers[elo.tier]?.icone
        val temIcone = url != null && baixarIcone(app, url, destino)
        if (!temIcone) destino.delete()
        val dados = montarEloWidget(elo, tiers, ultimoRr, if (temIcone) ICONE_ELO else null)
        val tmp = File(app.filesDir, "$ARQUIVO_ELO.tmp")
        tmp.writeText(eloParaJson(dados))
        val arquivo = File(app.filesDir, ARQUIVO_ELO)
        if (!tmp.renameTo(arquivo)) {
            arquivo.delete()
            tmp.renameTo(arquivo)
        }
    }
    atualizarWidgetElo(app)
}

private suspend fun baixarIcone(ctx: Context, url: String, destino: File): Boolean = try {
    val r = ImageLoader(ctx).execute(ImageRequest.Builder(ctx).data(url).size(128, 128).allowHardware(false).build())
    val bmp = (r as? SuccessResult)?.drawable?.toBitmap() ?: return false
    destino.outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    true
} catch (e: CancellationException) {
    throw e
} catch (_: Exception) {
    false
}

suspend fun atualizarWidgetElo(ctx: Context) {
    try {
        EloWidget().updateAll(ctx)
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
    }
}

/** Esquece o elo do widget e o redesenha vazio. */
suspend fun esquecerEloWidget(ctx: Context) {
    val app = ctx.applicationContext
    withContext(Dispatchers.IO) { apagarEloWidget(app.filesDir) }
    atualizarWidgetElo(app)
}

class EloWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val dados = lerEloWidget(File(context.filesDir, ARQUIVO_ELO))
        val icone = dados?.icone?.let {
            try {
                BitmapFactory.decodeFile(File(context.filesDir, it).path)
            } catch (_: Exception) {
                null
            }
        }
        provideContent { ConteudoElo(dados, icone) }
    }
}

class EloWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = EloWidget()
}

@Composable
private fun ConteudoElo(d: EloWidgetDados?, icone: Bitmap?) {
    Row(
        modifier = GlanceModifier
            .fillMaxSize()
            .background(FundoElo)
            .cornerRadius(16.dp)
            .padding(8.dp)
            .clickable(actionStartActivity<MainActivity>()),
        verticalAlignment = Alignment.CenterVertically,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (d == null) {
            Text("Abra o Perfil uma vez", style = TextStyle(color = ColorProvider(DestaqueElo), fontSize = 13.sp))
            return@Row
        }
        if (icone != null) {
            Image(
                provider = ImageProvider(icone),
                contentDescription = d.tier,
                contentScale = ContentScale.Fit,
                modifier = GlanceModifier.size(48.dp),
            )
            Spacer(GlanceModifier.width(8.dp))
        }
        Column {
            Text(d.tier, maxLines = 1, style = TextStyle(color = ColorProvider(DestaqueElo), fontSize = 15.sp, fontWeight = FontWeight.Bold))
            Text("${d.rr} RR", style = TextStyle(color = ColorProvider(TextoElo), fontSize = 13.sp))
            d.ultimoRr?.let {
                Text("Última: ${textoRr(it)}", style = TextStyle(color = ColorProvider(TextoFracoElo), fontSize = 11.sp))
            }
        }
    }
}
