package br.lojavava.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import br.lojavava.atualizacao.EstadoAtualizacao
import br.lojavava.colecao.possui
import br.lojavava.perfil.nomeTopo
import br.lojavava.perfil.subtituloLoja
import android.content.Intent
import android.widget.Toast
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.FileProvider
import br.lojavava.compartilhar.dataBrasilia
import br.lojavava.compartilhar.gerarImagemLoja
import br.lojavava.compartilhar.textoCompartilhar
import br.lojavava.loja.Item
import br.lojavava.loja.textoReais
import kotlinx.coroutines.launch
import br.lojavava.historico.DiaHistorico
import br.lojavava.historico.vezAnterior
import br.lojavava.perfil.FUSO_GRUPO
import coil.compose.AsyncImage
import java.time.LocalDate
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Loja do jogador. [sessao] muda a cada login novo e faz a loja ser lida de novo.
 * [atualizacao] liga a faixa "Atualização disponível" (nunca segura a loja).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LojaTela(
    nome: String,
    vm: LojaViewModel,
    sessao: Int,
    atualizacao: EstadoAtualizacao,
    aoAtualizar: () -> Unit,
    aoReconectar: () -> Unit,
    aoAbrirSkin: (nivel1: String) -> Unit,
    /** Toque num acessório: (uuid, ItemTypeID, preço em CR). */
    aoAbrirAcessorio: (id: String, tipo: String, preco: Int) -> Unit = { _, _, _ -> },
    desejos: Set<String> = emptySet(),
    /** Skins que a conta já tem (vazio enquanto a coleção não chega ou se falhar). */
    colecao: Set<String> = emptySet(),
    aoDesconectar: () -> Unit,
    /** Nick do jogo (null → [nome] do convite) e arte do card equipado (null → sem quadrado). */
    nick: String? = null,
    cardUrl: String? = null,
    /** R$ por VP (null → reais escondidos) e abrir as Configurações (menu ⋮). */
    taxaVp: Double? = null,
    aoConfiguracoes: () -> Unit = {},
    /** Raridade de cada skin (id do nível 1 → cor; as raras ganham brilho); vazio → sem brilho. */
    raridades: Map<String, Raridade> = emptyMap(),
    /** Lojas guardadas pelo bot, para dizer a última vez que cada skin veio; vazio → não diz nada. */
    historico: List<DiaHistorico> = emptyList(),
) {
    LaunchedEffect(sessao) { vm.carregar(sessao) }
    val estado by vm.estado.collectAsState()
    var ultimaPronta by remember { mutableStateOf<EstadoLoja.Pronta?>(null) }
    if (estado is EstadoLoja.Pronta) ultimaPronta = estado as EstadoLoja.Pronta
    var confirmarSaida by remember { mutableStateOf(false) }
    val ctx = LocalContext.current
    val escopo = rememberCoroutineScope()
    var compartilhando by remember { mutableStateOf(false) }
    val aoCompartilhar: (() -> Unit)? = ultimaPronta?.takeIf { !compartilhando }?.let { p ->
        {
            compartilhando = true
            escopo.launch {
                try {
                    val arq = gerarImagemLoja(ctx, nome, p.loja, p.skins)
                    val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.arquivos", arq)
                    val envio = Intent(Intent.ACTION_SEND).apply {
                        type = "image/png"
                        putExtra(Intent.EXTRA_STREAM, uri)
                        putExtra(Intent.EXTRA_TEXT, textoCompartilhar(nome.ifBlank { "Valorant" }, dataBrasilia()))
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                    ctx.startActivity(Intent.createChooser(envio, "Compartilhar loja"))
                } catch (e: kotlinx.coroutines.CancellationException) {
                    throw e
                } catch (_: Exception) {
                    Toast.makeText(ctx, "Não deu para gerar a imagem", Toast.LENGTH_SHORT).show()
                } finally {
                    compartilhando = false
                }
            }
        }
    }

    Column(Modifier.fillMaxSize().background(Fundo)) {
        val mostrada = when (val e = estado) {
            is EstadoLoja.Pronta -> e
            EstadoLoja.Carregando -> ultimaPronta
            else -> null
        }
        Topo(
            nome = nomeTopo(nick, nome),
            cardUrl = cardUrl,
            pronta = mostrada,
            aoReconectar = aoReconectar,
            aoCompartilhar = aoCompartilhar,
            aoConfiguracoes = aoConfiguracoes,
            aoDesconectar = { confirmarSaida = true },
        )
        FaixaAtualizacao(atualizacao, aoAtualizar)
        if (mostrada?.botPerdeuLogin == true) {
            Text(
                "O bot perdeu seu login — toque para entrar de novo",
                color = Color.White,
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Perigo)
                    .clickable(onClick = aoReconectar)
                    .padding(horizontal = 16.dp, vertical = 12.dp),
            )
        }
        PullToRefreshBox(
            isRefreshing = estado is EstadoLoja.Carregando && mostrada != null,
            onRefresh = vm::recarregar,
            modifier = Modifier.fillMaxSize(),
        ) {
            when {
                mostrada != null -> Conteudo(mostrada, desejos, colecao, taxaVp, aoAbrirSkin, aoAbrirAcessorio, raridades, historico)
                estado is EstadoLoja.LoginExpirou -> Aviso(
                    titulo = "Seu login expirou",
                    texto = "A Riot pediu para você entrar de novo.",
                    botao = "Entrar de novo",
                    aoClicar = aoReconectar,
                )
                estado is EstadoLoja.Erro -> Aviso(
                    titulo = "Ops",
                    texto = (estado as EstadoLoja.Erro).msg,
                    botao = "Tentar de novo",
                    aoClicar = vm::recarregar,
                )
                else -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            }
        }
    }

    if (confirmarSaida) {
        AlertDialog(
            onDismissRequest = { confirmarSaida = false },
            title = { Text("Desconectar deste celular?") },
            text = {
                Text(
                    "O app esquece sua conta neste celular. O bot do grupo continua funcionando. " +
                        "Para voltar a usar o app, peça um convite novo ao Matheus.",
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    confirmarSaida = false
                    aoDesconectar()
                }) { Text("Desconectar", color = Perigo) }
            },
            dismissButton = {
                TextButton(onClick = { confirmarSaida = false }) { Text("Cancelar", color = Texto) }
            },
            containerColor = Cartao,
            titleContentColor = Texto,
            textContentColor = Texto,
        )
    }
}

@Composable
private fun FaixaAtualizacao(estado: EstadoAtualizacao, aoAtualizar: () -> Unit) {
    val (texto, aviso) = when (estado) {
        EstadoAtualizacao.Nenhuma -> return
        is EstadoAtualizacao.Baixando -> "Baixando atualização…" to null
        is EstadoAtualizacao.Disponivel ->
            "Atualização disponível (v${estado.versao.versionName}) — toque para atualizar" to estado.aviso
    }
    Column(
        Modifier
            .fillMaxWidth()
            .background(Destaque)
            .clickable(enabled = estado is EstadoAtualizacao.Disponivel, onClick = aoAtualizar)
            .padding(horizontal = 16.dp, vertical = 12.dp),
    ) {
        Text(texto, color = SobreDestaque, fontWeight = FontWeight.Bold)
        if (aviso != null) Text(aviso, color = SobreDestaque, fontSize = 13.sp)
    }
}

@Composable
private fun Topo(
    nome: String,
    cardUrl: String?,
    pronta: EstadoLoja.Pronta?,
    aoReconectar: () -> Unit,
    aoCompartilhar: (() -> Unit)?,
    aoConfiguracoes: () -> Unit,
    aoDesconectar: () -> Unit,
) {
    var menu by remember { mutableStateOf(false) }
    var escolhendo by remember { mutableStateOf(false) }
    val mandarNoChat = LocalCompartilhar.current
    if (escolhendo && pronta != null && mandarNoChat != null) {
        EscolherOpcao("Qual skin?", opcoesDaLoja(pronta), "", { escolhendo = false }) {
            escolhendo = false
            mandarNoChat(it.campos)
        }
    }
    val falta = pronta?.let { restante(it.loja.diariaSegundos, it.carregadaEm) }
    TopoJogador(
        nick = nome,
        cardUrl = cardUrl,
        subtitulo = subtituloLoja(falta),
        modifier = Modifier.padding(start = 16.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
    ) {
        Box {
            IconButton(onClick = { menu = true }) {
                Text("⋮", color = Texto, fontSize = 22.sp, fontWeight = FontWeight.Bold)
            }
            DropdownMenu(
                expanded = menu,
                onDismissRequest = { menu = false },
                containerColor = Cartao,
            ) {
                DropdownMenuItem(
                    text = { Text("Compartilhar loja", color = if (aoCompartilhar != null) Texto else TextoFraco) },
                    enabled = aoCompartilhar != null,
                    onClick = {
                        menu = false
                        aoCompartilhar?.invoke()
                    },
                )
                if (mandarNoChat != null && pronta != null) {
                    DropdownMenuItem(
                        text = { Text("Mandar uma skin no chat", color = Texto) },
                        onClick = {
                            menu = false
                            escolhendo = true
                        },
                    )
                }
                DropdownMenuItem(
                    text = { Text("Configurações", color = Texto) },
                    onClick = {
                        menu = false
                        aoConfiguracoes()
                    },
                )
                DropdownMenuItem(
                    text = { Text("Entrar de novo na Riot", color = Texto) },
                    onClick = {
                        menu = false
                        aoReconectar()
                    },
                )
                DropdownMenuItem(
                    text = { Text("Desconectar deste celular", color = Texto) },
                    onClick = {
                        menu = false
                        aoDesconectar()
                    },
                )
            }
        }
    }
}

@Composable
private fun Aviso(titulo: String, texto: String, botao: String, aoClicar: () -> Unit) {
    // LazyColumn para o puxar-para-atualizar funcionar também aqui.
    LazyColumn(
        Modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        item {
            Text(titulo, style = MaterialTheme.typography.headlineSmall, color = Texto, textAlign = TextAlign.Center)
        }
        item { Text(texto, color = TextoFraco, textAlign = TextAlign.Center) }
        item { Button(onClick = aoClicar) { Text(botao) } }
    }
}

internal fun opcoesDaLoja(p: EstadoLoja.Pronta): List<Opcao> = p.loja.diaria.map {
    Opcao(nomeSkin(p.skins[it.id]), precoVp(it.preco), p.skins[it.id]?.imagem, mapOf("tipo" to "loja", "skin" to it.id))
}

/** Segundos que faltam, atualizado a cada segundo. */
@Composable
private fun restante(total: Long, desde: Long): Long {
    val agora by produceState(System.currentTimeMillis(), desde) {
        while (true) {
            value = System.currentTimeMillis()
            delay(1_000)
        }
    }
    return total - (agora - desde) / 1_000
}

private fun ate(desde: Long, segundos: Long): String =
    SimpleDateFormat("dd/MM", Locale.US).format(Date(desde + segundos * 1_000))

@Composable
private fun Conteudo(
    p: EstadoLoja.Pronta,
    desejos: Set<String>,
    colecao: Set<String>,
    taxaVp: Double?,
    aoAbrirSkin: (String) -> Unit,
    aoAbrirAcessorio: (String, String, Int) -> Unit,
    raridades: Map<String, Raridade>,
    historico: List<DiaHistorico>,
) {
    val loja = p.loja
    val hoje = LocalDate.now(FUSO_GRUPO).toString()
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item { FaixaSaldo(p, taxaVp) }
        item {
            // O contador só recompõe este título, não a lista inteira.
            val falta = restante(loja.diariaSegundos, p.carregadaEm)
            Secao("Loja diária", "troca em ${contador(falta)}")
        }
        grade(loja.diaria) { o ->
            CartaoItem(
                imagem = p.skins[o.id]?.imagem,
                nome = nomeSkin(p.skins[o.id]),
                desejo = o.id in desejos,
                jaTem = possui(colecao, o.id),
                raridade = raridades[o.id.lowercase()],
                aoTocar = { aoAbrirSkin(o.id) },
            ) {
                Preco(precoVp(o.preco))
                Detalhe(textoReais(o.preco, taxaVp))
                Detalhe(vezAnterior(historico, o.id, hoje))
            }
        }

        loja.mercado?.let { mercado ->
            item { Secao("Mercado noturno", "até ${ate(p.carregadaEm, loja.mercadoSegundos)}") }
            grade(mercado) { o ->
                CartaoItem(
                    imagem = p.skins[o.id]?.imagem,
                    nome = nomeSkin(p.skins[o.id]),
                    selo = "-${o.desconto}%",
                    corSelo = Perigo,
                    corTextoSelo = Color.White,
                    desejo = o.id in desejos,
                jaTem = possui(colecao, o.id),
                    raridade = raridades[o.id.lowercase()],
                    aoTocar = { aoAbrirSkin(o.id) },
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            precoVp(o.precoOriginal),
                            color = TextoFraco,
                            fontSize = 12.sp,
                            textDecoration = TextDecoration.LineThrough,
                        )
                        Spacer(Modifier.width(6.dp))
                        Preco(precoVp(o.preco))
                    }
                    Detalhe(textoReais(o.preco, taxaVp))
                    Detalhe(vezAnterior(historico, o.id, hoje))
                }
            }
        }

        loja.acessorios?.let { acessorios ->
            item { Secao("Acessórios", "até ${ate(p.carregadaEm, loja.acessoriosSegundos)}") }
            grade(acessorios) { o ->
                val item = p.acessorios[o.id]
                CartaoItem(
                    imagem = item?.imagem,
                    imagemVertical = item?.imagemVertical,
                    nome = nomeAcessorio(item),
                    selo = tipoAcessorio(o.tipo),
                    aoTocar = { aoAbrirAcessorio(o.id, o.tipo, o.preco) },
                ) { Preco(precoCr(o.preco)) }
            }
        }
    }
}

/** Saldo da conta no topo da loja; carrega à parte e nunca segura a loja. */
@Composable
private fun FaixaSaldo(p: EstadoLoja.Pronta, taxaVp: Double?) {
    Surface(color = Cartao, shape = FormaCartaoPequeno) {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            val c = p.carteira
            when {
                c != null -> {
                    Text(textoSaldo(c, taxaVp), color = Texto, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                    Text(
                        textoQuantasCabem(c.vp, p.loja.diaria.map { it.preco }),
                        color = TextoFraco,
                        fontSize = 13.sp,
                    )
                }
                p.carteiraFalhou -> Text("Saldo indisponível", color = TextoFraco, fontSize = 13.sp)
                else -> Text("Carregando saldo…", color = TextoFraco, fontSize = 13.sp)
            }
        }
    }
}

/** Itens em duas colunas. */
private fun <T> LazyListScope.grade(itens: List<T>, cartao: @Composable (T) -> Unit) {
    val linhas = itens.chunked(2)
    items(linhas.size) { i ->
        val linha = linhas[i]
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            linha.forEach { Box(Modifier.weight(1f)) { cartao(it) } }
            if (linha.size == 1) Spacer(Modifier.weight(1f))
        }
    }
}

@Composable
private fun Secao(titulo: String, detalhe: String) {
    Row(
        Modifier.fillMaxWidth().padding(top = 8.dp),
        verticalAlignment = Alignment.Bottom,
    ) {
        Text(
            titulo,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = Texto,
            modifier = Modifier.weight(1f),
        )
        Text(detalhe, color = TextoFraco, fontSize = 13.sp)
    }
}

@Composable
private fun Preco(texto: String) {
    Text(texto, color = Texto, fontWeight = FontWeight.Bold, fontSize = 14.sp)
}

/** Linha fraca abaixo do VP ("≈ R$ 66,32", "Última vez há 21 dias"); null não mostra nada. */
@Composable
private fun Detalhe(texto: String?) {
    if (texto != null) Text(texto, color = TextoFraco, fontSize = 12.sp)
}

@Composable
private fun CartaoItem(
    imagem: String?,
    nome: String,
    imagemVertical: String? = null,
    selo: String? = null,
    corSelo: Color = Destaque,
    corTextoSelo: Color = SobreDestaque,
    desejo: Boolean = false,
    jaTem: Boolean = false,
    raridade: Raridade? = null,
    aoTocar: (() -> Unit)? = null,
    preco: @Composable () -> Unit,
) {
    Surface(color = Cartao, shape = FormaCartaoPequeno, modifier = Modifier.entrada().brilhoRaridade(raridade, FormaCartaoPequeno)) {
        val toque = if (aoTocar != null) Modifier.clickable(onClick = aoTocar) else Modifier
        Column(Modifier.fillMaxWidth().then(toque).padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Box(Modifier.fillMaxWidth().height(96.dp)) {
                when {
                    imagemVertical != null -> Row(
                        Modifier.fillMaxSize(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Imagem(imagemVertical, Modifier.weight(0.35f).fillMaxSize())
                        Imagem(imagem, Modifier.weight(0.65f).fillMaxSize())
                    }
                    imagem != null -> Imagem(imagem, Modifier.fillMaxSize())
                    else -> Text(
                        nome,
                        color = Texto,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.align(Alignment.Center),
                    )
                }
                if (desejo) {
                    Text(
                        "⭐ Desejo",
                        color = Texto,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .clip(RoundedCornerShape(4.dp))
                            .background(Fundo)
                            .padding(horizontal = 6.dp, vertical = 2.dp),
                    )
                }
                if (jaTem) {
                    Text(
                        "✓ Você já tem",
                        color = SobreDestaque,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .clip(RoundedCornerShape(4.dp))
                            .background(Destaque)
                            .padding(horizontal = 6.dp, vertical = 2.dp),
                    )
                }
                if (selo != null) {
                    Text(
                        selo,
                        color = corTextoSelo,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .clip(RoundedCornerShape(4.dp))
                            .background(corSelo)
                            .padding(horizontal = 6.dp, vertical = 2.dp),
                    )
                }
            }
            Text(
                nome,
                color = Texto,
                fontSize = 13.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.height(36.dp),
            )
            preco()
        }
    }
}

@Composable
private fun Imagem(url: String?, modifier: Modifier) {
    if (url == null) {
        Box(modifier)
        return
    }
    AsyncImage(
        model = url,
        contentDescription = null,
        contentScale = ContentScale.Fit,
        modifier = modifier,
    )
}
