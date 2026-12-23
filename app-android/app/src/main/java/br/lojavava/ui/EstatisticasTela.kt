package br.lojavava.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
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
import br.lojavava.loja.ORDEM_CATEGORIAS
import br.lojavava.perfil.AgenteInfo
import br.lojavava.perfil.DIAS_ESTATISTICAS
import br.lojavava.perfil.EstadoEstatisticas
import br.lojavava.perfil.MapaInfo
import br.lojavava.perfil.Partida
import br.lojavava.perfil.PartidaStat
import br.lojavava.perfil.StatAgenteCompleto
import br.lojavava.perfil.StatArma
import br.lojavava.perfil.StatClasse
import br.lojavava.perfil.StatCompanheiro
import br.lojavava.perfil.StatMapa
import br.lojavava.perfil.comCompanheiros
import br.lojavava.perfil.filtrarPorModo
import br.lojavava.perfil.hsPorPartida
import br.lojavava.perfil.juntarPartidas
import br.lojavava.perfil.partidasNoMapa
import br.lojavava.perfil.porAgenteCompleto
import br.lojavava.perfil.porArma
import br.lojavava.perfil.porClasse
import br.lojavava.perfil.porMapa
import br.lojavava.perfil.precisao
import br.lojavava.perfil.textoHoras
import br.lojavava.perfil.textoMaisMenos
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
 * Conteúdo das abas de desempenho do Perfil (Precisão, Agentes, Mapas, Armas e Aliados), das partidas
 * [doAto] escolhido ou, sem um (null), dos últimos 30 dias no [modo] do filtro, juntando [partidasApp] (as que o Perfil já carregou) com as que o bot
 * guardou no servidor ([estado]). Enquanto o servidor responde, mostra só as do app.
 * Tocar num agente abre [AgenteTela]; num mapa, [MapaPartidasTela]; numa partida, o placar
 * ([abrirPartida] busca o detalhe). Enquanto uma dessas subtelas está aberta, [aoSubtela] recebe true
 * (o Perfil esconde o topo e as abas). Voltar mantém a rolagem de cada tela.
 */
@Composable
fun EstatisticasTela(
    estado: EstadoEstatisticas,
    partidasApp: List<Partida>,
    fontePerfil: FonteCatalogoPerfil,
    aba: AbaPerfil,
    modo: String?,
    doAto: List<PartidaStat>?,
    aoSubtela: (Boolean) -> Unit,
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
    val todas = remember(servidor, partidasApp) { juntarPartidas(servidor, partidasApp, System.currentTimeMillis()) }
    val partidas = remember(todas, modo, doAto) { doAto ?: filtrarPorModo(todas, modo) }
    val agentes = remember(partidas) { porAgenteCompleto(partidas) }
    val mapas = remember(partidas) { porMapa(partidas) }
    val armas = remember(partidas) { porArma(partidas) }
    val classes = remember(partidas, cat.agentes) { porClasse(partidas, cat.agentes) }
    val galera = remember(partidas, membros) { comCompanheiros(partidas, membros) }

    var agenteAberto by rememberSaveable { mutableStateOf<String?>(null) }
    var mapaAberto by rememberSaveable { mutableStateOf<String?>(null) }
    var partidaAberta by rememberSaveable { mutableStateOf<String?>(null) }
    var maestriaAberta by rememberSaveable { mutableStateOf(false) }
    // Ficam aqui (sempre na composição): voltar de uma subtela devolve a rolagem igual.
    val listaAgente = rememberSaveable(agenteAberto, saver = LazyListState.Saver) { LazyListState() }
    val listaMapa = rememberSaveable(agenteAberto, mapaAberto, saver = LazyListState.Saver) { LazyListState() }

    val agente = agenteAberto?.let { id -> agentes.firstOrNull { it.agente == id } }
    val emSubtela = partidaAberta != null || mapaAberto != null || agente != null
    SideEffect { aoSubtela(emSubtela) }
    DisposableEffect(Unit) { onDispose { aoSubtela(false) } }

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
        val agenteDoMapa = agenteAberto
        MapaPartidasTela(
            partidas = remember(partidas, mapa, agenteDoMapa) { partidasNoMapa(partidas, mapa, agenteDoMapa) },
            mapaId = mapa,
            mapa = cat.mapas[mapa],
            agentes = cat.agentes,
            agente = agenteDoMapa?.let { nomeAgente(cat.agentes[it]) },
            estadoLista = listaMapa,
            aoAbrirPartida = { partidaAberta = it },
            aoVoltar = { mapaAberto = null },
        )
        return
    }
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

    val carregando = estado is EstadoEstatisticas.Carregando
    val periodo = if (doAto != null) "neste ato" else "nos últimos $DIAS_ESTATISTICAS dias"
    when (aba) {
        AbaPerfil.Precisao -> AbaPrecisao(partidas, carregando)
        AbaPerfil.Agentes -> AbaAgentes(agentes, classes, cat.agentes, carregando, periodo) { agenteAberto = it }
        AbaPerfil.Mapas -> AbaMapas(mapas, cat.mapas, carregando, periodo) {
            agenteAberto = null
            mapaAberto = it
        }
        AbaPerfil.Armas -> AbaArmas(armas, cat.armas, carregando, periodo)
        AbaPerfil.Aliados -> AbaAliados(galera, cat.cards, carregando, periodo)
        else -> Unit
    }
}

private val ESPACO_LISTA = Arrangement.spacedBy(8.dp)
private val RECUO_LISTA = PaddingValues(start = 16.dp, end = 16.dp, bottom = 16.dp)

@Composable
private fun Carregandinho(carregando: Boolean) {
    if (carregando) {
        Box(Modifier.fillMaxWidth().padding(4.dp), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
        }
    }
}

@Composable
private fun AbaPrecisao(partidas: List<PartidaStat>, carregando: Boolean) {
    val p = remember(partidas) { precisao(partidas) }
    val hs = remember(partidas) { hsPorPartida(partidas) }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = RECUO_LISTA, verticalArrangement = ESPACO_LISTA) {
        item(key = "carregando") { Carregandinho(carregando) }
        item(key = "titulo-precisao") { TituloEstat("Onde você acerta") }
        item(key = "precisao") {
            if (p.total == 0) {
                VazioEstat("Sem tiros lidos ainda. As partidas que o Perfil carrega entram aqui")
            } else {
                CartaoPrecisao(p)
            }
        }
        item(key = "titulo-hs") { TituloEstat("HS% por partida") }
        item(key = "hs") {
            if (hs.size < 2) VazioEstat("Precisa de pelo menos 2 partidas com tiros") else GraficoHs(hs)
        }
    }
}

@Composable
private fun CartaoPrecisao(p: br.lojavava.perfil.Precisao) {
    val cabeca = Destaque
    val corpo = TextoFraco
    val perna = Perigo
    Surface(color = Cartao, shape = FormaCartao, modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Canvas(Modifier.size(width = 48.dp, height = 88.dp)) {
                val w = size.width
                val h = size.height
                drawCircle(cabeca, radius = w * 0.2f, center = Offset(w / 2, w * 0.2f))
                drawRoundRect(corpo, Offset(w * 0.12f, w * 0.46f), Size(w * 0.76f, h * 0.38f), CornerRadius(w * 0.16f))
                drawRoundRect(perna, Offset(w * 0.22f, h * 0.66f), Size(w * 0.24f, h * 0.34f), CornerRadius(w * 0.1f))
                drawRoundRect(perna, Offset(w * 0.54f, h * 0.66f), Size(w * 0.24f, h * 0.34f), CornerRadius(w * 0.1f))
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                LinhaZona("Cabeça", p.cabeca, p.pct(p.cabeca), cabeca)
                LinhaZona("Corpo", p.corpo, p.pct(p.corpo), corpo)
                LinhaZona("Pernas", p.perna, p.pct(p.perna), perna)
            }
        }
    }
}

@Composable
private fun LinhaZona(nome: String, tiros: Int, pct: Double?, cor: Color) {
    Column {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
            Text(nome, color = TextoFraco, fontSize = 13.sp, modifier = Modifier.weight(1f))
            Text(
                pct?.let { String.format(java.util.Locale.US, "%.1f%%", it).replace('.', ',') } ?: "—",
                color = Texto,
                fontWeight = FontWeight.Bold,
                fontSize = 16.sp,
            )
            Text("  $tiros tiros", color = TextoFraco, fontSize = 12.sp)
        }
        BarraInclinada(((pct ?: 0.0) / 100.0).toFloat().coerceIn(0f, 1f), cor, Modifier.padding(top = 4.dp), 6.dp)
    }
}

@Composable
private fun GraficoHs(valores: List<Int>) {
    val linha = Destaque
    val medio = valores.average()
    Surface(color = Cartao, shape = FormaCartao, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(Modifier.fillMaxWidth()) {
                Text("média ${medio.toInt()}%", color = Texto, fontSize = 12.sp, modifier = Modifier.weight(1f))
                Text("melhor ${valores.max()}% · pior ${valores.min()}%", color = TextoFraco, fontSize = 12.sp)
            }
            Canvas(Modifier.fillMaxWidth().height(72.dp)) {
                val maxV = maxOf(valores.max(), 1).toFloat()
                val minV = minOf(valores.min(), maxV.toInt()).toFloat()
                val faixa = (maxV - minV).coerceAtLeast(1f)
                fun ponto(i: Int) = Offset(
                    size.width * i / (valores.size - 1).coerceAtLeast(1),
                    size.height - size.height * 0.9f * ((valores[i] - minV) / faixa) - size.height * 0.05f,
                )
                val caminho = Path().apply {
                    moveTo(ponto(0).x, ponto(0).y)
                    for (i in 1 until valores.size) lineTo(ponto(i).x, ponto(i).y)
                }
                val area = Path().apply {
                    addPath(caminho)
                    lineTo(size.width, size.height)
                    lineTo(0f, size.height)
                    close()
                }
                drawPath(area, linha.copy(alpha = 0.15f))
                drawPath(caminho, linha, style = Stroke(width = 3f))
            }
            Row(Modifier.fillMaxWidth()) {
                Text("há ${valores.size} partidas", color = TextoFraco, fontSize = 11.sp, modifier = Modifier.weight(1f))
                Text("última", color = TextoFraco, fontSize = 11.sp)
            }
        }
    }
}

private val ORDENS_AGENTE = listOf(0 to "Partidas", 1 to "Tempo", 2 to "V%", 3 to "K/D", 4 to "HS")

@Composable
private fun AbaAgentes(
    agentes: List<StatAgenteCompleto>,
    classes: List<StatClasse>,
    catalogo: Map<String, AgenteInfo>,
    carregando: Boolean,
    periodo: String,
    aoAbrirAgente: (String) -> Unit,
) {
    var verClasses by rememberSaveable { mutableStateOf(false) }
    var ordem by rememberSaveable { mutableIntStateOf(0) }
    val ordenados = remember(agentes, ordem) {
        when (ordem) {
            1 -> agentes.sortedByDescending { it.horas ?: -1.0 }
            2 -> agentes.sortedByDescending { it.vitorias ?: -1 }
            3 -> agentes.sortedByDescending { it.kd }
            4 -> agentes.sortedByDescending { it.hs ?: -1 }
            else -> agentes
        }
    }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = RECUO_LISTA, verticalArrangement = ESPACO_LISTA) {
        item(key = "carregando") { Carregandinho(carregando) }
        item(key = "alternar") {
            ChipsLinha(listOf(false to "Agentes", true to "Classes"), verClasses) { verClasses = it }
        }
        if (verClasses) {
            if (classes.isEmpty()) {
                item(key = "classes-vazio") { VazioEstat("Nenhuma partida $periodo") }
            } else {
                items(classes, key = { "classe-${it.classe}" }) { c ->
                    CartaoDesempenho(
                        ordem = classes.indexOf(c),
                        titulo = c.classe,
                        subtitulo = "${c.vitoriasN}V – ${c.derrotasN}D · ${partidasTexto(c.partidas)}",
                        pct = c.vitorias,
                        celulas = listOf(
                            Celula(textoKd(c.kda), "KDA"),
                            Celula("${c.abates}", "abates"),
                            Celula("${c.mortes}", "mortes"),
                            Celula("${c.assistencias}", "assist."),
                        ),
                    )
                }
            }
        } else {
            item(key = "ordem") { ChipsLinha(ORDENS_AGENTE, ordem) { ordem = it } }
            if (ordenados.isEmpty()) {
                item(key = "agentes-vazio") { VazioEstat("Nenhuma partida $periodo") }
            } else {
                items(ordenados, key = { "agente-${it.agente}" }) { s ->
                    val info = catalogo[s.agente]
                    CartaoDesempenho(
                        ordem = ordenados.indexOf(s),
                        titulo = nomeAgente(info),
                        subtitulo = listOfNotNull(info?.classe, s.horas?.let { textoHoras(it) }, partidasTexto(s.partidas)).joinToString(" · "),
                        pct = s.vitorias,
                        celulas = listOf(
                            Celula(textoKd(s.kd), "K/D"),
                            Celula(textoNumero(s.adr), "ADR"),
                            Celula(textoNumero(s.acs), "ACS"),
                            Celula(
                                textoMaisMenos(s.maisMenosPorRound),
                                "+/−",
                                s.maisMenosPorRound?.let { if (it > 0) Destaque else if (it < 0) Perigo else null },
                            ),
                            Celula(textoPct(s.hs), "HS"),
                        ),
                        aoTocar = { aoAbrirAgente(s.agente) },
                        icone = {
                            Box(Modifier.size(40.dp).clip(FormaHexagono).background(CartaoAlto)) {
                                info?.icone?.let {
                                    AsyncImage(model = it, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                                }
                            }
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun AbaMapas(mapas: List<StatMapa>, catalogo: Map<String, MapaInfo>, carregando: Boolean, periodo: String, aoAbrir: (String) -> Unit) {
    LazyColumn(Modifier.fillMaxSize(), contentPadding = RECUO_LISTA, verticalArrangement = ESPACO_LISTA) {
        item(key = "carregando") { Carregandinho(carregando) }
        if (mapas.isEmpty()) {
            item(key = "mapas-vazio") { VazioEstat("Nenhuma partida $periodo") }
        } else {
            items(mapas, key = { "mapa-${it.mapa}" }) { m -> LinhaMapa(m, catalogo[m.mapa]) { aoAbrir(m.mapa) } }
        }
    }
}

@Composable
private fun AbaArmas(armas: List<StatArma>, catalogo: Map<String, ArmaCatalogo>, carregando: Boolean, periodo: String) {
    var categoria by rememberSaveable { mutableStateOf<String?>(null) }
    val categorias = remember(armas, catalogo) {
        val presentes = armas.mapNotNull { catalogo[it.arma]?.categoria }.toSet()
        ORDEM_CATEGORIAS.filter { it in presentes }
    }
    val lista = remember(armas, categoria, catalogo) {
        armas.filter { categoria == null || catalogo[it.arma]?.categoria == categoria }
    }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = RECUO_LISTA, verticalArrangement = ESPACO_LISTA) {
        item(key = "carregando") { Carregandinho(carregando) }
        if (armas.isEmpty()) {
            item(key = "armas-vazio") { VazioEstat("Sem dados de armas $periodo") }
        } else {
            item(key = "podio") {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    val podio = armas.filter { catalogo[it.arma] != null }.take(3)
                    podio.forEachIndexed { i, a -> PodioArma(i + 1, a, catalogo[a.arma], Modifier.weight(1f)) }
                    repeat(3 - podio.size) { Box(Modifier.weight(1f)) }
                }
            }
            if (categorias.size > 1) {
                item(key = "categorias") {
                    ChipsLinha(listOf<Pair<String?, String>>(null to "Todas") + categorias.map { it to it }, categoria) { categoria = it }
                }
            }
            item(key = "nota-armas") { Text("HS e ADR por arma a Riot não informa", color = TextoFraco, fontSize = 12.sp) }
            items(lista, key = { "arma-${it.arma}" }) { a ->
                val info = catalogo[a.arma]
                CartaoDesempenho(
                    ordem = lista.indexOf(a),
                    titulo = info?.nome?.takeIf { it.isNotBlank() } ?: "Arma especial",
                    subtitulo = info?.categoria ?: "",
                    pct = a.vitorias,
                    rotuloPct = "rounds ganhos",
                    celulas = listOf(
                        Celula("${a.abates}", "abates"),
                        Celula("${a.rounds}", "rounds"),
                        Celula(
                            if (a.rounds == 0) "—" else String.format(java.util.Locale.US, "%.1f", a.abates.toDouble() / a.rounds).replace('.', ','),
                            "abates/round",
                        ),
                    ),
                    icone = {
                        Box(Modifier.width(56.dp).height(28.dp), contentAlignment = Alignment.Center) {
                            info?.imagem?.let {
                                AsyncImage(model = it, contentDescription = null, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize())
                            }
                        }
                    },
                )
            }
        }
    }
}

@Composable
private fun PodioArma(posicao: Int, a: StatArma, info: ArmaCatalogo?, modifier: Modifier) {
    val medalha = when (posicao) {
        1 -> Color(0xFFE6B84A)
        2 -> Color(0xFFB9C1EE)
        else -> Color(0xFFD9955F)
    }
    Surface(color = Cartao, shape = FormaCartao, modifier = modifier) {
        Box(Modifier.fillMaxWidth().padding(8.dp)) {
            Text(
                "#$posicao",
                color = Color(0xFF0B1015),
                fontWeight = FontWeight.Bold,
                fontSize = 10.sp,
                modifier = Modifier.align(Alignment.TopEnd).clip(RoundedCornerShape(6.dp)).background(medalha).padding(horizontal = 5.dp, vertical = 1.dp),
            )
            Column(Modifier.fillMaxWidth().padding(top = 18.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.fillMaxWidth().height(28.dp), contentAlignment = Alignment.Center) {
                    info?.imagem?.let {
                        AsyncImage(model = it, contentDescription = null, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize())
                    }
                }
                Text(
                    info?.nome?.takeIf { it.isNotBlank() } ?: "Arma especial",
                    color = Texto,
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 6.dp),
                )
                Text("${a.abates} abates", color = TextoFraco, fontSize = 11.sp)
            }
        }
    }
}

@Composable
private fun AbaAliados(galera: List<StatCompanheiro>, cards: Map<String, String>, carregando: Boolean, periodo: String) {
    LazyColumn(Modifier.fillMaxSize(), contentPadding = RECUO_LISTA, verticalArrangement = ESPACO_LISTA) {
        item(key = "carregando") { Carregandinho(carregando) }
        item(key = "titulo-aliados") { TituloEstat("Com quem você joga na Galera") }
        if (galera.isEmpty()) {
            item(key = "aliados-vazio") { VazioEstat("Nenhuma partida com a galera $periodo") }
        } else {
            items(galera, key = { "galera-${it.membro.id}" }) { s ->
                CartaoDesempenho(
                    ordem = galera.indexOf(s),
                    titulo = nomeMembro(s.membro),
                    subtitulo = partidasTexto(s.partidas) + " juntos",
                    pct = s.vitorias,
                    celulas = listOf(
                        Celula(textoKd(s.kd), "seu K/D"),
                        Celula("${s.vitoriasN}V–${s.derrotasN}D", "juntos"),
                    ),
                    icone = { ArteCard(s.membro.card?.let { c -> cards[c] }, 40.dp) },
                )
            }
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
internal fun LinhaMapa(s: StatMapa, info: MapaInfo?, aoTocar: () -> Unit) {
    Surface(color = Cartao, shape = FormaCartaoPequeno, modifier = Modifier.fillMaxWidth().clip(FormaCartaoPequeno).clickable(onClick = aoTocar)) {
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
