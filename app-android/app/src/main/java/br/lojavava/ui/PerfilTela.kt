package br.lojavava.ui

import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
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
import coil.compose.AsyncImage

private val CorVitoria = Color(0xFF3CCB8F)

/**
 * Aba "Perfil": saldo completo, elo do ato e as últimas 10 partidas (aparecem uma a uma).
 * Cada parte carrega e falha sozinha. [carteiraDaLoja] tem prioridade sobre a lida aqui.
 */
@Composable
fun PerfilTela(
    estado: EstadoPerfil,
    carteiraDaLoja: Carteira?,
    aoReconectar: () -> Unit,
    aoAtualizar: () -> Unit,
) {
    LazyColumn(
        Modifier.fillMaxSize().background(Fundo),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item(key = "titulo") {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "Perfil",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = Texto,
                    modifier = Modifier.weight(1f),
                )
                TextButton(onClick = aoAtualizar) { Text("Atualizar", color = Vermelho) }
            }
        }
        item(key = "saldo") {
            CartaoSaldo(carteiraDaLoja ?: estado.carteira, carteiraDaLoja == null && estado.carteiraFalhou)
        }
        item(key = "elo") { CartaoElo(estado.elo, estado.tiers, aoReconectar) }
        item(key = "titulo-partidas") { Subtitulo("Últimas partidas") }
        when (val p = estado.partidas) {
            EstadoPartidas.Carregando -> item(key = "partidas-carregando") { Carregando() }
            EstadoPartidas.Erro -> item(key = "partidas-erro") { Aviso("Partidas indisponíveis agora") }
            EstadoPartidas.LoginExpirou -> item(key = "partidas-login") { LoginExpirou(aoReconectar) }
            is EstadoPartidas.Prontas -> if (p.ids.isEmpty()) {
                item(key = "partidas-vazio") { Aviso("Nenhuma partida recente") }
            } else {
                items(p.ids, key = { "partida-$it" }) { id ->
                    if (id in p.detalhes) LinhaPartida(p.detalhes[id]) else LinhaPartidaCarregando()
                }
            }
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
private fun CartaoSaldo(c: Carteira?, falhou: Boolean) {
    Surface(color = Cartao, shape = RoundedCornerShape(8.dp)) {
        Box(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp)) {
            when {
                c != null -> Row(Modifier.fillMaxWidth()) {
                    Moeda("VP", milhar(c.vp), Modifier.weight(1f))
                    Moeda("Radianita", milhar(c.radianita), Modifier.weight(1f))
                    Moeda("Kingdom Credits", milhar(c.kc), Modifier.weight(1f))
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
private fun LinhaPartida(p: Partida?) {
    Surface(color = Cartao, shape = RoundedCornerShape(8.dp)) {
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
            true -> CorVitoria
            false -> Vermelho
            null -> TextoFraco
        }
        val resultado = when (p.venceu) {
            true -> "Vitória"
            false -> "Derrota"
            null -> "—"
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
                    Text("${p.k}/${p.d}/${p.a}", color = Texto, fontSize = 12.sp)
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
