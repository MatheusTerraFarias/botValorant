package br.lojavava.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridItemSpanScope
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import br.lojavava.dados.FonteCatalogo
import br.lojavava.dados.FontePacotes
import br.lojavava.dados.FontePrecos
import br.lojavava.desejos.Pacote
import br.lojavava.desejos.agruparPacotes
import br.lojavava.desejos.filtrarPacotes
import br.lojavava.desejos.textoPacote
import br.lojavava.loja.SkinDetalhe
import coil.compose.AsyncImage
import kotlinx.coroutines.CancellationException

/**
 * Catálogo da aba. [falhou] = sem skins (só uma linha de aviso);
 * [semPacotes] = temas/bundles falharam (tudo cai em "Outras").
 */
private data class CatalogoDesejos(
    val skins: Map<String, SkinDetalhe>,
    val pacotes: List<Pacote>,
    val falhou: Boolean,
    val semPacotes: Boolean,
)

private suspend fun <T> ouNull(bloco: suspend () -> T): T? = try {
    bloco()
} catch (e: CancellationException) {
    throw e
} catch (_: Exception) {
    null
}

/**
 * Aba "Desejos": "Suas marcadas" no topo, a busca e a grade de pacotes (linhas de skin).
 * Tocar num pacote abre [PacoteTela]; tocar numa skin abre a tela dela. Skins de passe
 * (prêmio de contrato) não entram nos pacotes nem na busca, mas seguem em "Suas marcadas".
 */
@Composable
fun DesejosTela(
    desejos: Set<String>,
    catalogo: FonteCatalogo,
    fontePacotes: FontePacotes,
    aoAbrirSkin: (String) -> Unit,
    aoAlternar: (String) -> Unit,
    aoDesejarPacote: (List<String>) -> Unit,
    /** Preço estimado das skins (para o total do pacote) e R$ por VP (null → sem reais). */
    fontePrecos: FontePrecos? = null,
    taxaVp: Double? = null,
) {
    // Só para o total do pacote; falhou → o pacote não mostra total.
    val precos by produceState<Map<String, Int>>(emptyMap(), fontePrecos) {
        value = fontePrecos?.let { f -> ouNull { f.precos() } }.orEmpty()
    }
    val dados by produceState<CatalogoDesejos?>(null) {
        val skins = ouNull { catalogo.detalhes() }
        val temas = ouNull { fontePacotes.temas() }
        val bundles = ouNull { fontePacotes.bundles() }
        // Skins de passe não voltam à loja: ficam fora dos pacotes. Falhou → não filtra.
        val passe = ouNull { fontePacotes.niveisDePasse() }
        value = CatalogoDesejos(
            skins.orEmpty(),
            agruparPacotes(skins.orEmpty(), temas.orEmpty(), bundles.orEmpty(), passe.orEmpty()),
            falhou = skins == null,
            semPacotes = temas == null || bundles == null,
        )
    }
    var termo by rememberSaveable { mutableStateOf("") }
    var pacoteAberto by rememberSaveable { mutableStateOf<String?>(null) }
    // Fica aqui (sempre na composição, salvável): a rolagem volta igual do pacote/skin.
    val estadoGrade = rememberLazyGridState()

    val d = dados
    val aberto = pacoteAberto?.let { nome -> d?.pacotes?.firstOrNull { it.chave == nome } }
    if (aberto != null) {
        BackHandler { pacoteAberto = null }
        PacoteTela(
            aberto, desejos, aoAbrirSkin, aoAlternar, aoDesejarPacote, aoVoltar = { pacoteAberto = null },
            precos = precos, taxaVp = taxaVp,
        )
        return
    }

    Column(Modifier.fillMaxSize().background(Fundo)) {
        Text(
            "Lista de desejos",
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            color = Texto,
            modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 8.dp),
        )
        OutlinedTextField(
            value = termo,
            onValueChange = { termo = it },
            placeholder = { Text("Buscar pacote ou skin", color = TextoFraco) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            colors = OutlinedTextFieldDefaults.colors(
                focusedTextColor = Texto,
                unfocusedTextColor = Texto,
                focusedBorderColor = Destaque,
                unfocusedBorderColor = TextoFraco,
                cursorColor = Destaque,
            ),
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
        )
        if (d == null) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            return@Column
        }
        val buscando = termo.isNotBlank()
        val marcadas: List<Pair<String, SkinDetalhe?>> = remember(d, desejos) {
            desejos.map { it to d.skins[it] }.sortedBy { it.second?.nome ?: "￿" }
        }
        val pacotes = remember(d, termo) { filtrarPacotes(d.pacotes, termo) }
        LazyVerticalGrid(
            columns = GridCells.Fixed(2),
            state = estadoGrade,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            val inteira: LazyGridItemSpanScope.() -> GridItemSpan = { GridItemSpan(maxLineSpan) }
            if (d.falhou) {
                item(key = "falhou", span = inteira) {
                    Text("Não deu para carregar o catálogo de skins.", color = TextoFraco, fontSize = 13.sp)
                }
            }
            if (!buscando) {
                item(key = "titulo-marcadas", span = inteira) { TituloSecao("SUAS MARCADAS") }
                if (marcadas.isEmpty()) {
                    item(key = "vazia", span = inteira) {
                        Text(
                            "Sua lista está vazia. Abra um pacote e toque na ⭐ para receber " +
                                "um aviso quando a skin aparecer na sua loja.",
                            color = TextoFraco,
                            fontSize = 13.sp,
                        )
                    }
                }
                items(marcadas, key = { "marcada-${it.first}" }, span = { GridItemSpan(maxLineSpan) }) { (id, skin) ->
                    LinhaSkin(skin, true) { aoAbrirSkin(id) }
                }
            }
            if (!d.falhou) {
                item(key = "titulo-pacotes", span = inteira) {
                    TituloSecao("PACOTES", Modifier.padding(top = if (buscando) 0.dp else 8.dp))
                }
            }
            if (d.semPacotes && !d.falhou) {
                item(key = "sem-pacotes", span = inteira) {
                    Text("Não deu para carregar os pacotes.", color = TextoFraco, fontSize = 13.sp)
                }
            }
            if (buscando && pacotes.isEmpty()) {
                item(key = "nada", span = inteira) {
                    Text(
                        "Nenhum pacote ou skin com esse nome.",
                        color = TextoFraco,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth().padding(top = 24.dp),
                    )
                }
            }
            items(pacotes, key = { "pacote-${it.chave}" }) { p ->
                CartaoPacote(p, textoPacote(p, desejos)) { pacoteAberto = p.chave }
            }
        }
    }
}

@Composable
internal fun TituloSecao(texto: String, modifier: Modifier = Modifier) {
    Text(
        texto,
        color = TextoFraco,
        fontSize = 13.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = 1.sp,
        modifier = modifier,
    )
}

@Composable
private fun CartaoPacote(pacote: Pacote, legenda: String, aoTocar: () -> Unit) {
    Surface(color = Cartao, shape = RoundedCornerShape(8.dp)) {
        Column(Modifier.fillMaxWidth().clickable(onClick = aoTocar)) {
            Box(Modifier.fillMaxWidth().aspectRatio(16f / 9f).background(CartaoAlto), contentAlignment = Alignment.Center) {
                pacote.imagem?.let {
                    AsyncImage(
                        model = it,
                        contentDescription = null,
                        contentScale = if (pacote.banner) ContentScale.Crop else ContentScale.Fit,
                        modifier = if (pacote.banner) Modifier.fillMaxSize() else Modifier.fillMaxSize().padding(12.dp),
                    )
                }
            }
            Column(Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
                Text(
                    pacote.nome,
                    color = Texto,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(legenda, color = TextoFraco, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
private fun LinhaSkin(skin: SkinDetalhe?, desejada: Boolean, aoTocar: () -> Unit) {
    Surface(color = Cartao, shape = RoundedCornerShape(8.dp)) {
        Row(
            Modifier.fillMaxWidth().clickable(onClick = aoTocar).padding(8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(Modifier.size(width = 88.dp, height = 44.dp), contentAlignment = Alignment.Center) {
                skin?.imagem?.let {
                    AsyncImage(
                        model = it,
                        contentDescription = null,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
            Column(Modifier.weight(1f)) {
                Text(
                    skin?.nome?.takeIf { it.isNotBlank() } ?: "Skin nova",
                    color = Texto,
                    fontSize = 14.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                skin?.arma?.takeIf { it.isNotBlank() }?.let { Text(it, color = TextoFraco, fontSize = 12.sp) }
            }
            if (desejada) Icon(Icons.Filled.Star, contentDescription = "Marcada", tint = Destaque, modifier = Modifier.size(20.dp))
        }
    }
}
