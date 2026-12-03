package br.lojavava.widget

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Column
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.padding
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import br.lojavava.MainActivity

private val FundoVirada = Color(0xFF0F1923)
private val DestaqueVirada = Color(0xFF2EE6C5)
private val TextoFracoVirada = Color(0x99ECE8E1)

/** "Loja vira em 5h 12m"; só horas e minutos (o Glance não atualiza a cada segundo). */
fun textoContagem(viraEm: Long, agoraSegundos: Long): String {
    val resta = viraEm - agoraSegundos
    if (resta <= 0) return "Loja já virou"
    val minutosTotais = resta / 60
    val h = minutosTotais / 60
    val m = minutosTotais % 60
    return when {
        h > 0 -> "Loja vira em ${h}h ${m}m"
        m > 0 -> "Loja vira em ${m}m"
        else -> "Loja vira em instantes"
    }
}

/** Contagem até a próxima virada da loja, a partir da [UltimaLoja]. Tocar abre o app. */
class ViradaWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val ultima = ler(context)
        val agora = System.currentTimeMillis() / 1000
        provideContent {
            Column(
                modifier = GlanceModifier
                    .fillMaxSize()
                    .background(FundoVirada)
                    .cornerRadius(16.dp)
                    .padding(8.dp)
                    .clickable(actionStartActivity<MainActivity>()),
                verticalAlignment = Alignment.CenterVertically,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                if (ultima == null) {
                    Text("Abra o HavenHub uma vez", style = TextStyle(color = ColorProvider(DestaqueVirada), fontSize = 13.sp))
                } else {
                    Text(
                        textoContagem(ultima.viraEm, agora),
                        style = TextStyle(color = ColorProvider(DestaqueVirada), fontSize = 16.sp, fontWeight = FontWeight.Bold),
                    )
                    Text("Toque para ver a loja", style = TextStyle(color = ColorProvider(TextoFracoVirada), fontSize = 11.sp))
                }
            }
        }
    }
}

class ViradaWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = ViradaWidget()
}
