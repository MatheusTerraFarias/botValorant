package br.lojavava.loja

import android.content.Context
import android.content.SharedPreferences
import java.math.RoundingMode
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Locale

/** Taxa padrão em R$ por VP: o pacote de R$ 199,90 dá 5.350 VP (≈ R$ 0,0374 por VP). */
const val TAXA_PADRAO: Double = 199.90 / 5350

private val PT_BR = DecimalFormatSymbols(Locale.forLanguageTag("pt-BR"))

private fun formatoReais() = DecimalFormat("#,##0.00", PT_BR).apply { roundingMode = RoundingMode.HALF_UP }

private fun formatoVp() = DecimalFormat("#,##0", PT_BR)

/** "1.234,57" (pt-BR, duas casas). */
fun formatarReais(v: Double): String = formatoReais().format(v)

private fun taxaValida(taxa: Double?): Double? = taxa?.takeIf { it.isFinite() && it > 0 }

/** VP em reais pela [taxa] (R$ por VP); taxa ausente, zero ou inválida → null (esconde os reais). */
fun reais(vp: Int, taxa: Double?): Double? = taxaValida(taxa)?.let { vp * it }

/** "≈ R$ 66,32"; null quando a taxa esconde os reais. */
fun textoReais(vp: Int, taxa: Double?): String? = reais(vp, taxa)?.let { "≈ R$ ${formatarReais(it)}" }

/** Linha da carteira: "VP 260 ≈ R$ 9,72" (sem taxa: "VP 260"). */
fun textoVpReais(vp: Int, taxa: Double?): String =
    listOfNotNull("VP ${formatoVp().format(vp)}", textoReais(vp, taxa)).joinToString(" ")

/** "≈ 23.450 VP · ≈ R$ 876,10 (estimativa)" (sem taxa, só o VP). */
fun textoGasto(vp: Int, taxa: Double?): String =
    listOfNotNull("≈ ${formatoVp().format(vp)} VP", textoReais(vp, taxa)).joinToString(" · ") + " (estimativa)"

/** Taxa guardada: ausente → [TAXA_PADRAO]; "0", vazia ou inválida → null (reais escondidos). */
fun lerTaxa(guardada: String?): Double? {
    if (guardada == null) return TAXA_PADRAO
    return taxaValida(guardada.trim().toDoubleOrNull())
}

/**
 * Campo "Valor de 1.000 VP em R$" → taxa por VP. Aceita "37,36", "R$ 37.36" e "1.234,50";
 * vazio, zero ou inválido → null (esconde os reais).
 */
fun taxaDoCampoMil(texto: String): Double? {
    var t = texto.replace("R$", "").replace(" ", "").trim()
    if (t.isEmpty()) return null
    if (',' in t) t = t.replace(".", "").replace(',', '.')
    return taxaValida(t.toDoubleOrNull()?.div(1000))
}

/** Taxa por VP → texto do campo de 1.000 VP ("37,36"); sem taxa → "". */
fun campoMil(taxa: Double?): String = taxaValida(taxa)?.let { formatarReais(it * 1000) } ?: ""

/** Preço padrão em VP pelo `devName` do tier de conteúdo (`contenttiers`). */
fun precoDoTier(devName: String): Int? = when (devName) {
    "Select" -> 875
    "Deluxe" -> 1275
    "Premium" -> 1775
    "Exclusive" -> 2175
    "Ultra" -> 2475
    else -> null
}

const val CATEGORIA_CORPO_A_CORPO = "Corpo a corpo"

/**
 * Preço estimado (VP) de cada skin pela chave do nível 1: tier de conteúdo → preço padrão,
 * armas corpo a corpo ×2 (aproximado). Skin padrão, sem tier ou tier desconhecido ficam de fora.
 * [tiers] = uuid (minúsculo) do tier de conteúdo → `devName`.
 */
fun montarPrecos(
    detalhes: Collection<SkinDetalhe>,
    armas: Map<String, ArmaCatalogo>,
    tiers: Map<String, String>,
): Map<String, Int> {
    val precos = HashMap<String, Int>()
    for (s in detalhes) {
        val arma = armas[s.armaId]
        if (arma?.skinPadrao != null && arma.skinPadrao == s.skinId) continue
        val base = tiers[s.tierConteudo]?.let(::precoDoTier) ?: continue
        precos[s.nivel1.lowercase()] = if (arma?.categoria == CATEGORIA_CORPO_A_CORPO) base * 2 else base
    }
    return precos
}

/**
 * "Quanto já gastei": soma do preço estimado das skins da [colecao] (níveis 2+ contam como a
 * skin uma vez só). Skins de passe ([passe], prêmio de contrato) e sem preço não entram.
 */
fun estimarGasto(
    colecao: Set<String>,
    detalhes: Map<String, SkinDetalhe>,
    precos: Map<String, Int>,
    passe: Set<String>,
): Int {
    val porNivel = HashMap<String, SkinDetalhe>()
    for (s in detalhes.values) {
        porNivel[s.nivel1.lowercase()] = s
        s.outrosNiveis.forEach { porNivel[it.lowercase()] = s }
    }
    val passeMin = passe.mapTo(HashSet()) { it.lowercase() }
    return colecao.mapNotNull { porNivel[it.lowercase()] }
        .distinctBy { it.nivel1.lowercase() }
        .filter { s -> s.nivel1.lowercase() !in passeMin && s.outrosNiveis.none { it.lowercase() in passeMin } }
        .sumOf { precos[it.nivel1.lowercase()] ?: 0 }
}

/** Soma do preço estimado das skins do pacote que têm preço; nenhuma com preço → null. */
fun totalPacote(skins: List<SkinDetalhe>, precos: Map<String, Int>): Int? {
    val conhecidos = skins.mapNotNull { precos[it.nivel1.lowercase()] }
    return if (conhecidos.isEmpty()) null else conhecidos.sum()
}

/** Configurações do app em prefs comuns (nada sensível aqui). */
class Configuracoes(private val prefs: SharedPreferences) {
    /** R$ por VP; null = reais escondidos. Nunca configurada → [TAXA_PADRAO]. */
    var taxaVp: Double?
        get() = lerTaxa(prefs.getString(TAXA, null))
        set(v) = prefs.edit().putString(TAXA, taxaValida(v)?.toString() ?: "0").apply()

    private companion object {
        const val TAXA = "taxa_vp"
    }
}

fun prefsConfiguracoes(ctx: Context): SharedPreferences =
    ctx.getSharedPreferences("configuracoes", Context.MODE_PRIVATE)
