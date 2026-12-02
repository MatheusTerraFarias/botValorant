package br.lojavava.ui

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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.CircularProgressIndicator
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
import br.lojavava.desejos.buscarSkins
import br.lojavava.loja.SkinDetalhe
import coil.compose.AsyncImage
import kotlinx.coroutines.CancellationException

private const val MAX_RESULTADOS = 60

/** Catálogo de skins para a aba; [falhou] mostra só uma linha de aviso. */
private data class CatalogoDesejos(val skins: Map<String, SkinDetalhe>, val falhou: Boolean)

/**
 * Aba "Desejos": a lista de skins marcadas com ⭐ e uma busca por nome no catálogo.
 * Tocar numa skin abre a tela dela (onde fica a estrela).
 */
@Composable
fun DesejosTela(desejos: Set<String>, catalogo: FonteCatalogo, aoAbrirSkin: (String) -> Unit) {
    val dados by produceState<CatalogoDesejos?>(null) {
        value = try {
            CatalogoDesejos(catalogo.detalhes(), false)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            CatalogoDesejos(emptyMap(), true)
        }
    }
    var termo by rememberSaveable { mutableStateOf("") }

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
            placeholder = { Text("Buscar skin pelo nome", color = TextoFraco) },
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
        val d = dados
        if (d == null) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            return@Column
        }
        val buscando = termo.isNotBlank()
        val linhas: List<Pair<String, SkinDetalhe?>> = remember(d, termo, desejos) {
            if (buscando) buscarSkins(d.skins.values, termo).take(MAX_RESULTADOS).map { it.nivel1 to it }
            else desejos.map { it to d.skins[it] }.sortedBy { it.second?.nome ?: "￿" }
        }
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (d.falhou) {
                item { Text("Não deu para carregar o catálogo de skins.", color = TextoFraco, fontSize = 13.sp) }
            }
            if (linhas.isEmpty()) {
                item {
                    Text(
                        when {
                            buscando -> "Nenhuma skin com esse nome."
                            else -> "Sua lista está vazia. Busque uma skin e toque na ⭐ para receber " +
                                "um aviso quando ela aparecer na sua loja."
                        },
                        color = TextoFraco,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth().padding(top = 24.dp),
                    )
                }
            }
            items(linhas, key = { it.first }) { (id, skin) ->
                LinhaSkin(skin, id in desejos) { aoAbrirSkin(id) }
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
            if (desejada) Text("⭐", fontSize = 16.sp)
        }
    }
}
