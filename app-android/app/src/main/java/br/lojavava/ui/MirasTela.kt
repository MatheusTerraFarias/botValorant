package br.lojavava.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.Canvas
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import br.lojavava.miras.FONTES_MIRA
import br.lojavava.miras.LinhasMira
import br.lojavava.miras.Mira
import br.lojavava.miras.MiraPopular
import br.lojavava.miras.MiraPro
import br.lojavava.miras.MiraSalva
import br.lojavava.miras.agruparPros
import br.lojavava.miras.codigoValido
import br.lojavava.miras.lerMira

/** RRGGBBAA → cor (o alfa vem do próprio texto). */
private fun corDe(rgba: String): Color {
    val v = rgba.padEnd(8, 'F').toLongOrNull(16) ?: return Color.White
    return Color(red = ((v shr 24) and 0xFF).toInt(), green = ((v shr 16) and 0xFF).toInt(), blue = ((v shr 8) and 0xFF).toInt(), alpha = (v and 0xFF).toInt())
}

/**
 * Prévia APROXIMADA da mira (a Riot não documenta o formato): cor, contorno, ponto central e as linhas
 * internas e externas, sobre um fundo de mapa. A mira ao mirar (ADS) não entra aqui.
 */
@Composable
fun PreviaMira(mira: Mira, modifier: Modifier = Modifier, lado: Dp = 84.dp) {
    val s = mira.principal
    Canvas(
        modifier.size(lado).clip(FormaCartaoPequeno)
            .background(Brush.linearGradient(listOf(Color(0xFF6C7A6E), Color(0xFF3F4A43)))),
    ) {
        val un = size.width / 44f // um "pixel" do jogo
        val cx = size.width / 2f
        val cy = size.height / 2f
        val cor = corDe(s.cor)
        fun retangulo(x: Float, y: Float, w: Float, h: Float, alfa: Float) {
            if (s.contorno && s.opacidadeContorno > 0f) {
                val e = s.espessuraContorno * un
                drawRect(Color.Black.copy(alpha = s.opacidadeContorno.coerceIn(0f, 1f)), Offset(x - e, y - e), Size(w + 2 * e, h + 2 * e))
            }
            drawRect(cor.copy(alpha = (alfa * cor.alpha).coerceIn(0f, 1f)), Offset(x, y), Size(w, h))
        }
        fun linhas(l: LinhasMira) {
            if (!l.mostrar || l.opacidade <= 0f) return
            val t = l.espessura * un
            val o = l.distancia * un
            val h = l.comprimento * un
            val v = l.comprimentoVertical * un
            if (h > 0f) {
                retangulo(cx - o - h, cy - t / 2f, h, t, l.opacidade)
                retangulo(cx + o, cy - t / 2f, h, t, l.opacidade)
            }
            if (v > 0f) {
                retangulo(cx - t / 2f, cy - o - v, t, v, l.opacidade)
                retangulo(cx - t / 2f, cy + o, t, v, l.opacidade)
            }
        }
        linhas(s.externas)
        linhas(s.internas)
        if (s.ponto) {
            val z = s.tamanhoPonto * un
            retangulo(cx - z / 2f, cy - z / 2f, z, z, s.opacidadePonto)
        }
    }
}

private fun copiarCodigo(ctx: Context, codigo: String) {
    val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    cm.setPrimaryClip(ClipData.newPlainText("Mira do Valorant", codigo))
    Toast.makeText(ctx, "Código copiado. No jogo: Configurações > Mira > Importar", Toast.LENGTH_SHORT).show()
}

private val SECOES_MIRA = listOf(0 to "Pros do VCT", 1 to "Mais usadas", 2 to "Personalizadas")

/**
 * Aba "Miras": os códigos de mira de profissionais do VCT (por região e time), as formas mais usadas e as suas
 * ("Personalizadas": cole um código, dê um nome e salve). Cada mira tem a prévia e o botão que copia o código para
 * importar no jogo.
 */
@Composable
fun MirasTela(
    pros: List<MiraPro>,
    populares: List<MiraPopular>,
    salvas: List<MiraSalva>,
    aoSalvar: (nome: String, codigo: String) -> Unit,
    aoRemover: (codigo: String) -> Unit,
    /** A parte "Pixels" (lineups): mapa, agente e lado. */
    pixels: @Composable () -> Unit = {},
) {
    val ctx = LocalContext.current
    var topo by rememberSaveable { mutableIntStateOf(0) } // 0 = Miras, 1 = Pixels
    var secao by rememberSaveable { mutableIntStateOf(0) }
    var regiao by rememberSaveable { mutableStateOf<String?>(null) }
    var dialogo by rememberSaveable { mutableStateOf(false) }
    val grupos = remember(pros) { agruparPros(pros) }
    Column(Modifier.fillMaxSize().background(Fundo)) {
        Text(
            if (topo == 0) "MIRAS" else "PIXELS",
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            color = Texto,
            letterSpacing = 1.sp,
            modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp),
        )
        Text(
            if (topo == 0) "Copie o código e importe no jogo" else "Lineups por mapa, agente e lado",
            color = TextoFraco,
            fontSize = 13.sp,
            modifier = Modifier.padding(horizontal = 16.dp),
        )
        Box(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) { ChipsLinha(listOf(0 to "Miras", 1 to "Pixels"), topo) { topo = it } }
        if (topo == 1) {
            Box(Modifier.fillMaxSize().entradaLateral("pixels", 1)) { pixels() }
            return@Column
        }
        Box(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 8.dp)) { ChipsLinha(SECOES_MIRA, secao) { secao = it } }
        Box(Modifier.fillMaxSize().entradaLateral(secao, 1)) {
        when (secao) {
            0 -> LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                item(key = "regioes") {
                    ChipsLinha(listOf<Pair<String?, String>>(null to "Todas") + grupos.map { it.first to it.first }, regiao) { regiao = it }
                }
                grupos.filter { regiao == null || it.first == regiao }.forEach { (reg, times) ->
                    times.forEach { (time, lista) ->
                        item(key = "time-$reg-$time") {
                            Text(
                                (time.ifEmpty { "Outros jogadores" } + " · $reg").uppercase(),
                                color = TextoFraco,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 1.sp,
                                modifier = Modifier.padding(top = 8.dp),
                            )
                        }
                        items(lista, key = { "pro-${it.jogador}-${it.codigo}" }) { p ->
                            CartaoMira(p.jogador, FONTES_MIRA[p.fonte].orEmpty(), p.codigo, aoCopiar = { copiarCodigo(ctx, p.codigo) })
                        }
                    }
                }
                item(key = "nota") {
                    Text(
                        "Códigos copiados de listas públicas (Dexerto e PCGamesN). Jogadores trocam de mira, então alguns podem estar desatualizados.",
                        color = TextoFraco,
                        fontSize = 11.sp,
                        modifier = Modifier.padding(top = 8.dp),
                    )
                }
            }
            1 -> LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(populares, key = { "pop-${it.nome}" }) { p ->
                    CartaoMira(p.nome, "Forma popular", p.codigo, aoCopiar = { copiarCodigo(ctx, p.codigo) })
                }
                item(key = "nota") {
                    Text(
                        "Formas que a comunidade mais usa (TheSpike, set/2023). A Riot não publica quantas pessoas usam cada mira.",
                        color = TextoFraco,
                        fontSize = 11.sp,
                        modifier = Modifier.padding(top = 8.dp),
                    )
                }
            }
            else -> LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                item(key = "adicionar") {
                    Box(Modifier.padding(vertical = 4.dp)) { ChipCortado("+ ADICIONAR MIRA", true) { dialogo = true } }
                }
                if (salvas.isEmpty()) {
                    item(key = "vazio") {
                        Text(
                            "Você ainda não salvou nenhuma mira. No jogo, abra Configurações > Mira > Exportar, copie o código e cole aqui.",
                            color = TextoFraco,
                            fontSize = 13.sp,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth().padding(24.dp),
                        )
                    }
                }
                items(salvas, key = { "salva-${it.codigo}" }) { s ->
                    CartaoMira(s.nome, "Salva neste celular", s.codigo, aoCopiar = { copiarCodigo(ctx, s.codigo) }, aoRemover = { aoRemover(s.codigo) })
                }
            }
        }
}
    }
    if (dialogo) {
        DialogoNovaMira(onSalvar = { nome, codigo -> aoSalvar(nome, codigo); dialogo = false }, onFechar = { dialogo = false })
    }
}

@Composable
private fun CartaoMira(
    titulo: String,
    subtitulo: String,
    codigo: String,
    aoCopiar: () -> Unit,
    aoRemover: (() -> Unit)? = null,
) {
    val mira = remember(codigo) { lerMira(codigo) }
    Surface(color = Cartao, shape = FormaCartao, modifier = Modifier.entrada().fillMaxWidth().faixaDestaque()) {
        Row(
            Modifier.fillMaxWidth().padding(start = 16.dp, top = 10.dp, end = 10.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (mira != null) PreviaMira(mira)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(titulo.uppercase(), color = Texto, fontWeight = FontWeight.Bold, fontSize = 15.sp, letterSpacing = 0.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (subtitulo.isNotEmpty()) Text(subtitulo, color = TextoFraco, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(codigo, color = TextoFraco, fontSize = 10.sp, fontFamily = FontFamily.Monospace, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "COPIAR",
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp,
                        letterSpacing = 0.8.sp,
                        modifier = Modifier.clip(FormaChip).background(AcentoVal).clickable(onClick = aoCopiar).padding(horizontal = 16.dp, vertical = 6.dp),
                    )
                    if (mira?.ads != null) Text("ADS diferente", color = TextoFraco, fontSize = 11.sp)
                }
            }
            if (aoRemover != null) {
                IconButton(onClick = aoRemover) { Icon(Icons.Outlined.Delete, contentDescription = "Remover", tint = TextoFraco) }
            }
        }
    }
}

@Composable
private fun DialogoNovaMira(onSalvar: (String, String) -> Unit, onFechar: () -> Unit) {
    val ctx = LocalContext.current
    var nome by rememberSaveable { mutableStateOf("") }
    var texto by rememberSaveable { mutableStateOf("") }
    val valido = remember(texto) { codigoValido(texto) }
    val mira = remember(valido) { valido?.let { lerMira(it) } }
    AlertDialog(
        onDismissRequest = onFechar,
        title = { Text("Adicionar mira") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = nome,
                    onValueChange = { nome = it.take(40) },
                    label = { Text("Nome (opcional)") },
                    singleLine = true,
                    colors = campoMira(),
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = texto,
                    onValueChange = { texto = it },
                    label = { Text("Código da mira") },
                    placeholder = { Text("0;P;c;5;h;0;…", color = TextoFraco) },
                    isError = texto.isNotBlank() && valido == null,
                    supportingText = {
                        if (texto.isNotBlank() && valido == null) Text("Código inválido: copie de novo, sem espaços no meio.")
                    },
                    keyboardOptions = KeyboardOptions.Default,
                    minLines = 2,
                    maxLines = 4,
                    colors = campoMira(),
                    modifier = Modifier.fillMaxWidth(),
                )
                TextButton(onClick = {
                    val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    texto = cm.primaryClip?.getItemAt(0)?.coerceToText(ctx)?.toString().orEmpty().trim()
                }) { Text("Colar da área de transferência", color = Destaque) }
                if (mira != null) Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { PreviaMira(mira, lado = 96.dp) }
            }
        },
        confirmButton = {
            TextButton(onClick = { valido?.let { onSalvar(nome, it) } }, enabled = valido != null) { Text("Salvar", color = if (valido != null) Destaque else TextoFraco) }
        },
        dismissButton = { TextButton(onClick = onFechar) { Text("Cancelar", color = TextoFraco) } },
        shape = RoundedCornerShape(8.dp),
    )
}

@Composable
private fun campoMira() = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = Destaque,
    unfocusedBorderColor = TextoFraco,
    cursorColor = Destaque,
)
