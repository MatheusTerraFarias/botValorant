package br.lojavava.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import br.lojavava.dados.FonteCatalogo
import br.lojavava.desejos.normalizar
import br.lojavava.historico.DiaHistorico
import br.lojavava.historico.EstadoHistorico
import br.lojavava.historico.MSG_ERRO_HISTORICO
import br.lojavava.historico.MSG_HISTORICO_VAZIO
import br.lojavava.historico.dataCurta
import br.lojavava.historico.jaVieram
import br.lojavava.historico.maisApareceram
import br.lojavava.historico.quandoFoi
import br.lojavava.loja.SkinDetalhe
import br.lojavava.perfil.FUSO_GRUPO
import coil.compose.AsyncImage
import kotlinx.coroutines.CancellationException
import java.time.LocalDate

/** Uma skin pequena do dia: id do nível 1 e o texto do preço. */
private data class Miniatura(val id: String, val preco: String)

/**
 * "Histórico da loja" (aberto pelo cartão do Perfil): as skins que mais apareceram e as
 * lojas dos últimos dias (guardadas pelo bot). Tocar numa skin abre a tela dela;
 * [aoVoltar] mostra a seta de voltar.
 */
@Composable
fun HistoricoTela(
    estado: EstadoHistorico,
    catalogo: FonteCatalogo,
    aoAbrirSkin: (String) -> Unit,
    aoTentarDeNovo: () -> Unit,
    aoVoltar: (() -> Unit)? = null,
) {
    // O catálogo só dá nome e imagem; se falhar, as miniaturas ficam sem imagem.
    val skins by produceState<Map<String, SkinDetalhe>>(emptyMap()) {
        value = try {
            catalogo.detalhes()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            emptyMap()
        }
    }

    Column(Modifier.fillMaxSize().background(Fundo)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(start = if (aoVoltar != null) 0.dp else 16.dp, end = 16.dp, top = if (aoVoltar != null) 8.dp else 16.dp, bottom = 8.dp),
        ) {
            if (aoVoltar != null) {
                IconButton(onClick = aoVoltar) {
                    Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Voltar", tint = Texto)
                }
            }
            Text(
                "Histórico da loja",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = Texto,
            )
        }
        when (estado) {
            EstadoHistorico.Carregando ->
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            EstadoHistorico.Erro -> Column(
                Modifier.fillMaxSize().padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(MSG_ERRO_HISTORICO, color = TextoFraco, textAlign = TextAlign.Center)
                Button(onClick = aoTentarDeNovo) { Text("Tentar de novo") }
            }
            is EstadoHistorico.Pronto -> if (estado.dias.isEmpty()) {
                Text(
                    MSG_HISTORICO_VAZIO,
                    color = TextoFraco,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(24.dp),
                )
            } else {
                ListaHistorico(estado.dias, skins, aoAbrirSkin)
            }
        }
    }
}

@Composable
private fun ListaHistorico(dias: List<DiaHistorico>, skins: Map<String, SkinDetalhe>, aoAbrirSkin: (String) -> Unit) {
    val top = remember(dias) { maisApareceram(dias) }
    val vistas = remember(dias) { jaVieram(dias) }
    var termo by rememberSaveable { mutableStateOf("") }
    val hoje = LocalDate.now(FUSO_GRUPO).toString()
    CampoBusca(termo, { termo = it }, "Buscar skin que já veio")
    if (termo.isNotBlank()) {
        val alvo = normalizar(termo)
        val achadas = remember(vistas, skins, alvo) { vistas.filter { normalizar(nomeSkin(skins[it.id])).contains(alvo) } }
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (achadas.isEmpty()) {
                item(key = "nada") { Text("Nenhuma skin com esse nome veio desde ${dataCurta(dias.last().data)}", color = TextoFraco, fontSize = 14.sp) }
            }
            items(achadas, key = { it.id }) { v ->
                LinhaTop(skins[v.id], v.vezes, "Última vez: ${quandoFoi(v.ultima, hoje)}") { aoAbrirSkin(v.id) }
            }
        }
        return
    }
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (top.isNotEmpty()) {
            item(key = "titulo-top") { Subtitulo("Mais apareceram") }
            items(top, key = { "top-${it.first}" }) { (id, vezes) ->
                LinhaTop(skins[id], vezes, "Última vez: ${quandoFoi(vistas.first { it.id == id }.ultima, hoje)}") { aoAbrirSkin(id) }
            }
            item(key = "titulo-dias") { Subtitulo("Últimos dias") }
        }
        items(dias, key = { "dia-${it.data}" }) { d ->
            CartaoDia(d, skins, aoAbrirSkin)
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
private fun LinhaTop(skin: SkinDetalhe?, vezes: Int, quando: String, aoTocar: () -> Unit) {
    Surface(color = Cartao, shape = FormaCartaoPequeno) {
        Row(
            Modifier.fillMaxWidth().clickable(onClick = aoTocar).padding(8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(Modifier.size(width = 88.dp, height = 44.dp), contentAlignment = Alignment.Center) {
                Imagem(skin)
            }
            Column(Modifier.weight(1f)) {
                Text(nomeSkin(skin), color = Texto, fontSize = 14.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(quando, color = TextoFraco, fontSize = 13.sp)
            }
            Text(if (vezes == 1) "1 vez" else "$vezes vezes", color = TextoFraco, fontSize = 13.sp)
        }
    }
}

@Composable
private fun CartaoDia(dia: DiaHistorico, skins: Map<String, SkinDetalhe>, aoAbrirSkin: (String) -> Unit) {
    Surface(color = Cartao, shape = FormaCartaoPequeno) {
        Column(Modifier.fillMaxWidth().padding(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(dataCurta(dia.data), color = Texto, fontWeight = FontWeight.Bold, fontSize = 14.sp)
            Grade(dia.diaria.map { Miniatura(it.id, precoVp(it.preco)) }, skins, aoAbrirSkin)
            val mercado = dia.mercado
            if (!mercado.isNullOrEmpty()) {
                Text("Mercado noturno", color = TextoFraco, fontSize = 12.sp)
                Grade(
                    mercado.map { Miniatura(it.id, "${precoVp(it.preco)} (-${it.desconto}%)") },
                    skins,
                    aoAbrirSkin,
                )
            }
        }
    }
}

/** Miniaturas em linhas de 4. */
@Composable
private fun Grade(itens: List<Miniatura>, skins: Map<String, SkinDetalhe>, aoAbrirSkin: (String) -> Unit) {
    itens.chunked(4).forEach { linha ->
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            linha.forEach { m ->
                MiniaturaSkin(skins[m.id], m.preco, Modifier.weight(1f)) { aoAbrirSkin(m.id) }
            }
            repeat(4 - linha.size) { Spacer(Modifier.weight(1f)) }
        }
    }
}

@Composable
private fun MiniaturaSkin(skin: SkinDetalhe?, preco: String, modifier: Modifier, aoTocar: () -> Unit) {
    Column(
        modifier.clickable(onClick = aoTocar).padding(2.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.fillMaxWidth().height(36.dp), contentAlignment = Alignment.Center) { Imagem(skin) }
        Text(
            nomeSkin(skin),
            color = Texto,
            fontSize = 11.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
        )
        Text(preco, color = TextoFraco, fontSize = 10.sp, maxLines = 1, textAlign = TextAlign.Center)
    }
}

@Composable
private fun Imagem(skin: SkinDetalhe?) {
    skin?.imagem?.let {
        AsyncImage(
            model = it,
            contentDescription = null,
            contentScale = ContentScale.Fit,
            modifier = Modifier.fillMaxSize(),
        )
    }
}

private fun nomeSkin(skin: SkinDetalhe?): String = skin?.nome?.takeIf { it.isNotBlank() } ?: "Skin nova"
