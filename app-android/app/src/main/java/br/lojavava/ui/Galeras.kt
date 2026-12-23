package br.lojavava.ui

import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import br.lojavava.BuildConfig
import br.lojavava.Fluxo
import br.lojavava.galera.ChatViewModel
import br.lojavava.galera.ConviteGalera
import br.lojavava.galera.Membro
import br.lojavava.galera.nomeMembro
import br.lojavava.galera.textoDoConvite
import kotlinx.coroutines.launch

private const val PRINCIPAL = "HavenHub"

/** As galeras da pessoa: id (null = a principal) e nome. */
internal fun galerasPara(fluxo: Fluxo): List<Pair<String?, String>> =
    (if (fluxo.contaAtiva) listOf(null to PRINCIPAL) else emptyList()) + fluxo.galeras.map { it.id to it.nome }

/** "Mandar no chat" de qualquer tela ([pode] = as partidas dela são da própria pessoa): a pessoa escolhe a galera, e só então o cartão vai. */
@Composable
internal fun ComCompartilhar(fluxo: Fluxo, chat: ChatViewModel, pode: Boolean, conteudo: @Composable () -> Unit) {
    val ctx = LocalContext.current
    val escopo = rememberCoroutineScope()
    var campos by remember { mutableStateOf<Map<String, Any>?>(null) }
    val galeras = galerasPara(fluxo)
    CompositionLocalProvider(LocalCompartilhar provides if (!pode || galeras.isEmpty()) null else ({ campos = it }), content = conteudo)
    campos?.let { c ->
        EscolherOpcao("Mandar para qual galera?", galeras.map { (id, nome) -> Opcao(nome, null, null, mapOf("galera" to id.orEmpty())) }, "", { campos = null }) { o ->
            campos = null
            escopo.launch {
                val erro = chat.compartilhar((o.campos["galera"] as String).ifEmpty { null }, c)
                Toast.makeText(ctx, erro ?: "Mandado no chat de ${o.titulo}.", Toast.LENGTH_LONG).show()
            }
        }
    }
}

/** As janelas que o topo da Galera abre. */
private enum class Janela { Criar, Convite, Trocar, Remover, Passar, Largar }

/** Nome da galera aberta (toca para trocar, se houver mais de uma) e o ⋮ com o que dá para fazer nela. */
@Composable
fun TopoGaleras(fluxo: Fluxo, membros: List<Membro>, aoMudar: () -> Unit, aoAbrirSolicitacoes: () -> Unit) {
    val ctx = LocalContext.current
    val escopo = rememberCoroutineScope()
    val atual = fluxo.galeraAtual
    var trocando by remember { mutableStateOf(false) }
    var menu by remember { mutableStateOf(false) }
    var janela by rememberSaveable { mutableStateOf<Janela?>(null) }
    val opcoes = galerasPara(fluxo)
    val pedidos = if (atual == null && fluxo.podeNotificar) fluxo.esperando.size else 0

    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(end = 4.dp)) {
        Box(Modifier.weight(1f)) {
            Text(
                (atual?.nome ?: if (opcoes.size > 1) PRINCIPAL else "Galera") + if (opcoes.size > 1) " ▾" else "",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = Texto,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .clickable(enabled = opcoes.size > 1, onClickLabel = "Trocar de galera") { trocando = true }
                    .padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 8.dp),
            )
            DropdownMenu(expanded = trocando, onDismissRequest = { trocando = false }, containerColor = Cartao) {
                for ((id, nome) in opcoes) {
                    ItemMenu(nome + contagem(fluxo.naoLidas(id)), if (id == atual?.id) Destaque else Texto) {
                        trocando = false
                        fluxo.abrirGalera(id)
                    }
                }
            }
        }
        Box {
            IconButton(onClick = { menu = true }, modifier = Modifier.semantics { contentDescription = "Opções da galera" }) {
                BadgedBox(badge = { if (pedidos > 0) Badge(containerColor = AcentoVal, contentColor = Color.White) { Text("$pedidos") } }) {
                    Text("⋮", color = Texto, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                }
            }
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }, containerColor = Cartao) {
                val abrir = { j: Janela ->
                    menu = false
                    janela = j
                }
                if (atual == null && fluxo.podeNotificar) {
                    ItemMenu(if (pedidos > 0) "Solicitações ($pedidos)" else "Solicitações") {
                        menu = false
                        aoAbrirSolicitacoes()
                    }
                }
                if (atual?.minha == true) {
                    ItemMenu("Convidar") {
                        menu = false
                        val envio = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, textoDoConvite(atual, BuildConfig.PAINEL_URL))
                        ctx.startActivity(Intent.createChooser(envio, "Convidar para ${atual.nome}"))
                    }
                    ItemMenu("Trocar o código") { abrir(Janela.Trocar) }
                    ItemMenu("Remover alguém") { abrir(Janela.Remover) }
                    ItemMenu("Passar para outra pessoa") { abrir(Janela.Passar) }
                    ItemMenu("Apagar a galera", Perigo) { abrir(Janela.Largar) }
                } else if (atual != null) {
                    ItemMenu("Sair da galera", Perigo) { abrir(Janela.Largar) }
                }
                if (atual != null || fluxo.contaAtiva) {
                    val mudo = fluxo.silenciada(atual?.id)
                    ItemMenu(if (mudo) "Voltar a avisar do chat" else "Silenciar o chat") {
                        menu = false
                        escopo.launch { Toast.makeText(ctx, fluxo.silenciar(atual?.id, !mudo), Toast.LENGTH_LONG).show() }
                    }
                }
                ItemMenu("Criar uma galera") { abrir(Janela.Criar) }
                ItemMenu("Tenho um convite") { abrir(Janela.Convite) }
                if (!fluxo.contaAtiva && !fluxo.pediuGalera) {
                    ItemMenu("Pedir para entrar na do HavenHub") {
                        menu = false
                        escopo.launch { Toast.makeText(ctx, fluxo.pedirGalera(), Toast.LENGTH_LONG).show() }
                    }
                }
            }
        }
    }

    val fechar = { janela = null }
    // A galera de quando a janela abriu: ao sair ou apagar, [atual] muda antes de a janela fechar.
    val alvo = remember(janela) { atual }
    when (janela) {
        Janela.Criar -> CriarDialogo(fluxo::criarGalera, fechar)
        Janela.Convite -> CodigoDialogo(fechar) {
            janela = null
            fluxo.convite = it
        }
        Janela.Trocar -> alvo?.let { g ->
            ConfirmarDialogo("Trocar o código?", "O link e o código que você já mandou param de funcionar. Quem está na galera continua.", "Trocar", fechar) { fluxo.trocarCodigo(g) }
        }
        Janela.Remover -> alvo?.let { g ->
            EscolherDialogo("Remover alguém", "Remover", { "Remover $it?" }, "O código do convite também muda, para a pessoa não voltar com o antigo.", membros, fechar) { m ->
                fluxo.removerDaGalera(g, m.id).also { if (it == null) aoMudar() }
            }
        }
        Janela.Passar -> alvo?.let { g ->
            EscolherDialogo("Passar para quem?", "Passar", { "Passar ${g.nome} para $it?" }, "Só essa pessoa vai poder convidar, remover e apagar. Você continua na galera e pode sair quando quiser.", membros, fechar) { m ->
                fluxo.passarGalera(g, m.id)
            }
        }
        Janela.Largar -> alvo?.let { g ->
            if (g.minha) {
                ConfirmarDialogo("Apagar ${g.nome}?", "Ela some para todo mundo e não dá para desfazer. As contas e as partidas de cada um continuam.", "Apagar", fechar) { fluxo.largarGalera(g) }
            } else {
                ConfirmarDialogo("Sair de ${g.nome}?", "Ninguém dela vê mais os seus dados. Para voltar, só com outro convite.", "Sair", fechar) { fluxo.largarGalera(g) }
            }
        }
        null -> Unit
    }
}

/** " (3)", ou nada; o servidor conta até 100. */
internal fun contagem(n: Int): String = if (n == 0) "" else if (n > 99) " (99+)" else " ($n)"

@Composable
private fun ItemMenu(texto: String, cor: Color = Texto, aoTocar: () -> Unit) =
    DropdownMenuItem(text = { Text(texto, color = cor, maxLines = 1, overflow = TextOverflow.Ellipsis) }, onClick = aoTocar)

/**
 * Por cima da aba para quem não está em nenhuma galera: cria a dela, usa um convite ou pede para entrar na principal.
 * As outras abas continuam funcionando.
 */
@Composable
fun SemGalera(fluxo: Fluxo) {
    val ctx = LocalContext.current
    val escopo = rememberCoroutineScope()
    var enviando by remember { mutableStateOf(false) }
    var janela by rememberSaveable { mutableStateOf<Janela?>(null) }
    Box(
        Modifier
            .fillMaxSize()
            .background(Fundo)
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {},
        contentAlignment = Alignment.Center,
    ) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Monte a sua galera", color = Texto, fontWeight = FontWeight.Bold, fontSize = 20.sp, textAlign = TextAlign.Center)
            Text(
                "Um ranking só com quem você convidar: a loja do dia, o elo e as partidas de cada um.",
                color = TextoFraco,
                fontSize = 14.sp,
                textAlign = TextAlign.Center,
            )
            Button(onClick = { janela = Janela.Criar }, modifier = Modifier.fillMaxWidth()) { Text("Criar minha galera") }
            ChipCortado("Tenho um convite", false) { janela = Janela.Convite }
            if (fluxo.pediuGalera) {
                Text("Você pediu para entrar na do HavenHub. Assim que aceitarem, ela abre aqui.", color = TextoFraco, fontSize = 13.sp, textAlign = TextAlign.Center)
            } else {
                TextButton(
                    enabled = !enviando,
                    onClick = {
                        enviando = true
                        escopo.launch {
                            val msg = fluxo.pedirGalera()
                            enviando = false
                            Toast.makeText(ctx, msg, Toast.LENGTH_LONG).show()
                        }
                    },
                ) { Text(if (enviando) "Enviando…" else "Pedir para entrar na do HavenHub", color = Destaque) }
            }
        }
    }
    when (janela) {
        Janela.Criar -> CriarDialogo(fluxo::criarGalera) { janela = null }
        Janela.Convite -> CodigoDialogo({ janela = null }) {
            janela = null
            fluxo.convite = it
        }
        else -> Unit
    }
}

/** Janela com um botão que chama o servidor: fecha se der certo (null), senão mostra o texto do erro. */
@Composable
private fun JanelaDeAcao(
    titulo: String,
    rotulo: String,
    pode: Boolean,
    aoFechar: () -> Unit,
    acao: suspend () -> String?,
    perigo: Boolean = false,
    conteudo: @Composable () -> Unit,
) {
    val escopo = rememberCoroutineScope()
    var ocupado by remember { mutableStateOf(false) }
    var erro by remember { mutableStateOf<String?>(null) }
    AlertDialog(
        onDismissRequest = { if (!ocupado) aoFechar() },
        title = { Text(titulo) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                conteudo()
                erro?.let { Text(it, color = Perigo) }
            }
        },
        confirmButton = {
            TextButton(
                enabled = pode && !ocupado,
                onClick = {
                    ocupado = true
                    escopo.launch {
                        erro = acao()
                        ocupado = false
                        if (erro == null) aoFechar()
                    }
                },
            ) { Text(if (ocupado) "Aguarde…" else rotulo, color = if (!pode || ocupado) TextoFraco else if (perigo) Perigo else Destaque) }
        },
        dismissButton = { TextButton(enabled = !ocupado, onClick = aoFechar) { Text("Cancelar", color = TextoFraco) } },
        containerColor = Cartao,
        titleContentColor = Texto,
        textContentColor = TextoFraco,
    )
}

@Composable
private fun ConfirmarDialogo(titulo: String, texto: String, rotulo: String, aoFechar: () -> Unit, acao: suspend () -> String?) =
    JanelaDeAcao(titulo, rotulo, true, aoFechar, acao, perigo = true) { Text(texto) }

@Composable
private fun Campo(valor: String, rotulo: String, aoMudar: (String) -> Unit) = OutlinedTextField(
    value = valor,
    onValueChange = aoMudar,
    label = { Text(rotulo) },
    singleLine = true,
    colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = Destaque, unfocusedBorderColor = TextoFraco, cursorColor = Destaque),
    modifier = Modifier.fillMaxWidth(),
)

@Composable
private fun CriarDialogo(aoCriar: suspend (String) -> String?, aoFechar: () -> Unit) {
    var nome by rememberSaveable { mutableStateOf("") }
    JanelaDeAcao("Criar uma galera", "Criar", nome.trim().length >= 3, aoFechar, { aoCriar(nome) }) {
        Text("Depois é só tocar em ⋮ e Convidar. Cabem 10 pessoas, contando você.")
        Campo(nome, "Nome da galera") { nome = it.take(24) }
    }
}

/** Só confere o tamanho; quem diz se o código vale é a janela do convite, que abre em seguida. */
@Composable
private fun CodigoDialogo(aoFechar: () -> Unit, aoContinuar: (String) -> Unit) {
    var codigo by rememberSaveable { mutableStateOf("") }
    val limpo = codigo.filter { it.isLetterOrDigit() }.uppercase()
    AlertDialog(
        onDismissRequest = aoFechar,
        title = { Text("Tenho um convite") },
        text = { Campo(codigo, "Código de 8 letras") { codigo = it.take(12) } },
        confirmButton = { TextButton(enabled = limpo.length == 8, onClick = { aoContinuar(limpo) }) { Text("Continuar", color = if (limpo.length == 8) Destaque else TextoFraco) } },
        dismissButton = { TextButton(onClick = aoFechar) { Text("Cancelar", color = TextoFraco) } },
        containerColor = Cartao,
        titleContentColor = Texto,
        textContentColor = TextoFraco,
    )
}

@Composable
private fun EscolherDialogo(
    titulo: String,
    rotulo: String,
    pergunta: (nome: String) -> String,
    aviso: String,
    membros: List<Membro>,
    aoFechar: () -> Unit,
    acao: suspend (Membro) -> String?,
) {
    val outros = membros.filter { !it.voce }
    var alvo by remember { mutableStateOf<Membro?>(null) }
    alvo?.let { m ->
        ConfirmarDialogo(pergunta(nomeMembro(m)), aviso, rotulo, aoFechar) { acao(m) }
        return
    }
    AlertDialog(
        onDismissRequest = aoFechar,
        title = { Text(titulo) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                if (outros.isEmpty()) Text("Só você está nesta galera.")
                for (m in outros) {
                    Text(
                        nomeMembro(m),
                        color = Texto,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable { alvo = m }.padding(vertical = 14.dp),
                    )
                }
            }
        },
        confirmButton = { TextButton(onClick = aoFechar) { Text("Fechar", color = TextoFraco) } },
        containerColor = Cartao,
        titleContentColor = Texto,
        textContentColor = TextoFraco,
    )
}

/** Mostra de quem é o convite e o que a galera vai ver; só entra se a pessoa tocar em Entrar. */
@Composable
fun ConviteDialogo(
    codigo: String,
    ver: suspend (String) -> Pair<ConviteGalera?, String?>,
    entrar: suspend (String) -> String?,
    aoFechar: (entrou: Boolean) -> Unit,
) {
    val visto by produceState<Pair<ConviteGalera?, String?>?>(null, codigo) {
        value = null
        value = ver(codigo)
    }
    val convite = visto?.first
    var entrou by remember(codigo) { mutableStateOf(false) }
    JanelaDeAcao(
        convite?.nome ?: "Convite",
        if (convite?.jaEsta == true) "Abrir" else "Entrar",
        convite != null,
        { aoFechar(entrou) },
        { entrar(codigo).also { entrou = it == null } },
    ) {
        when {
            visto == null -> Text("Abrindo o convite…")
            convite == null -> Text(visto?.second ?: "Não deu para abrir o convite.")
            convite.jaEsta -> Text("Você já está nesta galera.")
            else -> {
                Text("${convite.dono} criou esta galera. " + if (convite.pessoas == 1) "Tem 1 pessoa nela." else "Tem ${convite.pessoas} pessoas nela.")
                Text("Todos desta galera vão ver a sua loja do dia, o seu elo e as suas partidas.", color = Texto)
            }
        }
    }
}
