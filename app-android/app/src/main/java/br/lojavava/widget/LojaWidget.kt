package br.lojavava.widget

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.lazy.LazyColumn
import androidx.glance.appwidget.lazy.items
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.updateAll
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.ContentScale
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import br.lojavava.MainActivity
import kotlinx.coroutines.CancellationException
import java.io.File

private val FundoWidget = Color(0xFF0B0F14)
private val CartaoWidget = Color(0xFF161C24)
private val Destaque = Color(0xFF2EE6C5) // teal do HavenHub
private val TextoWidget = Color(0xFFECE8E1)
private val TextoFracoWidget = Color(0x99ECE8E1)

/** Mostra a última loja guardada ([ler]); tocar abre o app. Nada de sessão aparece aqui. */
class LojaWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val ultima = ler(context)
        val pasta = pastaMiniaturas(context)
        val imagens = ultima?.itens?.map { item -> item.imagemArquivo?.let { carregar(File(pasta, it)) } }.orEmpty()
        val agora = System.currentTimeMillis() / 1000
        provideContent { Conteudo(ultima, imagens, agora) }
    }
}

class LojaWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = LojaWidget()
}

/** Redesenha todos os widgets da loja. Falha (ex.: sem widget) é ignorada. */
suspend fun atualizarWidget(ctx: Context) {
    try {
        LojaWidget().updateAll(ctx)
        ViradaWidget().updateAll(ctx)
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
    }
}

private fun carregar(arquivo: File): Bitmap? = try {
    if (arquivo.exists()) BitmapFactory.decodeFile(arquivo.path) else null
} catch (_: Exception) {
    null
}

// Altura (dp) no tamanho padrão 4x3 (minHeight 180dp):
// padding 8+8 = 16; cabeçalho (título e "Vira em" numa linha) ~18; espaço 4;
// 4 linhas x (miniatura 24 + padding 3+3 = 30, + espaço 3) = 132. Total ~170 <= 180.
// A lista é LazyColumn: se o launcher der menos altura, ela rola em vez de cortar.
private val ALTURA_MINIATURA = 24.dp
private val LARGURA_MINIATURA = 48.dp

@Composable
private fun Conteudo(ultima: UltimaLoja?, imagens: List<Bitmap?>, agora: Long) {
    val abrir = actionStartActivity<MainActivity>()
    Column(
        modifier = GlanceModifier
            .fillMaxSize()
            .background(FundoWidget)
            .cornerRadius(16.dp)
            .padding(8.dp)
            .clickable(abrir),
    ) {
        if (ultima == null) {
            Box(GlanceModifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(
                    "Abra o HavenHub uma vez",
                    style = TextStyle(color = ColorProvider(TextoWidget), fontSize = 14.sp),
                )
            }
            return@Column
        }
        Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                tituloWidget(ultima.nome),
                maxLines = 1,
                modifier = GlanceModifier.defaultWeight(),
                style = TextStyle(color = ColorProvider(Destaque), fontSize = 14.sp, fontWeight = FontWeight.Bold),
            )
            Spacer(GlanceModifier.width(6.dp))
            Text(
                textoViraEm(ultima.viraEm, agora),
                maxLines = 1,
                style = TextStyle(color = ColorProvider(TextoFracoWidget), fontSize = 11.sp),
            )
        }
        Spacer(GlanceModifier.height(4.dp))
        val linhas = ultima.itens.mapIndexed { i, item -> item to imagens.getOrNull(i) }
        LazyColumn(GlanceModifier.fillMaxWidth().defaultWeight()) {
            items(linhas) { (item, imagem) ->
                Column(GlanceModifier.fillMaxWidth().clickable(abrir)) {
                    Linha(item, imagem)
                    Spacer(GlanceModifier.height(3.dp))
                }
            }
        }
    }
}

@Composable
private fun Linha(item: ItemWidget, imagem: Bitmap?) {
    Row(
        modifier = GlanceModifier.fillMaxWidth().background(CartaoWidget).cornerRadius(8.dp).padding(3.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(GlanceModifier.size(width = LARGURA_MINIATURA, height = ALTURA_MINIATURA), contentAlignment = Alignment.Center) {
            if (imagem != null) {
                Image(
                    provider = ImageProvider(imagem),
                    contentDescription = item.nome,
                    contentScale = ContentScale.Fit,
                    modifier = GlanceModifier.size(width = LARGURA_MINIATURA, height = ALTURA_MINIATURA),
                )
            }
        }
        Spacer(GlanceModifier.width(6.dp))
        Text(
            item.nome,
            maxLines = 1,
            modifier = GlanceModifier.defaultWeight(),
            style = TextStyle(color = ColorProvider(TextoWidget), fontSize = 12.sp),
        )
        Spacer(GlanceModifier.width(6.dp))
        Text(
            item.preco,
            maxLines = 1,
            style = TextStyle(color = ColorProvider(Destaque), fontSize = 12.sp, fontWeight = FontWeight.Bold),
        )
    }
}
