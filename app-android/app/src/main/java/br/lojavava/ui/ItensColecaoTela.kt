package br.lojavava.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import br.lojavava.colecao.TipoItem
import br.lojavava.colecao.itensDoTipo
import br.lojavava.loja.Item
import coil.compose.AsyncImage
import kotlinx.coroutines.CancellationException

private sealed interface EstadoItens {
    data object Carregando : EstadoItens
    data object Falhou : EstadoItens
    data class Pronto(val ids: Set<String>, val catalogo: Map<String, Item>) : EstadoItens
}

/**
 * Coleção > Chaveiros, Cards ou Títulos: o que a pessoa tem desse tipo, com busca. [cabecalho] são os chips da
 * Coleção; [carregarIds] lê os ids do tipo na Riot e [carregarCatalogo] traz nomes e imagens; tocar abre a inspeção
 * (títulos não têm imagem, então só mostram o texto).
 */
@Composable
fun ItensColecaoTela(
    tipo: TipoItem,
    cabecalho: @Composable () -> Unit,
    carregarIds: suspend (TipoItem) -> Set<String>,
    dir: Int,
    carregarCatalogo: suspend () -> Map<String, Item>,
    aoAbrir: (id: String, tipoId: String) -> Unit,
) {
    val estado by produceState<EstadoItens>(EstadoItens.Carregando, tipo) {
        value = EstadoItens.Carregando
        value = try {
            EstadoItens.Pronto(carregarIds(tipo), carregarCatalogo())
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            EstadoItens.Falhou
        }
    }
    var termo by rememberSaveable(tipo) { mutableStateOf("") }
    Column(Modifier.fillMaxSize().background(Fundo)) {
        cabecalho()
        Column(Modifier.fillMaxSize().entradaLateral(tipo, dir)) {
        when (val e = estado) {
            EstadoItens.Carregando -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            EstadoItens.Falhou -> Text(
                "Não deu para carregar seus ${tipo.plural} agora.",
                color = TextoFraco,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(24.dp),
            )
            is EstadoItens.Pronto -> {
                val todos = remember(e) { itensDoTipo(e.ids, e.catalogo) }
                val lista = remember(e, termo) { itensDoTipo(e.ids, e.catalogo, termo) }
                Text(
                    "${todos.size} ${tipo.plural}",
                    color = TextoFraco, fontSize = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp,
                    modifier = Modifier.padding(horizontal = 16.dp),
                )
                CampoBusca(termo, { termo = it }, "Buscar ${tipo.rotulo.lowercase()}")
                if (lista.isEmpty()) {
                    Text(
                        if (todos.isEmpty()) "Você ainda não tem ${tipo.plural}" else "Nada com esse nome.",
                        color = TextoFraco, textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth().padding(top = 24.dp),
                    )
                } else when (tipo) {
                    TipoItem.Chaveiro -> GradeChaveiros(lista) { aoAbrir(it, tipo.id) }
                    TipoItem.Card -> ListaCards(lista) { aoAbrir(it, tipo.id) }
                    TipoItem.Titulo -> ListaTitulos(lista) { aoAbrir(it, tipo.id) }
                }
            }
        }
        }
    }
}

@Composable
private fun GradeChaveiros(lista: List<Pair<String, Item>>, aoAbrir: (String) -> Unit) {
    LazyVerticalGrid(
        columns = GridCells.Fixed(3),
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 16.dp, top = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items(lista, key = { it.first }) { (id, item) ->
            Surface(color = Cartao, shape = FormaCartaoPequeno, modifier = Modifier.entrada().clip(FormaCartaoPequeno).clickable { aoAbrir(id) }) {
                Column(Modifier.padding(8.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Box(Modifier.fillMaxWidth().aspectRatio(1f).clip(FormaCartaoPequeno).background(CartaoAlto)) {
                        AsyncImage(model = item.imagem, contentDescription = item.nome, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize().padding(6.dp))
                    }
                    Text(item.nome, color = Texto, fontSize = 11.sp, maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center, minLines = 2)
                }
            }
        }
    }
}

@Composable
private fun ListaCards(lista: List<Pair<String, Item>>, aoAbrir: (String) -> Unit) {
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 16.dp, top = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        items(lista, key = { it.first }) { (id, item) ->
            Surface(color = Cartao, shape = FormaCartao, modifier = Modifier.entrada().fillMaxWidth().clip(FormaCartao).clickable { aoAbrir(id) }) {
                Box(Modifier.fillMaxWidth().aspectRatio(3.2f)) {
                    AsyncImage(model = item.imagem, contentDescription = item.nome, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xCC000000)))))
                    Box(Modifier.fillMaxSize().faixaDestaque())
                    Text(
                        item.nome.uppercase(), color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp, letterSpacing = 0.8.sp,
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.align(Alignment.BottomStart).padding(start = 14.dp, end = 12.dp, bottom = 8.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun ListaTitulos(lista: List<Pair<String, Item>>, aoAbrir: (String) -> Unit) {
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 16.dp, top = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        items(lista, key = { it.first }) { (id, item) ->
            Surface(color = Cartao, shape = FormaCartaoPequeno, modifier = Modifier.entrada().fillMaxWidth().clip(FormaCartaoPequeno).clickable { aoAbrir(id) }) {
                Text(item.nome, color = Texto, fontWeight = FontWeight.Bold, fontSize = 14.sp, modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp))
            }
        }
    }
}
