package br.lojavava.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import br.lojavava.perfil.JogadorPartida
import br.lojavava.perfil.Momento
import br.lojavava.perfil.Partida
import br.lojavava.perfil.Ponto
import br.lojavava.perfil.ReplayPartida
import br.lojavava.perfil.TipoMomento
import br.lojavava.perfil.cena
import br.lojavava.perfil.nomeJogador
import br.lojavava.perfil.relogio
import coil.compose.AsyncImage
import kotlinx.coroutines.delay

private const val PASSO_MS = 1600L
private val Ouro = Color(0xFFE6B84A)

/** A partida vista de cima: escolhe o round e anda abate por abate. */
@Composable
fun ReplayNoMapa(p: Partida, replay: ReplayPartida, meuNick: String?, nicksBot: Map<String, String>) {
    var round by rememberSaveable(p.id) { mutableIntStateOf(0) }
    var passo by rememberSaveable(p.id) { mutableIntStateOf(0) }
    var tocando by remember { mutableStateOf(false) }
    val momentos = replay.rounds[round]
    val fim = momentos.lastIndex
    val agora = momentos.getOrNull(passo)
    val pessoas = remember(p) { p.jogadores.associateBy { it.puuid } }

    LaunchedEffect(tocando, passo, round) {
        if (!tocando) return@LaunchedEffect
        if (passo >= fim) tocando = false else { delay(PASSO_MS); passo++ }
    }
    fun ir(n: Int) { tocando = false; passo = n.coerceIn(0, maxOf(fim, 0)) }
    fun nome(id: String?) = nomeJogador(pessoas[id], meuNick, nicksBot).nome
    fun conta(m: Momento) = when {
        m.tipo == TipoMomento.Plantou -> "${nome(m.quem)} plantou a spike" + if (m.com.isEmpty()) "" else " no ${m.com}"
        m.tipo == TipoMomento.Desarmou -> "${nome(m.quem)} desarmou a spike"
        m.quem == null -> "${nome(m.vitima)} morreu"
        else -> "${nome(m.quem)} matou ${nome(m.vitima)}"
    }

    Column(Modifier.fillMaxWidth().padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            p.detalhesRounds.forEachIndexed { i, r ->
                val seu = r.vencedor == p.meuTime
                val cor = if (seu) Destaque else Perigo
                val escolhido = i == round
                Column(
                    Modifier.width(38.dp).height(44.dp).background(if (escolhido) Texto else Cartao)
                        .clickable { round = i; passo = 0; tocando = false }
                        .semantics { contentDescription = "Round ${r.numero}, ${if (seu) "vencido" else "perdido"}" },
                ) {
                    Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                        Text("${r.numero}", color = if (escolhido) Fundo else cor, fontWeight = FontWeight.Bold, fontSize = 14.sp, modifier = Modifier.clearAndSetSemantics { })
                    }
                    Box(Modifier.fillMaxWidth().height(3.dp).background(cor))
                }
            }
        }

        Mapa(
            replay.imagem, momentos, passo, round, pessoas, p.meuTime,
            Modifier.padding(horizontal = 16.dp).semantics { contentDescription = "${p.mapa} visto de cima. ${agora?.let(::conta).orEmpty()}" },
        )

        if (agora != null) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Botao(Icons.Filled.SkipPrevious, "Momento anterior", passo > 0) { ir(passo - 1) }
                Botao(if (tocando) Icons.Filled.Pause else Icons.Filled.PlayArrow, if (tocando) "Pausar" else "Tocar o round", true, destaque = true) {
                    if (!tocando && passo >= fim) passo = 0
                    tocando = !tocando
                }
                Botao(Icons.Filled.SkipNext, "Próximo momento", passo < fim) { ir(passo + 1) }
                Box(Modifier.weight(1f).height(44.dp), contentAlignment = Alignment.Center) {
                    Box(Modifier.fillMaxWidth().height(3.dp).background(Borda))
                    Row(Modifier.fillMaxSize()) {
                        momentos.forEachIndexed { i, m ->
                            Box(Modifier.weight(1f).fillMaxHeight().clickable { ir(i) }.clearAndSetSemantics { }, contentAlignment = Alignment.Center) {
                                val spike = m.tipo != TipoMomento.Abate
                                val cor = when {
                                    spike -> Ouro
                                    // Sem matador (queda, spike): conta para o outro time.
                                    m.quem == null -> if (pessoas[m.vitima]?.time == p.meuTime) Perigo else Destaque
                                    else -> if (pessoas[m.quem]?.time == p.meuTime) Destaque else Perigo
                                }
                                val forma = if (spike) FormaLosango else CircleShape
                                if (i == passo) Box(Modifier.size(18.dp).clip(forma).background(Texto))
                                Box(Modifier.size(11.dp).clip(forma).background(cor))
                            }
                        }
                    }
                }
                Text(relogio(agora.ms), color = TextoFraco, fontSize = 13.sp)
            }
        }

        p.detalhesRounds.getOrNull(round)?.let { r ->
            val seu = r.vencedor == p.meuTime
            Column(Modifier.padding(horizontal = 16.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Round ${r.numero}", color = Texto, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                    Text(if (seu) "vencido" else "perdido", color = if (seu) Destaque else Perigo, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                }
                Text(r.fim + when (r.atacando) { true -> ", atacando"; false -> ", defendendo"; null -> "" }, color = TextoFraco, fontSize = 13.sp)
                if (momentos.isEmpty()) Text("A Riot não registrou abates neste round.", color = TextoFraco, fontSize = 13.sp, modifier = Modifier.padding(top = 8.dp))
            }
        }

        Column(Modifier.padding(horizontal = 16.dp)) {
            momentos.forEachIndexed { i, m ->
                Row(
                    Modifier.fillMaxWidth().height(48.dp).background(if (i == passo) CartaoAlto else Color.Transparent)
                        .clickable { ir(i) }.semantics(mergeDescendants = true) { contentDescription = "${relogio(m.ms)}, ${conta(m)}" }
                        .alpha(if (i > passo) 0.55f else 1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Box(Modifier.width(3.dp).fillMaxHeight().background(if (i == passo) Ouro else Color.Transparent))
                    Text(relogio(m.ms), color = TextoFraco, fontSize = 13.sp, modifier = Modifier.width(34.dp).clearAndSetSemantics { })
                    if (m.tipo == TipoMomento.Abate) {
                        if (m.quem == null) Box(Modifier.weight(1f)) else Pessoa(pessoas[m.quem], nome(m.quem), p.meuTime)
                        Box(Modifier.width(70.dp).clearAndSetSemantics { }, contentAlignment = Alignment.Center) { Arma(m) }
                        Pessoa(pessoas[m.vitima], nome(m.vitima), p.meuTime)
                    } else {
                        Box(Modifier.size(12.dp).clip(FormaLosango).background(Ouro))
                        Text(conta(m), color = Texto, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.clearAndSetSemantics { })
                    }
                }
                Box(Modifier.fillMaxWidth().height(1.dp).background(Borda))
            }
        }

        Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(14.dp).border(3.dp, Destaque, CircleShape))
                Text("Seu time", color = TextoFraco, fontSize = 13.sp, modifier = Modifier.padding(end = 10.dp))
                Box(Modifier.size(14.dp).border(3.dp, Perigo, CircleShape))
                Text("Adversários", color = TextoFraco, fontSize = 13.sp)
            }
            Text(
                "As posições são as que a Riot guarda a cada abate, plantio e desarme. O caminho entre um e outro não é registrado.",
                color = TextoFraco, fontSize = 12.sp, lineHeight = 17.sp,
            )
        }
    }
}

/** Sempre no escuro (o desenho do mapa é cinza com linhas brancas), nos dois temas do app. */
@Composable
private fun Mapa(imagem: String, momentos: List<Momento>, passo: Int, round: Int, pessoas: Map<String, JogadorPartida>, meuTime: String?, modifier: Modifier) {
    val agora = momentos.getOrNull(passo)
    val c = remember(momentos, passo) { cena(momentos, passo) }
    fun cor(id: String) = if (pessoas[id]?.time == meuTime) PaletaEscura.destaque else PaletaEscura.perigo
    BoxWithConstraints(modifier.fillMaxWidth().aspectRatio(1f).clip(FormaCartao).background(PaletaEscura.cartao)) {
        val lado = maxWidth
        AsyncImage(model = imagem, contentDescription = null, modifier = Modifier.fillMaxSize().alpha(0.75f))
        Canvas(Modifier.fillMaxSize()) {
            fun em(p: Ponto) = Offset(p.x * size.width, p.y * size.height)
            val atirador = agora?.takeIf { it.tipo == TipoMomento.Abate }?.let { c.vivos[it.quem] }
            if (atirador != null) {
                drawLine(Ouro, em(atirador), em(agora.onde), 3.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 4.dp.toPx())))
            }
            c.mortos.forEach { (id, onde) -> xis(em(onde), cor(id)) }
        }
        c.spike?.let { NoMapa(it, lado, 20.dp, anima = false) { Box(Modifier.fillMaxSize().clip(FormaLosango).background(Ouro)) } }
        // Você por último, para ficar por cima.
        c.vivos.entries.sortedBy { pessoas[it.key]?.voce == true }.forEach { (id, onde) ->
            key(round, id) {
                val j = pessoas[id]
                val voce = j?.voce == true
                NoMapa(onde, lado, if (voce) 36.dp else 28.dp, anima = true) {
                    AsyncImage(
                        model = j?.agenteIcone,
                        contentDescription = null,
                        modifier = Modifier.fillMaxSize()
                            .then(if (voce) Modifier.border(2.dp, PaletaEscura.texto, CircleShape).padding(2.dp) else Modifier)
                            .clip(CircleShape).background(PaletaEscura.fundo).border(3.dp, cor(id), CircleShape).padding(2.dp).clip(CircleShape),
                    )
                }
            }
        }
    }
}

private fun DrawScope.xis(centro: Offset, cor: Color) {
    val r = 6.dp.toPx()
    drawLine(cor, centro + Offset(-r, -r), centro + Offset(r, r), 4.dp.toPx(), StrokeCap.Butt)
    drawLine(cor, centro + Offset(-r, r), centro + Offset(r, -r), 4.dp.toPx(), StrokeCap.Butt)
}

/** Põe [conteudo] centrado em [onde]; com [anima], desliza até a posição nova. */
@Composable
private fun NoMapa(onde: Ponto, lado: Dp, tamanho: Dp, anima: Boolean, conteudo: @Composable () -> Unit) {
    val ms = if (anima && efeitosLigados) 450 else 0
    val x by animateFloatAsState(onde.x, tween(ms), label = "x")
    val y by animateFloatAsState(onde.y, tween(ms), label = "y")
    Box(Modifier.offset { IntOffset((lado * x - tamanho / 2).roundToPx(), (lado * y - tamanho / 2).roundToPx()) }.size(tamanho)) { conteudo() }
}

@Composable
private fun Botao(icone: ImageVector, rotulo: String, ligado: Boolean, destaque: Boolean = false, aoTocar: () -> Unit) {
    Box(Modifier.size(44.dp).background(if (destaque) Destaque else Cartao).clickable(enabled = ligado, onClick = aoTocar), contentAlignment = Alignment.Center) {
        Icon(icone, contentDescription = rotulo, tint = if (destaque) SobreDestaque else if (ligado) Texto else Borda)
    }
}

@Composable
private fun RowScope.Pessoa(j: JogadorPartida?, nome: String, meuTime: String?) {
    Row(Modifier.weight(1f).clearAndSetSemantics { }, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        AsyncImage(model = j?.agenteIcone, contentDescription = null, modifier = Modifier.size(28.dp).background(CartaoAlto))
        Text(nome, color = if (j?.time == meuTime) Destaque else Perigo, fontWeight = FontWeight.Bold, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** A arma do abate; sem desenho no catálogo é arma de habilidade (Chamber, Neon). */
@Composable
private fun Arma(m: Momento) {
    var semImagem by remember(m.arma) { mutableStateOf(m.arma == null) }
    if (semImagem) {
        Text(m.com.ifEmpty { if (m.arma != null) "Habilidade" else "Morreu" }, color = TextoFraco, fontSize = 12.sp, maxLines = 1)
    } else {
        AsyncImage(
            model = "https://media.valorant-api.com/weapons/${m.arma}/displayicon.png",
            contentDescription = null,
            onError = { semImagem = true },
            colorFilter = ColorFilter.tint(Texto), // a arte é clara e some no tema claro
            modifier = Modifier.width(64.dp).height(18.dp).scale(-1f, 1f),
        )
    }
}
