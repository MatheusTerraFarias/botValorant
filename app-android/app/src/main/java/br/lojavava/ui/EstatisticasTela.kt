package br.lojavava.ui

import androidx.compose.foundation.background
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
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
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
import br.lojavava.dados.FonteCatalogoPerfil
import br.lojavava.galera.textoKd
import br.lojavava.galera.textoPct
import br.lojavava.perfil.AgenteInfo
import br.lojavava.perfil.DIAS_ESTATISTICAS
import br.lojavava.perfil.EstadoEstatisticas
import br.lojavava.perfil.MapaInfo
import br.lojavava.perfil.Partida
import br.lojavava.perfil.StatAgente
import br.lojavava.perfil.StatMapa
import br.lojavava.perfil.juntarPartidas
import br.lojavava.perfil.porAgente
import br.lojavava.perfil.porMapa
import br.lojavava.perfil.serieRr
import coil.compose.AsyncImage
import kotlinx.coroutines.CancellationException

private data class CatalogoEstatisticas(
    val agentes: Map<String, AgenteInfo> = emptyMap(),
    val mapas: Map<String, MapaInfo> = emptyMap(),
)

private suspend fun <T> catalogoOuVazio(vazio: T, bloco: suspend () -> T): T = try {
    bloco()
} catch (e: CancellationException) {
    throw e
} catch (_: Exception) {
    vazio
}

/**
 * Perfil > Estatísticas: gráfico de RR das últimas competitivas, e por agente e por mapa
 * (últimos 30 dias), juntando [partidasApp] (as que o Perfil já carregou) com as que o
 * bot guardou no servidor ([estado]). Enquanto o servidor responde, mostra só as do app.
 */
@Composable
fun EstatisticasTela(
    estado: EstadoEstatisticas,
    partidasApp: List<Partida>,
    fontePerfil: FonteCatalogoPerfil,
    aoVoltar: () -> Unit,
) {
    val cat by produceState(CatalogoEstatisticas()) {
        value = CatalogoEstatisticas(
            agentes = catalogoOuVazio(emptyMap()) { fontePerfil.agentes() },
            mapas = catalogoOuVazio(emptyMap()) { fontePerfil.mapas() },
        )
    }
    val servidor = (estado as? EstadoEstatisticas.Pronto)?.servidor.orEmpty()
    val partidas = remember(servidor, partidasApp) { juntarPartidas(servidor, partidasApp, System.currentTimeMillis()) }
    val agentes = remember(partidas) { porAgente(partidas) }
    val mapas = remember(partidas) { porMapa(partidas) }
    val serie = remember(partidas) { serieRr(partidas) }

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
                Column(Modifier.weight(1f)) {
                    Text(
                        "Estatísticas",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = Texto,
                    )
                    Text(
                        "Últimos $DIAS_ESTATISTICAS dias · ${partidas.size} partidas",
                        color = TextoFraco,
                        fontSize = 12.sp,
                    )
                }
                if (estado is EstadoEstatisticas.Carregando) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
            }
        }
        item(key = "titulo-rr") { Subtitulo("Gráfico de RR") }
        item(key = "grafico") { GraficoRr(serie) }
        item(key = "titulo-agentes") { Subtitulo("Por agente") }
        if (agentes.isEmpty()) {
            item(key = "agentes-vazio") { Vazio() }
        } else {
            items(agentes, key = { "agente-${it.agente}" }) { LinhaAgente(it, cat.agentes[it.agente]) }
        }
        item(key = "titulo-mapas") { Subtitulo("Por mapa") }
        if (mapas.isEmpty()) {
            item(key = "mapas-vazio") { Vazio() }
        } else {
            items(mapas, key = { "mapa-${it.mapa}" }) { LinhaMapa(it, cat.mapas[it.mapa]) }
        }
    }
}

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
private fun Vazio() {
    Text(
        "Nenhuma partida nos últimos $DIAS_ESTATISTICAS dias",
        color = TextoFraco,
        fontSize = 13.sp,
        textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth().padding(12.dp),
    )
}

private fun partidasTexto(n: Int) = if (n == 1) "1 partida" else "$n partidas"

@Composable
private fun LinhaAgente(s: StatAgente, info: AgenteInfo?) {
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
                Text(
                    info?.nome?.takeIf { it.isNotBlank() } ?: "Agente",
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
private fun LinhaMapa(s: StatMapa, info: MapaInfo?) {
    Surface(color = Cartao, shape = RoundedCornerShape(8.dp), modifier = Modifier.fillMaxWidth()) {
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
                        info?.nome?.takeIf { it.isNotBlank() } ?: s.mapa.substringAfterLast('/').ifEmpty { "Mapa" },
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
private fun NumeroPequeno(rotulo: String, valor: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(valor, color = Texto, fontWeight = FontWeight.Bold, fontSize = 14.sp, maxLines = 1)
        Text(rotulo, color = TextoFraco, fontSize = 11.sp, maxLines = 1)
    }
}
