package br.lojavava.ui

import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import br.lojavava.galera.marcados
import br.lojavava.galera.marcar
import br.lojavava.galera.nomeParaMarcar
import br.lojavava.galera.sugestoes
import br.lojavava.push.conversaNaTela
import br.lojavava.push.tirarAvisoDoChat
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import br.lojavava.galera.ChatViewModel
import br.lojavava.galera.Envio
import br.lojavava.galera.MAX_MENSAGEM
import br.lojavava.galera.Membro
import br.lojavava.galera.Mensagem
import br.lojavava.galera.abreBloco
import br.lojavava.galera.horaDaMensagem
import br.lojavava.galera.limitarMensagem
import br.lojavava.galera.mesmoDia
import br.lojavava.galera.Resposta
import br.lojavava.galera.rotuloDoDia
import br.lojavava.galera.trecho
import androidx.compose.material.icons.outlined.Close
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import kotlinx.coroutines.delay
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.material.icons.automirrored.outlined.Reply
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.foundation.layout.width
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import kotlinx.coroutines.launch

/** O que fazer ao tocar numa parte da conversa. */
internal class ToquesDoChat(
    val pessoa: (conta: String) -> Unit,
    val partida: (id: String, rr: Int?, conta: String) -> Unit,
    val skin: (id: String) -> Unit,
)

/**
 * A conversa da [galera]. Enquanto está na tela, busca mensagens novas; fora dela, para. [aoSair]: a pessoa não está
 * mais na galera. [aoAnexar]: o botão "+" (cartões).
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun ChatTela(
    vm: ChatViewModel,
    galera: String?,
    membros: List<Membro>,
    cat: CatalogoGalera,
    toques: ToquesDoChat,
    aoLer: () -> Unit,
    aoSair: () -> Unit,
    aoAnexar: () -> Unit,
) {
    val dono = LocalLifecycleOwner.current
    val ctx = LocalContext.current
    LaunchedEffect(vm, galera) {
        dono.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            val esta = galera.orEmpty()
            conversaNaTela = esta
            tirarAvisoDoChat(ctx, galera)
            try {
                vm.acompanhar(galera)
            } finally {
                if (conversaNaTela == esta) conversaNaTela = null
            }
            aoSair()
        }
    }
    val lido by vm.estado.collectAsState()
    if (lido.galera != galera || !lido.carregado) {
        Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
            if (lido.galera == galera && lido.semConexao) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Não deu para abrir a conversa. O app tenta de novo sozinho.", color = TextoFraco, textAlign = TextAlign.Center)
                    CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                }
            } else {
                CircularProgressIndicator()
            }
        }
        return
    }
    val novaPrimeiro = remember(lido.mensagens) { lido.mensagens.asReversed() }
    val lista = rememberLazyListState()
    val ultima = lido.mensagens.lastOrNull()
    val noFim by remember { derivedStateOf { lista.firstVisibleItemIndex <= 1 } }
    LaunchedEffect(ultima?.id) { aoLer() }
    // Quem está lendo o fim acompanha as novas; quem rolou para cima fica onde está. A própria mensagem sempre aparece.
    LaunchedEffect(ultima?.id, lido.envios.size) { if (noFim || lido.envios.isNotEmpty()) lista.scrollToItem(0) }
    val escopo = rememberCoroutineScope()
    val cards = remember(membros) { membros.associateBy { it.id } }
    val nomes = remember(membros) { membros.map(::nomeParaMarcar) }
    var acesa by remember { mutableStateOf<Long?>(null) }
    // Leva até a mensagem respondida e a acende por um instante; null = ela não está carregada.
    val irAte = { r: Resposta ->
        novaPrimeiro.indexOfFirst { it.id == r.id }.takeIf { it >= 0 }?.let { i ->
            {
                escopo.launch {
                    lista.animateScrollToItem(lido.envios.size + i, -lista.layoutInfo.viewportSize.height / 3) // no meio, fora de baixo do botão
                    acesa = r.id
                    delay(1_200)
                    acesa = null
                }
                Unit
            }
        }
    }
    val outros = remember(membros) { membros.filter { !it.voce }.map(::nomeParaMarcar) }

    Column(Modifier.fillMaxSize()) {
        Box(Modifier.weight(1f).fillMaxWidth()) {
            if (novaPrimeiro.isEmpty() && lido.envios.isEmpty()) {
                Text("Ninguém falou nada ainda. Comece a conversa.", color = TextoFraco, textAlign = TextAlign.Center, modifier = Modifier.align(Alignment.Center).padding(24.dp))
            }
            LazyColumn(Modifier.fillMaxSize(), state = lista, reverseLayout = true, contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)) {
                itemsIndexed(lido.envios.asReversed(), key = { _, e -> e.chave }) { _, e -> LinhaEnvio(e, { vm.tentar(e.chave) }, { vm.descartar(e.chave) }) }
                itemsIndexed(novaPrimeiro, key = { _, m -> m.id }) { i, m ->
                    val anterior = novaPrimeiro.getOrNull(i + 1)
                    Column(Modifier.fillMaxWidth()) {
                        if (anterior == null || !mesmoDia(anterior.em, m.em)) LinhaDoMeio(rotuloDoDia(m.em, System.currentTimeMillis()))
                        if (m.tipo == "sistema") {
                            LinhaDoMeio("${m.nome} ${m.texto} · ${horaDaMensagem(m.em)}")
                        } else {
                            LinhaMensagem(m, abreBloco(anterior, m), cards[m.conta]?.let { cat.card(it) }, nomes, cat, toques, m.id == acesa, m.resposta?.let(irAte), aoResponder = { vm.respondendo = m }, podeApagar = m.voce || lido.modera) {
                                escopo.launch { vm.apagar(m.id)?.let { Toast.makeText(ctx, it, Toast.LENGTH_LONG).show() } }
                            }
                        }
                    }
                }
                if (lido.temMais) {
                    item(key = "antigas") {
                        LaunchedEffect(lido.mensagens.firstOrNull()?.id) { vm.carregarAntigas() }
                        Box(Modifier.fillMaxWidth().padding(12.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp) }
                    }
                }
            }
            if (!noFim) {
                Box(Modifier.align(Alignment.BottomCenter).padding(bottom = 8.dp)) { ChipCortado("Ir para as mais novas", true) { escopo.launch { lista.scrollToItem(0) } } }
            }
        }
        if (lido.semConexao) Text("Sem conexão. Tentando de novo…", color = Perigo, fontSize = 12.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(4.dp))
        val prefs = remember { ctx.getSharedPreferences("chat", Context.MODE_PRIVATE) }
        var avisoVisto by remember { mutableStateOf(prefs.getBoolean("aviso_visto", false)) }
        if (avisoVisto) {
            vm.respondendo?.let { BarraResposta(it.comoResposta()) { vm.respondendo = null } }
            CampoMensagem(vm.rascunho, vm.respondendo?.id, outros, { vm.rascunho = limitarMensagem(it) }, aoAnexar) {
                vm.enviar(vm.rascunho)
                vm.rascunho = ""
            }
        } else {
            AvisoDePrivacidade {
                prefs.edit().putBoolean("aviso_visto", true).apply()
                avisoVisto = true
            }
        }
    }
}

/** Aparece uma vez, antes da primeira mensagem. */
@Composable
private fun AvisoDePrivacidade(aoAceitar: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(12.dp).clip(FormaCartaoPequeno).background(Cartao).padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Antes de escrever", color = Texto, fontWeight = FontWeight.Bold, fontSize = 15.sp)
        Text(
            "Todos da galera leem o que você mandar, e quem entrar depois também. As mensagens ficam 30 dias no servidor do HavenHub e não são cifradas de ponta a ponta: quem cuida do app consegue ler. Não mande senhas.",
            color = TextoFraco,
            fontSize = 13.sp,
        )
        Button(onClick = aoAceitar, modifier = Modifier.align(Alignment.End)) { Text("Entendi") }
    }
}

@Composable
private fun CampoMensagem(texto: String, respondendo: Long?, nomes: List<String>, aoMudar: (String) -> Unit, aoAnexar: () -> Unit, aoEnviar: () -> Unit) {
    var campo by remember { mutableStateOf(TextFieldValue(texto, TextRange(texto.length))) }
    // Enviou, trocou de galera ou passou do limite: quem manda é o rascunho.
    if (campo.text != texto) campo = TextFieldValue(texto, TextRange(minOf(campo.selection.end, texto.length)))
    val sugeridos = if (campo.selection.collapsed) sugestoes(texto, campo.selection.end, nomes) else emptyList()
    if (sugeridos.isNotEmpty()) {
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            sugeridos.forEach { nome ->
                ChipCortado("@$nome", false) {
                    val (novo, cursor) = marcar(texto, campo.selection.end, nome)
                    campo = TextFieldValue(novo, TextRange(cursor))
                    aoMudar(novo)
                }
            }
        }
    }
    val foco = remember { FocusRequester() }
    val teclado = LocalSoftwareKeyboardController.current
    LaunchedEffect(respondendo) {
        if (respondendo != null) {
            foco.requestFocus()
            teclado?.show() // o campo podia já estar ativo, com o teclado fechado
        }
    }
    val pode = texto.isNotBlank()
    val letras = texto.codePointCount(0, texto.length)
    Row(Modifier.fillMaxWidth().padding(start = 4.dp, end = 4.dp, top = 4.dp), verticalAlignment = Alignment.Bottom) {
        IconButton(onClick = aoAnexar) { Icon(Icons.Outlined.Add, contentDescription = "Compartilhar partida, números, maestria ou loja", tint = Destaque) }
        BasicTextField(
            value = campo,
            onValueChange = {
                campo = it
                aoMudar(it.text)
            },
            maxLines = 5,
            textStyle = TextStyle(color = Texto, fontSize = 15.sp),
            cursorBrush = SolidColor(AcentoVal),
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            modifier = Modifier.weight(1f).focusRequester(foco).semantics { contentDescription = "Mensagem" },
        ) { campo ->
            Column(
                Modifier.heightIn(min = 48.dp).clip(FormaCartaoPequeno).background(CartaoAlto).border(1.dp, Borda, FormaCartaoPequeno).padding(horizontal = 12.dp, vertical = 13.dp),
            ) {
                Box(Modifier.fillMaxWidth()) {
                    if (texto.isEmpty()) Text("Mensagem", color = TextoFraco, fontSize = 15.sp, modifier = Modifier.clearAndSetSemantics {})
                    campo()
                }
                if (letras > MAX_MENSAGEM - 50) Text("$letras/$MAX_MENSAGEM", color = TextoFraco, fontSize = 11.sp, modifier = Modifier.align(Alignment.End))
            }
        }
        IconButton(onClick = aoEnviar, enabled = pode) {
            Icon(Icons.AutoMirrored.Outlined.Send, contentDescription = "Enviar", tint = if (pode) Destaque else TextoFraco)
        }
    }
}

/** Arrastar a mensagem para a direita responde, como no WhatsApp. */
@Composable
private fun ArrastarParaResponder(aoResponder: () -> Unit, mensagem: @Composable () -> Unit) {
    val limite = with(LocalDensity.current) { 56.dp.toPx() }
    val vibrar = LocalHapticFeedback.current
    var puxada by remember { mutableFloatStateOf(0f) }
    val x = animateFloatAsState(puxada, if (puxada > 0f) snap() else spring(), label = "arrastar")
    Box(
        Modifier.fillMaxWidth().draggable(
            rememberDraggableState { d ->
                val antes = puxada
                puxada = (antes + d).coerceIn(0f, limite * 1.3f)
                if (antes < limite && puxada >= limite) vibrar.performHapticFeedback(HapticFeedbackType.LongPress)
            },
            Orientation.Horizontal,
            onDragStopped = {
                if (puxada >= limite) aoResponder()
                puxada = 0f
            },
        ),
        contentAlignment = Alignment.CenterStart,
    ) {
        Icon(
            Icons.AutoMirrored.Outlined.Reply, contentDescription = null, tint = Destaque,
            modifier = Modifier.padding(start = 8.dp).size(24.dp).graphicsLayer { alpha = (x.value / limite).coerceIn(0f, 1f) },
        )
        Box(Modifier.graphicsLayer { translationX = x.value }) { mensagem() }
    }
}

/** Dia, "Fulano entrou" e "Fulano saiu". */
@Composable
private fun LinhaDoMeio(texto: String) =
    Text(texto, color = TextoFraco, fontSize = 12.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp))

private val LarguraFala = 280.dp

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun LinhaMensagem(
    m: Mensagem, abre: Boolean, card: String?, nomes: List<String>, cat: CatalogoGalera, toques: ToquesDoChat,
    acesa: Boolean, aoIr: (() -> Unit)?, aoResponder: () -> Unit, podeApagar: Boolean, aoApagar: () -> Unit,
) {
    var menu by remember { mutableStateOf(false) }
    ArrastarParaResponder(aoResponder) { Row(
        Modifier.fillMaxWidth().padding(top = if (abre) 10.dp else 3.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp, if (m.voce) Alignment.End else Alignment.Start),
    ) {
        if (!m.voce) {
            if (abre) Box(Modifier.clickable(onClickLabel = "Abrir o perfil") { toques.pessoa(m.conta) }) { ArteCard(card, 32.dp) } else Box(Modifier.size(32.dp))
        }
        Column(horizontalAlignment = if (m.voce) Alignment.End else Alignment.Start) {
            if (abre && !m.voce) {
                Text(
                    m.nome, color = Destaque, fontWeight = FontWeight.Bold, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.clickable(onClickLabel = "Abrir o perfil") { toques.pessoa(m.conta) }.padding(bottom = 3.dp),
                )
            }
            Box {
                val tocar = toqueDoCartao(m, toques)
                Box(
                    Modifier.widthIn(max = LarguraFala).clip(FormaCartaoPequeno).background(if (m.voce) Destaque.copy(alpha = if (acesa) 0.4f else 0.16f) else if (acesa) CartaoAlto else Cartao).combinedClickable(
                        onLongClickLabel = "Responder ou apagar",
                        onLongClick = { menu = true },
                        onDoubleClick = aoResponder,
                        onClick = tocar ?: {},
                    ),
                ) {
                    if (m.tipo == "texto") {
                        ComCitada(m.resposta, aoIr) { Fala(m.texto.orEmpty(), horaDaMensagem(m.em), nomes, it) }
                    } else {
                        Column {
                            m.resposta?.let { Citada(it, MargemCitada, aoIr) }
                            CartaoDoChat(m, cat)
                        }
                    }
                }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }, containerColor = CartaoAlto) {
                    DropdownMenuItem(text = { Text("Responder", color = Texto) }, onClick = { menu = false; aoResponder() })
                    if (podeApagar) DropdownMenuItem(text = { Text("Apagar para todos", color = Perigo) }, onClick = { menu = false; aoApagar() })
                }
            }
        }
    } }
}

/** A mensagem respondida, dentro da resposta; tocar leva até ela. */
@Composable
private fun Citada(r: Resposta, modifier: Modifier = Modifier, aoIr: (() -> Unit)? = null, fundo: Color = Fundo.copy(alpha = 0.5f)) {
    Column(
        modifier.clip(FormaCartaoPequeno).background(fundo)
            .then(if (aoIr != null) Modifier.clickable(onClickLabel = "Ir até a mensagem", onClick = aoIr) else Modifier)
            .padding(horizontal = 10.dp, vertical = 6.dp),
    ) {
        if (r.tipo != null) Text(if (r.voce) "Você" else r.nome.orEmpty(), color = Destaque, fontWeight = FontWeight.Bold, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(trecho(r), color = TextoFraco, fontSize = 13.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

private val MargemCitada = Modifier.padding(start = 8.dp, end = 8.dp, top = 8.dp)

/** O texto embaixo da mensagem respondida, os dois com a largura do maior. */
@Composable
private fun ComCitada(r: Resposta?, aoIr: (() -> Unit)? = null, fala: @Composable (Modifier) -> Unit) {
    if (r == null) return fala(Modifier)
    Column(Modifier.width(IntrinsicSize.Max)) {
        Citada(r, MargemCitada.fillMaxWidth(), aoIr)
        fala(Modifier.fillMaxWidth())
    }
}

/** Em cima do campo: o que está sendo respondido, e o "x" para desistir. */
@Composable
private fun BarraResposta(r: Resposta, aoDesistir: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(start = 12.dp, end = 4.dp, top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Citada(r, Modifier.weight(1f), fundo = Cartao)
        IconButton(onClick = aoDesistir) { Icon(Icons.Outlined.Close, contentDescription = "Não responder mais", tint = TextoFraco) }
    }
}

@Composable
private fun Fala(texto: String, rodape: String, nomes: List<String> = emptyList(), modifier: Modifier = Modifier) {
    val cor = Destaque
    val comMarcados = remember(texto, nomes, cor) {
        buildAnnotatedString {
            append(texto)
            marcados(texto, nomes).forEach { addStyle(SpanStyle(color = cor, fontWeight = FontWeight.Bold), it.first, it.last + 1) }
        }
    }
    Column(modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
        Text(comMarcados, color = Texto, fontSize = 15.sp)
        Text(rodape, color = TextoFraco, fontSize = 11.sp, modifier = Modifier.align(Alignment.End))
    }
}

/** A mensagem que ainda não chegou: apagada enquanto envia; com o motivo e o que fazer, se falhou. */
@Composable
private fun LinhaEnvio(e: Envio, aoTentar: () -> Unit, aoDescartar: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalAlignment = Alignment.End) {
        Box(Modifier.alpha(0.6f).widthIn(max = LarguraFala).clip(FormaCartaoPequeno).background(Destaque.copy(alpha = 0.16f))) {
            ComCitada(e.resposta) { Fala(e.texto ?: "Cartão", if (e.erro == null) "Enviando…" else "Não enviada", modifier = it) }
        }
        if (e.erro != null) {
            Text(e.erro, color = Perigo, fontSize = 12.sp, textAlign = TextAlign.End, modifier = Modifier.widthIn(max = LarguraFala).padding(top = 4.dp))
            Row {
                TextButton(onClick = aoDescartar) { Text("Descartar", color = TextoFraco) }
                TextButton(onClick = aoTentar) { Text("Tentar de novo", color = Destaque) }
            }
        }
    }
}
