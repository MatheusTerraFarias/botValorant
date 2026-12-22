package br.lojavava.ui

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
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Por cima da Galera enquanto a conta não foi ativada no painel: conta nova (ou pausada) não vê os dados do grupo
 * nem entra no ranking. A Loja, as Miras e a Coleção continuam funcionando.
 */
@Composable
fun AguardandoAprovacao() {
    Box(
        Modifier
            .fillMaxSize()
            .background(Fundo)
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {},
        contentAlignment = Alignment.Center,
    ) {
        Column(Modifier.padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("AGUARDANDO APROVAÇÃO", color = AcentoVal, fontWeight = FontWeight.Bold, fontSize = 13.sp, letterSpacing = 1.sp)
            Text("Sua conta ainda não foi ativada no grupo", color = Texto, fontWeight = FontWeight.Bold, fontSize = 20.sp, textAlign = TextAlign.Center)
            Text(
                "Peça para o wmxz ou o Zeeus ativarem a sua conta. Enquanto isso, a Galera fica fechada; a Loja, as Miras e a Coleção funcionam normalmente.",
                color = TextoFraco,
                fontSize = 14.sp,
                textAlign = TextAlign.Center,
            )
        }
    }
}
