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
import br.lojavava.perfil.hsMedio
import br.lojavava.perfil.noModo
import br.lojavava.perfil.PartidaStat
import br.lojavava.perfil.atividadePorDia
import br.lojavava.perfil.filtrarPorModo
import br.lojavava.perfil.formaRecente
import br.lojavava.perfil.resumoSemana
import br.lojavava.perfil.serieRr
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
     * do filtro e um aviso de "abri uma subtela" (o Perfil esconde o topo e as abas enquanto ela está aberta).
     */
    estatisticas: (@Composable (aba: AbaPerfil, modo: String?, aoSubtela: (Boolean) -> Unit) -> Unit)? = null,
    temporada: (@Composable (aoVoltar: () -> Unit) -> Unit)? = null,
    maestria: (@Composable (aoVoltar: () -> Unit) -> Unit)? = null,
    /** "≈ 23.450 VP · ≈ R$ 876,10 (estimativa)"; null (coleção não carregou) esconde o cartão. */
    gasto: String? = null,
    /** Suas partidas (servidor + app, sem corte de dias), para a semana, a forma e o calendário. */
    partidasStat: List<PartidaStat> = emptyList(),
) {
    var partidaAberta by rememberSaveable { mutableStateOf<String?>(null) }
    var historicoAberto by rememberSaveable { mutableStateOf(false) }
    var temporadaAberta by rememberSaveable { mutableStateOf(false) }
    var maestriaAberta by rememberSaveable { mutableStateOf(false) }
    var modo by rememberSaveable { mutableStateOf<String?>(null) }
    var abaIdx by rememberSaveable { mutableStateOf(0) }
    val aba = AbaPerfil.entries[abaIdx.coerceIn(0, AbaPerfil.entries.size - 1)]
    var subtela by remember { mutableStateOf(false) }
    // Ficam aqui (sempre na composição, salvas): a rolagem volta igual do placar.
    val listaResumo = rememberLazyListState()
    val listaPartidas = rememberLazyListState()
    val aberta = partidaAberta?.let { id -> (estado.partidas as? EstadoPartidas.Prontas)?.detalhes?.get(id) }
    if (aberta != null) {
        BackHandler { partidaAberta = null }
        PartidaTela(aberta, aoVoltar = { partidaAberta = null }, meuNick = meuNick, nicksBot = nicksBot)
        return
    }
    if (temporada != null && temporadaAberta) {
        BackHandler { temporadaAberta = false }
        temporada { temporadaAberta = false }
        return
    }
    if (maestria != null && maestriaAberta) {
        BackHandler { maestriaAberta = false }
        maestria { maestriaAberta = false }
        return
    }
    if (historico != null && historicoAberto) {
        BackHandler { historicoAberto = false }
        historico { historicoAberto = false }
        return
    }
    val filtradas = remember(partidasStat, modo) { filtrarPorModo(partidasStat, modo) }
    Column(Modifier.fillMaxSize().background(Fundo)) {
        if (!subtela) {
            Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp)) {
                TopoJogador(nick = nome, cardUrl = cardUrl, subtitulo = "Perfil", tamanhoCard = 64.dp) {
                    TextButton(onClick = aoAtualizar) { Text("Atualizar", color = Destaque) }
                }
            }
            BarraAbasPerfil(aba) { abaIdx = it.ordinal }
            Box(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) { ChipsLinha(MODOS_FILTRO, modo) { modo = it } }
        }
        Box(Modifier.weight(1f).fillMaxWidth()) {
            when {
                aba == AbaPerfil.Resumo -> ResumoPerfil(
                    estado, carteiraDaLoja, aoReconectar, gasto, filtradas, listaResumo,
                    aoTemporada = temporada?.let { { temporadaAberta = true } },
                    aoMaestria = maestria?.let { { maestriaAberta = true } },
                    aoHistorico = historico?.let { { historicoAberto = true } },
                )
                aba == AbaPerfil.Partidas -> PartidasPerfil(estado, aoReconectar, modo, listaPartidas) { partidaAberta = it }
                estatisticas != null -> estatisticas(aba, modo) { subtela = it }
                else -> Aviso("Indisponível agora")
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
) {
    val agora = System.currentTimeMillis()
    val semana = remember(partidas) { resumoSemana(partidas, agora) }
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
                Surface(color = Cartao, shape = RoundedCornerShape(8.dp), modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp)) {
                        Text("Quanto já gastei", color = Texto, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                        Text(gasto, color = TextoFraco, fontSize = 13.sp)
                    }
                }
            }
        }
        item(key = "elo") { CartaoElo(estado.elo, estado.tiers, aoReconectar) }
        item(key = "titulo-semana") { Subtitulo("Esta semana") }
        item(key = "semana") { CartaoSemana(semana) }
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

@Composable
private fun PartidasPerfil(
    estado: EstadoPerfil,
    aoReconectar: () -> Unit,
    modo: String?,
    lista: androidx.compose.foundation.lazy.LazyListState,
    aoAbrir: (String) -> Unit,
) {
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
                val filtradas = p.ids.filter { id -> modo == null || p.detalhes[id]?.let { noModo(it.fila, modo) } == true }
                items(filtradas, key = { "partida-$it" }) { id ->
                    if (id in p.detalhes) {
                        LinhaPartida(p.detalhes[id]) { aoAbrir(id) }
                    } else {
                        LinhaPartidaCarregando()
                    }
                }
                val pendentes = if (modo == null) 0 else p.ids.count { it !in p.detalhes }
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

private val MODOS_FILTRO: List<Pair<String?, String>> = listOf(
    null to "Todos",
    "competitive" to "Competitivo",
    "unrated" to "Sem classificação",
    "swiftplay" to "Frenético",
    "spikerush" to "Disputa da Spike",
    "deathmatch" to "Mata-mata",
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
    Surface(color = Cartao, shape = RoundedCornerShape(8.dp)) {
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
    Surface(color = Cartao, shape = RoundedCornerShape(8.dp), modifier = Modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().clickable(onClick = aoTocar).padding(12.dp),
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
    Surface(color = Cartao, shape = RoundedCornerShape(8.dp)) {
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
            Text("${elo.rr} RR", color = Texto, fontSize = 14.sp)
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
    Surface(color = Cartao, shape = RoundedCornerShape(8.dp), modifier = Modifier.fillMaxWidth()) {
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
    Surface(color = Cartao, shape = RoundedCornerShape(8.dp)) {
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
