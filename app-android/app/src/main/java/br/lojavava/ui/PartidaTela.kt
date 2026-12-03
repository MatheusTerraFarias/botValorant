package br.lojavava.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import br.lojavava.perfil.JogadorPartida
import br.lojavava.perfil.Partida
import br.lojavava.perfil.gruposPartida
import br.lojavava.perfil.horarioPartida
import br.lojavava.perfil.textoRr
import coil.compose.AsyncImage

/**
 * Placar de uma partida: faixa com a arte do mapa escurecida (mapa, modo e horário em cima;
 * resultado, RR se competitiva, e placar embaixo) e os times — o seu primeiro — com agente,
 * nick, K/D/A, HS% e ACS,
 * ordenados por ACS. Mata-mata vira um grupo só. Sua linha fica destacada.
 */
@Composable
fun PartidaTela(partida: Partida, aoVoltar: () -> Unit, meuNick: String? = null) {
    val grupos = gruposPartida(partida)
    LazyColumn(
        Modifier.fillMaxSize().background(Fundo),
        contentPadding = PaddingValues(bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        item(key = "cabecalho") { Cabecalho(partida, aoVoltar) }
        for (g in grupos) {
            item(key = "titulo-${g.titulo}") {
                Text(
                    g.titulo.uppercase(),
                    color = TextoFraco,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.sp,
                    modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 2.dp),
                )
            }
            item(key = "colunas-${g.titulo}") { Colunas() }
            itemsIndexed(g.jogadores, key = { i, _ -> "jogador-${g.titulo}-$i" }) { _, j -> LinhaJogador(j, meuNick) }
        }
        if (partida.jogadores.isEmpty()) {
            item(key = "vazio") {
                Text(
                    "Placar indisponível",
                    color = TextoFraco,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                )
            }
        }
    }
}

@Composable
private fun Cabecalho(p: Partida, aoVoltar: () -> Unit) {
    val (resultado, cor) = when (p.venceu) {
        true -> "Vitória" to Destaque
        false -> "Derrota" to Perigo
        null -> "Empate" to TextoFraco
    }
    Box(Modifier.fillMaxWidth().height(200.dp).background(CartaoAlto)) {
        p.mapaSplash?.let {
            AsyncImage(
                model = it,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }
        // Escurece a arte para o texto ler bem em cima e embaixo.
        Box(
            Modifier.fillMaxSize().background(
                Brush.verticalGradient(
                    0f to Fundo.copy(alpha = 0.75f),
                    0.45f to Fundo.copy(alpha = 0.35f),
                    1f to Fundo.copy(alpha = 0.95f),
                ),
            ),
        )
        Row(Modifier.align(Alignment.TopStart).padding(top = 8.dp, end = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = aoVoltar) {
                Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Voltar", tint = Texto)
            }
            Column {
                Text(p.mapa, color = Texto, fontWeight = FontWeight.Bold, fontSize = 20.sp, maxLines = 1)
                val linha = listOfNotNull(p.modo, p.inicio?.let(::horarioPartida)).joinToString(" · ")
                Text(linha, color = Texto.copy(alpha = 0.8f), fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        Row(
            Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(16.dp),
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(verticalAlignment = Alignment.Bottom) {
                Text(resultado.uppercase(), color = cor, fontWeight = FontWeight.Bold, fontSize = 24.sp, letterSpacing = 1.sp)
                p.rr?.let { rr ->
                    Text(
                        " · ${textoRr(rr)}",
                        color = corRr(rr),
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp,
                        modifier = Modifier.padding(bottom = 3.dp),
                    )
                }
            }
            if (p.placar.isNotEmpty()) {
                Text(p.placar, color = Texto, fontWeight = FontWeight.Bold, fontSize = 28.sp)
            }
        }
    }
}

private val LarguraKda = 76.dp
private val LarguraAcs = 44.dp
private val LarguraHs = 40.dp

/** Cor do RR: ganho em Destaque, perda em Perigo, zero apagado. */
internal fun corRr(rr: Int) = when {
    rr > 0 -> Destaque
    rr < 0 -> Perigo
    else -> TextoFraco
}

@Composable
private fun Colunas() {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 26.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("JOGADOR", color = TextoFraco, fontSize = 11.sp, modifier = Modifier.weight(1f).padding(start = 46.dp))
        Text("K / D / A", color = TextoFraco, fontSize = 11.sp, textAlign = TextAlign.Center, modifier = Modifier.width(LarguraKda))
        Text("HS%", color = TextoFraco, fontSize = 11.sp, textAlign = TextAlign.End, modifier = Modifier.width(LarguraHs))
        Text("ACS", color = TextoFraco, fontSize = 11.sp, textAlign = TextAlign.End, modifier = Modifier.width(LarguraAcs))
    }
}

@Composable
private fun LinhaJogador(j: JogadorPartida, meuNick: String? = null) {
    // A Riot não manda os nicks nas partidas; na sua linha usamos o seu.
    val nome = if (j.voce && !meuNick.isNullOrBlank() && j.nick == j.agente) meuNick else j.nick
    val fundo = if (j.voce) Destaque.copy(alpha = 0.14f) else Cartao
    Surface(
        color = fundo,
        shape = RoundedCornerShape(8.dp),
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
    ) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(Modifier.size(36.dp).clip(RoundedCornerShape(6.dp)).background(CartaoAlto)) {
                j.agenteIcone?.let {
                    AsyncImage(
                        model = it,
                        contentDescription = j.agente,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
            Column(Modifier.weight(1f)) {
                Text(
                    nome,
                    color = if (j.voce) Destaque else Texto,
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (nome != j.agente) {
                    Text(j.agente, color = TextoFraco, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            Text(
                "${j.k} / ${j.d} / ${j.a}",
                color = Texto,
                fontSize = 13.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.width(LarguraKda),
            )
            Text(
                j.hs?.let { "$it%" } ?: "—",
                color = if (j.hs == null) TextoFraco else Texto,
                fontSize = 13.sp,
                textAlign = TextAlign.End,
                modifier = Modifier.width(LarguraHs),
            )
            Text(
                "${j.acs}",
                color = if (j.voce) Destaque else Texto,
                fontWeight = FontWeight.Bold,
                fontSize = 14.sp,
                textAlign = TextAlign.End,
                modifier = Modifier.width(LarguraAcs),
            )
        }
    }
}
