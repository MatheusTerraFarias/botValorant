package br.lojavava.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import br.lojavava.perfil.textoRr

/**
 * Cartão com a linha do RR acumulado ([serie], da competitiva mais velha para a mais nova):
 * grade fraca, linha do zero tracejada, linha verde-água com pontos. Vazia → convite para jogar.
 */
@Composable
fun GraficoRr(serie: List<Int>, modifier: Modifier = Modifier) {
    Surface(color = Cartao, shape = RoundedCornerShape(8.dp), modifier = modifier.fillMaxWidth()) {
        Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (serie.isEmpty()) {
                Text(
                    "Jogue umas competitivas para ver o gráfico",
                    color = TextoFraco,
                    fontSize = 13.sp,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(vertical = 16.dp),
                )
                return@Column
            }
            Row(Modifier.fillMaxWidth()) {
                Text(
                    "Últimas ${serie.size} competitivas",
                    color = TextoFraco,
                    fontSize = 12.sp,
                    modifier = Modifier.weight(1f),
                )
                val total = serie.last()
                Text(textoRr(total), color = corRr(total), fontWeight = FontWeight.Bold, fontSize = 13.sp)
            }
            LinhaRr(serie, Modifier.fillMaxWidth().height(140.dp))
        }
    }
}

@Composable
private fun LinhaRr(serie: List<Int>, modifier: Modifier) {
    val corBorda = Borda
    val corFraca = TextoFraco
    val corDestaque = Destaque
    Canvas(modifier) {
        val menor = minOf(serie.min(), 0)
        val maior = maxOf(serie.max(), 0)
        val faixa = (maior - menor).takeIf { it > 0 } ?: 1
        val margem = 6.dp.toPx()
        val altura = size.height - 2 * margem
        val largura = size.width - 2 * margem
        fun y(v: Int) = margem + altura * (maior - v) / faixa.toFloat()
        fun x(i: Int) = margem + if (serie.size == 1) largura / 2 else largura * i / (serie.size - 1).toFloat()

        val grade = corBorda.copy(alpha = 0.5f)
        for (n in 0..4) {
            val gy = margem + altura * n / 4f
            drawLine(grade, Offset(0f, gy), Offset(size.width, gy), strokeWidth = 1.dp.toPx())
        }
        drawLine(
            corFraca,
            Offset(0f, y(0)),
            Offset(size.width, y(0)),
            strokeWidth = 1.dp.toPx(),
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 4.dp.toPx())),
        )
        if (serie.size > 1) {
            val caminho = Path().apply {
                moveTo(x(0), y(serie[0]))
                for (i in 1 until serie.size) lineTo(x(i), y(serie[i]))
            }
            drawPath(caminho, corDestaque, style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
        serie.forEachIndexed { i, v ->
            drawCircle(corDestaque, radius = 3.5.dp.toPx(), center = Offset(x(i), y(v)))
        }
    }
}
