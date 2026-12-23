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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.EmojiEvents
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import br.lojavava.loja.Ato
import br.lojavava.painel.ContaNova
import br.lojavava.perfil.filtrarPorModo
import br.lojavava.galera.inicioSemana
import br.lojavava.galera.noPeriodo
import br.lojavava.galera.temRr
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import br.lojavava.galera.OrdemGalera
import br.lojavava.galera.destaquesDaSemana
import br.lojavava.galera.DestaquesSemana
import br.lojavava.galera.ordenarMembros
import br.lojavava.galera.textoKd
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import br.lojavava.dados.FonteCards
import br.lojavava.dados.FonteCatalogo
import br.lojavava.dados.FonteCatalogoPerfil
import br.lojavava.galera.EstadoGalera
import br.lojavava.galera.MSG_ERRO_GALERA
import br.lojavava.galera.Membro
import br.lojavava.galera.eu
import br.lojavava.galera.PartidaMembro
import br.lojavava.galera.nicksDe
import br.lojavava.galera.nomeMembro
import br.lojavava.perfil.Partida
import br.lojavava.perfil.PartidaStat
import br.lojavava.perfil.doServidor
import br.lojavava.galera.textoElo
import br.lojavava.galera.textoRrSemana
import br.lojavava.loja.SkinDetalhe
import br.lojavava.perfil.AgenteInfo
import br.lojavava.perfil.MapaInfo
import br.lojavava.perfil.Tier
import coil.compose.AsyncImage
import kotlinx.coroutines.CancellationException

/** Nomes e imagens do catálogo usados pela Galera; cada parte que falhar fica vazia. */
internal data class CatalogoGalera(
    val cards: Map<String, String> = emptyMap(),
    val tiers: Map<Int, Tier> = emptyMap(),
    val agentes: Map<String, AgenteInfo> = emptyMap(),
    val mapas: Map<String, MapaInfo> = emptyMap(),
    val skins: Map<String, SkinDetalhe> = emptyMap(),
) {
    fun nomeTier(n: Int): String = tiers[n]?.nome?.takeIf { it.isNotBlank() } ?: "Tier $n"
    fun elo(m: Membro): String = if (m.buscando) "Buscando os dados…" else textoElo(m.tier, m.rr, ::nomeTier)
    fun iconeTier(m: Membro): String? = m.tier?.let { tiers[it]?.icone }
    fun card(m: Membro): String? = m.card?.let { cards[it] }
}

private suspend fun <T> ouVazio(vazio: T, bloco: suspend () -> T): T = try {
    bloco()
} catch (e: CancellationException) {
    throw e
} catch (_: Exception) {
    vazio
}

/**
 * Aba "Galera": ranking por elo de todas as contas do bot. Tocar num membro abre o
 * perfil dele ([MembroTela]) e de lá o "Comparar comigo" ([CompararTela]); voltar
 * mantém a rolagem. Falha na leitura mostra o erro com "Tentar de novo".
 */
@Composable
internal fun GaleraTela(
    estado: EstadoGalera,
    catalogo: FonteCatalogo,
    fonteCards: FonteCards,
    fontePerfil: FonteCatalogoPerfil,
    aoAbrirSkin: (String) -> Unit,
    aoTentarDeNovo: () -> Unit,
    partidasDe: suspend (conta: String) -> List<PartidaMembro>? = { null },
    abrirPartida: suspend (id: String, rr: Int?, puuid: String) -> Partida? = { _, _, _ -> null },
    solicitacoes: List<ContaNova>? = null, // null = não administra
    aoDecidir: suspend (ContaNova, aprovar: Boolean) -> String = { _, _ -> "" },
    topo: @Composable (abrirSolicitacoes: () -> Unit) -> Unit = {},
    naoLidas: Int = 0,
    /** Veio da notificação de uma mensagem. */
    abrirNoChat: Boolean = false,
    aoAbrirNoChat: () -> Unit = {},
    /** A conversa; [voltarAoRanking] para quando a pessoa sai da galera com ela aberta. */
    chat: @Composable (cat: CatalogoGalera, toques: ToquesDoChat, voltarAoRanking: () -> Unit) -> Unit = { _, _, _ -> },
) {
    val cat by produceState(CatalogoGalera()) {
        value = CatalogoGalera(
            cards = ouVazio(emptyMap()) { fonteCards.cards() },
            tiers = ouVazio(emptyMap()) { fontePerfil.tiers() },
            agentes = ouVazio(emptyMap()) { fontePerfil.agentes() },
            mapas = ouVazio(emptyMap()) { fontePerfil.mapas() },
            skins = ouVazio(emptyMap()) { catalogo.detalhes() },
        )
    }
    var aberto by rememberSaveable { mutableStateOf<String?>(null) }
    var comparando by rememberSaveable { mutableStateOf(false) }
    var ordem by rememberSaveable { mutableStateOf(OrdemGalera.Elo) }
    var hallAberto by rememberSaveable { mutableStateOf(false) }
    var noChat by rememberSaveable { mutableStateOf(false) }
    // Partida tocada na conversa: id, RR e de quem é (o placar abre do lado dessa pessoa).
    var partidaDoChat by remember { mutableStateOf<Triple<String, Int?, String>?>(null) }
    var solicitacoesAbertas by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(abrirNoChat) {
        if (abrirNoChat) {
            aberto = null
            partidaDoChat = null
            solicitacoesAbertas = false
            hallAberto = false
            noChat = true
            aoAbrirNoChat()
        }
    }
    // Fica aqui (sempre na composição, salvável): a rolagem volta igual do membro.
    val estadoLista = rememberLazyListState()

    val membros = (estado as? EstadoGalera.Pronto)?.membros.orEmpty()
    // Período dos números: false = a semana (o que o painel já manda); true = o ato atual, somado das partidas
    // de cada um (o painel entrega até 120 dias de partidas por conta).
    var periodoAto by rememberSaveable { mutableStateOf(false) }
    val atoAtual by produceState<Pair<String, Ato>?>(null) {
        value = try {
            val agoraMs = System.currentTimeMillis()
            fontePerfil.atos().entries.firstOrNull { (_, a) -> a.inicio != null && a.fim != null && agoraMs >= a.inicio && agoraMs < a.fim }?.toPair()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
    }
    val inicioAto = atoAtual?.second?.inicio
    // Modo de jogo dos números (null = todos); vale também no perfil e na comparação.
    var modo by rememberSaveable { mutableStateOf<String?>(null) }
    // O painel só manda a semana com todos os modos: para o ato ou um modo, soma as partidas de cada um (lidas uma vez).
    val somar = modo != null || (periodoAto && inicioAto != null)
    var partidasDeTodos by remember(membros) { mutableStateOf<Map<String, List<PartidaStat>>?>(null) }
    LaunchedEffect(somar, membros) {
        if (!somar || partidasDeTodos != null || membros.isEmpty()) return@LaunchedEffect
        partidasDeTodos = coroutineScope {
            membros.map { m -> async { m.id to partidasDe(m.id).orEmpty().map(::doServidor) } }.awaitAll()
        }.toMap()
    }
    val somando = somar && partidasDeTodos == null
    // Os mesmos membros com os números do período e do modo escolhidos (a ordem do elo não muda).
    val exibidos = remember(membros, somar, periodoAto, inicioAto, modo, partidasDeTodos) {
        if (!somar) return@remember membros
        val desde = inicioAto?.takeIf { periodoAto }
        val ha30Dias = System.currentTimeMillis() - 30L * 24 * 60 * 60 * 1000
        membros.map { noPeriodo(it, partidasDeTodos?.get(it.id).orEmpty(), modo, desde ?: inicioSemana(), desde ?: ha30Dias) }
    }
    val membro = aberto?.let { id -> exibidos.firstOrNull { it.id == id } }
    val voce = eu(exibidos)
    var partidaAberta by rememberSaveable(aberto) { mutableStateOf<String?>(null) }
    // first = já respondeu; second = partidas do membro aberto (null = falhou).
    val partidasDoMembro by produceState<Pair<Boolean, List<PartidaStat>?>>(false to null, aberto) {
        val id = aberto
        value = if (id == null) false to null
        else true to partidasDe(id)?.map(::doServidor)?.sortedByDescending { it.inicio ?: 0L }
    }
    if (solicitacoesAbertas && solicitacoes != null) {
        Box(Modifier.fillMaxSize().entradaLateral("solicitacoes")) { SolicitacoesTela(solicitacoes, aoDecidir) { solicitacoesAbertas = false } }
        return
    }
    if (hallAberto && membro == null) {
        Box(Modifier.fillMaxSize().entradaLateral("hall")) { HallDaFamaTela(membros, cat, partidasDe) { hallAberto = false } }
        return
    }
    partidaDoChat?.let { (id, rr, conta) ->
        BackHandler { partidaDoChat = null }
        Box(Modifier.fillMaxSize().entradaLateral("partida-chat")) {
            CarregarPartida(id, rr, { i, r -> abrirPartida(i, r, membros.firstOrNull { it.id == conta }?.puuid.orEmpty()) }, null, nicksDe(membros)) { partidaDoChat = null }
        }
        return
    }
    val idPartida = partidaAberta
    if (membro != null && idPartida != null) {
        BackHandler { partidaAberta = null }
        val rr = partidasDoMembro.second?.firstOrNull { it.id == idPartida.lowercase() }?.rr
        Box(Modifier.fillMaxSize().entradaLateral("partida")) {
            CarregarPartida(idPartida, rr, { i, r -> abrirPartida(i, r, membro.puuid.orEmpty()) }, null, nicksDe(membros)) { partidaAberta = null }
        }
        return
    }
    if (membro != null && comparando && voce != null) {
        BackHandler { comparando = false }
        Box(Modifier.fillMaxSize().entradaLateral("comparar")) { CompararTela(voce, membro, cat, modo, aoVoltar = { comparando = false }) }
        return
    }
    if (membro != null) {
        BackHandler { aberto = null }
        Box(Modifier.fillMaxSize().entradaLateral("membro-" + membro.id)) {
            MembroTela(
                membro,
                cat,
                podeComparar = voce != null && !membro.voce,
                aoAbrirSkin = aoAbrirSkin,
                aoComparar = { comparando = true },
                aoVoltar = { aberto = null },
                posicao = membros.indexOfFirst { it.id == membro.id } + 1,
                doAto = periodoAto,
                modo = modo,
                aoMudarModo = { modo = it },
                partidas = if (partidasDoMembro.first) partidasDoMembro.second?.let { filtrarPorModo(it, modo) } else null,
                carregouPartidas = partidasDoMembro.first,
                aoAbrirPartida = { partidaAberta = it },
            )
        }
        return
    }

    Column(Modifier.fillMaxSize().background(Fundo)) {
        topo { solicitacoesAbertas = true }
        BarraAbas(listOf("Ranking", "Chat" + contagem(if (noChat) 0 else naoLidas)), if (noChat) 1 else 0) { noChat = it == 1 }
        if (noChat) {
            val toques = ToquesDoChat(
                // Quem já saiu da galera não tem perfil para abrir.
                pessoa = { conta -> if (membros.any { it.id == conta }) { comparando = false; aberto = conta } },
                partida = { id, rr, conta -> partidaDoChat = Triple(id, rr, conta) },
                skin = aoAbrirSkin,
            )
            chat(cat, toques) { noChat = false }
            return@Column
        }
        when (estado) {
            EstadoGalera.Carregando ->
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            EstadoGalera.Erro -> Column(
                Modifier.fillMaxSize().padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(MSG_ERRO_GALERA, color = TextoFraco, textAlign = TextAlign.Center)
                Button(onClick = aoTentarDeNovo) { Text("Tentar de novo") }
            }
            is EstadoGalera.Pronto -> if (membros.isEmpty()) {
                Text(
                    "Ninguém no ranking ainda",
                    color = TextoFraco,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(24.dp),
                )
            } else {
                val comRr = temRr(modo)
                val ordemVale = if (!comRr && ordem == OrdemGalera.RrSemana) OrdemGalera.Elo else ordem
                // Modo sem RR: o número mostrado é o de partidas.
                val mostrar = if (comRr || ordem == OrdemGalera.Kd) ordem else OrdemGalera.Partidas
                val ordenados = remember(exibidos, ordemVale) { ordenarMembros(exibidos, ordemVale) }
                val destaques = remember(exibidos) { destaquesDaSemana(exibidos) }
                val abrir = { m: Membro ->
                    comparando = false
                    aberto = m.id
                }
                LazyColumn(
                    Modifier.fillMaxSize(),
                    state = estadoLista,
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    item(key = "hall") { CartaoHall { hallAberto = true } }
                    atoAtual?.let { ato ->
                        item(key = "periodo") { ChipsLinha(listOf(false to "Esta semana", true to ato.second.nome), periodoAto) { periodoAto = it } }
                    }
                    item(key = "modo") { ChipsLinha(MODOS_DA_GALERA, modo) { modo = it } }
                    item(key = "ordem") {
                        ChipsLinha(OrdemGalera.entries.filter { comRr || it != OrdemGalera.RrSemana }.map { it to rotuloDaOrdem(it, periodoAto) }, ordemVale) { ordem = it }
                    }
                    if (somando) {
                        item(key = "carregando-ato") {
                            Row(Modifier.fillMaxWidth().padding(24.dp), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                                CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                                Text(if (periodoAto) "Somando as partidas do ato…" else "Somando as partidas desse modo…", color = TextoFraco, modifier = Modifier.padding(start = 10.dp))
                            }
                        }
                        return@LazyColumn
                    }
                    // Com 3 ou mais, os 3 primeiros viram o pódio (o 1º no meio, maior); o resto segue em lista.
                    val comPodio = ordenados.size >= 3
                    if (comPodio) {
                        item(key = "podio") { Podio(ordenados.take(3), mostrar, periodoAto, cat, abrir) }
                    }
                    if (destaques.subiu != null || destaques.jogou != null || destaques.kd != null) {
                        item(key = "titulo-semana") { TituloEstat(if (periodoAto) "Do ato" else "Da semana") }
                        item(key = "semana") { CartaoDestaques(destaques) }
                    }
                    if (!comPodio || ordenados.size > 3) item(key = "titulo-ranking") { TituloEstat("Ranking") }
                    itemsIndexed(if (comPodio) ordenados.drop(3) else ordenados, key = { _, m -> "membro-${m.id}" }) { i, m ->
                        LinhaMembro((if (comPodio) 4 else 1) + i, m, cat, mostrar, periodoAto) { abrir(m) }
                    }
                }
            }
        }
    }
}

/** Os modos do Perfil, com o "Todos" por extenso: aqui ele divide a tela com outras fileiras de filtro. */
internal val MODOS_DA_GALERA = listOf<Pair<String?, String>>(null to "Todos os modos") + MODOS_FILTRO.drop(1)

@Composable
private fun LinhaMembro(posicao: Int, m: Membro, cat: CatalogoGalera, ordem: OrdemGalera, doAto: Boolean, aoTocar: () -> Unit) {
    Surface(color = Cartao, shape = FormaCartaoPequeno, modifier = Modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().clickable(onClick = aoTocar).padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                "$posicao",
                color = TextoFraco,
                fontWeight = FontWeight.Bold,
                fontSize = 14.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.width(20.dp),
            )
            ArteCard(cat.card(m), 44.dp)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    nomeMembro(m) + if (m.voce) " (você)" else "",
                    color = Texto,
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                LinhaElo(m, cat, tamanhoIcone = 18.dp, fonte = 13)
            }
            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    textoDaOrdem(m, ordem, doAto),
                    color = if (ordem == OrdemGalera.Kd || ordem == OrdemGalera.Partidas) Texto else corRrSemana(m.rrSemana),
                    fontWeight = FontWeight.Bold,
                    fontSize = 12.sp,
                )
                if (m.loginExpirou) SeloLoginExpirou()
            }
        }
    }
}

/** Atalho para o Hall da fama (campeões de cada mês). */
@Composable
private fun CartaoHall(aoTocar: () -> Unit) {
    Surface(color = Cartao, shape = FormaCartao, modifier = Modifier.entrada().fillMaxWidth().clip(FormaCartao).faixaDestaque().clickable(onClick = aoTocar)) {
        Row(Modifier.fillMaxWidth().padding(start = 16.dp, top = 12.dp, end = 12.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Icon(Icons.Outlined.EmojiEvents, contentDescription = null, tint = Destaque)
            Column(Modifier.weight(1f)) {
                Text("HALL DA FAMA", color = Texto, fontWeight = FontWeight.Bold, fontSize = 15.sp, letterSpacing = 0.5.sp)
                Text("Os campeões de cada mês", color = TextoFraco, fontSize = 12.sp)
            }
            Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, contentDescription = null, tint = TextoFraco)
        }
    }
}

/** Rótulo do chip de ordenação: "RR da semana" vira "RR do ato" quando o período é o ato. */
private fun rotuloDaOrdem(o: OrdemGalera, doAto: Boolean): String =
    if (doAto && o == OrdemGalera.RrSemana) "RR do ato" else o.rotulo

/** O número que a lista mostra à direita, conforme a ordenação. */
private fun textoDaOrdem(m: Membro, ordem: OrdemGalera, doAto: Boolean = false): String = if (m.buscando) "" else when (ordem) {
    OrdemGalera.Kd -> "K/D ${textoKd(m.kd)}"
    OrdemGalera.Partidas -> if (m.partidasSemana == 1) "1 partida" else "${m.partidasSemana} partidas"
    else -> if (doAto) textoRrSemana(m.rrSemana).replace("na semana", "no ato") else textoRrSemana(m.rrSemana)
}

/** Os 3 primeiros: o 1º no meio e maior, 2º à esquerda e 3º à direita. */
@Composable
private fun Podio(tres: List<Membro>, ordem: OrdemGalera, doAto: Boolean, cat: CatalogoGalera, aoAbrir: (Membro) -> Unit) {
    val medalha = listOf(Color(0xFFE6B84A), Color(0xFFB9C1EE), Color(0xFFD9955F))
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Bottom) {
        for (lugar in listOf(1, 0, 2)) {
            val m = tres[lugar]
            val primeiro = lugar == 0
            Surface(
                color = Cartao,
                shape = RoundedCornerShape(14.dp),
                border = if (primeiro) androidx.compose.foundation.BorderStroke(1.dp, Destaque) else null,
                modifier = Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).clickable { aoAbrir(m) },
            ) {
                Column(
                    Modifier.fillMaxWidth().padding(horizontal = 6.dp).padding(top = 10.dp, bottom = if (primeiro) 18.dp else 10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    ArteCard(cat.card(m), if (primeiro) 60.dp else 46.dp)
                    Text(
                        nomeMembro(m),
                        color = Texto,
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(cat.elo(m), color = TextoFraco, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        textoDaOrdem(m, ordem, doAto).removeSuffix(" na semana").removeSuffix(" no ato"),
                        color = if (ordem == OrdemGalera.Kd || ordem == OrdemGalera.Partidas) Texto else corRrSemana(m.rrSemana),
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp,
                        maxLines = 1,
                    )
                    Text(
                        "${lugar + 1}º",
                        color = Color(0xFF0B1015),
                        fontWeight = FontWeight.Bold,
                        fontSize = 11.sp,
                        modifier = Modifier.clip(RoundedCornerShape(6.dp)).background(medalha[lugar]).padding(horizontal = 8.dp, vertical = 1.dp),
                    )
                }
            }
        }
    }
}

/** "Da semana": quem mais subiu, mais jogou e tem o melhor K/D (some o que ninguém tem). */
@Composable
private fun CartaoDestaques(d: DestaquesSemana) {
    Surface(color = Cartao, shape = FormaCartao, modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Destaque1("Mais subiu", d.subiu?.let { nomeMembro(it) }, d.subiu?.let { "+${it.rrSemana} RR" }, Modifier.weight(1f))
            Destaque1("Mais jogou", d.jogou?.let { nomeMembro(it) }, d.jogou?.let { if (it.partidasSemana == 1) "1 partida" else "${it.partidasSemana} partidas" }, Modifier.weight(1f))
            Destaque1("Melhor K/D", d.kd?.let { nomeMembro(it) }, d.kd?.let { textoKd(it.kd) }, Modifier.weight(1f))
        }
    }
}

@Composable
private fun Destaque1(rotulo: String, nome: String?, valor: String?, modifier: Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(rotulo, color = TextoFraco, fontSize = 11.sp, maxLines = 1)
        Text(nome ?: "—", color = Texto, fontWeight = FontWeight.Bold, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (valor != null) Text(valor, color = Destaque, fontWeight = FontWeight.SemiBold, fontSize = 12.sp, maxLines = 1)
    }
}

/** Ícone do tier + "Ouro 2 · 55 RR" (ou "Sem elo"). */
@Composable
internal fun LinhaElo(m: Membro, cat: CatalogoGalera, tamanhoIcone: Dp, fonte: Int) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        cat.iconeTier(m)?.let {
            AsyncImage(model = it, contentDescription = null, contentScale = ContentScale.Fit, modifier = Modifier.size(tamanhoIcone))
        }
        Text(cat.elo(m), color = Texto, fontSize = fonte.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
internal fun corRrSemana(rr: Int): Color = when {
    rr > 0 -> Destaque
    rr < 0 -> Perigo
    else -> TextoFraco
}

/** Selo cinza da conta do bot com login vencido (o bot não consegue atualizar os dados dela). */
@Composable
internal fun SeloLoginExpirou() {
    Text(
        "login expirou",
        color = TextoFraco,
        fontSize = 11.sp,
        modifier = Modifier
            .background(CartaoAlto, RoundedCornerShape(50))
            .padding(horizontal = 8.dp, vertical = 2.dp),
    )
}

/** Arte do card do jogador (quadrada); sem arte, um quadrado vazio do mesmo tamanho. */
@Composable
internal fun ArteCard(url: String?, tamanho: Dp) {
    val forma = RoundedCornerShape(8.dp)
    Box(Modifier.size(tamanho).clip(forma).background(CartaoAlto)) {
        if (url != null) {
            AsyncImage(model = url, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        }
    }
}
