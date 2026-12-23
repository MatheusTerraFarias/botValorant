package br.lojavava.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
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
import br.lojavava.perfil.AbateInfo
import br.lojavava.perfil.JogadorPartida
import br.lojavava.perfil.Partida
import br.lojavava.perfil.RoundInfo
import br.lojavava.perfil.gruposPartida
import br.lojavava.perfil.nomeJogador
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
fun PartidaTela(partida: Partida, aoVoltar: () -> Unit, meuNick: String? = null, nicksBot: Map<String, String> = emptyMap()) {
    val grupos = gruposPartida(partida)
    var aba by rememberSaveable(partida.id) { mutableIntStateOf(0) }
    LazyColumn(
        Modifier.fillMaxSize().background(Fundo),
        contentPadding = PaddingValues(bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        item(key = "cabecalho") { Cabecalho(partida, aoVoltar) }
        partida.replay?.let { replay ->
            item(key = "abas") { BarraAbas(listOf("Placar", "Replay no mapa"), aba) { aba = it } }
            if (aba == 1) {
                item(key = "replay") { ReplayNoMapa(partida, replay, meuNick, nicksBot) }
                return@LazyColumn
            }
        }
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
            itemsIndexed(g.jogadores, key = { i, _ -> "jogador-${g.titulo}-$i" }) { _, j -> LinhaJogador(j, meuNick, nicksBot) }
        }
        item(key = "titulo-rounds") {
            Text(
                "ROUNDS",
                color = TextoFraco,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.sp,
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 2.dp),
            )
        }
        if (partida.detalhesRounds.isEmpty()) {
            item(key = "rounds-vazio") {
                Text(
                    "Sem detalhes de rounds",
                    color = TextoFraco,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(8.dp),
                )
            }
        } else {
            itemsIndexed(partida.detalhesRounds, key = { i, _ -> "round-$i" }) { _, r ->
                LinhaRound(r, partida.meuTime, meuNick, nicksBot)
            }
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

/** Linha de um round (toque expande os abates "Matador → Vítima"). */
@Composable
private fun LinhaRound(r: RoundInfo, meuTime: String?, meuNick: String?, nicksBot: Map<String, String>) {
    var aberto by rememberSaveable(r.numero) { mutableStateOf(false) }
    val (quem, cor) = when {
        meuTime == null -> r.vencedor.ifEmpty { "—" } to TextoFraco
        r.vencedor == meuTime -> "Seu time" to Destaque
        else -> "Inimigo" to Perigo
    }
    Surface(
        color = Cartao,
        shape = RoundedCornerShape(8.dp),
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).clickable { aberto = !aberto },
    ) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("${r.numero}", color = TextoFraco, fontWeight = FontWeight.Bold, fontSize = 13.sp, modifier = Modifier.width(24.dp))
                Text(
                    quem,
                    color = cor,
                    fontWeight = FontWeight.Bold,
                    fontSize = 12.sp,
                    modifier = Modifier.clip(RoundedCornerShape(6.dp)).background(cor.copy(alpha = 0.15f))
                        .padding(horizontal = 8.dp, vertical = 2.dp),
                )
                Text(r.fim, color = Texto, fontSize = 13.sp, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (r.plantou) Text("💣", fontSize = 13.sp)
                if (r.desarmou) Text("✂", fontSize = 13.sp, color = Destaque)
            }
            if (aberto) {
                if (r.abates.isEmpty()) {
                    Text("Sem abates registrados", color = TextoFraco, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp))
                }
                for (a in r.abates) LinhaAbate(a, meuNick, nicksBot)
            }
        }
    }
}

@Composable
private fun LinhaAbate(a: AbateInfo, meuNick: String?, nicksBot: Map<String, String>) {
    Row(
        Modifier.fillMaxWidth().padding(top = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        IconeAgente(a.matador)
        Text(nomeJogador(a.matador, meuNick, nicksBot).nome, color = Texto, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
        Text("→", color = TextoFraco, fontSize = 13.sp)
        IconeAgente(a.vitima)
        Text(nomeJogador(a.vitima, meuNick, nicksBot).nome, color = TextoFraco, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
    }
}

@Composable
private fun IconeAgente(j: JogadorPartida?) {
    Box(Modifier.size(22.dp).clip(RoundedCornerShape(4.dp)).background(CartaoAlto)) {
        j?.agenteIcone?.let {
            AsyncImage(model = it, contentDescription = j.agente, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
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
            Column(Modifier.weight(1f)) {
                Text(p.mapa, color = Texto, fontWeight = FontWeight.Bold, fontSize = 20.sp, maxLines = 1)
                val linha = listOfNotNull(p.modo, p.inicio?.let(::horarioPartida)).joinToString(" · ")
                Text(linha, color = Texto.copy(alpha = 0.8f), fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            BotaoMandarNoChat(mapOf("tipo" to "partida", "partida" to p.id))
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
@Composable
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
private fun LinhaJogador(j: JogadorPartida, meuNick: String? = null, nicksBot: Map<String, String> = emptyMap()) {
    val nomeJ = nomeJogador(j, meuNick, nicksBot)
    val nome = nomeJ.nome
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
                Row {
                    Text(
                        nome,
                        color = if (j.voce) Destaque else Texto,
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (nomeJ.tag.isNotEmpty()) Text(nomeJ.tag, color = TextoFraco, fontSize = 12.sp, maxLines = 1, modifier = Modifier.padding(start = 2.dp, top = 2.dp))
                }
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
