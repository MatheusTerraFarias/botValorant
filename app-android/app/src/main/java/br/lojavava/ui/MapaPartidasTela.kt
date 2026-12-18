package br.lojavava.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import br.lojavava.galera.textoKd
import br.lojavava.perfil.AgenteInfo
import br.lojavava.perfil.MapaInfo
import br.lojavava.perfil.PartidaStat
import br.lojavava.perfil.hsPercentual
import br.lojavava.perfil.horarioPartida
import br.lojavava.perfil.nomeModo
import br.lojavava.perfil.textoRr
import coil.compose.AsyncImage

/**
 * Partidas num mapa (últimos 30 dias; só com [agente], se dado), mais novas primeiro.
 * Tocar numa chama [aoAbrirPartida] com o id (abre o placar).
 */
@Composable
fun MapaPartidasTela(
    partidas: List<PartidaStat>,
    mapaId: String,
    mapa: MapaInfo?,
    agentes: Map<String, AgenteInfo>,
    /** Nome do agente do filtro; null = todos. */
    agente: String?,
    estadoLista: LazyListState,
    aoAbrirPartida: (String) -> Unit,
    aoVoltar: () -> Unit,
) {
    LazyColumn(
        Modifier.fillMaxSize().background(Fundo),
        state = estadoLista,
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item(key = "topo") {
            TopoSubtela(nomeMapa(mapaId, mapa), listOfNotNull(agente, partidasTexto(partidas.size)).joinToString(" · "), aoVoltar)
        }
        if (partidas.isEmpty()) {
            item(key = "vazio") { VazioEstat("Nenhuma partida neste mapa") }
        } else {
            items(partidas, key = { "partida-${it.id}" }) { p ->
                LinhaPartidaStat(p, nomeMapa(mapaId, mapa), mapa?.faixa, p.agente?.let { nomeAgente(agentes[it]) } ?: "—") { aoAbrirPartida(p.id) }
            }
        }
    }
}

/** Uma partida das estatísticas, no jeito da lista do Perfil. */
@Composable
internal fun LinhaPartidaStat(p: PartidaStat, nomeMapa: String, faixa: String?, nomeAgente: String, aoTocar: () -> Unit) {
    val cor = when (p.venceu) {
        true -> Destaque
        false -> Perigo
        null -> TextoFraco
    }
    val resultado = when (p.venceu) {
        true -> "Vitória"
        false -> "Derrota"
        null -> "—"
    }
    val forma = RoundedCornerShape(8.dp)
    Surface(color = Cartao, shape = forma, modifier = Modifier.fillMaxWidth().clip(forma).clickable(onClick = aoTocar)) {
        Box(Modifier.fillMaxWidth()) {
            // Faixa do mapa ao fundo, escurecida para o texto ler bem.
            faixa?.let {
                AsyncImage(model = it, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.matchParentSize())
                Box(
                    Modifier.matchParentSize().background(
                        Brush.horizontalGradient(0f to Cartao.copy(alpha = 0.92f), 0.6f to Cartao.copy(alpha = 0.7f), 1f to Cartao.copy(alpha = 0.92f)),
                    ),
                )
            }
            Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
                Box(Modifier.width(4.dp).fillMaxHeight().background(cor))
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            "$nomeMapa · $nomeAgente",
                            color = Texto,
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            listOfNotNull(nomeModo(p.fila).takeIf { it.isNotBlank() }, p.inicio?.let(::horarioPartida)).joinToString(" · "),
                            color = TextoFraco,
                            fontSize = 12.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text(resultado, color = cor, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                        Text(
                            listOfNotNull("${p.k}/${p.d} · K/D ${textoKd(if (p.d == 0) p.k.toDouble() else p.k.toDouble() / p.d)}", hsPercentual(p.tirosCabeca, p.tirosTotal)?.let { "HS $it%" })
                                .joinToString(" · "),
                            color = Texto,
                            fontSize = 12.sp,
                        )
                        p.rr?.let { rr ->
                            Text(textoRr(rr), color = corRr(rr), fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        }
                    }
                }
            }
        }
    }
}
