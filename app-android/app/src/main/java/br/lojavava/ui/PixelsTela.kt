package br.lojavava.ui

import android.annotation.SuppressLint
import android.content.Intent
import android.view.View
import android.view.ViewGroup
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import android.net.Uri
import android.widget.Toast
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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import br.lojavava.dados.FonteCatalogoPerfil
import br.lojavava.miras.Lado
import br.lojavava.miras.ORIGEM_PLAYER
import br.lojavava.miras.PixelSalvo
import br.lojavava.miras.VideoPixel
import br.lojavava.miras.agentesComVideo
import br.lojavava.miras.linkDoVideo
import br.lojavava.miras.paginaDoPlayer
import br.lojavava.miras.videosDe
import br.lojavava.miras.buscaDePixels
import br.lojavava.miras.linkDePixel
import br.lojavava.miras.arteReduzida
import br.lojavava.miras.mapasDeAtaqueEDefesa
import br.lojavava.miras.pixelsDe
import br.lojavava.perfil.AgenteInfo
import br.lojavava.perfil.MapaInfo
import coil.compose.AsyncImage
import coil.request.ImageRequest
import kotlinx.coroutines.CancellationException

private data class CatalogoPixels(val mapas: Map<String, MapaInfo>, val agentes: Map<String, AgenteInfo>)

/**
 * Pixels (lineups): escolha o **mapa**, depois o **agente** e por fim o **lado** (ataque ou defesa). Na tela do
 * pixel há a busca de vídeos daquele agente naquele mapa e a sua lista de pixels guardados (título e link).
 * Não existe base aberta de lineups, então o app leva à busca e guarda o que você achar de bom.
 */
@Composable
fun PixelsTela(
    fontePerfil: FonteCatalogoPerfil,
    salvos: List<PixelSalvo>,
    aoSalvar: (PixelSalvo) -> Unit,
    aoRemover: (PixelSalvo) -> Unit,
    videos: List<VideoPixel> = emptyList(),
) {
    val cat by produceState<CatalogoPixels?>(null) {
        value = try {
            CatalogoPixels(fontePerfil.mapas(), fontePerfil.agentes())
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            CatalogoPixels(emptyMap(), emptyMap())
        }
    }
    var mapa by rememberSaveable { mutableStateOf<String?>(null) }
    var agente by rememberSaveable { mutableStateOf<String?>(null) }
    var ladoNome by rememberSaveable { mutableStateOf<String?>(null) }
    val lado = Lado.entries.firstOrNull { it.name == ladoNome }
    // Voltar desfaz um passo de cada vez: lado, agente, mapa.
    BackHandler(enabled = mapa != null) {
        when {
            ladoNome != null -> ladoNome = null
            agente != null -> agente = null
            else -> mapa = null
        }
    }
    val c = cat
    if (c == null) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        return
    }
    // Entra deslizando para frente ao aprofundar (mapa > agente > lado) e para trás ao voltar.
    val profundidade = listOfNotNull(mapa, agente, ladoNome).size
    val profAnterior = remember { intArrayOf(profundidade) }
    val dirPassos = if (profundidade >= profAnterior[0]) 1 else -1
    SideEffect { profAnterior[0] = profundidade }
    val infoMapa = mapa?.let { c.mapas[it] }
    val infoAgente = agente?.let { c.agentes[it] }
    Column(Modifier.fillMaxSize()) {
        Trilha(
            listOfNotNull(infoMapa?.nome, infoAgente?.nome, lado?.rotulo),
            aoVoltar = {
                when {
                    ladoNome != null -> ladoNome = null
                    agente != null -> agente = null
                    mapa != null -> mapa = null
                }
            },
        )
        Box(Modifier.fillMaxSize().entradaLateral("$mapa/$agente/$ladoNome", dirPassos)) {
        when {
            mapa == null || infoMapa == null -> EscolherMapa(mapasDeAtaqueEDefesa(c.mapas)) { mapa = it }
            agente == null || infoAgente == null -> EscolherAgente(c.agentes, agentesComVideo(videos, infoMapa.nome)) { agente = it }
            lado == null -> EscolherLado { ladoNome = it.name }
            else -> TelaDoPixel(
                mapaId = mapa!!, agenteId = agente!!, lado = lado,
                nomeMapa = infoMapa.nome, nomeAgente = infoAgente.nome,
                salvos = salvos, aoSalvar = aoSalvar, aoRemover = aoRemover,
                videos = videosDe(videos, infoMapa.nome, infoAgente.nome, lado),
            )
        }
}
    }
}

/** "MAPA › AGENTE › LADO": o caminho escolhido até aqui; tocar em "voltar" desfaz um passo. */
@Composable
private fun Trilha(partes: List<String>, aoVoltar: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (partes.isEmpty()) {
            Text("ESCOLHA O MAPA", color = TextoFraco, fontSize = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
        } else {
            Text(
                "‹ VOLTAR",
                color = Color.White,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.8.sp,
                modifier = Modifier.clip(FormaChip).background(AcentoVal).clickable(onClick = aoVoltar).padding(horizontal = 14.dp, vertical = 6.dp),
            )
            Text(partes.joinToString("  ›  ").uppercase(), color = Texto, fontSize = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.8.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun EscolherMapa(mapas: List<Pair<String, MapaInfo>>, aoEscolher: (String) -> Unit) {
    if (mapas.isEmpty()) {
        Text("Não deu para carregar os mapas agora.", color = TextoFraco, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(24.dp))
        return
    }
    LazyVerticalGrid(
        columns = GridCells.Fixed(2),
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 16.dp, top = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items(mapas, key = { it.first }) { (id, m) ->
            Surface(color = Cartao, shape = FormaCartao, modifier = Modifier.entrada().clip(FormaCartao).clickable { aoEscolher(id) }) {
                Box(Modifier.fillMaxWidth().aspectRatio(1.5f)) {
                    ArteReduzida(m.splash, Modifier.fillMaxSize())
                    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xCC000000)))))
                    Box(Modifier.align(Alignment.CenterStart).fillMaxSize().faixaDestaque())
                    Text(
                        m.nome.uppercase(),
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp,
                        letterSpacing = 1.sp,
                        modifier = Modifier.align(Alignment.BottomStart).padding(start = 14.dp, bottom = 8.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun EscolherAgente(agentes: Map<String, AgenteInfo>, comVideo: Set<String>, aoEscolher: (String) -> Unit) {
    // Os agentes com vídeos curados neste mapa vêm primeiro; os outros ficam apagados (ainda dá para buscar no YouTube).
    val lista = remember(agentes, comVideo) {
        agentes.entries.map { it.key to it.value }.sortedWith(compareBy({ it.second.nome.lowercase() !in comVideo }, { it.second.nome.lowercase() }))
    }
    LazyVerticalGrid(
        columns = GridCells.Fixed(4),
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 16.dp, top = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        items(lista, key = { it.first }) { (id, a) ->
            Column(
                Modifier.entrada().alpha(if (a.nome.lowercase() in comVideo || comVideo.isEmpty()) 1f else 0.45f).clip(FormaCartaoPequeno).clickable { aoEscolher(id) }.padding(vertical = 4.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Box(Modifier.size(64.dp).clip(FormaHexagono).background(CartaoAlto)) {
                    a.icone?.let { AsyncImage(model = it, contentDescription = a.nome, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize()) }
                }
                Text(a.nome, color = Texto, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
private fun EscolherLado(aoEscolher: (Lado) -> Unit) {
    Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("De que lado você joga?", color = Texto, fontSize = 16.sp, fontWeight = FontWeight.Bold)
        for ((lado, cor, dica) in listOf(
            Triple(Lado.Ataque, AcentoVal, "Você vai plantar a spike"),
            Triple(Lado.Defesa, Color(0xFF2EE6C5), "Você vai defender os sites"),
        )) {
            Surface(color = Cartao, shape = FormaCartao, modifier = Modifier.entrada().fillMaxWidth().clip(FormaCartao).faixaDestaque(cor).clickable { aoEscolher(lado) }) {
                Column(Modifier.fillMaxWidth().padding(start = 20.dp, top = 22.dp, end = 16.dp, bottom = 22.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(lado.rotulo.uppercase(), color = Texto, fontWeight = FontWeight.Bold, fontSize = 22.sp, letterSpacing = 1.sp)
                    Text(dica, color = TextoFraco, fontSize = 13.sp)
                }
            }
        }
    }
}

@Composable
private fun TelaDoPixel(
    mapaId: String,
    agenteId: String,
    lado: Lado,
    nomeMapa: String,
    nomeAgente: String,
    salvos: List<PixelSalvo>,
    aoSalvar: (PixelSalvo) -> Unit,
    aoRemover: (PixelSalvo) -> Unit,
    videos: List<VideoPixel>,
) {
    val ctx = LocalContext.current
    var tocando by remember { mutableStateOf<VideoPixel?>(null) }
    val daqui = remember(salvos, mapaId, agenteId, lado) { pixelsDe(salvos, mapaId, agenteId, lado) }
    var dialogo by rememberSaveable { mutableStateOf(false) }
    fun abrir(url: String) {
        try {
            ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (_: Exception) {
            Toast.makeText(ctx, "Não achei um app para abrir o link", Toast.LENGTH_SHORT).show()
        }
    }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 16.dp, top = 4.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (videos.isNotEmpty()) {
            item(key = "videos-titulo") {
                Text("VÍDEOS", color = TextoFraco, fontSize = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp, modifier = Modifier.padding(top = 2.dp))
            }
            items(videos, key = { "vd-${it.id}" }) { v ->
                Surface(color = Cartao, shape = FormaCartaoPequeno, modifier = Modifier.entrada().fillMaxWidth().clip(FormaCartaoPequeno).clickable { tocando = v }) {
                    Row(Modifier.fillMaxWidth().padding(start = 14.dp, top = 10.dp, end = 14.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        // A miniatura do YouTube; o Short é em pé, então ele ganha um quadro em pé (o centro da miniatura).
                        Box(
                            Modifier.then(if (v.curto) Modifier.size(width = 48.dp, height = 80.dp) else Modifier.size(width = 112.dp, height = 63.dp))
                                .clip(FormaCartaoPequeno).background(CartaoAlto),
                            contentAlignment = Alignment.Center,
                        ) {
                            AsyncImage(model = "https://i.ytimg.com/vi/${v.id}/mqdefault.jpg", contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                            Box(Modifier.size(26.dp).clip(FormaHexagono).background(AcentoVal.copy(alpha = 0.92f)), contentAlignment = Alignment.Center) {
                                Icon(Icons.Filled.PlayArrow, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                            }
                        }
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(v.titulo, color = Texto, fontWeight = FontWeight.Bold, fontSize = 13.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            Text(
                                listOfNotNull(v.canal, if (v.curto) "Short" else "Vídeo", if (v.mapa == "*") "todos os mapas" else null).joinToString(" · "),
                                color = TextoFraco, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }
        item(key = "buscar") {
            Surface(color = Cartao, shape = FormaCartao, modifier = Modifier.entrada().fillMaxWidth().clip(FormaCartao).faixaDestaque().clickable { abrir(buscaDePixels(nomeAgente, nomeMapa, lado)) }) {
                Column(Modifier.fillMaxWidth().padding(start = 20.dp, top = 14.dp, end = 14.dp, bottom = 14.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(if (videos.isEmpty()) "VER PIXELS NO YOUTUBE" else "MAIS NO YOUTUBE", color = Texto, fontWeight = FontWeight.Bold, fontSize = 15.sp, letterSpacing = 0.5.sp)
                    Text("$nomeAgente em $nomeMapa, no ${lado.rotulo.lowercase()}", color = TextoFraco, fontSize = 12.sp)
                }
            }
        }
        item(key = "titulo") {
            Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("SEUS PIXELS", color = TextoFraco, fontSize = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp, modifier = Modifier.weight(1f))
                ChipCortado("+ ADICIONAR", true) { dialogo = true }
            }
        }
        if (daqui.isEmpty()) {
            item(key = "vazio") {
                Text(
                    "Nenhum pixel guardado aqui. Achou um bom no vídeo? Toque em adicionar e guarde o título e o link.",
                    color = TextoFraco,
                    fontSize = 13.sp,
                    modifier = Modifier.padding(vertical = 12.dp),
                )
            }
        }
        items(daqui, key = { "px-${it.titulo}-${it.link}" }) { p ->
            Surface(color = Cartao, shape = FormaCartaoPequeno, modifier = Modifier.entrada().fillMaxWidth()) {
                Row(Modifier.fillMaxWidth().padding(start = 14.dp, top = 8.dp, end = 4.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f).clickable(enabled = p.link.isNotEmpty()) { abrir(p.link) }) {
                        Text(p.titulo, color = Texto, fontWeight = FontWeight.Bold, fontSize = 14.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Text(if (p.link.isEmpty()) "sem link" else "toque para abrir o link", color = TextoFraco, fontSize = 11.sp)
                    }
                    IconButton(onClick = { aoRemover(p) }) { Icon(Icons.Outlined.Delete, contentDescription = "Remover", tint = TextoFraco) }
                }
            }
        }
    }
    tocando?.let { v -> PlayerDeVideo(v, aoFechar = { tocando = null }, aoAbrirFora = { abrir(linkDoVideo(v)) }) }
    if (dialogo) {
        DialogoNovoPixel(
            onSalvar = { titulo, link -> aoSalvar(PixelSalvo(mapaId, agenteId, lado, titulo, link)); dialogo = false },
            onFechar = { dialogo = false },
        )
    }
}

@Composable
private fun DialogoNovoPixel(onSalvar: (String, String) -> Unit, onFechar: () -> Unit) {
    var titulo by rememberSaveable { mutableStateOf("") }
    var link by rememberSaveable { mutableStateOf("") }
    val linkLimpo = remember(link) { linkDePixel(link) }
    val pode = titulo.isNotBlank() && linkLimpo != null
    AlertDialog(
        onDismissRequest = onFechar,
        title = { Text("Guardar pixel") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = titulo,
                    onValueChange = { titulo = it.take(60) },
                    label = { Text("Título (ex.: Dardo do A, da escada)") },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = Destaque, unfocusedBorderColor = TextoFraco, cursorColor = Destaque),
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = link,
                    onValueChange = { link = it },
                    label = { Text("Link do vídeo (opcional)") },
                    singleLine = true,
                    isError = link.isNotBlank() && linkLimpo == null,
                    supportingText = { if (link.isNotBlank() && linkLimpo == null) Text("O link precisa começar com https://") },
                    colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = Destaque, unfocusedBorderColor = TextoFraco, cursorColor = Destaque),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { if (pode) onSalvar(titulo.trim(), linkLimpo.orEmpty()) }, enabled = pode) {
                Text("Salvar", color = if (pode) Destaque else TextoFraco)
            }
        },
        dismissButton = { TextButton(onClick = onFechar) { Text("Cancelar", color = TextoFraco) } },
        shape = RoundedCornerShape(8.dp),
    )
}

/** Toca o vídeo do YouTube aqui dentro (um WebView com o player embutido); o botão leva ao app do YouTube. */
@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun PlayerDeVideo(v: VideoPixel, aoFechar: () -> Unit, aoAbrirFora: () -> Unit) {
    var telaCheia by remember { mutableStateOf<View?>(null) }
    var voltarDaTelaCheia by remember { mutableStateOf<WebChromeClient.CustomViewCallback?>(null) }
    BackHandler(enabled = telaCheia != null) { voltarDaTelaCheia?.onCustomViewHidden() }
    Dialog(onDismissRequest = aoFechar, properties = DialogProperties(usePlatformDefaultWidth = false, dismissOnClickOutside = false)) {
        Box(Modifier.fillMaxSize().background(Color(0xFF0B0F14))) {
            Column(Modifier.fillMaxSize().padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(v.titulo, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f).padding(start = 8.dp))
                    IconButton(onClick = aoFechar) { Icon(Icons.Filled.Close, contentDescription = "Fechar", tint = Color.White) }
                }
                AndroidView(
                    modifier = Modifier.fillMaxWidth().weight(1f, fill = !v.curto).then(if (v.curto) Modifier.fillMaxHeight(0.82f) else Modifier.aspectRatio(16f / 9f)),
                    factory = { c ->
                        WebView(c).apply {
                            setBackgroundColor(android.graphics.Color.BLACK)
                            settings.javaScriptEnabled = true
                            settings.domStorageEnabled = true
                            settings.mediaPlaybackRequiresUserGesture = false
                            webViewClient = WebViewClient()
                            webChromeClient = object : WebChromeClient() {
                                override fun onShowCustomView(view: View, callback: CustomViewCallback) {
                                    telaCheia = view
                                    voltarDaTelaCheia = callback
                                }

                                override fun onHideCustomView() {
                                    telaCheia = null
                                    voltarDaTelaCheia = null
                                }
                            }
                            loadDataWithBaseURL(ORIGEM_PLAYER, paginaDoPlayer(v.id), "text/html", "utf-8", null)
                        }
                    },
                    onRelease = { it.destroy() },
                )
                Text(
                    "ABRIR NO YOUTUBE",
                    color = Color.White,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.sp,
                    modifier = Modifier.align(Alignment.CenterHorizontally).clip(FormaChip).background(AcentoVal).clickable(onClick = aoAbrirFora).padding(horizontal = 18.dp, vertical = 8.dp),
                )
            }
            telaCheia?.let { vista ->
                AndroidView(
                    modifier = Modifier.fillMaxSize().background(Color.Black),
                    factory = { c ->
                        FrameLayout(c).apply {
                            (vista.parent as? ViewGroup)?.removeView(vista)
                            addView(vista, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
                        }
                    },
                )
            }
        }
    }
}

/** Arte grande da Riot, reduzida pelo nosso site. */
@Composable
internal fun ArteReduzida(url: String?, modifier: Modifier) {
    var arte by remember(url) { mutableStateOf(url?.let(::arteReduzida)) }
    AsyncImage(
        // Sem este cabeçalho o site devolve PNG, bem maior.
        model = ImageRequest.Builder(LocalContext.current).data(arte).addHeader("Accept", "image/webp").crossfade(true).build(),
        contentDescription = null,
        contentScale = ContentScale.Crop,
        onError = { arte = url }, // site fora do ar: vai a original
        modifier = modifier,
    )
}
