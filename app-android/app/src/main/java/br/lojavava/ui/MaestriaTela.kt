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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import br.lojavava.dados.FonteCatalogo
import br.lojavava.dados.FonteCatalogoPerfil
import br.lojavava.loja.Item
import br.lojavava.perfil.AgenteInfo
import br.lojavava.perfil.EstadoMaestria
import br.lojavava.perfil.Maestria
import br.lojavava.perfil.NivelMaestria
import br.lojavava.perfil.tipoRecompensa
import coil.compose.AsyncImage
import kotlinx.coroutines.CancellationException

/**
 * Maestria dos agentes: lista (nível, barra, XP para o próximo), do nível mais alto ao mais baixo;
 * tocar abre o agente com os prêmios que faltam liberar (e o custo em Créditos do Reino).
 * [agenteInicial] abre direto um agente (vindo da tela do agente); aí o voltar sai da maestria.
 */
@Composable
fun MaestriaTela(
    estado: EstadoMaestria,
    fontePerfil: FonteCatalogoPerfil,
    fonteItens: FonteCatalogo,
    aoCarregar: () -> Unit,
    aoTentar: () -> Unit,
    aoReconectar: () -> Unit,
    aoVoltar: () -> Unit,
    agenteInicial: String? = null,
) {
    LaunchedEffect(estado) { if (estado is EstadoMaestria.Carregando) aoCarregar() }
    val agentes by produceState(emptyMap<String, AgenteInfo>()) { value = ouVazio { fontePerfil.agentes() } }
    val itens by produceState(emptyMap<String, Item>()) {
        value = ouVazio { fonteItens.acessorios() } + ouVazio { fonteItens.skins() }
    }
    var aberto by rememberSaveable { mutableStateOf(agenteInicial?.lowercase()) }
    val lista = (estado as? EstadoMaestria.Pronta)?.lista.orEmpty()
    val m = aberto?.let { id -> lista.firstOrNull { it.agente == id } }
    val voltarDoAgente = { if (agenteInicial != null) aoVoltar() else aberto = null }
    if (aberto != null && agenteInicial == null) BackHandler { aberto = null }

    LazyColumn(
        Modifier.fillMaxSize().background(Fundo),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (m != null) {
            item(key = "topo-agente") {
                TopoSubtela("Maestria · ${nomeAgente(agentes[m.agente])}", textoNivel(m), voltarDoAgente) {
                    m.maestria?.takeIf { it > 0 }?.let { BotaoMandarNoChat(mapOf("tipo" to "maestria", "agente" to m.agente, "nivel" to it)) }
                }
            }
            item(key = "barra") { BarraMaestria(m) }
            if (m.faltando.isEmpty()) {
                item(key = "completa") { VazioEstat("Você já tem todos os prêmios desse agente") }
            } else {
                item(key = "titulo-falta") {
                    TituloEstat(if (m.kcFalta > 0) "Falta liberar · ${milhar(m.kcFalta)} KC" else "Falta liberar")
                }
                items(m.faltando.indices.toList(), key = { "falta-$it" }) { i ->
                    LinhaPremio(m.faltando[i], m.faltando[i].numero, itens, liberado = false)
                }
            }
            if (m.liberados.isNotEmpty()) {
                item(key = "liberados") {
                    var ver by rememberSaveable { mutableStateOf(false) }
                    TextButton(onClick = { ver = !ver }) {
                        Text((if (ver) "Esconder" else "Ver") + " liberados (${m.liberados.size})", color = Destaque)
                    }
                    if (ver) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            m.liberados.forEach { n -> LinhaPremio(n, n.numero, itens, liberado = true) }
                        }
                    }
                }
            }
            return@LazyColumn
        }
        item(key = "topo") { TopoSubtela("Maestria", "Nível e prêmios de cada agente", aoVoltar) }
        when (estado) {
            EstadoMaestria.Carregando -> item(key = "carregando") {
                Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            }
            EstadoMaestria.Erro -> item(key = "erro") {
                Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                    VazioEstat("Maestria indisponível agora")
                    TextButton(onClick = aoTentar) { Text("Tentar de novo", color = Destaque) }
                }
            }
            EstadoMaestria.LoginExpirou -> item(key = "login") {
                Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                    VazioEstat("Seu login expirou")
                    Button(onClick = aoReconectar) { Text("Entrar de novo") }
                }
            }
            is EstadoMaestria.Pronta -> if (lista.isEmpty()) {
                item(key = "vazio") { VazioEstat("Nenhum contrato de agente") }
            } else {
                items(lista, key = { "agente-${it.agente}" }) { a -> LinhaMaestria(a, agentes[a.agente]) { aberto = a.agente } }
            }
        }
    }
}

// O progresso do contrato antigo vem zerado para quem usa a maestria nova: com ela, só o nível.
private fun textoNivel(m: Maestria): String = m.maestria?.let { "Maestria $it" + (m.maestriaAto?.let { a -> " · neste ato: $a" } ?: "") }
    ?: ("Nível ${m.nivel}/${m.total}" + (m.xpFalta?.let { " · faltam ${milhar(it)} XP" } ?: " · completa"))

@Composable
private fun BarraMaestria(m: Maestria) {
    if (m.maestria != null) return
    LinearProgressIndicator(
        progress = { if (m.total == 0) 1f else m.nivel.toFloat() / m.total },
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        color = Destaque,
        trackColor = CartaoAlto,
    )
}

@Composable
private fun LinhaMaestria(m: Maestria, info: AgenteInfo?, aoTocar: () -> Unit) {
    Surface(color = Cartao, shape = FormaCartaoPequeno, modifier = Modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().clickable(onClick = aoTocar).padding(10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(Modifier.size(44.dp).clip(RoundedCornerShape(8.dp)).background(CartaoAlto)) {
                info?.icone?.let { AsyncImage(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
            }
            Column(Modifier.weight(1f)) {
                Text(nomeAgente(info), color = Texto, fontWeight = FontWeight.Bold, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(textoNivel(m), color = TextoFraco, fontSize = 12.sp)
                BarraMaestria(m)
            }
        }
    }
}

@Composable
private fun LinhaPremio(n: NivelMaestria, nivel: Int, itens: Map<String, Item>, liberado: Boolean) {
    val tipo = tipoRecompensa(n.tipo, n.uuid)
    val item = itens[n.uuid]
    val nome = when {
        n.tipo == "Currency" -> "${milhar(n.quantidade)} $tipo"
        else -> item?.nome?.takeIf { it.isNotBlank() } ?: tipo
    }
    Surface(color = Cartao, shape = FormaCartaoPequeno, modifier = Modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().padding(10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(Modifier.size(56.dp).clip(RoundedCornerShape(8.dp)).background(CartaoAlto), contentAlignment = Alignment.Center) {
                val img = item?.imagem
                if (img != null) {
                    AsyncImage(img, null, Modifier.fillMaxSize().padding(4.dp), contentScale = ContentScale.Fit)
                } else {
                    Text(tipo.take(1), color = TextoFraco, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                }
            }
            Column(Modifier.weight(1f)) {
                Text(nome, color = Texto, fontWeight = FontWeight.Bold, fontSize = 14.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text("Nível $nivel · $tipo", color = TextoFraco, fontSize = 12.sp)
            }
            Text(
                when {
                    liberado -> "Liberado"
                    n.custoKc != null && n.custoKc > 0 -> "${milhar(n.custoKc)} KC"
                    else -> "${milhar(n.xp)} XP"
                },
                color = if (liberado) TextoFraco else Destaque,
                fontWeight = FontWeight.Bold,
                fontSize = 12.sp,
            )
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
