package br.lojavava.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import br.lojavava.perfil.formaRecente
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import br.lojavava.galera.Membro
import br.lojavava.galera.nomeMembro
import br.lojavava.galera.temRr
import br.lojavava.galera.textoKd
import br.lojavava.galera.textoPct
import br.lojavava.galera.textoRrSemana
import br.lojavava.loja.SkinDetalhe
import br.lojavava.perfil.PartidaStat
import coil.compose.AsyncImage

/**
 * Perfil de um membro da galera: card, nome, elo e a posição na galera; RR da semana, K/D, HS% e vitórias
 * em caixinhas (últimos 30 dias) e três abas: Resumo (últimas 15 partidas, agente e mapa mais jogados, a
 * última partida e, se [podeComparar], o botão "Comparar comigo"), Partidas (recentes; tocar abre o placar)
 * e Loja de hoje (tocar abre a skin).
 */
@Composable
internal fun MembroTela(
    m: Membro,
    cat: CatalogoGalera,
    podeComparar: Boolean,
    aoAbrirSkin: (String) -> Unit,
    aoComparar: () -> Unit,
    aoVoltar: () -> Unit,
    partidas: List<PartidaStat>? = null,
    carregouPartidas: Boolean = true,
    aoAbrirPartida: (String) -> Unit = {},
    /** Lugar dele na lista por elo (1 = primeiro); 0 = não mostrar. */
    posicao: Int = 0,
    /** Os números são do ato (e não da semana): muda os rótulos. */
    doAto: Boolean = false,
    /** Modo de jogo dos números e das partidas; null = todos. */
    modo: String? = null,
    aoMudarModo: (String?) -> Unit = {},
) {
    var aba by rememberSaveable { mutableIntStateOf(0) }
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
                ArteCard(cat.card(m), 64.dp)
                Column(Modifier.weight(1f).padding(start = 12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        nomeMembro(m),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = Texto,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    LinhaElo(m, cat, tamanhoIcone = 24.dp, fonte = 14)
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (posicao > 0) Text("${posicao}º na galera", color = Destaque, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        if (m.loginExpirou) SeloLoginExpirou()
                    }
                }
            }
        }
        item(key = "modo") { ChipsLinha(MODOS_DA_GALERA, modo, aoMudarModo) }
        item(key = "stats") {
            Surface(color = Cartao, shape = FormaCartao) {
                Column(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 4.dp)) {
                    CelulasLinha(
                        listOfNotNull(
                            Celula(
                                if (m.rrSemana > 0) "+${m.rrSemana}" else if (m.rrSemana < 0) "−${-m.rrSemana}" else "0",
                                if (doAto) "RR do ato" else "RR semana",
                                corRrSemana(m.rrSemana),
                            ).takeIf { temRr(modo) },
                            Celula(textoKd(m.kd), "K/D"),
                            Celula(textoPct(m.hs), "HS"),
                            Celula(textoPct(m.vitorias), "Vitórias"),
                        ),
                    )
                    Text(
                        (if (m.partidasSemana == 1) "1 partida" else "${m.partidasSemana} partidas").let { if (doAto) "Ato atual · $it" else "Últimos 30 dias · $it na semana" },
                        color = TextoFraco,
                        fontSize = 12.sp,
                        modifier = Modifier.padding(start = 8.dp, top = 6.dp, bottom = 4.dp),
                    )
                }
            }
        }
        item(key = "abas") { BarraAbas(listOf("Resumo", "Partidas", "Loja de hoje"), aba) { aba = it } }
        when (aba) {
            0 -> {
                if (!partidas.isNullOrEmpty()) {
                    item(key = "titulo-forma") { TituloEstat("Últimas ${minOf(partidas.size, 15)} partidas") }
                    item(key = "forma") { FormaRecente(formaRecente(partidas)) }
                }
                item(key = "titulo-favoritos") { TituloEstat("Mais jogados") }
                item(key = "favoritos") {
                    Surface(color = Cartao, shape = FormaCartao) {
                        Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            val agente = m.agenteTop?.let { cat.agentes[it] }
                            Favorito("Agente mais jogado", agente?.nome ?: "—", agente?.icone)
                            val mapa = m.mapaTop?.let { cat.mapas[it] }
                            Favorito("Mapa mais jogado", mapa?.nome ?: "—", mapa?.splash)
                        }
                    }
                }
                partidas?.firstOrNull()?.let { p ->
                    item(key = "titulo-ultima") { TituloEstat("Última partida") }
                    item(key = "ultima") {
                        val mapa = p.mapa?.let { cat.mapas[it] }
                        LinhaPartidaStat(
                            p,
                            nomeMapa(p.mapa.orEmpty(), mapa),
                            mapa?.faixa,
                            p.agente?.let { nomeAgente(cat.agentes[it]) } ?: "—",
                        ) { aoAbrirPartida(p.id) }
                    }
                }
                if (podeComparar) {
                    item(key = "comparar") {
                        Button(onClick = aoComparar, modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) {
                            Text("Comparar comigo")
                        }
                    }
                }
            }
            1 -> {
                if (partidas.isNullOrEmpty()) {
                    item(key = "partidas-vazio") {
                        Text(
                            when {
                                !carregouPartidas -> "Carregando partidas…"
                                partidas == null -> "Não deu para carregar as partidas"
                                modo != null -> "Nenhuma partida desse modo"
                                else -> "Sem partidas guardadas"
                            },
                            color = TextoFraco,
                            fontSize = 13.sp,
                        )
                    }
                } else {
                    items(partidas.take(20), key = { "partida-${it.id}" }) { p ->
                        val mapa = p.mapa?.let { cat.mapas[it] }
                        LinhaPartidaStat(
                            p,
                            nomeMapa(p.mapa.orEmpty(), mapa),
                            mapa?.faixa,
                            p.agente?.let { nomeAgente(cat.agentes[it]) } ?: "—",
                        ) { aoAbrirPartida(p.id) }
                    }
                }
            }
            else -> {
                if (m.lojaHoje.isEmpty()) {
                    item(key = "loja-vazia") {
                        Text("A loja de hoje ainda não chegou", color = TextoFraco, fontSize = 13.sp)
                    }
                } else {
                    items(m.lojaHoje.chunked(2), key = { "loja-${it.first()}" }) { par ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            par.forEach { id -> SkinDaLoja(cat.skins[id], Modifier.weight(1f)) { aoAbrirSkin(id) } }
                            if (par.size == 1) Spacer(Modifier.weight(1f))
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun Numero(rotulo: String, valor: String, modifier: Modifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(valor, color = Texto, fontWeight = FontWeight.Bold, fontSize = 18.sp, maxLines = 1)
        Text(rotulo, color = TextoFraco, fontSize = 12.sp, maxLines = 1)
    }
}

@Composable
private fun Favorito(rotulo: String, nome: String, imagem: String?) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Box(Modifier.size(40.dp).background(CartaoAlto, RoundedCornerShape(8.dp))) {
            imagem?.let {
                AsyncImage(model = it, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            }
        }
        Column {
            Text(nome, color = Texto, fontWeight = FontWeight.Bold, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(rotulo, color = TextoFraco, fontSize = 12.sp)
        }
    }
}

@Composable
private fun SkinDaLoja(skin: SkinDetalhe?, modifier: Modifier, aoTocar: () -> Unit) {
    Surface(color = Cartao, shape = FormaCartaoPequeno, modifier = modifier) {
        Column(Modifier.clickable(onClick = aoTocar).padding(8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.fillMaxWidth().aspectRatio(2f), contentAlignment = Alignment.Center) {
                skin?.imagem?.let {
                    AsyncImage(model = it, contentDescription = null, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize())
                }
            }
            Spacer(Modifier.height(4.dp))
            Text(
                skin?.nome?.takeIf { it.isNotBlank() } ?: "Skin nova",
                color = Texto,
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
            )
        }
    }
}
