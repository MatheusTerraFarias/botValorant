package br.lojavava.ui

import android.content.Context
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import java.time.LocalDate
import kotlin.math.PI
import kotlin.math.sin

private val FundoAbertura = Color(0xFF0F1923)
private val AzulLogo = Color(0xFF2EE6C5)
private val CremeLogo = Color(0xFFECE8E1)

/** Duração total da abertura, em segundos (o último pedaço é o desaparecer). */
private const val DURACAO = 2.8f

private const val NOME = "HAVENHUB"

/** Os 6 cantos do hexágono da logo (viewport 108 do ícone do app). */
private val CANTOS = listOf(54f to 27f, 77.4f to 40.5f, 77.4f to 67.5f, 54f to 81f, 30.6f to 67.5f, 30.6f to 40.5f)

/** A abertura toca na primeira vez do dia em que o app abre, e só com os efeitos ligados. */
fun deveAbrirComAnimacao(ctx: Context): Boolean {
    if (!efeitosLigados) return false
    val hoje = LocalDate.now().toString()
    val prefs = ctx.getSharedPreferences("aparencia", Context.MODE_PRIVATE)
    if (prefs.getString("abertura_dia", null) == hoje) return false
    prefs.edit().putString("abertura_dia", hoje).apply()
    return true
}

private fun seg(t: Float, a: Float, b: Float) = ((t - a) / (b - a)).coerceIn(0f, 1f)

private fun suave(t: Float) = 1f - (1f - t.coerceIn(0f, 1f)).let { it * it * it }

/**
 * Abertura: o contorno do hexágono da logo é traçado, o H cresce de baixo para cima, a barra do meio abre, a logo
 * dá um brilho e o nome aparece letra por letra. Um toque pula. [aoTerminar] é chamado no fim ou no toque.
 */
@Composable
fun AberturaAoAbrir(aoTerminar: () -> Unit) {
    val relogio = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        relogio.animateTo(DURACAO, tween((DURACAO * 1000).toInt(), easing = LinearEasing))
        aoTerminar()
    }
    Dialog(
        onDismissRequest = {},
        properties = DialogProperties(
            dismissOnBackPress = false,
            dismissOnClickOutside = false,
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
        ),
    ) {
        BoxWithConstraints(
            Modifier
                .fillMaxSize()
                .background(FundoAbertura)
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { aoTerminar() }
                // Some no último pedaço, deixando a Loja aparecer por baixo.
                .graphicsLayer { alpha = 1f - seg(relogio.value, 2.5f, DURACAO) },
        ) {
            val largura = maxWidth
            val altura = maxHeight
            Canvas(Modifier.fillMaxSize()) { desenharLogo(relogio.value) }
            Row(Modifier.align(Alignment.Center).offset(y = altura * -0.06f + largura * 0.36f)) {
                NOME.forEachIndexed { i, letra ->
                    Text(
                        letra.toString(),
                        color = CremeLogo,
                        fontSize = 22.sp,
                        fontWeight = FontWeight.Medium,
                        letterSpacing = 6.sp,
                        modifier = Modifier.graphicsLayer {
                            val t = relogio.value
                            alpha = suave(seg(t, 1.5f + i * 0.07f, 1.5f + i * 0.07f + 0.25f))
                        },
                    )
                }
            }
            Text(
                "loja · miras · coleção",
                color = Color(0xFF96A0AA),
                fontSize = 12.sp,
                letterSpacing = 1.sp,
                modifier = Modifier
                    .align(Alignment.Center)
                    .offset(y = altura * -0.06f + largura * 0.36f + largura * 0.095f)
                    .graphicsLayer { alpha = suave(seg(relogio.value, 1.9f, 2.3f)) },
            )
        }
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.desenharLogo(t: Float) {
    val k = size.width * 0.52f / 46.8f
    val cx = size.width / 2f
    val cy = size.height * 0.44f
    fun ponto(x: Float, y: Float) = Offset(cx + (x - 54f) * k, cy + (y - 54f) * k)
    val hex = Path().apply {
        val a = ponto(CANTOS[0].first, CANTOS[0].second)
        moveTo(a.x, a.y)
        for (i in 1 until CANTOS.size) {
            val p = ponto(CANTOS[i].first, CANTOS[i].second)
            lineTo(p.x, p.y)
        }
        close()
    }
    val traco = 4.5f * k
    // Brilho (depois de pronta): halos do mesmo hexágono, mais grossos e mais fracos.
    val pulso = sin(seg(t, 1.45f, 2.1f) * PI.toFloat()) * 0.9f
    if (pulso > 0f) {
        for (i in 1..4) {
            drawPath(hex, AzulLogo.copy(alpha = pulso * 0.16f / i), style = Stroke(width = traco + i * 7f * k / 6f * 2f, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
    }
    // Contorno do hexágono sendo traçado.
    val hp = suave(seg(t, 0.15f, 1.05f))
    if (hp > 0f) {
        val medida = PathMeasure()
        medida.setPath(hex, false)
        val parcial = Path()
        medida.getSegment(0f, medida.length * hp, parcial, true)
        drawPath(parcial, AzulLogo, style = Stroke(width = traco, cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
    // Barras do H, de baixo para cima.
    val bp = suave(seg(t, 0.85f, 1.3f))
    if (bp > 0f) {
        val topo = 67f - 26f * bp
        for ((x0, x1) in listOf(43f to 48.5f, 59.5f to 65f)) {
            drawRect(CremeLogo, topLeft = ponto(x0, topo), size = Size((x1 - x0) * k, (67f - topo) * k))
        }
    }
    // Barra do meio, abrindo do centro para as pontas.
    val mp = suave(seg(t, 1.2f, 1.5f))
    if (mp > 0f) {
        val meia = 11f * mp
        drawRect(AzulLogo, topLeft = ponto(54f - meia, 51.5f), size = Size(meia * 2f * k, 5f * k))
    }
}
