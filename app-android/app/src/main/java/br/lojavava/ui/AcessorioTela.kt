package br.lojavava.ui

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import br.lojavava.dados.FonteCatalogo
import br.lojavava.loja.AcessorioDetalhe
import coil.ImageLoader
import coil.compose.AsyncImage
import coil.decode.GifDecoder
import coil.decode.ImageDecoderDecoder
import kotlinx.coroutines.CancellationException

/** Resultado da leitura: [detalhe] null = não achou ou falhou (a tela mostra só o nome). */
private class DadosAcessorio(val detalhe: AcessorioDetalhe?)

/**
 * Inspeção de um acessório da loja ([tipo] = ItemTypeID, [preco] em CR quando veio da loja).
 * Spray: GIF animado se houver; card: as três artes; chaveiro: imagem grande; título: o texto.
 */
@Composable
fun AcessorioTela(
    id: String,
    tipo: String,
    preco: Int?,
    catalogo: FonteCatalogo,
    aoVoltar: () -> Unit,
) {
    val dados by produceState<DadosAcessorio?>(null, id) {
        value = DadosAcessorio(
            try {
                catalogo.acessorioDetalhe(id)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                null
            },
        )
    }

    Column(Modifier.fillMaxSize().background(Fundo)) {
        val d = dados
        val detalhe = d?.detalhe
        Row(
            Modifier.fillMaxWidth().padding(start = 4.dp, end = 16.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = aoVoltar) {
                Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Voltar", tint = Texto)
            }
            Text(
                if (d == null) "" else detalhe?.nome?.takeIf { it.isNotBlank() } ?: "Item novo",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = Texto,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
        }
        if (d == null) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            return@Column
        }
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        detalhe?.tipo ?: tipoAcessorio(tipo),
                        color = Destaque,
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp,
                        modifier = Modifier.weight(1f),
                    )
                    if (preco != null) {
                        Text(precoCr(preco), color = Texto, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                    }
                }
            }
            if (detalhe != null) {
                val texto = detalhe.texto
                when {
                    texto != null -> item { CartaoTitulo(texto) }
                    detalhe.animacao != null -> item { Quadro(detalhe.animacao, 280.dp, animado = true) }
                    detalhe.tipo == "Card" -> items(detalhe.imagens.size) { i ->
                        val (rotulo, url) = detalhe.imagens[i]
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(rotulo, color = TextoFraco, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                            Quadro(url, if (rotulo == "Em pé") 420.dp else if (rotulo == "Deitado") 120.dp else 140.dp)
                        }
                    }
                    else -> detalhe.imagens.firstOrNull()?.let { (_, url) -> item { Quadro(url, 280.dp) } }
                }
            }
        }
    }
}

/** Título do jogador como texto grande, num cartão com borda em [Destaque]. */
@Composable
private fun CartaoTitulo(texto: String) {
    Surface(
        color = Cartao,
        shape = RoundedCornerShape(8.dp),
        modifier = Modifier.fillMaxWidth().border(1.dp, Destaque, RoundedCornerShape(8.dp)),
    ) {
        Text(
            texto,
            color = Destaque,
            fontSize = 28.sp,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 32.dp),
        )
    }
}

/** Imagem centrada num cartão; [animado] usa o carregador com GIF. */
@Composable
private fun Quadro(url: String, altura: Dp, animado: Boolean = false) {
    Surface(color = Cartao, shape = RoundedCornerShape(8.dp)) {
        Box(Modifier.fillMaxWidth().height(altura).padding(12.dp), contentAlignment = Alignment.Center) {
            if (animado) {
                AsyncImage(
                    model = url,
                    contentDescription = null,
                    imageLoader = carregadorGif(),
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                AsyncImage(
                    model = url,
                    contentDescription = null,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
    }
}

/** ImageLoader do Coil que anima GIF (ImageDecoder no Android 9+, GifDecoder antes). */
@Composable
private fun carregadorGif(): ImageLoader {
    val ctx = LocalContext.current.applicationContext
    return remember(ctx) {
        ImageLoader.Builder(ctx)
            .components {
                if (Build.VERSION.SDK_INT >= 28) add(ImageDecoderDecoder.Factory()) else add(GifDecoder.Factory())
            }
            .build()
    }
}
