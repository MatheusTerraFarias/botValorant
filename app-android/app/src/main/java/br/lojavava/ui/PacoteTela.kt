package br.lojavava.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import br.lojavava.desejos.Pacote
import br.lojavava.desejos.textoPacote
import br.lojavava.desejos.todosMarcados
import br.lojavava.loja.SkinDetalhe
import br.lojavava.loja.textoGasto
import br.lojavava.loja.totalPacote
import coil.compose.AsyncImage

/**
 * Um pacote da aba Desejos: imagem do bundle, "Desejar o pacote todo" (vira
 * "Tirar o pacote dos desejos" quando todas estão marcadas) e a grade das skins,
 * cada uma com a ⭐. Tocar numa skin abre a tela dela.
 */
@Composable
fun PacoteTela(
    pacote: Pacote,
    desejos: Set<String>,
    aoAbrirSkin: (String) -> Unit,
    aoAlternar: (String) -> Unit,
    aoDesejarPacote: (List<String>) -> Unit,
    aoVoltar: () -> Unit,
    /** Preço estimado por nível 1 e R$ por VP (null → só o VP). */
    precos: Map<String, Int> = emptyMap(),
    taxaVp: Double? = null,
) {
    val total = totalPacote(pacote.skins, precos)
    val ids = pacote.skins.map { it.nivel1 }
    val todas = todosMarcados(ids, desejos)
    LazyVerticalGrid(
        columns = GridCells.Fixed(2),
        state = rememberLazyGridState(),
        modifier = Modifier.fillMaxSize().background(Fundo),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item(key = "topo", span = { GridItemSpan(maxLineSpan) }) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 8.dp)) {
                IconButton(onClick = aoVoltar) {
                    Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Voltar", tint = Texto)
                }
                Column {
                    Text(
                        pacote.nome,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = Texto,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(textoPacote(pacote, desejos), color = TextoFraco, fontSize = 13.sp)
                    if (total != null) {
                        Text("Pacote todo ${textoGasto(total, taxaVp)}", color = TextoFraco, fontSize = 13.sp)
                    }
                }
            }
        }
        if (pacote.imagem != null) {
            item(key = "imagem", span = { GridItemSpan(maxLineSpan) }) {
                Box(
                    Modifier.fillMaxWidth().aspectRatio(16f / 9f).background(CartaoAlto, RoundedCornerShape(8.dp)),
                ) {
                    AsyncImage(
                        model = pacote.imagem,
                        contentDescription = null,
                        contentScale = if (pacote.banner) ContentScale.Crop else ContentScale.Fit,
                        modifier = if (pacote.banner) Modifier.fillMaxSize() else Modifier.fillMaxSize().padding(12.dp),
                    )
                }
            }
        }
        if (!pacote.sintetico) item(key = "botao", span = { GridItemSpan(maxLineSpan) }) {
            if (todas) {
                OutlinedButton(onClick = { aoDesejarPacote(ids) }, modifier = Modifier.fillMaxWidth()) {
                    Text("Tirar o pacote dos desejos", color = Texto)
                }
            } else {
                Button(
                    onClick = { aoDesejarPacote(ids) },
                    enabled = ids.isNotEmpty(),
                    colors = ButtonDefaults.buttonColors(containerColor = Destaque, contentColor = SobreDestaque),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(Icons.Filled.Star, contentDescription = null, modifier = Modifier.padding(end = 6.dp))
                    Text("Desejar o pacote todo", fontWeight = FontWeight.Bold)
                }
            }
        }
        items(pacote.skins, key = { "skin-${it.nivel1}" }) { s ->
            CartaoSkinPacote(
                s,
                desejada = s.nivel1.lowercase() in desejos,
                aoTocar = { aoAbrirSkin(s.nivel1) },
                aoEstrela = { aoAlternar(s.nivel1) },
            )
        }
    }
}

@Composable
private fun CartaoSkinPacote(skin: SkinDetalhe, desejada: Boolean, aoTocar: () -> Unit, aoEstrela: () -> Unit) {
    val forma = RoundedCornerShape(8.dp)
    val base = Modifier.fillMaxWidth()
    Surface(color = Cartao, shape = forma) {
        Column((if (desejada) base.border(1.5.dp, Destaque, forma) else base).clickable(onClick = aoTocar)) {
            Box(Modifier.fillMaxWidth().aspectRatio(2.4f).padding(start = 10.dp, end = 10.dp, top = 10.dp)) {
                ImagemArma(skin.imagem)
            }
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(start = 10.dp)) {
                Column(Modifier.weight(1f).padding(vertical = 6.dp)) {
                    Text(
                        skin.nome,
                        color = Texto,
                        fontSize = 13.sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(skin.arma, color = TextoFraco, fontSize = 11.sp, maxLines = 1)
                }
                IconButton(onClick = aoEstrela) {
                    Icon(
                        if (desejada) Icons.Filled.Star else Icons.Outlined.StarBorder,
                        contentDescription = if (desejada) "Tirar dos desejos" else "Desejar",
                        tint = if (desejada) Destaque else TextoFraco,
                    )
                }
            }
        }
    }
}
