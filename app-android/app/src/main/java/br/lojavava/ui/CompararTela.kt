package br.lojavava.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import br.lojavava.galera.LinhaComparacao
import br.lojavava.galera.Membro
import br.lojavava.galera.NomesComparacao
import br.lojavava.galera.Vencedor
import br.lojavava.galera.comparar
import br.lojavava.galera.nomeMembro

/** "Comparar comigo": você à esquerda, o membro à direita; o melhor de cada linha em teal. */
@Composable
internal fun CompararTela(eu: Membro, ele: Membro, cat: CatalogoGalera, modo: String?, aoVoltar: () -> Unit) {
    val linhas = remember(eu, ele, cat) {
        comparar(
            eu,
            ele,
            NomesComparacao(
                tier = cat::nomeTier,
                agente = { cat.agentes[it]?.nome },
                mapa = { cat.mapas[it]?.nome },
            ),
        )
    }
    LazyColumn(
        Modifier.fillMaxSize().background(Fundo),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item(key = "topo") {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 8.dp)) {
                IconButton(onClick = aoVoltar) {
                    Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Voltar", tint = Texto)
                }
                Text(MODOS_FILTRO.firstOrNull { modo != null && it.first == modo }?.let { "Comparar: ${it.second}" } ?: "Comparar", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = Texto)
            }
        }
        item(key = "cabecalho") {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Cabeca("Você", cat.card(eu), Modifier.weight(1f))
                Cabeca(nomeMembro(ele), cat.card(ele), Modifier.weight(1f))
            }
        }
        items(linhas, key = { "linha-${it.rotulo}" }) { LinhaComparar(it) }
    }
}

@Composable
private fun Cabeca(nome: String, card: String?, modifier: Modifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        ArteCard(card, 64.dp)
        Text(
            nome,
            color = Texto,
            fontWeight = FontWeight.Bold,
            fontSize = 14.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun LinhaComparar(l: LinhaComparacao) {
    Surface(color = Cartao, shape = FormaCartaoPequeno) {
        Column(Modifier.fillMaxWidth().padding(10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(l.rotulo, color = TextoFraco, fontSize = 12.sp)
            Row(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Valor(l.eu, l.vencedor == Vencedor.Eu, Modifier.weight(1f))
                Valor(l.ele, l.vencedor == Vencedor.Ele, Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun Valor(texto: String, melhor: Boolean, modifier: Modifier) {
    Box(
        modifier
            .background(if (melhor) Destaque.copy(alpha = 0.14f) else CartaoAlto, RoundedCornerShape(6.dp))
            .padding(vertical = 8.dp, horizontal = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            texto,
            color = if (melhor) Destaque else Texto,
            fontWeight = if (melhor) FontWeight.Bold else FontWeight.Normal,
            fontSize = 14.sp,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
        )
    }
}
