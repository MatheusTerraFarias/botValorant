package br.lojavava.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.runtime.remember
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.GpsFixed
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material.icons.outlined.Storefront
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Abas da parte de baixo, na ordem em que aparecem. */
enum class Aba(val rotulo: String, val icone: ImageVector) {
    Loja("Loja", Icons.Outlined.Storefront),
    Miras("Miras", Icons.Outlined.GpsFixed),
    Colecao("Coleção", Icons.Outlined.GridView),
    Galera("Galera", Icons.Outlined.Groups),
    Perfil("Perfil", Icons.Outlined.Person),
}

/** O Android pode dizer que o teclado está visível sem ele ocupar espaço (flutuante, ou preso em alguns aparelhos): vale a altura. */
fun tecladoOcupaTela(alturaTeclado: Int, barraSistema: Int) = alturaTeclado > barraSistema

/** Conteúdo da [atual] em cima e a barra de abas embaixo. */
@Composable
fun Abas(atual: Aba, naoLidas: Int, aoEscolher: (Aba) -> Unit, conteudo: @Composable (Aba) -> Unit) {
    Column(Modifier.fillMaxSize().background(Fundo)) {
        // A aba nova entra deslizando para o lado de onde ela fica na barra.
        val ultima = remember { intArrayOf(atual.ordinal) }
        val dir = if (atual.ordinal >= ultima[0]) 1 else -1
        SideEffect { ultima[0] = atual.ordinal }
        Box(Modifier.weight(1f).fillMaxWidth().entradaLateral(atual, dir)) { conteudo(atual) }
        // Com o teclado aberto, o espaço é de quem está escrevendo.
        val teclado = WindowInsets.ime
        val barraSistema = WindowInsets.navigationBars
        val densidade = LocalDensity.current
        val digitando by remember(teclado, barraSistema, densidade) {
            derivedStateOf { tecladoOcupaTela(teclado.getBottom(densidade), barraSistema.getBottom(densidade)) }
        }
        if (!digitando) BarraInferior(atual, naoLidas, aoEscolher)
    }
}

/**
 * Barra de baixo: uma placa de cantos cortados (como os cartões) com ícone e nome em cada aba; a aba
 * atual ganha uma faixa vermelha inclinada no topo, o ícone em vermelho e o nome em destaque.
 */
@Composable
private fun BarraInferior(atual: Aba, naoLidas: Int, aoEscolher: (Aba) -> Unit) {
    val forma = FormaCortada(14.dp)
    Box(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp)) {
        Row(
            Modifier.fillMaxWidth().height(62.dp).clip(forma).background(Cartao).border(1.dp, Borda, forma),
        ) {
            Aba.entries.forEach { aba -> ItemBarra(aba, aba == atual, if (aba == Aba.Galera) naoLidas else 0, Modifier.weight(1f).fillMaxHeight()) { aoEscolher(aba) } }
        }
    }
}

@Composable
private fun ItemBarra(aba: Aba, ativa: Boolean, naoLidas: Int, modifier: Modifier, aoTocar: () -> Unit) {
    val faixa by animateFloatAsState(if (ativa) 1f else 0f, tween(if (efeitosLigados) 240 else 0), label = "faixa")
    // Sem o retângulo cinza do toque: a troca de cor e a faixa já mostram qual aba está ativa.
    Box(modifier.clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = aoTocar), contentAlignment = Alignment.Center) {
        if (faixa > 0f) {
            // Brilho suave que desce da faixa e a própria faixa inclinada no topo.
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(AcentoVal.copy(alpha = 0.16f * faixa), Color.Transparent))))
            Box(
                Modifier.align(Alignment.TopCenter).fillMaxWidth(0.72f * faixa).height(4.dp)
                    .clip(FormaParalelogramo(6.dp)).background(AcentoVal),
            )
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(2.dp)) {
            BadgedBox(badge = {
                if (naoLidas > 0) {
                    Badge(Modifier.semantics { contentDescription = "$naoLidas mensagens não lidas" }, containerColor = AcentoVal, contentColor = Color.White) { Text(if (naoLidas > 99) "99+" else "$naoLidas") }
                }
            }) { Icon(aba.icone, contentDescription = null, tint = if (ativa) AcentoVal else TextoFraco) }
            Text(
                aba.rotulo,
                fontSize = 11.sp,
                maxLines = 1,
                fontWeight = if (ativa) FontWeight.Bold else FontWeight.Normal,
                color = if (ativa) Texto else TextoFraco,
            )
        }
    }
}
