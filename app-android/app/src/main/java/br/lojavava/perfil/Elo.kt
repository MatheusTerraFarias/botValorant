package br.lojavava.perfil

import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.intOrNull

/** Elo competitivo no ato atual; [maiorTier] = maior tier alcançado no ato. */
data class Elo(val tier: Int, val rr: Int, val maiorTier: Int?)

/** Nome e ícone de um tier (do catálogo). */
data class Tier(val nome: String, val icone: String?)

/** Tiers 0–2 são "sem classificação"/sem uso. */
private const val PRIMEIRO_TIER = 3

/**
 * Lê `mmr/v1/players/{puuid}`.
 * Tier/RR vêm de `LatestCompetitiveUpdate` (`TierAfterUpdate`/`RankedRatingAfterUpdate`)
 * quando essa atualização é do ato atual; senão, do próprio ato
 * (`SeasonalInfoBySeasonID[temporada].CompetitiveTier`/`RankedRating`).
 * O maior do ato é o maior tier com vitória (`WinsByTier`), nunca abaixo do atual.
 * [temporadaAtual] null = usa a temporada da última atualização.
 * Sem partidas no ato ou ainda sem tier → null.
 */
fun parseElo(json: JsonObject, temporadaAtual: String?): Elo? {
    val ultima = json.obj("LatestCompetitiveUpdate")
    val temporadaUltima = ultima?.texto("SeasonID")?.lowercase()
    val temporada = temporadaAtual?.lowercase() ?: temporadaUltima ?: return null
    val atos = json.obj("QueueSkills")?.obj("competitive")?.obj("SeasonalInfoBySeasonID") ?: return null
    val ato = atos.entries.firstOrNull { it.key.lowercase() == temporada }?.value as? JsonObject ?: return null

    val daUltima = ultima != null && temporadaUltima == temporada && (ultima.inteiro("TierAfterUpdate") ?: 0) >= PRIMEIRO_TIER
    val tier = if (daUltima) ultima!!.inteiro("TierAfterUpdate")!! else ato.inteiro("CompetitiveTier") ?: 0
    if (tier < PRIMEIRO_TIER) return null
    val rr = (if (daUltima) ultima!!.inteiro("RankedRatingAfterUpdate") else ato.inteiro("RankedRating")) ?: 0

    val comVitoria = ato.obj("WinsByTier")?.keys?.mapNotNull { it.toIntOrNull() }.orEmpty()
    val maior = (comVitoria + listOfNotNull(ato.inteiro("CompetitiveTier"), tier)).maxOrNull()
    return Elo(tier, rr, maior)
}

/** "DIAMANTE 1" → "Diamante 1". */
fun nomeTier(bruto: String): String =
    bruto.trim().lowercase().split(Regex("""\s+""")).joinToString(" ") { p ->
        p.replaceFirstChar { it.titlecase() }
    }

internal fun JsonObject.obj(chave: String): JsonObject? = this[chave] as? JsonObject

internal fun JsonObject.texto(chave: String): String? =
    (this[chave] as? JsonPrimitive)?.takeUnless { it is JsonNull }?.content?.takeIf { it.isNotEmpty() }

internal fun JsonObject.inteiro(chave: String): Int? =
    (this[chave] as? JsonPrimitive)?.takeUnless { it is JsonNull }?.intOrNull
