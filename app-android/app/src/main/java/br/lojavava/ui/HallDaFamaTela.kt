package br.lojavava.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import br.lojavava.galera.Membro
import br.lojavava.galera.PartidaMembro
import br.lojavava.galera.nomeMembro
import br.lojavava.perfil.Colocado
import br.lojavava.perfil.PartidaStat
import br.lojavava.perfil.PremioMes
import br.lojavava.perfil.doServidor
import br.lojavava.perfil.mesesComPartidas
import br.lojavava.perfil.premiosDoMes
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import java.time.YearMonth
import java.time.format.TextStyle
import java.util.Locale

/** "dezembro de 2026". */
internal fun nomeDoMes(mes: YearMonth): String =
    mes.month.getDisplayName(TextStyle.FULL, Locale("pt", "BR")) + " de " + mes.year

/**
 * Galera > Hall da fama: os campeões de cada mês (mais RR, mais partidas, melhor K/D, mais vitórias e mais
 * tempo de jogo) a partir das partidas que o bot guardou de cada um. Escolha o mês nos chips; o mais novo
 * vem marcado. Carrega as partidas de todos de uma vez ao abrir; quem o painel não entrega fica de fora.
 */
@Composable
internal fun HallDaFamaTela(
    membros: List<Membro>,
    cat: CatalogoGalera,
    partidasDe: suspend (conta: String) -> List<PartidaMembro>?,
    aoVoltar: () -> Unit,
) {
    BackHandler(onBack = aoVoltar)
    val dados by produceState<Map<Membro, List<PartidaStat>>?>(null, membros) {
        value = try {
            coroutineScope {
                membros.map { m -> async { m to partidasDe(m.id).orEmpty().map(::doServidor) } }.awaitAll()
            }.toMap()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            emptyMap()
        }
    }
    var escolhido by rememberSaveable { mutableStateOf<String?>(null) }
    Column(Modifier.fillMaxSize().background(Fundo).padding(horizontal = 16.dp)) {
        TopoSubtela("Hall da fama", "Os campeões de cada mês", aoVoltar)
        val d = dados
        if (d == null) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            return@Column
        }
        val meses = remember(d) { mesesComPartidas(d) }
        if (meses.isEmpty()) {
            Text(
                "Ainda não há partidas guardadas para montar o Hall da fama",
                color = TextoFraco,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(24.dp),
            )
            return@Column
        }
        val mes = meses.firstOrNull { it.toString() == escolhido } ?: meses.first()
        val premios = remember(d, mes) { premiosDoMes(d, mes) }
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(top = 8.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item(key = "meses") {
                ChipsLinha(meses.map { it.toString() to nomeDoMes(it).replaceFirstChar { c -> c.uppercase() } }, mes.toString()) { escolhido = it }
            }
            if (mes == YearMonth.now()) {
                item(key = "andamento") { Text("Mês em andamento: os prêmios ainda mudam", color = TextoFraco, fontSize = 12.sp) }
            }
            if (premios.isEmpty()) {
                item(key = "vazio") {
                    Text("Nenhum prêmio neste mês", color = TextoFraco, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(24.dp))
                }
            }
            items(premios, key = { "premio-${it.titulo}" }) { PremioCartao(it, cat) }
            item(key = "nota") {
                Text(
                    "Conta as partidas que o bot guardou de cada um (o painel entrega até 120 dias).",
                    color = TextoFraco,
                    fontSize = 11.sp,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
        }
    }
}

@Composable
private fun PremioCartao(p: PremioMes, cat: CatalogoGalera) {
    Surface(color = Cartao, shape = FormaCartao, modifier = Modifier.entrada().fillMaxWidth().faixaDestaque()) {
        Column(Modifier.fillMaxWidth().padding(start = 16.dp, top = 12.dp, end = 12.dp, bottom = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Column {
                Text(p.titulo.uppercase(), color = Texto, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                Text(p.regra, color = TextoFraco, fontSize = 11.sp)
            }
            p.ranking.forEachIndexed { i, c -> LinhaColocado(i, c, cat) }
        }
    }
}

private val MEDALHAS = listOf(Color(0xFFE6B84A), Color(0xFFB9C1EE), Color(0xFFD9955F))

@Composable
private fun LinhaColocado(i: Int, c: Colocado, cat: CatalogoGalera) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(CartaoAlto.copy(alpha = 0.5f)).padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(
            "${i + 1}º",
            color = Color(0xFF0B1015),
            fontWeight = FontWeight.Bold,
            fontSize = 11.sp,
            modifier = Modifier.clip(RoundedCornerShape(6.dp)).background(MEDALHAS[i.coerceAtMost(2)]).padding(horizontal = 7.dp, vertical = 1.dp),
        )
        ArteCard(cat.card(c.membro), 32.dp)
        Text(
            nomeMembro(c.membro) + if (c.membro.voce) " (você)" else "",
            color = Texto,
            fontWeight = if (i == 0) FontWeight.Bold else FontWeight.Normal,
            fontSize = 14.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Text(c.valor, color = if (i == 0) Destaque else Texto, fontWeight = FontWeight.Bold, fontSize = 14.sp)
    }
}
