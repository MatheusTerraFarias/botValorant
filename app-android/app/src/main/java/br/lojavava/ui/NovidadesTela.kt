package br.lojavava.ui

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import br.lojavava.BuildConfig
import br.lojavava.novidades.NOVIDADES
import br.lojavava.novidades.Novidade
import br.lojavava.novidades.marcarNovidadesVistas
import br.lojavava.novidades.novidadeNaoVista
import br.lojavava.novidades.novidadesVistasAte

/** Mostra uma vez as novidades da versão para quem acabou de atualizar. Colocar no topo do app. */
@Composable
fun NovidadesAoAbrir(liberado: Boolean = true) {
    val ctx = LocalContext.current
    var nota by remember { mutableStateOf(novidadeNaoVista(novidadesVistasAte(ctx), BuildConfig.VERSION_CODE)) }
    nota?.takeIf { liberado }?.let { n ->
        NovidadesDialogo(n) {
            marcarNovidadesVistas(ctx, BuildConfig.VERSION_CODE)
            nota = null
        }
    }
}

/** Configurações > Novidades: reabre a nota da versão atual. */
@Composable
fun SecaoNovidades() {
    var aberta by remember { mutableStateOf(false) }
    val atual = NOVIDADES.firstOrNull { it.codigo <= BuildConfig.VERSION_CODE }
    Surface(color = Cartao, shape = FormaCartaoPequeno) {
        Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Novidades", color = Texto, fontWeight = FontWeight.Bold, fontSize = 16.sp)
            Text(
                "Versão ${BuildConfig.VERSION_NAME}" + (atual?.let { " · ${it.titulo}" } ?: ""),
                color = TextoFraco,
                fontSize = 13.sp,
            )
            if (atual != null) ChipCortado("VER O QUE MUDOU", true) { aberta = true }
        }
    }
    if (aberta && atual != null) NovidadesDialogo(atual) { aberta = false }
}

/** Configurações > Diagnóstico: por que o app pediu login de novo na última vez (ou que nunca apagou). */
@Composable
fun SecaoDiagnostico(ultimo: String?) {
    Surface(color = Cartao, shape = FormaCartaoPequeno) {
        Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("Diagnóstico", color = Texto, fontWeight = FontWeight.Bold, fontSize = 16.sp)
            Text("Último registro do login neste aparelho:", color = TextoFraco, fontSize = 13.sp)
            Text(ultimo ?: "nenhum apagamento registrado", color = Texto, fontSize = 13.sp)
        }
    }
}

/** Configurações > Sobre: quem fez e o e-mail de suporte (tocar abre o aplicativo de e-mail). */
@Composable
fun SecaoSobre() {
    val ctx = LocalContext.current
    Surface(color = Cartao, shape = FormaCartaoPequeno) {
        Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Sobre", color = Texto, fontWeight = FontWeight.Bold, fontSize = 16.sp)
            Text("Feito por Matheus Terra Farias e Wallaf Lucas Farias.", color = Texto, fontSize = 13.sp)
            Text("Dúvida ou problema? Escreva para $EMAIL_SUPORTE", color = TextoFraco, fontSize = 13.sp)
            ChipCortado("FALAR COM O SUPORTE", true) {
                try {
                    ctx.startActivity(Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:$EMAIL_SUPORTE?subject=HavenHub%20${BuildConfig.VERSION_NAME}")))
                } catch (_: ActivityNotFoundException) {
                    Toast.makeText(ctx, "Nenhum aplicativo de e-mail neste celular.", Toast.LENGTH_LONG).show()
                }
            }
        }
    }
}

private const val EMAIL_SUPORTE = "havenhubsupport@gmail.com"

/** A nota de uma versão: título, seções com marcadores e o botão que fecha. */
@Composable
fun NovidadesDialogo(n: Novidade, aoFechar: () -> Unit) {
    AlertDialog(
        onDismissRequest = aoFechar,
        title = {
            Column {
                Text("NOVIDADES · v${n.versao}", color = AcentoVal, fontSize = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
                Text(n.titulo, fontWeight = FontWeight.Bold)
            }
        },
        text = {
            Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                n.secoes.forEach { (secao, itens) ->
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(secao.uppercase(), color = TextoFraco, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
                        itens.forEach { item ->
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Top) {
                                Box(Modifier.padding(top = 6.dp).size(6.dp).clip(FormaParalelogramo(2.dp)).background(AcentoVal))
                                Text(item, color = Texto, fontSize = 14.sp)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Text(
                "ENTENDI",
                color = Color.White,
                fontWeight = FontWeight.Bold,
                fontSize = 13.sp,
                letterSpacing = 0.8.sp,
                modifier = Modifier.clip(FormaChip).background(AcentoVal).clickable(onClick = aoFechar).padding(horizontal = 22.dp, vertical = 9.dp),
            )
        },
        shape = RoundedCornerShape(8.dp),
    )
}
