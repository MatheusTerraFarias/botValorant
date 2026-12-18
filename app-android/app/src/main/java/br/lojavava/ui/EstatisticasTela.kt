package br.lojavava.ui

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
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
import br.lojavava.dados.FonteCards
import br.lojavava.dados.FonteCatalogo
import br.lojavava.dados.FonteCatalogoPerfil
import br.lojavava.galera.nicksDe
import br.lojavava.galera.nomeMembro
import br.lojavava.galera.textoKd
import br.lojavava.galera.textoPct
import br.lojavava.loja.ArmaCatalogo
import br.lojavava.perfil.AgenteInfo
import br.lojavava.perfil.DIAS_ESTATISTICAS
import br.lojavava.perfil.EstadoEstatisticas
import br.lojavava.perfil.MapaInfo
import br.lojavava.perfil.Partida
import br.lojavava.perfil.StatAgenteCompleto
import br.lojavava.perfil.StatArma
import br.lojavava.perfil.StatClasse
import br.lojavava.perfil.StatCompanheiro
import br.lojavava.perfil.StatMapa
import br.lojavava.perfil.juntarPartidas
import br.lojavava.perfil.comCompanheiros
import br.lojavava.perfil.partidasNoMapa
import br.lojavava.perfil.porAgenteCompleto
import br.lojavava.perfil.porArma
import br.lojavava.perfil.porClasse
import br.lojavava.perfil.porMapa
import br.lojavava.perfil.serieRr
import br.lojavava.perfil.textoNumero
import coil.compose.AsyncImage
import kotlinx.coroutines.CancellationException

private data class CatalogoEstatisticas(
    val agentes: Map<String, AgenteInfo> = emptyMap(),
    val mapas: Map<String, MapaInfo> = emptyMap(),
    val armas: Map<String, ArmaCatalogo> = emptyMap(),
    val cards: Map<String, String> = emptyMap(),
)

private suspend fun <T> catalogoOuVazio(vazio: T, bloco: suspend () -> T): T = try {
    bloco()
} catch (e: CancellationException) {
    throw e
} catch (_: Exception) {
    vazio
}

/**
 * Perfil > Estatísticas: gráfico de RR das últimas competitivas, por agente, por mapa, top armas,
 * top classe e com a galera (últimos 30 dias), juntando [partidasApp] (as que o Perfil já carregou)
 * com as que o bot guardou no servidor ([estado]). Enquanto o servidor responde, mostra só as do app.
 * Tocar num agente abre [AgenteTela]; num mapa, [MapaPartidasTela]; numa partida, o placar
 * ([abrirPartida] busca o detalhe). Voltar mantém a rolagem de cada tela.
 */
@Composable
fun EstatisticasTela(
    estado: EstadoEstatisticas,
    partidasApp: List<Partida>,
    fontePerfil: FonteCatalogoPerfil,
    aoVoltar: () -> Unit,
    /** Armas (nomes/ícones) e cards da galera; null → sem eles. */
    fonteLoja: FonteCatalogo? = null,
    fonteCards: FonteCards? = null,
    abrirPartida: suspend (id: String, rr: Int?) -> Partida? = { _, _ -> null },
    meuNick: String? = null,
    /** Maestria de um agente (botão na tela do agente); null esconde o botão. */
    maestria: (@Composable (agente: String, aoVoltar: () -> Unit) -> Unit)? = null,
) {
    val cat by produceState(CatalogoEstatisticas()) {
        value = CatalogoEstatisticas(
            agentes = catalogoOuVazio(emptyMap()) { fontePerfil.agentes() },
            mapas = catalogoOuVazio(emptyMap()) { fontePerfil.mapas() },
            armas = catalogoOuVazio(emptyMap()) { fonteLoja?.armas().orEmpty() },
            cards = catalogoOuVazio(emptyMap()) { fonteCards?.cards().orEmpty() },
        )
    }
    val pronto = estado as? EstadoEstatisticas.Pronto
    val servidor = pronto?.servidor.orEmpty()
    val membros = pronto?.membros.orEmpty()
    val partidas = remember(servidor, partidasApp) { juntarPartidas(servidor, partidasApp, System.currentTimeMillis()) }
    val agentes = remember(partidas) { porAgenteCompleto(partidas) }
    val mapas = remember(partidas) { porMapa(partidas) }
    val serie = remember(partidas) { serieRr(partidas) }
    val armas = remember(partidas) { porArma(partidas) }
    val classes = remember(partidas, cat.agentes) { porClasse(partidas, cat.agentes) }
    val galera = remember(partidas, membros) { comCompanheiros(partidas, membros) }

    var agenteAberto by rememberSaveable { mutableStateOf<String?>(null) }
    var mapaAberto by rememberSaveable { mutableStateOf<String?>(null) }
    var partidaAberta by rememberSaveable { mutableStateOf<String?>(null) }
    var maestriaAberta by rememberSaveable { mutableStateOf(false) }
    // Ficam aqui (sempre na composição): voltar de uma subtela devolve a rolagem igual.
    val listaPrincipal = rememberLazyListState()
    val listaAgente = rememberSaveable(agenteAberto, saver = LazyListState.Saver) { LazyListState() }
    val listaMapa = rememberSaveable(agenteAberto, mapaAberto, saver = LazyListState.Saver) { LazyListState() }

    val idPartida = partidaAberta
    if (idPartida != null) {
        BackHandler { partidaAberta = null }
        val rr = partidas.firstOrNull { it.id == idPartida }?.rr
        CarregarPartida(idPartida, rr, abrirPartida, meuNick, nicksDe(membros)) { partidaAberta = null }
        return
    }
    val mapa = mapaAberto
    if (mapa != null) {
        BackHandler { mapaAberto = null }
        val agente = agenteAberto
        MapaPartidasTela(
            partidas = remember(partidas, mapa, agente) { partidasNoMapa(partidas, mapa, agente) },
            mapaId = mapa,
            mapa = cat.mapas[mapa],
            agentes = cat.agentes,
            agente = agente?.let { nomeAgente(cat.agentes[it]) },
            estadoLista = listaMapa,
            aoAbrirPartida = { partidaAberta = it },
            aoVoltar = { mapaAberto = null },
        )
        return
    }
    val agente = agenteAberto?.let { id -> agentes.firstOrNull { it.agente == id } }
    if (agente != null && maestria != null && maestriaAberta) {
        BackHandler { maestriaAberta = false }
        maestria(agente.agente) { maestriaAberta = false }
        return
    }
    if (agente != null) {
        BackHandler { agenteAberto = null }
        AgenteTela(
            agente, cat.agentes[agente.agente], cat.mapas, listaAgente,
            aoAbrirMapa = { mapaAberto = it },
            aoVoltar = { agenteAberto = null },
            aoMaestria = maestria?.let { { maestriaAberta = true } },
        )
        return
    }

    LazyColumn(
        Modifier.fillMaxSize().background(Fundo),
        state = listaPrincipal,
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item(key = "topo") {
            TopoSubtela("Estatísticas", "Últimos $DIAS_ESTATISTICAS dias · ${partidas.size} partidas", aoVoltar) {
                if (estado is EstadoEstatisticas.Carregando) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
            }
        }
        item(key = "titulo-rr") { TituloEstat("Gráfico de RR") }
        item(key = "grafico") { GraficoRr(serie) }
        item(key = "titulo-agentes") { TituloEstat("Por agente") }
        if (agentes.isEmpty()) {
            item(key = "agentes-vazio") { VazioEstat() }
        } else {
            items(agentes, key = { "agente-${it.agente}" }) { LinhaAgente(it, cat.agentes[it.agente]) { agenteAberto = it.agente } }
        }
        item(key = "titulo-mapas") { TituloEstat("Por mapa") }
        if (mapas.isEmpty()) {
            item(key = "mapas-vazio") { VazioEstat() }
        } else {
            items(mapas, key = { "mapa-${it.mapa}" }) {
                LinhaMapa(it, cat.mapas[it.mapa]) {
                    agenteAberto = null
                    mapaAberto = it.mapa
                }
            }
        }
        item(key = "titulo-armas") { TituloEstat("Top armas") }
        item(key = "nota-armas") { Text("HS por arma não é informado pela Riot", color = TextoFraco, fontSize = 12.sp) }
        if (armas.isEmpty()) {
            item(key = "armas-vazio") { VazioEstat("Sem dados de armas nos últimos $DIAS_ESTATISTICAS dias") }
        } else {
            items(armas, key = { "arma-${it.arma}" }) { LinhaArma(it, cat.armas[it.arma]) }
        }
        item(key = "titulo-classes") { TituloEstat("Top classe") }
        if (classes.isEmpty()) {
            item(key = "classes-vazio") { VazioEstat() }
        } else {
            items(classes, key = { "classe-${it.classe}" }) { LinhaClasse(it) }
        }
        item(key = "titulo-galera") { TituloEstat("Com a galera") }
        if (galera.isEmpty()) {
            item(key = "galera-vazio") { VazioEstat("Nenhuma partida com a galera nos últimos $DIAS_ESTATISTICAS dias") }
        } else {
            items(galera, key = { "galera-${it.membro.id}" }) { LinhaCompanheiro(it, it.membro.card?.let { c -> cat.cards[c] }) }
        }
    }
}

/** Placar de uma partida das estatísticas: busca o detalhe e mostra [PartidaTela]. */
@Composable
internal fun CarregarPartida(
    id: String,
    rr: Int?,
    abrir: suspend (String, Int?) -> Partida?,
    meuNick: String?,
    nicksBot: Map<String, String>,
    aoVoltar: () -> Unit,
) {
    // first = já respondeu; second = a partida (null = falhou).
    val carregada by produceState<Pair<Boolean, Partida?>>(false to null, id) { value = true to abrir(id, rr) }
    val p = carregada.second
    if (p != null) {
        PartidaTela(p, aoVoltar = aoVoltar, meuNick = meuNick, nicksBot = nicksBot)
        return
    }
    Column(Modifier.fillMaxSize().background(Fundo).padding(horizontal = 16.dp)) {
        TopoSubtela("Partida", null, aoVoltar)
        Text(
            if (carregada.first) "Não deu para carregar esta partida" else "Carregando partida…",
            color = TextoFraco,
            fontSize = 13.sp,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(12.dp),
        )
    }
}

/** Topo das telas de estatísticas: voltar, título, subtítulo e [extra] à direita. */
@Composable
internal fun TopoSubtela(titulo: String, subtitulo: String?, aoVoltar: () -> Unit, extra: @Composable () -> Unit = {}) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 8.dp)) {
        IconButton(onClick = aoVoltar) {
            Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Voltar", tint = Texto)
        }
        Column(Modifier.weight(1f)) {
            Text(
                titulo,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = Texto,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (subtitulo != null) Text(subtitulo, color = TextoFraco, fontSize = 12.sp)
        }
        extra()
    }
}

internal fun nomeAgente(info: AgenteInfo?): String = info?.nome?.takeIf { it.isNotBlank() } ?: "Agente"

internal fun nomeMapa(id: String, info: MapaInfo?): String =
    info?.nome?.takeIf { it.isNotBlank() } ?: id.substringAfterLast('/').ifEmpty { "Mapa" }

@Composable
internal fun TituloEstat(texto: String) {
    Text(
        texto,
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.Bold,
        color = Texto,
        modifier = Modifier.padding(top = 8.dp),
    )
}

@Composable
internal fun VazioEstat(texto: String = "Nenhuma partida nos últimos $DIAS_ESTATISTICAS dias") {
    Text(
        texto,
        color = TextoFraco,
        fontSize = 13.sp,
        textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth().padding(12.dp),
    )
}

internal fun partidasTexto(n: Int) = if (n == 1) "1 partida" else "$n partidas"

@Composable
private fun LinhaAgente(s: StatAgenteCompleto, info: AgenteInfo?, aoTocar: () -> Unit) {
    Surface(color = Cartao, shape = RoundedCornerShape(8.dp), modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).clickable(onClick = aoTocar)) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(Modifier.size(40.dp).clip(RoundedCornerShape(6.dp)).background(CartaoAlto)) {
                info?.icone?.let {
                    AsyncImage(model = it, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                }
            }
            Column(Modifier.weight(1f)) {
                Text(
                    nomeAgente(info),
                    color = Texto,
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(partidasTexto(s.partidas), color = TextoFraco, fontSize = 12.sp)
            }
            NumeroPequeno("Vitórias", textoPct(s.vitorias))
            NumeroPequeno("K/D", textoKd(s.kd))
            NumeroPequeno("HS", textoPct(s.hs))
        }
    }
}

@Composable
internal fun LinhaMapa(s: StatMapa, info: MapaInfo?, aoTocar: () -> Unit) {
    Surface(color = Cartao, shape = RoundedCornerShape(8.dp), modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).clickable(onClick = aoTocar)) {
        Box(Modifier.fillMaxWidth()) {
            // Faixa do mapa ao fundo, escurecida para o texto ler bem.
            info?.faixa?.let {
                AsyncImage(model = it, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.matchParentSize())
                Box(
                    Modifier.matchParentSize().background(
                        Brush.horizontalGradient(0f to Cartao.copy(alpha = 0.92f), 0.6f to Cartao.copy(alpha = 0.7f), 1f to Cartao.copy(alpha = 0.92f)),
                    ),
                )
            }
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        nomeMapa(s.mapa, info),
                        color = Texto,
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(partidasTexto(s.partidas), color = TextoFraco, fontSize = 12.sp)
                }
                NumeroPequeno("Vitórias", textoPct(s.vitorias))
            }
        }
    }
}

@Composable
internal fun NumeroPequeno(rotulo: String, valor: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(valor, color = Texto, fontWeight = FontWeight.Bold, fontSize = 14.sp, maxLines = 1)
        Text(rotulo, color = TextoFraco, fontSize = 11.sp, maxLines = 1)
    }
}

@Composable
private fun LinhaArma(s: StatArma, info: ArmaCatalogo?) {
    Surface(color = Cartao, shape = RoundedCornerShape(8.dp), modifier = Modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(Modifier.width(64.dp).height(32.dp), contentAlignment = Alignment.Center) {
                info?.imagem?.let {
                    AsyncImage(model = it, contentDescription = null, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize())
                }
            }
            Column(Modifier.weight(1f)) {
                Text(
                    info?.nome?.takeIf { it.isNotBlank() } ?: "Arma",
                    color = Texto,
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(if (s.rounds == 1) "1 round" else "${s.rounds} rounds", color = TextoFraco, fontSize = 12.sp)
            }
            NumeroPequeno("Abates", s.abates.toString())
            NumeroPequeno("Vitórias", textoPct(s.vitorias))
        }
    }
}

@Composable
private fun LinhaClasse(s: StatClasse) {
    Surface(color = Cartao, shape = RoundedCornerShape(8.dp), modifier = Modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Column(Modifier.weight(1f)) {
                Text(s.classe, color = Texto, fontWeight = FontWeight.Bold, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(partidasTexto(s.partidas), color = TextoFraco, fontSize = 12.sp)
            }
            NumeroPequeno("Vitórias", textoPct(s.vitorias))
            NumeroPequeno("K/D", textoKd(s.kd))
            NumeroPequeno("ADR", textoNumero(s.adr))
            NumeroPequeno("HS", textoPct(s.hs))
        }
    }
}

@Composable
private fun LinhaCompanheiro(s: StatCompanheiro, card: String?) {
    Surface(color = Cartao, shape = RoundedCornerShape(8.dp), modifier = Modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            ArteCard(card, 40.dp)
            Column(Modifier.weight(1f)) {
                Text(nomeMembro(s.membro), color = Texto, fontWeight = FontWeight.Bold, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(partidasTexto(s.partidas) + " juntos", color = TextoFraco, fontSize = 12.sp)
            }
            NumeroPequeno("Vitórias", textoPct(s.vitorias))
            NumeroPequeno("Seu K/D", textoKd(s.kd))
        }
    }
}
