package br.lojavava.ui

import androidx.annotation.OptIn
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import br.lojavava.dados.FonteCatalogo
import br.lojavava.dados.FontePrecos
import br.lojavava.loja.textoGasto
import br.lojavava.loja.Item
import br.lojavava.loja.SkinDetalhe
import br.lojavava.loja.Variacao
import coil.compose.AsyncImage
import kotlinx.coroutines.CancellationException

/** O que a tela da skin conseguiu ler; qualquer parte pode faltar sem derrubar a tela. */
private data class DadosSkin(val detalhe: SkinDetalhe?, val item: Item?)

private suspend fun <T> tentar(bloco: suspend () -> T): T? = try {
    bloco()
} catch (e: CancellationException) {
    throw e
} catch (_: Exception) {
    null
}

/**
 * Tela de uma skin ([nivel1] = uuid do nível 1): imagem grande, níveis e cores.
 * O vídeo (Media3) só toca quando a pessoa toca numa variação com ▶ e é liberado ao sair.
 * A estrela no topo marca/desmarca a skin na lista de desejos.
 */
@Composable
fun SkinTela(
    nivel1: String,
    catalogo: FonteCatalogo,
    desejada: Boolean,
    aoAlternarDesejo: () -> Unit,
    aoVoltar: () -> Unit,
    /** Preço estimado pelo tier (null → sem preço) e R$ por VP (null → só o VP). */
    fontePrecos: FontePrecos? = null,
    taxaVp: Double? = null,
) {
    val preco by produceState<Int?>(null, nivel1, fontePrecos) {
        value = fontePrecos?.let { f -> tentar { f.precos()[nivel1.lowercase()] } }
    }
    val dados by produceState<DadosSkin?>(null, nivel1) {
        val detalhe = tentar { catalogo.detalhes()[nivel1] }
        val item = if (detalhe == null) tentar { catalogo.skins()[nivel1] } else null
        value = DadosSkin(detalhe, item)
    }
    var selecionada by remember(nivel1) { mutableStateOf<Variacao?>(null) }
    var tocando by remember(nivel1) { mutableStateOf<String?>(null) }

    Column(Modifier.fillMaxSize().background(Fundo)) {
        val d = dados
        val nome = d?.detalhe?.nome?.takeIf { it.isNotBlank() } ?: nomeSkin(d?.item)
        Row(
            Modifier.fillMaxWidth().padding(start = 4.dp, end = 16.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = aoVoltar) {
                Text("←", color = Texto, fontSize = 22.sp, fontWeight = FontWeight.Bold)
            }
            Text(
                if (d == null) "" else nome,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = Texto,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            IconButton(onClick = aoAlternarDesejo) {
                Text(
                    if (desejada) "★" else "☆",
                    color = if (desejada) Destaque else Texto,
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
        if (d == null) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            return@Column
        }
        val detalhe = d.detalhe
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item {
                Surface(color = Cartao, shape = RoundedCornerShape(8.dp)) {
                    Box(
                        Modifier.fillMaxWidth().height(200.dp).padding(8.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        val video = tocando
                        val imagem = selecionada?.imagem ?: detalhe?.imagem ?: d.item?.imagem
                        when {
                            video != null -> Video(video)
                            imagem != null -> AsyncImage(
                                model = imagem,
                                contentDescription = null,
                                contentScale = ContentScale.Fit,
                                modifier = Modifier.fillMaxSize(),
                            )
                            else -> Text(nome, color = Texto, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
            item {
                Column {
                    Text(nome, color = Texto, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                    detalhe?.arma?.takeIf { it.isNotBlank() }?.let {
                        Text(it, color = TextoFraco, fontSize = 13.sp)
                    }
                    preco?.let { Text(textoGasto(it, taxaVp), color = TextoFraco, fontSize = 13.sp) }
                }
            }
            if (detalhe == null || (detalhe.niveis.size <= 1 && detalhe.cores.size <= 1)) {
                item { Text("Sem variações", color = TextoFraco) }
            } else {
                val aoTocar = { v: Variacao ->
                    selecionada = v
                    tocando = v.video
                }
                if (detalhe.niveis.size > 1) secao("Níveis", detalhe.niveis, selecionada, aoTocar)
                if (detalhe.cores.size > 1) secao("Cores", detalhe.cores, selecionada, aoTocar)
            }
        }
    }
}

private fun LazyListScope.secao(
    titulo: String,
    lista: List<Variacao>,
    selecionada: Variacao?,
    aoTocar: (Variacao) -> Unit,
) {
    item {
        Text(
            titulo,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = Texto,
            modifier = Modifier.padding(top = 8.dp),
        )
    }
    items(lista) { v -> LinhaVariacao(v, v == selecionada) { aoTocar(v) } }
}

@Composable
private fun LinhaVariacao(v: Variacao, marcada: Boolean, aoTocar: () -> Unit) {
    val forma = RoundedCornerShape(8.dp)
    Surface(
        color = Cartao,
        shape = forma,
        modifier = if (marcada) Modifier.border(1.dp, Destaque, forma) else Modifier,
    ) {
        Row(
            Modifier.fillMaxWidth().clickable(onClick = aoTocar).padding(8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(Modifier.size(width = 88.dp, height = 44.dp), contentAlignment = Alignment.Center) {
                if (v.imagem != null) {
                    AsyncImage(
                        model = v.imagem,
                        contentDescription = null,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
            Text(
                v.nome,
                color = Texto,
                fontSize = 14.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            if (v.video != null) {
                Text(
                    "▶",
                    color = SobreDestaque,
                    fontSize = 14.sp,
                    modifier = Modifier
                        .clip(RoundedCornerShape(4.dp))
                        .background(Destaque)
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                )
            }
        }
    }
}

/**
 * Player do Media3; o ExoPlayer é liberado quando o vídeo sai da tela. Com o app em
 * segundo plano (ON_STOP) o vídeo pausa; ao voltar (ON_START) só retoma se estava tocando.
 */
@OptIn(UnstableApi::class)
@Composable
private fun Video(url: String) {
    val contexto = LocalContext.current
    val player = remember(url) {
        ExoPlayer.Builder(contexto).build().apply {
            setMediaItem(MediaItem.fromUri(url))
            repeatMode = Player.REPEAT_MODE_ONE
            playWhenReady = true
            prepare()
        }
    }
    val dono = LocalLifecycleOwner.current
    DisposableEffect(player, dono) {
        var retomar = false
        val observador = LifecycleEventObserver { _, evento ->
            when (evento) {
                Lifecycle.Event.ON_STOP -> {
                    retomar = player.playWhenReady
                    player.pause()
                }
                Lifecycle.Event.ON_START -> if (retomar) {
                    retomar = false
                    player.play()
                }
                else -> Unit
            }
        }
        dono.lifecycle.addObserver(observador)
        onDispose {
            dono.lifecycle.removeObserver(observador)
            player.release()
        }
    }
    AndroidView(
        factory = { PlayerView(it).apply { this.player = player } },
        update = { it.player = player },
        onRelease = { it.player = null },
        modifier = Modifier.fillMaxSize(),
    )
}
