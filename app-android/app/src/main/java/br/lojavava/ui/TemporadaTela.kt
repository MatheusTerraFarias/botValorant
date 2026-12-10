package br.lojavava.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import br.lojavava.dados.FonteCatalogoPerfil
import br.lojavava.galera.textoKd
import br.lojavava.galera.textoPct
import br.lojavava.loja.Ato
import br.lojavava.perfil.AgenteInfo
import br.lojavava.perfil.EstadoAto
import br.lojavava.perfil.mesclarPartidas
import br.lojavava.perfil.EstadoEstatisticas
import br.lojavava.perfil.Partida
import br.lojavava.perfil.StatAgenteCompleto
import br.lojavava.perfil.juntarPartidas
import br.lojavava.perfil.porAgenteCompleto
import br.lojavava.perfil.porAto
import br.lojavava.perfil.textoNumero
import br.lojavava.perfil.textoRr
import coil.compose.AsyncImage
import kotlinx.coroutines.CancellationException

/** Nome do ato ("E9 · Ato 3"); uuid fora do catálogo → "Ato desconhecido". */
internal fun nomeAto(temporada: String, atos: Map<String, Ato>): String =
    atos[temporada.lowercase()]?.nome?.takeIf { it.isNotBlank() } ?: "Ato desconhecido"

/** Linha de chips que rola de lado; [selecionado] null = o chip "Todos"-like de valor null. */
@Composable
internal fun <T> ChipsLinha(opcoes: List<Pair<T, String>>, selecionado: T, aoEscolher: (T) -> Unit) {
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        for ((valor, rotulo) in opcoes) {
            FilterChip(selected = valor == selecionado, onClick = { aoEscolher(valor) }, label = { Text(rotulo) })
        }
    }
}

/**
 * Perfil > Temporada: escolha um ato (o mais novo vem marcado) e veja partidas, vitórias, K/D, HS,
 * ADR, RR do ato e os 3 agentes mais jogados nele. Junta servidor + as do app + as que [ato] baixou
 * direto da Riot ([carregarAto] pede o ato escolhido; sem corte de dias, vale o começo do ato).
 */
@Composable
fun TemporadaTela(
    estado: EstadoEstatisticas,
    partidasApp: List<Partida>,
    fontePerfil: FonteCatalogoPerfil,
    ato: EstadoAto,
    carregarAto: (uuid: String?, conhecidos: Set<String>) -> Unit,
    aoVoltar: () -> Unit,
) {
    BackHandler(onBack = aoVoltar)
    val cat by produceState(Pair(emptyMap<String, Ato>(), emptyMap<String, AgenteInfo>())) {
        val atos = try { fontePerfil.atos() } catch (e: CancellationException) { throw e } catch (_: Exception) { emptyMap() }
        val agentes = try { fontePerfil.agentes() } catch (e: CancellationException) { throw e } catch (_: Exception) { emptyMap() }
        value = atos to agentes
    }
    val servidor = (estado as? EstadoEstatisticas.Pronto)?.servidor.orEmpty()
    val conhecidas = remember(servidor, partidasApp) {
        juntarPartidas(servidor, partidasApp, System.currentTimeMillis(), dias = null)
    }
    val partidas = remember(conhecidas, ato.partidas) { mesclarPartidas(conhecidas, ato.partidas) }
    val atos = remember(partidas) { porAto(partidas) }
    var escolhido by rememberSaveable { mutableStateOf<String?>(null) }
    val atual = atos.firstOrNull { it.temporada == escolhido } ?: atos.firstOrNull()
    val pronto = estado is EstadoEstatisticas.Pronto
    LaunchedEffect(pronto, atual?.temporada) {
        if (pronto) carregarAto(atual?.temporada, conhecidas.map { it.id }.toSet())
    }
    val agentes = remember(partidas, atual) {
        porAgenteCompleto(partidas.filter { it.temporada == atual?.temporada }).take(3)
    }

    LazyColumn(
        Modifier.fillMaxSize().background(Fundo),
        state = rememberLazyListState(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item(key = "topo") {
            TopoSubtela("Temporada", "Todas as partidas, por ato", aoVoltar) {
                if (estado is EstadoEstatisticas.Carregando) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
            }
        }
        if (ato.carregando || ato.aviso != null) {
            item(key = "progresso") {
                Text(
                    ato.aviso ?: if (ato.total > 0) "Carregando partidas do ato… ${ato.feito}/${ato.total}" else "Carregando partidas do ato…",
                    color = TextoFraco,
                    fontSize = 12.sp,
                )
            }
        }
        if (atual == null) {
            if (!ato.carregando) item(key = "vazio") { VazioEstat("Sem partidas neste ato") }
            return@LazyColumn
        }
        item(key = "atos") {
            ChipsLinha(atos.map { it.temporada to nomeAto(it.temporada, cat.first) }, atual.temporada) { escolhido = it }
        }
        item(key = "resumo") {
            Surface(color = Cartao, shape = RoundedCornerShape(8.dp), modifier = Modifier.fillMaxWidth()) {
                Row(
                    Modifier.fillMaxWidth().padding(12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    NumeroPequeno("Partidas", atual.partidas.toString())
                    NumeroPequeno("Vitórias", textoPct(atual.vitorias))
                    NumeroPequeno("K/D", textoKd(atual.kd))
                    NumeroPequeno("HS", textoPct(atual.hs))
                    NumeroPequeno("ADR", textoNumero(atual.adr))
                    NumeroPequeno("RR", atual.rr?.let { textoRr(it) } ?: "—")
                }
            }
        }
        item(key = "nota") { Text("Partidas antigas sem detalhes não entram no ADR.", color = TextoFraco, fontSize = 12.sp) }
        item(key = "titulo-agentes") { TituloEstat("Top agentes do ato") }
        items(agentes, key = { "agente-${it.agente}" }) { LinhaAgenteAto(it, cat.second[it.agente]) }
    }
}

@Composable
private fun LinhaAgenteAto(s: StatAgenteCompleto, info: AgenteInfo?) {
    Surface(color = Cartao, shape = RoundedCornerShape(8.dp), modifier = Modifier.fillMaxWidth()) {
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
                Text(nomeAgente(info), color = Texto, fontWeight = FontWeight.Bold, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(partidasTexto(s.partidas), color = TextoFraco, fontSize = 12.sp)
            }
            NumeroPequeno("Vitórias", textoPct(s.vitorias))
            NumeroPequeno("K/D", textoKd(s.kd))
        }
    }
}
