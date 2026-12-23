package br.lojavava.ui

import android.content.Context
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.material3.Icon
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.Icons
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import br.lojavava.loja.SkinDetalhe
import br.lojavava.loja.TierConteudo

/*
 * Visual "Valorant" do app: formas de cantos cortados, brilho por raridade e animações curtas.
 * Tudo respeita a opção "Efeitos" das Configurações (desligada: nada anima) e a escala de animação do
 * sistema (o Compose já zera as durações quando ela é 0).
 */

/** O vermelho do Valorant, para detalhes (faixa do cartão, chip escolhido). */
val AcentoVal = Color(0xFFFF4655)

/** Retângulo com os cantos de cima à direita e de baixo à esquerda cortados em diagonal. */
data class FormaCortada(val corte: Dp) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val c = with(density) { corte.toPx() }.coerceAtMost(minOf(size.width, size.height) / 2f)
        val p = Path().apply {
            moveTo(0f, 0f)
            lineTo(size.width - c, 0f)
            lineTo(size.width, c)
            lineTo(size.width, size.height)
            lineTo(c, size.height)
            lineTo(0f, size.height - c)
            close()
        }
        return Outline.Generic(p)
    }
}

/** Paralelogramo (lados inclinados) dos chips. */
data class FormaParalelogramo(val inclinacao: Dp) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val i = with(density) { inclinacao.toPx() }.coerceAtMost(size.width / 3f)
        val p = Path().apply {
            moveTo(i, 0f)
            lineTo(size.width, 0f)
            lineTo(size.width - i, size.height)
            lineTo(0f, size.height)
            close()
        }
        return Outline.Generic(p)
    }
}

/** Losango (a spike no replay). */
object FormaLosango : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline = Outline.Generic(
        Path().apply {
            moveTo(size.width / 2f, 0f)
            lineTo(size.width, size.height / 2f)
            lineTo(size.width / 2f, size.height)
            lineTo(0f, size.height / 2f)
            close()
        },
    )
}

/** Hexágono (ícones de agente). */
object FormaHexagono : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val w = size.width
        val h = size.height
        val p = Path().apply {
            moveTo(w / 2f, 0f)
            lineTo(w, h * 0.25f)
            lineTo(w, h * 0.75f)
            lineTo(w / 2f, h)
            lineTo(0f, h * 0.75f)
            lineTo(0f, h * 0.25f)
            close()
        }
        return Outline.Generic(p)
    }
}

/** Forma dos cartões grandes e dos pequenos. */
val FormaCartao: Shape = FormaCortada(12.dp)
val FormaCartaoPequeno: Shape = FormaCortada(8.dp)

/** Forma dos chips de filtro. */
val FormaChip: Shape = FormaParalelogramo(8.dp)

// ---- Opção "Efeitos" ----------------------------------------------------------------------------

private val estadoEfeitos = mutableStateOf(true)

/** Se os efeitos estão ligados (lido nas telas; mudar na Configurações recompõe tudo). */
val efeitosLigados: Boolean get() = estadoEfeitos.value

private fun prefsAparencia(ctx: Context) = ctx.getSharedPreferences("aparencia", Context.MODE_PRIVATE)

/** Lê a opção guardada (padrão: ligada). Chamar ao abrir o app. */
fun carregarEfeitos(ctx: Context) {
    estadoEfeitos.value = prefsAparencia(ctx).getBoolean("efeitos", true)
}

/** Liga ou desliga os efeitos e guarda a escolha. */
fun definirEfeitos(ctx: Context, ligados: Boolean) {
    prefsAparencia(ctx).edit().putBoolean("efeitos", ligados).apply()
    estadoEfeitos.value = ligados
}

/** Configurações > Efeitos: um interruptor para ligar e desligar as animações. */
@Composable
fun SecaoEfeitos(ligados: Boolean, aoMudar: (Boolean) -> Unit) {
    Surface(color = Cartao, shape = FormaCartaoPequeno) {
        Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Efeitos", color = Texto, fontWeight = FontWeight.Bold, fontSize = 16.sp)
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("Animações e brilhos", color = Texto, fontSize = 14.sp, modifier = Modifier.weight(1f))
                Switch(checked = ligados, onCheckedChange = aoMudar, colors = SwitchDefaults.colors(checkedTrackColor = Destaque))
            }
            Text(
                "Contadores, barras que enchem, cartões que entram em sequência e o brilho das skins raras.",
                color = TextoFraco,
                fontSize = 12.sp,
            )
        }
    }
}

// ---- Animações ----------------------------------------------------------------------------------

/** [alvo] (0..1) animado a partir de 0 na primeira composição (sem efeitos: já no valor). */
@Composable
fun animarFracao(alvo: Float, ms: Int = 800): Float {
    val ligados = efeitosLigados
    var meta by remember { mutableStateOf(if (ligados) 0f else alvo) }
    LaunchedEffect(alvo) { meta = alvo }
    val v by animateFloatAsState(meta, tween(if (ligados) ms else 0, easing = FastOutSlowInEasing), label = "fracao")
    return v
}

/** Contador que sobe de 0 até [alvo] na primeira composição (e acompanha mudanças). */
@Composable
fun contarAte(alvo: Double, ms: Int = 900): Double {
    val ligados = efeitosLigados
    var meta by remember { mutableStateOf(if (ligados) 0f else alvo.toFloat()) }
    LaunchedEffect(alvo) { meta = alvo.toFloat() }
    val v by animateFloatAsState(meta, tween(if (ligados) ms else 0, easing = FastOutSlowInEasing), label = "contador")
    return v.toDouble()
}

/** Texto com número que sobe até [alvo]; [formato] monta o texto a cada passo. */
@Composable
fun TextoContado(
    alvo: Double,
    formato: (Double) -> String,
    color: Color,
    modifier: Modifier = Modifier,
    fontWeight: FontWeight? = null,
    fontSize: androidx.compose.ui.unit.TextUnit = androidx.compose.ui.unit.TextUnit.Unspecified,
) {
    Text(formato(contarAte(alvo)), color = color, modifier = modifier, fontWeight = fontWeight, fontSize = fontSize, maxLines = 1)
}

/**
 * Entrada de um cartão: sobe do fundo e aparece. [ordem] atrasa um pouco (escalonado: 0, 1, 2…, no máximo 8),
 * para uma lista entrar em sequência.
 */
@Composable
fun Modifier.entrada(ordem: Int = 0): Modifier {
    val ligados = efeitosLigados
    var visivel by remember { mutableStateOf(!ligados) }
    LaunchedEffect(Unit) { visivel = true }
    val t by animateFloatAsState(
        if (visivel) 1f else 0f,
        tween(if (ligados) 380 else 0, delayMillis = if (ligados) ordem.coerceIn(0, 8) * 45 else 0, easing = FastOutSlowInEasing),
        label = "entrada",
    )
    return this.graphicsLayer {
        alpha = t
        translationY = (1f - t) * 24.dp.toPx()
    }
}

/**
 * Entrada de uma tela, ou de um conteúdo que troca: desliza de lado ([dir] = 1 vem da direita, -1 da esquerda) e
 * aparece. Anima de novo sempre que [chave] muda; só a entrada (quem sai some na hora). Sem efeitos, não faz nada.
 */
@Composable
fun Modifier.entradaLateral(chave: Any? = Unit, dir: Int = 1): Modifier {
    val ligados = efeitosLigados
    val p = remember(chave) { Animatable(if (ligados) 0f else 1f) }
    LaunchedEffect(chave) { if (ligados) p.animateTo(1f, tween(300, easing = FastOutSlowInEasing)) }
    return this.graphicsLayer {
        alpha = p.value
        translationX = dir * (1f - p.value) * size.width / 10f
    }
}

// ---- Raridade -----------------------------------------------------------------------------------

/** Cor da raridade de uma skin; [rara] (Exclusiva, Ultra) ganha o brilho que passa devagar. */
data class Raridade(val cor: Color, val rara: Boolean)

/** `highlightColor` da Riot (RRGGBBAA) → cor; formato inesperado → null. */
internal fun corDoTier(hex: String?): Color? =
    hex?.takeIf { it.length == 8 }?.toLongOrNull(16)?.let { Color(((it shr 8) or ((it and 0xFF) shl 24)).toInt()) }

/** Raridade da [skin] pelo tier de conteúdo; skin sem tier (padrão) ou sem cor → null. */
fun raridadeDe(skin: SkinDetalhe?, tiers: Map<String, TierConteudo>): Raridade? {
    val tier = skin?.tierConteudo?.takeIf { it.isNotBlank() }?.let { tiers[it.lowercase()] } ?: return null
    val cor = corDoTier(tier.cor) ?: return null
    return Raridade(cor, tier.devName.equals("Exclusive", true) || tier.devName.equals("Ultra", true))
}

/**
 * Borda na cor da raridade e, nas raras, um brilho diagonal que atravessa o cartão de tempos em tempos.
 * [r] null → sem nada. O [forma] recorta o brilho no formato do cartão.
 */
fun Modifier.brilhoRaridade(r: Raridade?, forma: Shape): Modifier = composed {
    if (r == null) return@composed this
    val ligados = efeitosLigados
    // O State só é lido dentro do desenho: a animação redesenha o cartão, mas não recompõe nada.
    val passo = if (ligados && r.rara) {
        rememberInfiniteTransition(label = "brilho").animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(tween(2600, easing = LinearEasing), RepeatMode.Restart),
            label = "passo",
        )
    } else {
        null
    }
    this.clip(forma).drawWithContent {
        drawContent()
        contorno(
            forma.createOutline(size, layoutDirection, this),
            SolidColor(r.cor.copy(alpha = if (r.rara) 0.95f else 0.7f)),
            Stroke(width = 2.dp.toPx()),
        )
        if (passo != null) {
            // Padrão de faixas repetido (TileMode.Repeated) que desliza ao longo do próprio eixo: ao fim do
            // ciclo o desenho é idêntico ao do começo, então o laço não tem salto nem recomeço visível.
            val vx = size.width * 0.9f
            val vy = size.height * 0.5f
            val p = passo.value
            val ini = Offset(p * vx, p * vy)
            drawRect(
                brush = Brush.linearGradient(
                    colorStops = arrayOf(
                        0f to Color.Transparent,
                        0.32f to Color.Transparent,
                        0.5f to r.cor.copy(alpha = 0.42f),
                        0.68f to Color.Transparent,
                        1f to Color.Transparent,
                    ),
                    start = ini,
                    end = Offset(ini.x + vx, ini.y + vy),
                    tileMode = androidx.compose.ui.graphics.TileMode.Repeated,
                ),
                size = size,
            )
        }
    }
}

/** Faixa vertical de destaque na borda esquerda do cartão (o desenho de painel do Valorant). */
fun Modifier.faixaDestaque(cor: Color = AcentoVal, largura: Dp = 4.dp): Modifier = drawWithContent {
    drawContent()
    drawRect(cor, size = Size(largura.toPx(), size.height))
}

/** Traça o contorno de uma [Outline] (qualquer forma que o app usa). */
private fun DrawScope.contorno(outline: Outline, brush: Brush, estilo: Stroke) {
    when (outline) {
        is Outline.Generic -> drawPath(outline.path, brush, style = estilo)
        is Outline.Rounded -> drawPath(Path().apply { addRoundRect(outline.roundRect) }, brush, style = estilo)
        is Outline.Rectangle -> drawRect(brush, topLeft = outline.rect.topLeft, size = outline.rect.size, style = estilo)
    }
}

// ---- Componentes --------------------------------------------------------------------------------

/**
 * Chip de filtro de cantos inclinados: o escolhido fica [AcentoVal]; os outros, em cinza-escuro.
 */
@Composable
fun ChipCortado(rotulo: String, selecionado: Boolean, aoTocar: () -> Unit) {
    Text(
        rotulo,
        color = if (selecionado) Color.White else Texto,
        fontWeight = if (selecionado) FontWeight.Bold else FontWeight.Normal,
        fontSize = 13.sp,
        maxLines = 1,
        modifier = Modifier
            .clip(FormaChip)
            .background(if (selecionado) AcentoVal else CartaoAlto)
            .clickable(onClick = aoTocar)
            .padding(horizontal = 18.dp, vertical = 8.dp),
    )
}

/**
 * Campo de busca compacto (40 dp) de cantos cortados: lupa, texto pequeno e um "x" para limpar. A borda fica
 * vermelha enquanto o campo está em foco. Substitui os campos de texto grandes nas buscas do app.
 */
@Composable
fun CampoBusca(valor: String, aoMudar: (String) -> Unit, dica: String, modifier: Modifier = Modifier) {
    var foco by remember { mutableStateOf(false) }
    val borda = if (foco) AcentoVal else Borda
    Row(
        modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp).height(40.dp)
            .clip(FormaCartaoPequeno).background(CartaoAlto.copy(alpha = 0.6f)).border(1.dp, borda, FormaCartaoPequeno)
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(Icons.Outlined.Search, contentDescription = null, tint = TextoFraco, modifier = Modifier.size(18.dp))
        Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
            BasicTextField(
                value = valor,
                onValueChange = aoMudar,
                singleLine = true,
                textStyle = TextStyle(color = Texto, fontSize = 14.sp),
                cursorBrush = SolidColor(AcentoVal),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                modifier = Modifier.fillMaxWidth().onFocusChanged { foco = it.isFocused },
            )
            if (valor.isEmpty()) Text(dica, color = TextoFraco, fontSize = 14.sp, maxLines = 1)
        }
        if (valor.isNotEmpty()) {
            Icon(
                Icons.Outlined.Close,
                contentDescription = "Limpar",
                tint = TextoFraco,
                modifier = Modifier.size(18.dp).clickable { aoMudar("") },
            )
        }
    }
}
