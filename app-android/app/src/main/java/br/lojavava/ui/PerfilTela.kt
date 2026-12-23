package br.lojavava.ui

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Insights
import androidx.compose.material.icons.outlined.DateRange
import androidx.compose.material.icons.outlined.MilitaryTech
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.material3.Icon
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import br.lojavava.loja.Carteira
import br.lojavava.perfil.Elo
import br.lojavava.perfil.EstadoElo
import br.lojavava.perfil.EstadoPartidas
import br.lojavava.perfil.EstadoPerfil
import br.lojavava.perfil.Partida
import br.lojavava.perfil.Tier
import br.lojavava.perfil.MODO_OUTROS
import br.lojavava.perfil.MODO_PERSONALIZADAS
import br.lojavava.perfil.hsMedio
import br.lojavava.perfil.noModo
import br.lojavava.perfil.PartidaStat
import br.lojavava.perfil.atividadePorDia
import br.lojavava.perfil.atosRecentes
import br.lojavava.perfil.filtrarPorModo
import br.lojavava.perfil.formaRecente
import br.lojavava.perfil.resumoDesde
import br.lojavava.perfil.serieRr
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import br.lojavava.loja.Ato
import br.lojavava.perfil.AgenteInfo
import br.lojavava.perfil.EstadoAto
import br.lojavava.perfil.MapaInfo
import br.lojavava.perfil.mesclarPartidas
import br.lojavava.perfil.porAto
import androidx.compose.runtime.remember
import br.lojavava.perfil.textoRr
import coil.compose.AsyncImage

/**
 * Aba "Perfil", em abas que rolam para o lado (Resumo, Partidas, Precisão, Agentes, Mapas, Armas, Aliados)
 * e um filtro de modo que vale para todas. O Resumo traz saldo, elo, a semana, as últimas 15 partidas, o
 * calendário de atividade e os atalhos (Temporada, Maestria, Histórico da loja); Partidas, as últimas 10
 * (aparecem uma a uma), cada uma com HS% e, nas competitivas, o RR. As outras abas vêm de [estatisticas].
 * Cada parte carrega e falha sozinha. [carteiraDaLoja] tem prioridade sobre a lida aqui.
 * Tocar numa partida abre o placar ([PartidaTela]); voltar mantém a rolagem.
 */
@Composable
fun PerfilTela(
    estado: EstadoPerfil,
    carteiraDaLoja: Carteira?,
    aoReconectar: () -> Unit,
    aoAtualizar: () -> Unit,
    /** Nome do topo (nick do jogo ou do convite) e arte do card equipado (null → sem quadrado). */
    nome: String = "",
    cardUrl: String? = null,
    /** Seu nick do jogo, para a sua linha no placar (a Riot não manda os nicks). */
    meuNick: String? = null,
    nicksBot: Map<String, String> = emptyMap(),
    historico: (@Composable (aoVoltar: () -> Unit) -> Unit)? = null,
    /**
     * Conteúdo das abas de desempenho (Precisão, Agentes, Mapas, Armas, Aliados): recebe a aba, o modo
     * do filtro, as partidas do ato escolhido (null = últimos 30 dias) e um aviso de "abri uma subtela" (o Perfil esconde o topo e as abas enquanto ela está aberta).
     */
    estatisticas: (@Composable (aba: AbaPerfil, modo: String?, doAto: List<PartidaStat>?, aoSubtela: (Boolean) -> Unit) -> Unit)? = null,
    temporada: (@Composable (aoVoltar: () -> Unit) -> Unit)? = null,
    maestria: (@Composable (aoVoltar: () -> Unit) -> Unit)? = null,
    /** "≈ 23.450 VP · ≈ R$ 876,10 (estimativa)"; null (coleção não carregou) esconde o cartão. */
    gasto: String? = null,
    /** Suas partidas (servidor + app, sem corte de dias), para a semana, a forma e o calendário. */
    partidasStat: List<PartidaStat> = emptyList(),
    /** Chamado quando um modo (fila da Riot) é escolhido no filtro: busca as últimas partidas dele. */
    aoEscolherModo: (String) -> Unit = {},
    /** Todas as partidas de um ato: estado da leitura, o pedido ([carregarAto]) e os nomes. */
    ato: EstadoAto = EstadoAto(),
    carregarAto: (uuid: String?, conhecidos: Set<String>) -> Unit = { _, _ -> },
    atos: Map<String, Ato> = emptyMap(),
    mapas: Map<String, MapaInfo> = emptyMap(),
    agentes: Map<String, AgenteInfo> = emptyMap(),
    /** Busca o placar de uma partida da lista por ato (o Perfil só tem o detalhe das mais recentes). */
    abrirPartida: suspend (id: String, rr: Int?) -> Partida? = { _, _ -> null },
) {
    var partidaAberta by rememberSaveable { mutableStateOf<String?>(null) }
    var partidaStatAberta by rememberSaveable { mutableStateOf<String?>(null) }
    var historicoAberto by rememberSaveable { mutableStateOf(false) }
    var temporadaAberta by rememberSaveable { mutableStateOf(false) }
    var maestriaAberta by rememberSaveable { mutableStateOf(false) }
    var modo by rememberSaveable { mutableStateOf<String?>(null) }
    var abaIdx by rememberSaveable { mutableStateOf(0) }
    val aba = AbaPerfil.entries[abaIdx.coerceIn(0, AbaPerfil.entries.size - 1)]
    // Com o filtro num modo e a lista inicial pronta, pede as últimas partidas daquele modo (não refaz se já veio).
    val partidasProntas = estado.partidas is EstadoPartidas.Prontas
    LaunchedEffect(modo, partidasProntas) {
        if (modo != null && modo != MODO_OUTROS && partidasProntas) aoEscolherModo(modo!!)
    }
    var subtela by remember { mutableStateOf(false) }
    // Ficam aqui (sempre na composição, salvas): a rolagem volta igual do placar.
    val listaResumo = rememberLazyListState()
    val listaPartidas = rememberLazyListState()
    val aberta = partidaAberta?.let { id -> (estado.partidas as? EstadoPartidas.Prontas)?.detalhes?.get(id) }
    if (aberta != null) {
        BackHandler { partidaAberta = null }
        Box(Modifier.fillMaxSize().entradaLateral("partida")) { PartidaTela(aberta, aoVoltar = { partidaAberta = null }, meuNick = meuNick, nicksBot = nicksBot) }
        return
    }
    val idStat = partidaStatAberta
    if (idStat != null) {
        BackHandler { partidaStatAberta = null }
        val rr = partidasStat.firstOrNull { it.id == idStat }?.rr
        Box(Modifier.fillMaxSize().entradaLateral("partida-stat")) { CarregarPartida(idStat, rr, abrirPartida, meuNick, nicksBot) { partidaStatAberta = null } }
        return
    }
    if (temporada != null && temporadaAberta) {
        BackHandler { temporadaAberta = false }
        Box(Modifier.fillMaxSize().entradaLateral("temporada")) { temporada { temporadaAberta = false } }
        return
    }
    if (maestria != null && maestriaAberta) {
        BackHandler { maestriaAberta = false }
        Box(Modifier.fillMaxSize().entradaLateral("maestria")) { maestria { maestriaAberta = false } }
        return
    }
    if (historico != null && historicoAberto) {
        BackHandler { historicoAberto = false }
        Box(Modifier.fillMaxSize().entradaLateral("historico")) { historico { historicoAberto = false } }
        return
    }
    // Tudo o que se sabe (servidor + app + o que o ato baixou da Riot), no modo do filtro.
    val filtradas = remember(partidasStat, ato.partidas, modo) { filtrarPorModo(mesclarPartidas(partidasStat, ato.partidas), modo) }
    // Período das abas (menos o Resumo, que tem o dele): null = recentes; um uuid = o ato inteiro, baixado da Riot.
    var atoEscolhido by rememberSaveable { mutableStateOf<String?>(null) }
    LaunchedEffect(atoEscolhido, partidasStat.size) { atoEscolhido?.let { carregarAto(it, partidasStat.map { p -> p.id }.toSet()) } }
    val doAto = remember(filtradas, atoEscolhido) { atoEscolhido?.let { a -> filtradas.filter { it.temporada == a } } }
    val opcoesAto = remember(atos, partidasStat) {
        atosRecentes(atos, System.currentTimeMillis()).ifEmpty { porAto(partidasStat).map { it.temporada to nomeAto(it.temporada, atos) } }
    }
    val agoraMs = System.currentTimeMillis()
    val atoAtual = remember(atos) { atos.entries.firstOrNull { (_, a) -> a.inicio != null && a.fim != null && agoraMs >= a.inicio && agoraMs < a.fim }?.toPair() }
    Column(Modifier.fillMaxSize().background(Fundo)) {
        if (!subtela) {
            Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp)) {
                TopoJogador(nick = nome, cardUrl = cardUrl, subtitulo = "Perfil", tamanhoCard = 64.dp) {
                    TextButton(onClick = aoAtualizar) { Text("Atualizar", color = Destaque) }
                }
            }
            BarraAbasPerfil(aba) { abaIdx = it.ordinal }
            Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (aba != AbaPerfil.Resumo && opcoesAto.isNotEmpty()) {
                    val recentes = if (aba == AbaPerfil.Partidas) "Recentes" else "30 dias"
                    ChipsLinha(listOf<Pair<String?, String>>(null to recentes) + opcoesAto, atoEscolhido) { atoEscolhido = it }
                }
                ChipsLinha(MODOS_FILTRO, modo) { modo = it }
                if (aba != AbaPerfil.Resumo && atoEscolhido != null) ProgressoAto(ato)
            }
        }
        Box(Modifier.weight(1f).fillMaxWidth()) {
            // Troca de aba: a nova entra deslizando de lado (para a direita se for mais adiante) e a antiga some.
            AnimatedContent(
                targetState = aba,
                transitionSpec = {
                    if (!efeitosLigados) {
                        EnterTransition.None togetherWith ExitTransition.None
                    } else {
                        val dir = if (targetState.ordinal > initialState.ordinal) 1 else -1
                        (fadeIn(tween(240)) + slideInHorizontally(tween(260)) { dir * it / 8 }) togetherWith
                            (fadeOut(tween(120)) + slideOutHorizontally(tween(200)) { -dir * it / 10 })
                    }
                },
                label = "abas",
            ) { aba ->
            when {
                aba == AbaPerfil.Resumo -> ResumoPerfil(
                    estado, carteiraDaLoja, aoReconectar, gasto, filtradas, listaResumo,
                    atoAtual = atoAtual, ato = ato, carregarAto = carregarAto, conhecidos = partidasStat.map { it.id }.toSet(),
                    aoTemporada = temporada?.let { { temporadaAberta = true } },
                    aoMaestria = maestria?.let { { maestriaAberta = true } },
                    aoHistorico = historico?.let { { historicoAberto = true } },
                )
                aba == AbaPerfil.Partidas -> PartidasPerfil(
                    estado, aoReconectar, modo, listaPartidas, { partidaAberta = it },
                    atoEscolhido != null, doAto ?: filtradas, ato.carregando, mapas, agentes, { partidaStatAberta = it },
                )
                estatisticas != null -> estatisticas(aba, modo, doAto) { subtela = it }
                else -> Aviso("Indisponível agora")
            }
            }
        }
    }
}

@Composable
private fun ResumoPerfil(
    estado: EstadoPerfil,
    carteiraDaLoja: Carteira?,
    aoReconectar: () -> Unit,
    gasto: String?,
    partidas: List<PartidaStat>,
    lista: androidx.compose.foundation.lazy.LazyListState,
    aoTemporada: (() -> Unit)?,
    aoMaestria: (() -> Unit)?,
    aoHistorico: (() -> Unit)?,
    atoAtual: Pair<String, Ato>?,
    ato: EstadoAto,
    carregarAto: (String?, Set<String>) -> Unit,
    conhecidos: Set<String>,
) {
    val agora = System.currentTimeMillis()
    // false = últimos 7 dias; true = o ato atual inteiro (baixa da Riot o que o servidor ainda não tem).
    var doAto by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(doAto, atoAtual?.first, conhecidos.size) { if (doAto && atoAtual != null) carregarAto(atoAtual.first, conhecidos) }
    val inicioAto = atoAtual?.second?.inicio
    val periodo = remember(partidas, doAto, inicioAto) { resumoDesde(partidas, if (doAto && inicioAto != null) inicioAto else agora - 7L * 24 * 60 * 60 * 1000) }
    val forma = remember(partidas) { formaRecente(partidas) }
    val atividade = remember(partidas) { atividadePorDia(partidas) }
    val serie = remember(partidas) { serieRr(partidas) }
    LazyColumn(
        Modifier.fillMaxSize(),
        state = lista,
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item(key = "saldo") {
            CartaoSaldo(carteiraDaLoja ?: estado.carteira, carteiraDaLoja == null && estado.carteiraFalhou)
        }
        if (gasto != null) {
            item(key = "gasto") {
                Surface(color = Cartao, shape = FormaCartaoPequeno, modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp)) {
                        Text("Quanto já gastei", color = Texto, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                        Text(gasto, color = TextoFraco, fontSize = 13.sp)
                    }
                }
            }
        }
        item(key = "elo") { CartaoElo(estado.elo, estado.tiers, aoReconectar) }
        item(key = "titulo-semana") { Subtitulo(if (doAto && atoAtual != null) atoAtual.second.nome else "Resumo") }
        if (atoAtual != null) {
            item(key = "periodo") { ChipsLinha(listOf(false to "Esta semana", true to atoAtual.second.nome), doAto) { doAto = it } }
        }
        if (doAto && atoAtual != null && (ato.carregando || ato.aviso != null)) {
            item(key = "progresso-ato") { ProgressoAto(ato) }
        }
        item(key = "semana") { if (doAto) CartaoPeriodo(periodo) else CartaoSemana(periodo.base) }
        if (forma.isNotEmpty()) {
            item(key = "titulo-forma") { Subtitulo("Últimas ${forma.size} partidas") }
            item(key = "forma") { FormaRecente(forma) }
        }
        if (serie.size >= 2) {
            item(key = "titulo-rr") { Subtitulo("Gráfico de RR") }
            item(key = "grafico-rr") { GraficoRr(serie) }
        }
        item(key = "titulo-atividade") { Subtitulo("Atividade") }
        item(key = "atividade") { CalendarioAtividade(atividade) }
        if (aoTemporada != null) {
            item(key = "temporada") {
                CartaoAtalho(Icons.Outlined.DateRange, "Temporada", "Seu desempenho ato por ato", aoTemporada)
            }
        }
        if (aoMaestria != null) {
            item(key = "maestria") {
                CartaoAtalho(Icons.Outlined.MilitaryTech, "Maestria", "Nível de cada agente e o que falta liberar", aoMaestria)
            }
        }
        if (aoHistorico != null) {
            item(key = "historico") {
                CartaoAtalho(Icons.Outlined.History, "Histórico da loja", "Suas lojas dos últimos dias, guardadas pelo bot", aoHistorico)
            }
        }
    }
}

/** O que falta baixar do ato, ou o aviso de que não deu; nada quando está completo. */
@Composable
private fun ProgressoAto(ato: EstadoAto) {
    if (!ato.carregando && ato.aviso == null) return
    Text(
        ato.aviso ?: if (ato.total > 0) "Carregando partidas do ato… ${ato.feito}/${ato.total}" else "Carregando partidas do ato…",
        color = TextoFraco,
        fontSize = 12.sp,
    )
}

@Composable
private fun PartidasPerfil(
    estado: EstadoPerfil,
    aoReconectar: () -> Unit,
    modo: String?,
    lista: androidx.compose.foundation.lazy.LazyListState,
    aoAbrir: (String) -> Unit,
    /** true = [filtradas] são as do ato escolhido; false = "Recentes" (as últimas 10, ou todas do modo). */
    noAto: Boolean,
    /** Já no modo do filtro (e no ato, se houver um). */
    filtradas: List<PartidaStat>,
    carregandoAto: Boolean,
    mapas: Map<String, MapaInfo>,
    agentes: Map<String, AgenteInfo>,
    aoAbrirStat: (String) -> Unit,
) {
    // Ato ou modo escolhido: lista todo o histórico (servidor + o que o app já leu), sem esperar a Riot;
    // a Riot só acrescenta o que ainda não estava guardado.
    if (noAto || modo != null) {
        val doAto = remember(filtradas) { filtradas.sortedByDescending { it.inicio ?: 0L } }
        val faltaDaRiot = (estado.partidas as? EstadoPartidas.Prontas)?.let { p ->
            val ids = modo?.let { p.idsPorModo[it] }
            if (modo != null && modo != MODO_OUTROS && ids == null) 1 else ids?.count { it !in p.detalhes } ?: 0
        } ?: 0
        LazyColumn(
            Modifier.fillMaxSize(),
            state = lista,
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item(key = "titulo-ato") {
                Text(
                    "${partidasTexto(doAto.size)}" + (if (noAto) " neste ato" else "") + (if (modo != null) " neste modo" else ""),
                    color = TextoFraco,
                    fontSize = 13.sp,
                )
            }
            if (faltaDaRiot > 0 && !noAto) {
                item(key = "atualizando") { Text("Atualizando com a Riot…", color = TextoFraco, fontSize = 12.sp) }
            }
            if (doAto.isEmpty() && !carregandoAto && faltaDaRiot == 0) {
                item(key = "ato-vazio") { Aviso(if (noAto) "Nenhuma partida deste ato por aqui. A Riot só entrega as mais recentes." else "Nenhuma partida aqui") }
            }
            items(doAto, key = { "ato-${it.id}" }) { p ->
                val m = p.mapa?.let { mapas[it] }
                LinhaPartidaStat(p, nomeMapa(p.mapa.orEmpty(), m), m?.faixa, p.agente?.let { nomeAgente(agentes[it]) } ?: "—") {
                    aoAbrirStat(p.id)
                }
            }
        }
        return
    }
    LazyColumn(
        Modifier.fillMaxSize(),
        state = lista,
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item(key = "titulo-partidas") {
            val hs = (estado.partidas as? EstadoPartidas.Prontas)?.let { hsMedio(it.detalhes.values.toList()) }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
                Box(Modifier.weight(1f)) { Subtitulo("Últimas partidas") }
                if (hs != null) Text("HS médio $hs%", color = TextoFraco, fontSize = 13.sp)
            }
        }
        when (val p = estado.partidas) {
            EstadoPartidas.Carregando -> item(key = "partidas-carregando") { Carregando() }
            EstadoPartidas.Erro -> item(key = "partidas-erro") { Aviso("Partidas indisponíveis agora") }
            EstadoPartidas.LoginExpirou -> item(key = "partidas-login") { LoginExpirou(aoReconectar) }
            is EstadoPartidas.Prontas -> if (p.ids.isEmpty()) {
                item(key = "partidas-vazio") { Aviso("Nenhuma partida recente") }
            } else {
                // Com um modo da Riot escolhido e a lista dele já buscada, mostra ela inteira (até 20); antes
                // disso (ou em "Outros") filtra as 10 últimas.
                val doModo = if (modo != null && modo != MODO_OUTROS) p.idsPorModo[modo] else null
                val buscando = modo != null && modo != MODO_OUTROS && doModo == null
                val filtradas = doModo ?: p.ids.filter { id -> modo == null || p.detalhes[id]?.let { noModo(it.fila, modo) } == true }
                items(filtradas, key = { "partida-$it" }) { id ->
                    if (id in p.detalhes) {
                        LinhaPartida(p.detalhes[id]) { aoAbrir(id) }
                    } else {
                        LinhaPartidaCarregando()
                    }
                }
                val pendentes = when {
                    modo == null -> 0
                    doModo != null -> doModo.count { it !in p.detalhes }
                    else -> p.ids.count { it !in p.detalhes } + if (buscando) 1 else 0
                }
                avisoDoModo(filtradas.size, pendentes)?.let { aviso ->
                    item(key = "partidas-modo-aviso") {
                        if (pendentes > 0) {
                            Row(Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                                CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                                Text(aviso, color = TextoFraco, modifier = Modifier.padding(start = 8.dp))
                            }
                        } else {
                            Aviso(aviso)
                        }
                    }
                }
            }
        }
    }
}

/** Aviso sob a lista filtrada: carregando enquanto houver [pendentes]; vazio só quando nada carrega. */
internal fun avisoDoModo(filtradas: Int, pendentes: Int): String? = when {
    pendentes > 0 -> if (pendentes == 1) "Carregando 1 partida…" else "Carregando $pendentes partidas…"
    filtradas == 0 -> "Nenhuma partida desse modo"
    else -> null
}

internal val MODOS_FILTRO: List<Pair<String?, String>> = listOf(
    null to "Todos",
    "competitive" to "Competitivo",
    "unrated" to "Sem classificação",
    "swiftplay" to "Frenético",
    "spikerush" to "Disputa da Spike",
    "deathmatch" to "Mata-mata",
    "hurm" to "Mata-mata em equipe",
    MODO_PERSONALIZADAS to "Personalizadas",
    MODO_OUTROS to "Outros",
)

@Composable
private fun Subtitulo(texto: String) {
    Text(
        texto,
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.Bold,
        color = Texto,
        modifier = Modifier.padding(top = 8.dp),
    )
}

@Composable
private fun CartaoSaldo(c: Carteira?, falhou: Boolean) {
    Surface(color = Cartao, shape = FormaCartaoPequeno) {
        Box(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp)) {
            when {
                c != null -> Row(Modifier.fillMaxWidth()) {
                    Moeda("VP", milhar(c.vp), Modifier.weight(1f))
                    Moeda("Radianita", milhar(c.radianita), Modifier.weight(1f))
                    Moeda("Créditos do Reino", milhar(c.kc), Modifier.weight(1f))
                }
                falhou -> Text("Saldo indisponível", color = TextoFraco, fontSize = 13.sp)
                else -> Text("Carregando saldo…", color = TextoFraco, fontSize = 13.sp)
            }
        }
    }
}

@Composable
private fun Moeda(nome: String, valor: String, modifier: Modifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(valor, color = Texto, fontWeight = FontWeight.Bold, fontSize = 16.sp, maxLines = 1)
        Text(nome, color = TextoFraco, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun CartaoAtalho(icone: ImageVector, titulo: String, descricao: String, aoTocar: () -> Unit) {
    Surface(color = Cartao, shape = FormaCartaoPequeno, modifier = Modifier.entrada().fillMaxWidth().faixaDestaque()) {
        Row(
            Modifier.fillMaxWidth().clickable(onClick = aoTocar).padding(start = 16.dp, top = 12.dp, end = 12.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(icone, contentDescription = null, tint = Destaque)
            Column(Modifier.weight(1f)) {
                Text(titulo, color = Texto, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                Text(descricao, color = TextoFraco, fontSize = 12.sp)
            }
            Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, contentDescription = null, tint = TextoFraco)
        }
    }
}

@Composable
private fun CartaoElo(estado: EstadoElo, tiers: Map<Int, Tier>, aoReconectar: () -> Unit) {
    Surface(color = Cartao, shape = FormaCartaoPequeno) {
        Box(Modifier.fillMaxWidth().padding(12.dp)) {
            when (estado) {
                EstadoElo.Carregando -> Carregando()
                EstadoElo.Erro -> Text("Elo indisponível agora", color = TextoFraco, fontSize = 14.sp)
                EstadoElo.LoginExpirou -> LoginExpirou(aoReconectar)
                is EstadoElo.Pronto -> {
                    val elo = estado.elo
                    if (elo == null) {
                        Text("Sem elo nesta temporada", color = TextoFraco, fontSize = 14.sp)
                    } else {
                        EloPronto(elo, tiers)
                    }
                }
            }
        }
    }
}

@Composable
private fun EloPronto(elo: Elo, tiers: Map<Int, Tier>) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Box(Modifier.size(64.dp), contentAlignment = Alignment.Center) {
            tiers[elo.tier]?.icone?.let {
                AsyncImage(
                    model = it,
                    contentDescription = null,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(nomeDoTier(elo.tier, tiers), color = Texto, fontWeight = FontWeight.Bold, fontSize = 18.sp)
            TextoContado(elo.rr.toDouble(), { "${Math.round(it)} RR" }, Texto, fontSize = 14.sp)
            elo.maiorTier?.let {
                Text("Maior do ato: ${nomeDoTier(it, tiers)}", color = TextoFraco, fontSize = 13.sp)
            }
        }
    }
}

private fun nomeDoTier(n: Int, tiers: Map<Int, Tier>): String =
    tiers[n]?.nome?.takeIf { it.isNotBlank() } ?: "Tier $n"

@Composable
private fun LinhaPartida(p: Partida?, aoTocar: () -> Unit) {
    Surface(color = Cartao, shape = FormaCartaoPequeno, modifier = Modifier.fillMaxWidth()) {
        if (p == null) {
            Text(
                "Não deu para carregar esta partida",
                color = TextoFraco,
                fontSize = 13.sp,
                modifier = Modifier.fillMaxWidth().padding(12.dp),
            )
            return@Surface
        }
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
        Box(Modifier.fillMaxWidth().clickable(onClick = aoTocar)) {
            // Faixa do mapa ao fundo, escurecida para o texto ler bem.
            p.mapaFaixa?.let {
                AsyncImage(
                    model = it,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.matchParentSize(),
                )
                Box(
                    Modifier.matchParentSize().background(
                        Brush.horizontalGradient(
                            0f to Cartao.copy(alpha = 0.92f),
                            0.6f to Cartao.copy(alpha = 0.7f),
                            1f to Cartao.copy(alpha = 0.92f),
                        ),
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
                            "${p.mapa} · ${p.agente}",
                            color = Texto,
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(p.modo, color = TextoFraco, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text(
                            if (p.placar.isEmpty()) resultado else "$resultado ${p.placar}",
                            color = cor,
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp,
                        )
                        Text(
                            listOfNotNull("${p.k}/${p.d}/${p.a}", p.hs?.let { "HS $it%" }).joinToString(" · "),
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

@Composable
private fun LinhaPartidaCarregando() {
    Surface(color = Cartao, shape = FormaCartaoPequeno) {
        Text(
            "Carregando partida…",
            color = TextoFraco,
            fontSize = 13.sp,
            modifier = Modifier.fillMaxWidth().padding(12.dp),
        )
    }
}

@Composable
private fun Carregando() {
    Box(Modifier.fillMaxWidth().padding(8.dp), contentAlignment = Alignment.Center) {
        CircularProgressIndicator(Modifier.size(28.dp))
    }
}

@Composable
private fun Aviso(texto: String) {
    Text(
        texto,
        color = TextoFraco,
        textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth().padding(16.dp),
    )
}

@Composable
private fun LoginExpirou(aoReconectar: () -> Unit) {
    Column(
        Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text("Seu login expirou", color = TextoFraco, textAlign = TextAlign.Center)
        Button(onClick = aoReconectar) { Text("Entrar de novo") }
    }
}
