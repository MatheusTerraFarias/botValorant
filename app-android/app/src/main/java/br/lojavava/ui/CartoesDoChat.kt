package br.lojavava.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import br.lojavava.galera.Mensagem
import br.lojavava.galera.decimalDe
import br.lojavava.galera.horaDaMensagem
import br.lojavava.galera.inteiroDe
import br.lojavava.galera.simDe
import br.lojavava.galera.textoDe
import br.lojavava.galera.textoElo
import br.lojavava.galera.textoKd
import br.lojavava.perfil.PartidaStat
import br.lojavava.perfil.nomeModo
import br.lojavava.perfil.textoRr
import coil.compose.AsyncImage
import kotlinx.serialization.json.JsonObject

private val LARGURA = 260.dp

/** O catálogo guarda os ids em minúsculas; os do servidor vêm como a Riot mandou. */
private fun JsonObject.idDe(chave: String): String? = textoDe(chave)?.lowercase()

/** Tocar na partida abre o placar; na skin, a skin. Os outros cartões não abrem nada. */
internal fun toqueDoCartao(m: Mensagem, toques: ToquesDoChat): (() -> Unit)? {
    val c = m.cartao ?: return null
    return when (m.tipo) {
        "partida" -> c.textoDe("partida")?.let { id -> { toques.partida(id, c.inteiroDe("rr"), m.conta) } }
        "loja" -> c.idDe("skin")?.let { id -> { toques.skin(id) } }
        else -> null
    }
}

@Composable
internal fun CartaoDoChat(m: Mensagem, cat: CatalogoGalera) {
    val c = m.cartao
    val hora = horaDaMensagem(m.em)
    when {
        c == null -> Text("Mensagem indisponível", color = TextoFraco, fontSize = 13.sp, modifier = Modifier.padding(12.dp))
        m.tipo == "partida" -> CartaoPartida(c, cat, hora)
        m.tipo == "numeros" -> CartaoNumeros(c, cat, hora)
        m.tipo == "maestria" -> CartaoComImagem(cat.agentes[c.idDe("agente")]?.icone, 48.dp, nomeAgente(cat.agentes[c.idDe("agente")]), "Maestria ${c.inteiroDe("nivel") ?: "—"}", hora)
        m.tipo == "loja" -> CartaoLoja(c, cat, hora)
        else -> Text("Atualize o app para ver esta mensagem", color = TextoFraco, fontSize = 13.sp, modifier = Modifier.padding(12.dp))
    }
}

@Composable
private fun Rodape(texto: String, hora: String) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(texto, color = TextoFraco, fontSize = 11.sp)
        Text(hora, color = TextoFraco, fontSize = 11.sp)
    }
}

@Composable
private fun Icone(url: String?, tamanho: Dp) = Box(Modifier.size(tamanho).clip(FormaCartaoPequeno).background(CartaoAlto)) {
    url?.let { AsyncImage(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
}

@Composable
private fun CartaoPartida(c: JsonObject, cat: CatalogoGalera, hora: String) {
    val venceu = c.simDe("venceu")
    val mapa = c.idDe("mapa")
    val info = mapa?.let { cat.mapas[it] }
    val agente = cat.agentes[c.idDe("agente")]
    Column(Modifier.width(LARGURA)) {
        Box(Modifier.fillMaxWidth().height(84.dp).background(CartaoAlto)) {
            (info?.faixa ?: info?.splash)?.let { AsyncImage(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
            // Cores fixas: ficam por cima da arte do mapa, igual nos dois temas.
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0x590B0F14), Color(0xE60B0F14)))))
            Row(Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Icone(agente?.icone, 40.dp)
                Column(Modifier.weight(1f)) {
                    Text(if (venceu == null) "Empate" else if (venceu) "Vitória" else "Derrota", color = if (venceu == null) Color(0xFFECE8E1) else if (venceu) Color(0xFF2EE6C5) else Color(0xFFFF6B78), fontWeight = FontWeight.Bold, fontSize = 17.sp)
                    Text(mapa?.let { nomeMapa(it, info) } ?: "Mapa", color = Color(0xFFECE8E1), fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
        Column(Modifier.padding(horizontal = 12.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Numero("K / D / A", listOf("k", "d", "a").joinToString(" / ") { (c.inteiroDe(it) ?: 0).toString() })
                c.inteiroDe("hs")?.let { Numero("HS", "$it%") }
                if (c.textoDe("fila") == "competitive") c.inteiroDe("rr")?.let { Numero("RR", textoRr(it).removeSuffix(" RR"), corRr(it)) }
            }
            Rodape(c.textoDe("fila")?.let(::nomeModo) ?: "Partida", hora)
        }
    }
}

@Composable
private fun Numero(rotulo: String, valor: String, cor: Color = Texto) = Column {
    Text(valor, color = cor, fontWeight = FontWeight.Bold, fontSize = 17.sp, maxLines = 1)
    Text(rotulo, color = TextoFraco, fontSize = 11.sp)
}

@Composable
private fun CartaoNumeros(c: JsonObject, cat: CatalogoGalera, hora: String) {
    val tier = c.inteiroDe("tier")
    Column(Modifier.width(LARGURA).padding(horizontal = 12.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            tier?.let { cat.tiers[it]?.icone }?.let { AsyncImage(it, null, Modifier.size(28.dp)) }
            Column {
                Text("Minha semana", color = Texto, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                Text(textoElo(tier, c.inteiroDe("rr"), cat::nomeTier), color = TextoFraco, fontSize = 12.sp)
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Numero("K/D", textoKd(c.decimalDe("kd")))
            Numero("HS", c.inteiroDe("hs")?.let { "$it%" } ?: "—")
            Numero("Vitórias", c.inteiroDe("vitorias")?.let { "$it%" } ?: "—")
            Numero("RR", c.inteiroDe("rrSemana")?.let { textoRr(it).removeSuffix(" RR") } ?: "—", corRr(c.inteiroDe("rrSemana") ?: 0))
        }
        Rodape(c.inteiroDe("partidas").let { if (it == 1) "1 partida" else "$it partidas" }, hora)
    }
}

@Composable
private fun CartaoComImagem(imagem: String?, tamanho: Dp, titulo: String, detalhe: String, hora: String) {
    Row(Modifier.width(LARGURA).padding(horizontal = 12.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Icone(imagem, tamanho)
        Column(Modifier.weight(1f)) {
            Text(titulo, color = Texto, fontWeight = FontWeight.Bold, fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Rodape(detalhe, hora)
        }
    }
}

@Composable
private fun CartaoLoja(c: JsonObject, cat: CatalogoGalera, hora: String) {
    val skin = cat.skins[c.idDe("skin")]
    Column(Modifier.width(LARGURA).padding(horizontal = 12.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        AsyncImage(skin?.imagem, null, Modifier.fillMaxWidth().height(80.dp), contentScale = ContentScale.Fit)
        Text(skin?.nome ?: "Skin nova", color = Texto, fontWeight = FontWeight.Bold, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Rodape("Na minha loja · ${c.inteiroDe("preco")?.let(::precoVp) ?: "—"}", hora)
    }
}

/** Manda um cartão para o chat de uma galera, que a pessoa escolhe; null = não está em nenhuma (os botões somem). */
val LocalCompartilhar = staticCompositionLocalOf<((Map<String, Any>) -> Unit)?> { null }

/** Botão de texto "Mandar no chat"; some para quem não está em galera nenhuma. */
@Composable
internal fun BotaoMandarNoChat(campos: Map<String, Any>) {
    val mandar = LocalCompartilhar.current ?: return
    TextButton(onClick = { mandar(campos) }) { Text("Mandar no chat", color = Destaque) }
}

/** Uma opção das listas de escolher. */
internal data class Opcao(val titulo: String, val detalhe: String?, val imagem: String?, val campos: Map<String, Any>)

internal fun opcaoPartida(p: PartidaStat, cat: CatalogoGalera) = Opcao(
    listOfNotNull(p.agente?.let { nomeAgente(cat.agentes[it]) }, p.mapa?.let { nomeMapa(it, cat.mapas[it]) }).joinToString(" · "),
    "${if (p.venceu == null) "Empate" else if (p.venceu) "Vitória" else "Derrota"} · ${p.k}/${p.d}/${p.a} · ${nomeModo(p.fila)}",
    p.agente?.let { cat.agentes[it]?.icone },
    mapOf("tipo" to "partida", "partida" to p.id),
)

/** Janela com uma lista para escolher. [opcoes] null = carregando. */
@Composable
internal fun EscolherOpcao(titulo: String, opcoes: List<Opcao>?, vazio: String, aoFechar: () -> Unit, aoEscolher: (Opcao) -> Unit) {
    AlertDialog(
        onDismissRequest = aoFechar,
        title = { Text(titulo) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                if (opcoes == null) Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
                if (opcoes?.isEmpty() == true) Text(vazio)
                for (o in opcoes.orEmpty()) {
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable { aoEscolher(o) }.padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        o.imagem?.let { AsyncImage(it, null, Modifier.size(width = 56.dp, height = 36.dp), contentScale = ContentScale.Fit) }
                        Column(Modifier.weight(1f)) {
                            Text(o.titulo, color = Texto, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            o.detalhe?.let { Text(it, color = TextoFraco, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = aoFechar) { Text("Cancelar", color = TextoFraco) } },
        containerColor = Cartao,
        titleContentColor = Texto,
        textContentColor = TextoFraco,
    )
}

/** De onde o "+" do chat tira as opções. As listas em null ainda estão carregando. */
internal class FontesDoAnexo(val loja: List<Opcao>?, val maestria: List<Opcao>?, val aoPedirMaestria: () -> Unit, val partidas: suspend () -> List<Opcao>)

/** O "+" do chat: escolhe o tipo de cartão e, se precisar, qual partida, agente ou skin. */
@Composable
internal fun AnexarAoChat(fontes: FontesDoAnexo, aoFechar: () -> Unit, aoEscolher: (Map<String, Any>) -> Unit) {
    var tipo by remember { mutableStateOf<String?>(null) }
    var partidas by remember { mutableStateOf<List<Opcao>?>(null) }
    LaunchedEffect(tipo) {
        if (tipo == "partida") partidas = fontes.partidas()
        if (tipo == "maestria") fontes.aoPedirMaestria()
    }
    val mandar = { o: Opcao -> aoEscolher(o.campos) }
    when (tipo) {
        "partida" -> EscolherOpcao("Qual partida?", partidas, "Nenhuma partida sua chegou ao HavenHub ainda.", aoFechar, mandar)
        "maestria" -> EscolherOpcao("Qual agente?", fontes.maestria, "Não deu para ler a sua maestria agora.", aoFechar, mandar)
        "loja" -> EscolherOpcao("Qual skin?", fontes.loja, "Abra a Loja para carregar as skins de hoje.", aoFechar, mandar)
        else -> EscolherOpcao(
            "Mandar no chat",
            listOf(
                Opcao("Partida", "Uma das suas últimas", null, mapOf("tipo" to "partida")),
                Opcao("Meus números", "K/D, HS, vitórias e elo da semana", null, mapOf("tipo" to "numeros")),
                Opcao("Maestria", "O nível de um agente", null, mapOf("tipo" to "maestria")),
                Opcao("Loja", "Uma skin da sua loja de hoje", null, mapOf("tipo" to "loja")),
            ),
            "",
            aoFechar,
        ) { o -> if (o.campos["tipo"] == "numeros") mandar(o) else tipo = o.campos["tipo"] as String }
    }
}
