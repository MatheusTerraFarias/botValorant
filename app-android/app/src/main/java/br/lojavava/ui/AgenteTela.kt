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
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import br.lojavava.galera.textoKd
import br.lojavava.galera.textoPct
import br.lojavava.perfil.AgenteInfo
import br.lojavava.perfil.MapaInfo
import br.lojavava.perfil.StatAgenteCompleto
import br.lojavava.perfil.textoHoras
import br.lojavava.perfil.textoMaisMenos
import br.lojavava.perfil.textoNumero
import coil.compose.AsyncImage

/**
 * Estatísticas de um agente (últimos 30 dias): horas, ADR, +/- por round, K/D, HS, vitória %,
 * melhor mapa e os mapas jogados com ele. Tocar num mapa chama [aoAbrirMapa] (partidas no mapa
 * com o agente). Sem dado → "—".
 */
@Composable
fun AgenteTela(
    s: StatAgenteCompleto,
    info: AgenteInfo?,
    mapas: Map<String, MapaInfo>,
    estadoLista: LazyListState,
    aoAbrirMapa: (String) -> Unit,
    aoVoltar: () -> Unit,
    /** Abre a maestria deste agente; null esconde o botão. */
    aoMaestria: (() -> Unit)? = null,
) {
    LazyColumn(
        Modifier.fillMaxSize().background(Fundo),
        state = estadoLista,
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item(key = "topo") {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 8.dp)) {
                IconButton(onClick = aoVoltar) {
                    Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Voltar", tint = Texto)
                }
                Box(Modifier.size(56.dp).clip(RoundedCornerShape(8.dp)).background(CartaoAlto)) {
                    info?.icone?.let {
                        AsyncImage(model = it, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                    }
                }
                Column(Modifier.weight(1f).padding(start = 12.dp)) {
                    Text(
                        nomeAgente(info),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = Texto,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        listOfNotNull(info?.classe?.takeIf { it.isNotBlank() }, partidasTexto(s.partidas)).joinToString(" · "),
                        color = TextoFraco,
                        fontSize = 12.sp,
                    )
                }
                if (aoMaestria != null) TextButton(onClick = aoMaestria) { Text("Maestria", color = Destaque) }
            }
        }
        item(key = "numeros") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    CartaoNumero("Horas", textoHoras(s.horas), Modifier.weight(1f))
                    CartaoNumero("ADR", textoNumero(s.adr), Modifier.weight(1f))
                    CartaoNumero("+/- por round", textoMaisMenos(s.maisMenosPorRound), Modifier.weight(1f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    CartaoNumero("K/D", textoKd(s.kd), Modifier.weight(1f))
                    CartaoNumero("HS", textoPct(s.hs), Modifier.weight(1f))
                    CartaoNumero("Vitórias", textoPct(s.vitorias), Modifier.weight(1f))
                }
            }
        }
        item(key = "titulo-melhor") { TituloEstat("Melhor mapa") }
        val melhor = s.melhorMapa?.let { m -> s.mapas.firstOrNull { it.mapa == m } }
        item(key = "melhor") {
            if (melhor == null) VazioEstat("Sem mapa com resultado") else LinhaMapa(melhor, mapas[melhor.mapa]) { aoAbrirMapa(melhor.mapa) }
        }
        item(key = "titulo-mapas") { TituloEstat("Mapas com o agente") }
        if (s.mapas.isEmpty()) {
            item(key = "mapas-vazio") { VazioEstat() }
        } else {
            items(s.mapas, key = { "mapa-${it.mapa}" }) { LinhaMapa(it, mapas[it.mapa]) { aoAbrirMapa(it.mapa) } }
        }
    }
}

@Composable
private fun CartaoNumero(rotulo: String, valor: String, modifier: Modifier) {
    Surface(color = Cartao, shape = RoundedCornerShape(8.dp), modifier = modifier) {
        Column(Modifier.fillMaxWidth().padding(vertical = 10.dp, horizontal = 6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(valor, color = Texto, fontWeight = FontWeight.Bold, fontSize = 18.sp, maxLines = 1)
            Text(rotulo, color = TextoFraco, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}
