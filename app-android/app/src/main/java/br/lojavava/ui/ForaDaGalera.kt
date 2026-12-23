package br.lojavava.ui

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch

/**
 * Por cima da Galera para quem não foi aceito: não vê os dados do grupo nem entra no ranking, e pode pedir para entrar.
 * [aoPedir] manda o pedido e devolve o texto do resultado. As outras abas continuam funcionando.
 */
@Composable
fun ForaDaGalera(pediu: Boolean, aoPedir: suspend () -> String) {
    val ctx = LocalContext.current
    val escopo = rememberCoroutineScope()
    var enviando by remember { mutableStateOf(false) }
    Box(
        Modifier
            .fillMaxSize()
            .background(Fundo)
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {},
        contentAlignment = Alignment.Center,
    ) {
        Column(Modifier.padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(if (pediu) "PEDIDO ENVIADO" else "GALERA FECHADA", color = AcentoVal, fontWeight = FontWeight.Bold, fontSize = 13.sp, letterSpacing = 1.sp)
            Text(if (pediu) "Aguardando resposta" else "A Galera é só para convidados", color = Texto, fontWeight = FontWeight.Bold, fontSize = 20.sp, textAlign = TextAlign.Center)
            Text(
                if (pediu) "Assim que aceitarem, a Galera abre aqui. O resto do app funciona normalmente."
                else "Aqui fica o ranking do grupo. Se você conhece o pessoal, peça para entrar. O resto do app funciona normalmente.",
                color = TextoFraco,
                fontSize = 14.sp,
                textAlign = TextAlign.Center,
            )
            if (!pediu) {
                ChipCortado(if (enviando) "ENVIANDO…" else "PEDIR PARA ENTRAR", !enviando) {
                    if (!enviando) {
                        enviando = true
                        escopo.launch {
                            val msg = aoPedir()
                            enviando = false
                            Toast.makeText(ctx, msg, Toast.LENGTH_LONG).show()
                        }
                    }
                }
            }
        }
    }
}
