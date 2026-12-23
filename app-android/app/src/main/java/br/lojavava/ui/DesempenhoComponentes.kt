package br.lojavava.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import br.lojavava.galera.textoKd
import br.lojavava.galera.textoPct
import br.lojavava.perfil.DiaAtividade
import br.lojavava.perfil.ResumoPeriodo
import br.lojavava.perfil.ResumoSemana
import br.lojavava.perfil.textoRr
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

/** As abas do Perfil, na ordem da barra. */
enum class AbaPerfil(val rotulo: String) {
    Resumo("Resumo"),
    Partidas("Partidas"),
    Precisao("Precisão"),
    Agentes("Agentes"),
    Mapas("Mapas"),
    Armas("Armas"),
    Aliados("Aliados"),
}

/** Barra de abas que rola para o lado; a selecionada fica com o sublinhado em [Destaque]. */
@Composable
fun BarraAbasPerfil(aba: AbaPerfil, aoEscolher: (AbaPerfil) -> Unit) {
    BarraAbas(AbaPerfil.entries.map { it.rotulo }, aba.ordinal) { aoEscolher(AbaPerfil.entries[it]) }
}

/** Barra de abas genérica: [rotulos], a aba [atual] (índice) e [aoEscolher] com o índice tocado. */
@Composable
fun BarraAbas(rotulos: List<String>, atual: Int, aoEscolher: (Int) -> Unit) {
    // Abas numeradas ("01 RESUMO"): o número e a linha de baixo ficam vermelhos na aba atual.
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
        rotulos.forEachIndexed { i, rotulo ->
            val selecionada = i == atual
            val cor by androidx.compose.animation.animateColorAsState(
                if (selecionada) AcentoVal else Borda,
                androidx.compose.animation.core.tween(if (efeitosLigados) 200 else 0),
                label = "linha-aba",
            )
            Column(Modifier.clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { aoEscolher(i) }.padding(end = 18.dp, top = 8.dp)) {
                Text(
                    "%02d".format(i + 1),
                    color = if (selecionada) AcentoVal else TextoFraco.copy(alpha = 0.7f),
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.sp,
                )
                Text(
                    rotulo.uppercase(),
                    color = if (selecionada) Texto else TextoFraco,
                    fontWeight = if (selecionada) FontWeight.Bold else FontWeight.Normal,
                    fontSize = 12.sp,
                    letterSpacing = 0.8.sp,
                    maxLines = 1,
                )
                Box(Modifier.padding(top = 6.dp).fillMaxWidth().height(2.dp).background(cor))
            }
        }
    }
}

/** Uma caixinha de número: [valor] em destaque e [rotulo] pequeno embaixo; [cor] null = [Texto]. */
data class Celula(
    val valor: String,
    val rotulo: String,
    val cor: Color? = null,
    /** Com [numero] e [formato], o valor sobe de 0 até o número ao aparecer (e [valor] vira o texto final). */
    val numero: Double? = null,
    val formato: ((Double) -> String)? = null,
)

/** Célula de um inteiro que sobe até ele; [sinal] mostra "+" e o menos de verdade; [sufixo] vai depois ("%"). */
fun celulaInt(valor: Int?, rotulo: String, cor: Color? = null, sinal: Boolean = false, sufixo: String = ""): Celula {
    fun texto(n: Int) = (if (sinal && n > 0) "+$n" else if (n < 0) "−${-n}" else "$n") + sufixo
    return if (valor == null) Celula("—", rotulo, cor) else Celula(texto(valor), rotulo, cor, valor.toDouble()) { texto(Math.round(it).toInt()) }
}

/** Célula de um K/D que sobe até ele (duas casas, vírgula). */
fun celulaKd(kd: Double?, rotulo: String = "K/D"): Celula =
    if (kd == null) Celula("—", rotulo) else Celula(textoKd(kd), rotulo, null, kd) { textoKd(it) }

/** Cor da porcentagem de vitórias: verde a partir de 50 %, vermelho abaixo; sem dado, fraca. */
@Composable
internal fun corVitorias(pct: Int?): Color = when {
    pct == null -> TextoFraco
    pct >= 50 -> Destaque
    else -> Perigo
}

/**
 * Cartão do desempenho: [icone] + [titulo]/[subtitulo] à esquerda, a porcentagem [pct] grande à
 * direita (com [rotuloPct] embaixo), uma barra de progresso e as [celulas] em caixinha.
 */
@Composable
fun CartaoDesempenho(
    titulo: String,
    subtitulo: String,
    pct: Int?,
    celulas: List<Celula>,
    modifier: Modifier = Modifier,
    rotuloPct: String = "vitórias",
    aoTocar: (() -> Unit)? = null,
    /** Posição na lista: atrasa a entrada para os cartões aparecerem em sequência. */
    ordem: Int = 0,
    icone: @Composable () -> Unit = {},
) {
    val forma = FormaCartao
    val cor = corVitorias(pct)
    Surface(
        color = Cartao,
        shape = forma,
        modifier = modifier.entrada(ordem).fillMaxWidth().clip(forma).then(if (aoTocar != null) Modifier.clickable(onClick = aoTocar) else Modifier),
    ) {
      Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
        Box(Modifier.width(4.dp).fillMaxHeight().background(AcentoVal))
        Column(Modifier.weight(1f).padding(horizontal = 12.dp, vertical = 10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                icone()
                Column(Modifier.weight(1f)) {
                    Text(titulo.uppercase(), color = Texto, fontWeight = FontWeight.Bold, fontSize = 16.sp, letterSpacing = 0.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(subtitulo, color = TextoFraco, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Column(horizontalAlignment = Alignment.End) {
                    if (pct != null) {
                        TextoContado(pct.toDouble(), { "${Math.round(it)}%" }, cor, fontWeight = FontWeight.Bold, fontSize = 20.sp)
                    } else {
                        Text(textoPct(pct), color = cor, fontWeight = FontWeight.Bold, fontSize = 20.sp)
                    }
                    Text(rotuloPct, color = TextoFraco, fontSize = 11.sp)
                }
            }
            BarraInclinada(((pct ?: 0).coerceIn(0, 100)) / 100f, cor, Modifier.padding(top = 8.dp))
            if (celulas.isNotEmpty()) CelulasLinha(celulas, Modifier.padding(top = 8.dp))
        }
      }
    }
}

/** Barra de progresso de ponta inclinada que enche de 0 até [fracao] ao aparecer. */
@Composable
fun BarraInclinada(fracao: Float, cor: Color, modifier: Modifier = Modifier, altura: androidx.compose.ui.unit.Dp = 5.dp, trilho: Color = CartaoAlto) {
    val f = animarFracao(fracao.coerceIn(0f, 1f))
    Box(modifier.fillMaxWidth().height(altura).clip(FormaParalelogramo(altura)).background(trilho)) {
        Box(Modifier.fillMaxWidth(f).height(altura).clip(FormaParalelogramo(altura)).background(cor))
    }
}

/** As [celulas] lado a lado numa faixa escura, separadas por uma linha fina. */
@Composable
fun CelulasLinha(celulas: List<Celula>, modifier: Modifier = Modifier) {
    Row(
        modifier.fillMaxWidth().clip(FormaCartaoPequeno).background(CartaoAlto.copy(alpha = 0.6f)).padding(vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        celulas.forEachIndexed { i, c ->
            if (i > 0) Box(Modifier.width(1.dp).height(26.dp).background(Borda))
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                if (c.numero != null && c.formato != null) {
                    TextoContado(c.numero, c.formato, c.cor ?: Texto, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                } else {
                    Text(c.valor, color = c.cor ?: Texto, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, maxLines = 1)
                }
                Text(c.rotulo, color = TextoFraco, fontSize = 11.sp, maxLines = 1)
            }
        }
    }
}

/** Resumo do ato: a faixa da semana (RR, partidas, V–D, K/D) e embaixo vitórias %, HS e ADR. */
@Composable
fun CartaoPeriodo(p: ResumoPeriodo) {
    Surface(color = Cartao, shape = FormaCartao, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(horizontal = 4.dp, vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            CelulasLinha(
                listOf(
                    celulaInt(p.base.rr, "RR", p.base.rr?.let { corRr(it) }, sinal = true),
                    celulaInt(p.base.partidas, "partidas"),
                    Celula("${p.base.vitorias}–${p.base.derrotas}", "V–D"),
                    celulaKd(p.base.kd),
                ),
            )
            CelulasLinha(
                listOf(
                    celulaInt(p.vitoriasPct, "vitórias", corVitorias(p.vitoriasPct), sufixo = "%"),
                    celulaInt(p.hs, "HS", sufixo = "%"),
                    celulaInt(p.adr, "ADR"),
                ),
            )
        }
    }
}

@Composable
fun CartaoSemana(r: ResumoSemana) {
    Surface(color = Cartao, shape = FormaCartao, modifier = Modifier.fillMaxWidth()) {
        CelulasLinha(
            listOf(
                celulaInt(r.rr, "RR", r.rr?.let { corRr(it) }, sinal = true),
                celulaInt(r.partidas, "partidas"),
                Celula("${r.vitorias}–${r.derrotas}", "V–D"),
                celulaKd(r.kd),
            ),
            Modifier.padding(horizontal = 4.dp, vertical = 4.dp),
        )
    }
}

/** Quadradinhos verdes (vitória) e vermelhos (derrota) das últimas partidas, da mais nova para a mais velha. */
@Composable
fun FormaRecente(forma: List<Boolean?>, total: Int = 15) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        for (i in 0 until total) {
            val r = forma.getOrNull(i)
            val cor = when {
                i >= forma.size -> Color.Transparent
                r == true -> Destaque
                r == false -> Perigo
                else -> CartaoAlto
            }
            Box(Modifier.weight(1f).aspectRatio(1f).clip(RoundedCornerShape(5.dp)).background(cor))
        }
    }
}

private val METRICAS_ATIVIDADE = listOf(0 to "Partidas", 1 to "K/D", 2 to "Vitórias", 3 to "Tempo")
private const val SEMANAS_ATIVIDADE = 12
private val DIAS_SEMANA = listOf("Dom", "Seg", "Ter", "Qua", "Qui", "Sex", "Sáb")

/**
 * Calendário das últimas 12 semanas (uma coluna por semana, domingo em cima). A cor vai do
 * escuro ao [Destaque] conforme a métrica escolhida; tocar num dia mostra os números dele.
 */
@Composable
fun CalendarioAtividade(dias: Map<LocalDate, DiaAtividade>, hoje: LocalDate = LocalDate.now()) {
    var metrica by rememberSaveable { mutableIntStateOf(0) }
    var escolhido by rememberSaveable { mutableStateOf<Long?>(null) }
    val domingoAtual = hoje.minusDays((hoje.dayOfWeek.value % 7).toLong())
    val inicio = domingoAtual.minusWeeks((SEMANAS_ATIVIDADE - 1).toLong())
    fun valor(d: DiaAtividade?): Double? = when (metrica) {
        0 -> d?.partidas?.toDouble()
        1 -> d?.kd
        2 -> d?.vitoriasPct?.toDouble()
        else -> d?.minutos?.toDouble()
    }
    val maximo = dias.values.filter { it.dia >= inicio }.mapNotNull { valor(it) }.maxOrNull() ?: 0.0
    Surface(color = Cartao, shape = FormaCartao, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            ChipsLinha(METRICAS_ATIVIDADE, metrica) { metrica = it }
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                val rotulo = 28.dp
                val folga = 3.dp
                val lado = (maxWidth - rotulo - folga * SEMANAS_ATIVIDADE) / SEMANAS_ATIVIDADE
                Row(horizontalArrangement = Arrangement.spacedBy(folga)) {
                    Column(Modifier.width(rotulo), verticalArrangement = Arrangement.spacedBy(folga)) {
                        DIAS_SEMANA.forEach {
                            Box(Modifier.height(lado), contentAlignment = Alignment.CenterStart) {
                                Text(it, color = TextoFraco, fontSize = 9.sp, maxLines = 1)
                            }
                        }
                    }
                    for (w in 0 until SEMANAS_ATIVIDADE) {
                        Column(verticalArrangement = Arrangement.spacedBy(folga)) {
                            for (d in 0 until 7) {
                                val data = inicio.plusDays((w * 7 + d).toLong())
                                if (data.isAfter(hoje)) {
                                    Box(Modifier.size(lado))
                                } else {
                                    val v = valor(dias[data])
                                    val cor = if (v == null || v <= 0.0 || maximo <= 0.0) CartaoAlto
                                    else Destaque.copy(alpha = (0.25f + 0.75f * (v / maximo).toFloat()).coerceIn(0.25f, 1f))
                                    Box(
                                        Modifier.size(lado).clip(RoundedCornerShape(4.dp)).background(cor)
                                            .clickable { escolhido = data.toEpochDay() },
                                    )
                                }
                            }
                        }
                    }
                }
            }
            val dia = escolhido?.let { LocalDate.ofEpochDay(it) }
            Text(
                if (dia == null) "Toque num dia para ver os números dele" else textoDia(dia, dias[dia]),
                color = TextoFraco,
                fontSize = 12.sp,
                textAlign = TextAlign.Start,
            )
        }
    }
}

private val FORMATO_DIA = DateTimeFormatter.ofPattern("EEE, d 'de' MMM", Locale("pt", "BR"))

internal fun textoDia(dia: LocalDate, d: DiaAtividade?): String {
    val data = FORMATO_DIA.format(dia)
    if (d == null) return "$data · nenhuma partida"
    val partes = mutableListOf(partidasTexto(d.partidas), "K/D ${textoKd(d.kd)}")
    d.vitoriasPct?.let { partes += "$it% de vitórias" }
    d.minutos?.let { partes += if (it >= 60) "${it / 60} h ${it % 60} min" else "$it min" }
    return "$data · " + partes.joinToString(" · ")
}
