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
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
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
import br.lojavava.colecao.ArmaColecao
import br.lojavava.colecao.EstadoColecao
import br.lojavava.colecao.agruparPorArma
import br.lojavava.colecao.contarSkins
import br.lojavava.colecao.contarSkinsColecao
import br.lojavava.colecao.filtrarColecao
import br.lojavava.colecao.montarColecao
import br.lojavava.dados.FonteCatalogo
import br.lojavava.dados.FontePacotes
import br.lojavava.colecao.progressoPorLinha
import br.lojavava.colecao.TipoItem
import br.lojavava.desejos.Pacote
import br.lojavava.desejos.agruparPacotes
import br.lojavava.loja.ArmaCatalogo
import br.lojavava.loja.SkinDetalhe
import br.lojavava.loja.TierConteudo
import br.lojavava.perfil.EstadoLoadout
import coil.compose.AsyncImage
import kotlinx.coroutines.CancellationException

/**
 * Detalhes e armas do catálogo; [falhou] mostra só uma linha de aviso.
 * Sem [armas] (catálogo falhou), a aba cai na lista simples por arma.
 */
private data class CatalogoColecao(
    val skins: Map<String, SkinDetalhe>,
    val armas: Map<String, ArmaCatalogo>,
    val tiers: Map<String, TierConteudo>,
    val falhou: Boolean,
)

/**
 * Aba "Coleção" estilo Valorant: grade de armas por categoria, cada uma com a skin
 * equipada e "N skins"; tocar abre a arma ([ArmaTela]). A busca mostra a lista de skins.
 * Tocar numa skin abre a tela dela. Se o loadout falhar, cada arma mostra a padrão.
 */
@Composable
fun ColecaoTela(
    estado: EstadoColecao,
    loadout: EstadoLoadout,
    catalogo: FonteCatalogo,
    aoAbrirSkin: (String) -> Unit,
    aoReconectar: () -> Unit,
    aoTentarDeNovo: () -> Unit,
    /** Temas e pacotes (linhas de skins) para a aba "Linhas"; null esconde a aba. */
    fontePacotes: FontePacotes? = null,
    /** Lista de desejos dentro da Coleção: recebe o cabeçalho com os chips (Armas, Linhas, Desejos). Null esconde o chip. */
    desejos: (@Composable (cabecalho: @Composable () -> Unit) -> Unit)? = null,
    /** Chaveiros, cards e títulos: lê os ids do tipo na Riot e abre a inspeção de um item. Null esconde esses chips. */
    carregarTipo: (suspend (TipoItem) -> Set<String>)? = null,
    aoAbrirAcessorio: ((id: String, tipoId: String) -> Unit)? = null,
) {
    val dados by produceState<CatalogoColecao?>(null) {
        value = try {
            CatalogoColecao(catalogo.detalhes(), catalogo.armas(), runCatching { catalogo.tiersConteudo() }.getOrDefault(emptyMap()), false)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            CatalogoColecao(emptyMap(), emptyMap(), emptyMap(), true)
        }
    }
    // Linhas de skins (Reaver, Oni…) para o progresso; só depois do catálogo de skins, falha deixa vazio.
    val pacotes by produceState<List<Pacote>?>(null, dados?.skins, fontePacotes) {
        val skins = dados?.skins ?: return@produceState
        value = if (fontePacotes == null || skins.isEmpty()) emptyList() else try {
            agruparPacotes(skins, fontePacotes.temas(), fontePacotes.bundles(), fontePacotes.niveisDePasse())
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            emptyList()
        }
    }
    // 0 = Armas, 1 = Linhas, 2 = Desejos, 3 = Chaveiros, 4 = Cards, 5 = Títulos.
    var modoCol by rememberSaveable { mutableStateOf(0) }
    val chipsModo: @Composable () -> Unit = {
        val opcoes = listOf(0 to "Armas") +
            (if (carregarTipo != null) listOf(3 to "Chaveiros", 4 to "Cards", 5 to "Títulos") else emptyList()) +
            listOf(1 to "Linhas") + (if (desejos != null) listOf(2 to "Desejos") else emptyList())
        Box(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) { ChipsLinha(opcoes, modoCol) { modoCol = it } }
    }
    // Para que lado a troca de chip desliza: segue a ordem dos chips (Armas, Chaveiros, Cards, Títulos, Linhas, Desejos).
    val ordemChips = listOf(0, 3, 4, 5, 1, 2)
    val modoAnterior = remember { intArrayOf(modoCol) }
    val dirModo = if (ordemChips.indexOf(modoCol) >= ordemChips.indexOf(modoAnterior[0])) 1 else -1
    SideEffect { modoAnterior[0] = modoCol }
    var termo by rememberSaveable { mutableStateOf("") }
    var armaAberta by rememberSaveable { mutableStateOf<String?>(null) }
    // Fica aqui (sempre na composição, salvável): a rolagem da grade volta igual da arma/skin.
    val estadoGrade = rememberLazyGridState()

    if (modoCol == 2 && desejos != null) {
        Box(Modifier.fillMaxSize().entradaLateral(modoCol, dirModo)) { desejos(chipsModo) }
        return
    }
    val d = dados
    val categorias = remember(estado, d, loadout) {
        if (estado is EstadoColecao.Pronta && d != null && d.armas.isNotEmpty()) {
            montarColecao(estado.ids, d.skins, d.armas, (loadout as? EstadoLoadout.Pronto)?.loadout)
        } else {
            null
        }
    }
    val aberta = armaAberta?.let { id -> categorias?.flatMap { it.second }?.firstOrNull { it.armaId == id } }
    if (aberta != null && loadout != EstadoLoadout.LoginExpirou) {
        BackHandler { armaAberta = null }
        Box(Modifier.fillMaxSize().entradaLateral(aberta.armaId)) {
            ArmaTela(aberta, loadout is EstadoLoadout.Pronto, d?.tiers.orEmpty(), aoAbrirSkin, aoVoltar = { armaAberta = null })
        }
        return
    }

    Column(Modifier.fillMaxSize().background(Fundo)) {
        val grupos = remember(estado, d) {
            if (estado is EstadoColecao.Pronta && d != null) agruparPorArma(estado.ids, d.skins) else null
        }
        Text(
            when {
                categorias != null -> "Coleção (${contarSkinsColecao(categorias)} skins)"
                grupos != null -> "Coleção (${contarSkins(grupos)} skins)"
                else -> "Coleção"
            },
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            color = Texto,
            modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 8.dp),
        )
        if (loadout == EstadoLoadout.LoginExpirou) {
            AvisoColecao("Seu login expirou", "Entrar de novo", aoReconectar)
            return@Column
        }
        when (estado) {
            EstadoColecao.LoginExpirou -> {
                AvisoColecao("Seu login expirou", "Entrar de novo", aoReconectar)
                return@Column
            }
            is EstadoColecao.Erro -> {
                AvisoColecao(estado.msg, "Tentar de novo", aoTentarDeNovo)
                return@Column
            }
            else -> Unit
        }
        if (modoCol in 3..5 && carregarTipo != null && aoAbrirAcessorio != null) {
            // Chaveiros, cards e títulos não esperam o catálogo de skins.
            ItensColecaoTela(
                TipoItem.entries[modoCol - 3], chipsModo, carregarTipo, dirModo,
                carregarCatalogo = { catalogo.acessorios() }, aoAbrir = aoAbrirAcessorio,
            )
            return@Column
        }
        if (grupos == null || d == null) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            return@Column
        }
        if (grupos.isEmpty()) {
            Text(
                "Você ainda não tem skins",
                color = TextoFraco,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(top = 24.dp),
            )
            return@Column
        }
        if (fontePacotes != null || desejos != null) {
            chipsModo()
            if (modoCol == 1 && fontePacotes != null) {
                val ids = (estado as? EstadoColecao.Pronta)?.ids.orEmpty()
                val linhas = remember(pacotes, ids) { pacotes?.let { progressoPorLinha(it, ids) } }
                Box(Modifier.fillMaxSize().entradaLateral(modoCol, dirModo)) { LinhasColecao(linhas, aoAbrirSkin) }
                return@Column
            }
        }
        Column(Modifier.fillMaxSize().entradaLateral(modoCol, dirModo)) {
            CampoBusca(termo, { termo = it }, "Buscar na coleção")
            if (categorias != null && termo.isBlank()) {
                GradeArmas(categorias, estadoGrade) { armaAberta = it.armaId }
                return@Column
            }
            val filtrados = remember(grupos, termo) { filtrarColecao(grupos, termo) }
            LazyColumn(
                Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (d.falhou) {
                    item { Text("Não deu para carregar o catálogo de skins.", color = TextoFraco, fontSize = 13.sp) }
                }
                if (filtrados.isEmpty()) {
                    item {
                        Text(
                            "Nenhuma skin com esse nome.",
                            color = TextoFraco,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth().padding(top = 24.dp),
                        )
                    }
                }
                filtrados.forEach { (arma, skins) ->
                    item(key = "arma-$arma") {
                        Text(
                            "$arma (${skins.size})",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = Texto,
                            modifier = Modifier.padding(top = 8.dp),
                        )
                    }
                    items(skins, key = { "skin-${it.nivel1}" }) { s ->
                        LinhaColecao(s) { aoAbrirSkin(s.nivel1) }
                    }
                }
            }
        }
    }
}

@Composable
private fun GradeArmas(
    categorias: List<Pair<String, List<ArmaColecao>>>,
    estado: LazyGridState,
    aoAbrir: (ArmaColecao) -> Unit,
) {
    LazyVerticalGrid(
        state = estado,
        columns = GridCells.Fixed(2),
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        categorias.forEach { (categoria, armas) ->
            item(key = "cat-$categoria", span = { GridItemSpan(maxLineSpan) }) {
                Text(
                    categoria.uppercase(),
                    color = TextoFraco,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.sp,
                    modifier = Modifier.padding(top = 8.dp),
                )
            }
            armas.forEach { arma ->
                item(key = "arma-${arma.armaId}") { CartaoArma(arma) { aoAbrir(arma) } }
            }
        }
    }
}

@Composable
private fun CartaoArma(arma: ArmaColecao, aoTocar: () -> Unit) {
    Surface(color = Cartao, shape = FormaCartaoPequeno) {
        Column(Modifier.fillMaxWidth().clickable(onClick = aoTocar).padding(10.dp)) {
            Box(Modifier.fillMaxWidth().aspectRatio(2.4f), contentAlignment = Alignment.Center) {
                ImagemArma(arma.imagemEquipada)
            }
            Text(
                arma.nome,
                color = Texto,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 6.dp),
            )
            Text(textoSkins(arma.skins.size), color = TextoFraco, fontSize = 12.sp)
        }
    }
}

internal fun textoSkins(n: Int) = if (n == 1) "1 skin" else "$n skins"

/** Imagem da skin/arma; sem imagem, um "?" no lugar. */
@Composable
internal fun ImagemArma(url: String?, modifier: Modifier = Modifier.fillMaxSize()) {
    if (url != null) {
        AsyncImage(model = url, contentDescription = null, contentScale = ContentScale.Fit, modifier = modifier)
    } else {
        Box(modifier, contentAlignment = Alignment.Center) { Text("?", color = TextoFraco, fontSize = 22.sp) }
    }
}

@Composable
private fun AvisoColecao(texto: String, botao: String, aoClicar: () -> Unit) {
    Column(
        Modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(texto, color = TextoFraco, textAlign = TextAlign.Center)
        Button(onClick = aoClicar) { Text(botao) }
    }
}

@Composable
private fun LinhaColecao(skin: SkinDetalhe, aoTocar: () -> Unit) {
    Surface(color = Cartao, shape = FormaCartaoPequeno) {
        Row(
            Modifier.fillMaxWidth().clickable(onClick = aoTocar).padding(8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(Modifier.size(width = 88.dp, height = 44.dp), contentAlignment = Alignment.Center) {
                skin.imagem?.let {
                    AsyncImage(
                        model = it,
                        contentDescription = null,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
            Text(
                skin.nome.takeIf { it.isNotBlank() } ?: "Skin nova",
                color = Texto,
                fontSize = 14.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
        }
    }
}
