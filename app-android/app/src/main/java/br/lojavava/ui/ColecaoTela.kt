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
import androidx.compose.material3.Button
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
import br.lojavava.colecao.EstadoColecao
import br.lojavava.colecao.agruparPorArma
import br.lojavava.colecao.contarSkins
import br.lojavava.colecao.filtrarColecao
import br.lojavava.dados.FonteCatalogo
import br.lojavava.loja.SkinDetalhe
import coil.compose.AsyncImage
import kotlinx.coroutines.CancellationException

/** Detalhes do catálogo para agrupar; [falhou] mostra só uma linha de aviso. */
private data class CatalogoColecao(val skins: Map<String, SkinDetalhe>, val falhou: Boolean)

/**
 * Aba "Coleção": as skins da conta, com contagem, busca e grupos por arma.
 * Tocar numa skin abre a tela dela.
 */
@Composable
fun ColecaoTela(
    estado: EstadoColecao,
    catalogo: FonteCatalogo,
    aoAbrirSkin: (String) -> Unit,
    aoReconectar: () -> Unit,
    aoTentarDeNovo: () -> Unit,
) {
    val dados by produceState<CatalogoColecao?>(null) {
        value = try {
            CatalogoColecao(catalogo.detalhes(), false)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            CatalogoColecao(emptyMap(), true)
        }
    }
    var termo by rememberSaveable { mutableStateOf("") }

    Column(Modifier.fillMaxSize().background(Fundo)) {
        val d = dados
        val grupos = remember(estado, d) {
            if (estado is EstadoColecao.Pronta && d != null) agruparPorArma(estado.ids, d.skins) else null
        }
        Text(
            if (grupos != null) "Coleção (${contarSkins(grupos)} skins)" else "Coleção",
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            color = Texto,
            modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 8.dp),
        )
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
        OutlinedTextField(
            value = termo,
            onValueChange = { termo = it },
            placeholder = { Text("Buscar na coleção", color = TextoFraco) },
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
    Surface(color = Cartao, shape = RoundedCornerShape(8.dp)) {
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
