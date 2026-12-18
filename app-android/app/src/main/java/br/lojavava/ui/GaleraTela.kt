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
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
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
    fun elo(m: Membro): String = textoElo(m.tier, m.rr, ::nomeTier)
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
fun GaleraTela(
    estado: EstadoGalera,
    catalogo: FonteCatalogo,
    fonteCards: FonteCards,
    fontePerfil: FonteCatalogoPerfil,
    aoAbrirSkin: (String) -> Unit,
    aoTentarDeNovo: () -> Unit,
    partidasDe: suspend (conta: String) -> List<PartidaMembro>? = { null },
    abrirPartida: suspend (id: String, rr: Int?, puuid: String) -> Partida? = { _, _, _ -> null },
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
    // Fica aqui (sempre na composição, salvável): a rolagem volta igual do membro.
    val estadoLista = rememberLazyListState()

    val membros = (estado as? EstadoGalera.Pronto)?.membros.orEmpty()
    val membro = aberto?.let { id -> membros.firstOrNull { it.id == id } }
    val voce = eu(membros)
    var partidaAberta by rememberSaveable(aberto) { mutableStateOf<String?>(null) }
    // first = já respondeu; second = partidas do membro aberto (null = falhou).
    val partidasDoMembro by produceState<Pair<Boolean, List<PartidaStat>?>>(false to null, aberto) {
        val id = aberto
        value = if (id == null) false to null
        else true to partidasDe(id)?.map(::doServidor)?.sortedByDescending { it.inicio ?: 0L }
    }
    val idPartida = partidaAberta
    if (membro != null && idPartida != null) {
        BackHandler { partidaAberta = null }
        val rr = partidasDoMembro.second?.firstOrNull { it.id == idPartida.lowercase() }?.rr
        CarregarPartida(idPartida, rr, { i, r -> abrirPartida(i, r, membro.puuid.orEmpty()) }, null, nicksDe(membros)) { partidaAberta = null }
        return
    }
    if (membro != null && comparando && voce != null) {
        BackHandler { comparando = false }
        CompararTela(voce, membro, cat, aoVoltar = { comparando = false })
        return
    }
    if (membro != null) {
        BackHandler { aberto = null }
        MembroTela(
            membro,
            cat,
            podeComparar = voce != null && !membro.voce,
            aoAbrirSkin = aoAbrirSkin,
            aoComparar = { comparando = true },
            aoVoltar = { aberto = null },
            posicao = membros.indexOfFirst { it.id == membro.id } + 1,
            partidas = if (partidasDoMembro.first) partidasDoMembro.second else null,
            carregouPartidas = partidasDoMembro.first,
            aoAbrirPartida = { partidaAberta = it },
        )
        return
    }

    Column(Modifier.fillMaxSize().background(Fundo)) {
        Text(
            "Galera",
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            color = Texto,
            modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 8.dp),
        )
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
                val ordenados = remember(membros, ordem) { ordenarMembros(membros, ordem) }
                val destaques = remember(membros) { destaquesDaSemana(membros) }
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
                    item(key = "ordem") {
                        ChipsLinha(OrdemGalera.entries.map { it to it.rotulo }, ordem) { ordem = it }
                    }
                    // Com 3 ou mais, os 3 primeiros viram o pódio (o 1º no meio, maior); o resto segue em lista.
                    val comPodio = ordenados.size >= 3
                    if (comPodio) {
                        item(key = "podio") { Podio(ordenados.take(3), ordem, cat, abrir) }
                    }
                    if (destaques.subiu != null || destaques.jogou != null || destaques.kd != null) {
                        item(key = "titulo-semana") { TituloEstat("Da semana") }
                        item(key = "semana") { CartaoDestaques(destaques) }
                    }
                    item(key = "titulo-ranking") { TituloEstat("Ranking") }
                    itemsIndexed(if (comPodio) ordenados.drop(3) else ordenados, key = { _, m -> "membro-${m.id}" }) { i, m ->
                        LinhaMembro((if (comPodio) 4 else 1) + i, m, cat, ordem) { abrir(m) }
                    }
                }
            }
        }
    }
}

@Composable
private fun LinhaMembro(posicao: Int, m: Membro, cat: CatalogoGalera, ordem: OrdemGalera, aoTocar: () -> Unit) {
    Surface(color = Cartao, shape = RoundedCornerShape(8.dp), modifier = Modifier.fillMaxWidth()) {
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
                    textoDaOrdem(m, ordem),
                    color = if (ordem == OrdemGalera.Kd || ordem == OrdemGalera.Partidas) Texto else corRrSemana(m.rrSemana),
                    fontWeight = FontWeight.Bold,
                    fontSize = 12.sp,
                )
                if (m.loginExpirou) SeloLoginExpirou()
            }
        }
    }
}

/** O número que a lista mostra à direita, conforme a ordenação. */
private fun textoDaOrdem(m: Membro, ordem: OrdemGalera): String = when (ordem) {
    OrdemGalera.Kd -> "K/D ${textoKd(m.kd)}"
    OrdemGalera.Partidas -> if (m.partidasSemana == 1) "1 partida" else "${m.partidasSemana} partidas"
    else -> textoRrSemana(m.rrSemana)
}

/** Os 3 primeiros: o 1º no meio e maior, 2º à esquerda e 3º à direita. */
@Composable
private fun Podio(tres: List<Membro>, ordem: OrdemGalera, cat: CatalogoGalera, aoAbrir: (Membro) -> Unit) {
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
                        textoDaOrdem(m, ordem).removeSuffix(" na semana"),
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
    Surface(color = Cartao, shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Destaque1("Mais subiu", d.subiu?.let { nomeMembro(it) }, d.subiu?.let { "+${it.rrSemana} RR" }, Modifier.weight(1f))
            Destaque1("Mais jogou", d.jogou?.let { nomeMembro(it) }, d.jogou?.let { "${it.partidasSemana} partidas" }, Modifier.weight(1f))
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
