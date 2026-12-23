package br.lojavava.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import br.lojavava.dados.FonteCatalogo
import br.lojavava.dados.FonteCatalogoPerfil
import br.lojavava.galera.textoKd
import br.lojavava.galera.textoPct
import br.lojavava.loja.Item
import br.lojavava.perfil.AgenteInfo
import br.lojavava.perfil.DIAS_ESTATISTICAS
import br.lojavava.perfil.EstadoMaestria
import br.lojavava.perfil.Maestria
import br.lojavava.perfil.NivelMaestria
import br.lojavava.perfil.OrdemMaestria
import br.lojavava.perfil.PartidaStat
import br.lojavava.perfil.StatAgenteCompleto
import br.lojavava.perfil.ordenarMaestria
import br.lojavava.perfil.porAgenteCompleto
import br.lojavava.perfil.textoHoras
import br.lojavava.perfil.tipoRecompensa
import coil.compose.AsyncImage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

/** Posição do painel do agente na lista: topo, resumo, painel. */
private const val ITEM_PAINEL = 2
private val ORDENS = OrdemMaestria.entries.map { it to it.rotulo }

/**
 * Maestria dos agentes, igual à do site: resumo, o painel do agente escolhido (retrato, níveis, como você joga com
 * ele e os prêmios) e todos os agentes em cartões; tocar num cartão troca o painel.
 * [agenteInicial] já vem escolhido (vindo da tela do agente). [partidas]: as dos últimos 30 dias.
 */
@Composable
fun MaestriaTela(
    estado: EstadoMaestria,
    partidas: List<PartidaStat>,
    fontePerfil: FonteCatalogoPerfil,
    fonteItens: FonteCatalogo,
    aoCarregar: () -> Unit,
    aoTentar: () -> Unit,
    aoReconectar: () -> Unit,
    aoVoltar: () -> Unit,
    agenteInicial: String? = null,
) {
    LaunchedEffect(estado) { if (estado is EstadoMaestria.Carregando) aoCarregar() }
    val catalogo by produceState<Map<String, AgenteInfo>?>(null) { value = ouVazio { fontePerfil.agentes() } }
    val itens by produceState(emptyMap<String, Item>()) {
        value = ouVazio { fonteItens.acessorios() } + ouVazio { fonteItens.skins() }
    }
    val usos = remember(partidas) { porAgenteCompleto(partidas).associateBy { it.agente } }
    var escolhido by rememberSaveable { mutableStateOf(agenteInicial?.lowercase()) }
    var ordem by rememberSaveable { mutableStateOf(OrdemMaestria.Maestria) }
    var classe by rememberSaveable { mutableStateOf<String?>(null) }
    val rolagem = rememberLazyListState()
    val escopo = rememberCoroutineScope()

    val agentes = catalogo.orEmpty()
    val lista = (estado as? EstadoMaestria.Pronta)?.lista.orEmpty()
    val visiveis = remember(lista, ordem, classe, catalogo, usos) { ordenarMaestria(lista, ordem, classe, agentes, usos.mapValues { it.value.partidas }) }
    val temNivel = lista.any { it.maestria != null } // a Riot pode não responder o nível

    LazyColumn(
        Modifier.fillMaxSize().background(Fundo),
        state = rolagem,
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item(key = "topo") { TopoSubtela("Maestria", "Nível e prêmios de cada agente", aoVoltar) }
        when {
            estado is EstadoMaestria.Erro -> item(key = "erro") {
                Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                    VazioEstat("Maestria indisponível agora")
                    TextButton(onClick = aoTentar) { Text("Tentar de novo", color = Destaque) }
                }
            }
            estado is EstadoMaestria.LoginExpirou -> item(key = "login") {
                Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                    VazioEstat("Seu login expirou")
                    Button(onClick = aoReconectar) { Text("Entrar de novo") }
                }
            }
            estado is EstadoMaestria.Carregando || catalogo == null -> item(key = "carregando") {
                Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            }
            lista.isEmpty() -> item(key = "vazio") { VazioEstat("Nenhum contrato de agente") }
            else -> {
                val m = lista.firstOrNull { it.agente == escolhido } ?: lista.first()
                item(key = "resumo") { Resumo(lista, temNivel) }
                item(key = "painel") { Painel(m, agentes[m.agente], usos[m.agente], itens, temNivel) }
                item(key = "titulo") { TituloEstat("Todos os agentes") }
                item(key = "ordem") { ChipsLinha(ORDENS, ordem) { ordem = it } }
                item(key = "classe") {
                    ChipsLinha(listOf<Pair<String?, String>>(null to "Todas as funções") + agentes.values.mapNotNull { it.classe }.distinct().sorted().map { it to it }, classe) { classe = it }
                }
                items(visiveis.chunked(2), key = { dupla -> dupla.joinToString { it.agente } }) { dupla ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        dupla.forEach { x ->
                            CartaoAgente(x, agentes[x.agente], usos[x.agente], temNivel, x == m, Modifier.weight(1f)) {
                                escolhido = x.agente
                                escopo.launch { rolagem.animateScrollToItem(ITEM_PAINEL) }
                            }
                        }
                        if (dupla.size == 1) Spacer(Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

private fun textoNivel(v: Int?, temNivel: Boolean) = if (temNivel) milhar(v ?: 0) else "—"

/** As cores do cartaz do agente, da mais viva para a mais escura. */
@Composable
private fun coresDe(info: AgenteInfo?): Pair<Color, Color> {
    val viva = corDoTier(info?.cores?.getOrNull(0)) ?: Borda
    return viva to (corDoTier(info?.cores?.getOrNull(2)) ?: viva)
}

@Composable
private fun BarraPremios(m: Maestria, modifier: Modifier = Modifier, trilho: Color = CartaoAlto) =
    BarraInclinada(m.liberados.size.toFloat() / m.total.coerceAtLeast(1), if (m.faltando.isEmpty()) Destaque else AcentoVal, modifier, trilho = trilho)

@Composable
private fun Resumo(lista: List<Maestria>, temNivel: Boolean) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            CartaoNumero("Maestria somada", textoNivel(lista.sumOf { it.maestria ?: 0 }, temNivel), Modifier.weight(1f))
            CartaoNumero("Subiu neste ato", textoNivel(lista.sumOf { it.maestriaAto ?: 0 }, temNivel), Modifier.weight(1f))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            CartaoNumero("Agentes com maestria", if (temNivel) "${lista.count { (it.maestria ?: 0) > 0 }} de ${lista.size}" else "—", Modifier.weight(1f))
            CartaoNumero("Prêmios liberados", "${lista.sumOf { it.liberados.size }} de ${lista.sumOf { it.total }}", Modifier.weight(1f))
        }
    }
}

@Composable
private fun Painel(m: Maestria, info: AgenteInfo?, uso: StatAgenteCompleto?, itens: Map<String, Item>, temNivel: Boolean) {
    val (viva, escura) = coresDe(info)
    Surface(color = Cartao, shape = FormaCartao, modifier = Modifier.fillMaxWidth()) {
        Column {
            Box(
                Modifier.fillMaxWidth().heightIn(min = 460.dp).clipToBounds().background(Brush.verticalGradient(0f to viva, 0.45f to escura, 0.8f to Cartao)),
                contentAlignment = Alignment.BottomStart,
            ) {
                // Maior que o painel de propósito: o recorte mostra da cintura para cima.
                Box(Modifier.matchParentSize().entradaLateral(m.agente).wrapContentSize(Alignment.TopCenter, unbounded = true)) {
                    ArteReduzida(info?.retrato, Modifier.size(500.dp))
                }
                Column(
                    Modifier.fillMaxWidth().background(Brush.verticalGradient(0f to Cartao.copy(alpha = 0f), 0.4f to Cartao)).padding(start = 16.dp, end = 16.dp, top = 80.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(nomeAgente(info), color = Texto, fontWeight = FontWeight.Bold, fontSize = 32.sp)
                            info?.classe?.let { Text(it, color = Texto, fontSize = 14.sp) }
                        }
                        m.maestria?.takeIf { it > 0 }?.let { BotaoMandarNoChat(mapOf("tipo" to "maestria", "agente" to m.agente, "nivel" to it)) }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(32.dp)) {
                        NumeroGrande("Maestria", textoNivel(m.maestria, temNivel), Texto)
                        NumeroGrande("Neste ato", textoNivel(m.maestriaAto, temNivel), Destaque)
                    }
                    if (uso == null) {
                        Text("Sem partidas suas com ${nomeAgente(info)} nos últimos $DIAS_ESTATISTICAS dias.", color = TextoFraco, fontSize = 13.sp)
                    } else {
                        Text("Nos últimos $DIAS_ESTATISTICAS dias", color = TextoFraco, fontSize = 13.sp)
                        CelulasLinha(
                            listOf(
                                Celula("${uso.partidas}", "partidas"), Celula(textoPct(uso.vitorias), "vitórias"), Celula(textoKd(uso.kd), "K/D"),
                                Celula(textoPct(uso.hs), "HS"), Celula(textoHoras(uso.horas), "jogadas"),
                            ),
                        )
                    }
                }
            }
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Prêmios: ${m.liberados.size} de ${m.total}", color = Texto, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                if (m.faltando.isEmpty()) Text("Você já tem todos", color = TextoFraco, fontSize = 13.sp)
                else if (m.kcFalta > 0) Text("Faltam ${milhar(m.kcFalta)} Créditos do Reino para liberar todos", color = TextoFraco, fontSize = 13.sp)
                BarraPremios(m)
                m.premios.chunked(3).forEach { linha ->
                    Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        linha.forEach { (p, tem) -> Premio(p, tem, itens[p.uuid], Modifier.weight(1f)) }
                        repeat(3 - linha.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
        }
    }
}

@Composable
private fun NumeroGrande(rotulo: String, valor: String, cor: Color) {
    Column {
        Text(rotulo, color = TextoFraco, fontSize = 13.sp)
        Text(valor, color = cor, fontWeight = FontWeight.Bold, fontSize = 38.sp)
    }
}

@Composable
private fun Premio(p: NivelMaestria, tem: Boolean, item: Item?, modifier: Modifier) {
    val tipo = tipoRecompensa(p.tipo, p.uuid)
    Column(modifier) {
        Box(
            Modifier.fillMaxWidth().height(80.dp).alpha(if (tem) 1f else 0.45f).clip(FormaCartaoPequeno).background(CartaoAlto).padding(8.dp),
            contentAlignment = Alignment.Center,
        ) {
            if (item?.imagem != null) AsyncImage(item.imagem, null, Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
            else Text(tipo, color = TextoFraco, fontSize = 12.sp, textAlign = TextAlign.Center)
        }
        Text(
            if (p.tipo == "Currency") "${milhar(p.quantidade)} $tipo" else item?.nome?.takeIf { it.isNotBlank() } ?: tipo,
            color = Texto, fontWeight = FontWeight.Bold, fontSize = 13.sp, lineHeight = 17.sp, maxLines = 3, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 4.dp),
        )
        if (p.tipo != "Currency") Text(tipo, color = TextoFraco, fontSize = 12.sp)
        Text(
            if (tem) "Liberado" else if ((p.custoKc ?: 0) > 0) "${milhar(p.custoKc!!)} KC" else "Falta liberar",
            color = if (tem) Destaque else TextoFraco, fontSize = 12.sp,
        )
    }
}

@Composable
private fun CartaoAgente(m: Maestria, info: AgenteInfo?, uso: StatAgenteCompleto?, temNivel: Boolean, escolhido: Boolean, modifier: Modifier, aoTocar: () -> Unit) {
    val (viva, escura) = coresDe(info)
    Box(
        modifier.height(232.dp).clip(FormaCartaoPequeno).background(Brush.verticalGradient(0f to viva, 0.6f to escura))
            .selectable(selected = escolhido, onClick = aoTocar)
            .then(if (escolhido) Modifier.border(3.dp, AcentoVal, FormaCartaoPequeno) else Modifier),
    ) {
        Box(Modifier.matchParentSize().wrapContentSize(Alignment.TopCenter, unbounded = true)) { ArteReduzida(info?.retrato, Modifier.size(290.dp)) }
        // Sobre a arte o texto é sempre claro, nos dois temas.
        Column(
            Modifier.align(Alignment.BottomStart).fillMaxWidth().background(Brush.verticalGradient(0f to Color.Transparent, 0.45f to Color(0xD90B0F14)))
                .padding(start = 12.dp, end = 12.dp, top = 44.dp, bottom = 12.dp),
        ) {
            Text(textoNivel(m.maestria, temNivel), color = PaletaEscura.texto, fontWeight = FontWeight.Bold, fontSize = 30.sp)
            Text(nomeAgente(info), color = PaletaEscura.texto, fontWeight = FontWeight.Bold, fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(uso?.let { "${partidasTexto(it.partidas)}, K/D ${textoKd(it.kd)}" } ?: "Sem partidas no mês", color = PaletaEscura.texto, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text("${m.liberados.size} de ${m.total} prêmios", color = PaletaEscura.texto, fontSize = 12.sp)
            BarraPremios(m, Modifier.padding(top = 6.dp), trilho = PaletaEscura.texto.copy(alpha = 0.25f))
        }
    }
}

private suspend fun <T> ouVazio(bloco: suspend () -> Map<String, T>): Map<String, T> = try {
    bloco()
} catch (e: CancellationException) {
    throw e
} catch (_: Exception) {
    emptyMap()
}
