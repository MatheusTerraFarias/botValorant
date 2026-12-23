package br.lojavava.perfil

import br.lojavava.loja.Ato
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.longOrNull

/** Tamanho de cada página do histórico e do RR pedida à Riot. */
const val PAGINA_RIOT = 20

/** Teto de partidas olhadas por ato (evita varrer o histórico inteiro). */
const val LIMITE_PARTIDAS_ATO = 300

/** Atos que já começaram (uuid e nome), do mais novo ao mais antigo. */
fun atosRecentes(atos: Map<String, Ato>, agora: Long, n: Int = 6): List<Pair<String, String>> =
    atos.entries.filter { it.value.inicio != null && it.value.inicio!! <= agora }
        .sortedByDescending { it.value.inicio }.take(n).map { it.key to it.value.nome }

/** Uma linha do histórico: id e início em ms (null = sem horário). */
data class EntradaHistorico(val id: String, val inicio: Long?)

private fun JsonObject.longo(chave: String): Long? = (this[chave] as? JsonPrimitive)?.longOrNull

/** `match-history/v1/history/{puuid}` → id (minúsculo) e `GameStartTime`, mais novas primeiro. */
fun parseHistoricoComInicio(json: JsonObject): List<EntradaHistorico> =
    (json["History"] as? JsonArray).orEmpty().mapNotNull { e ->
        val o = e as? JsonObject ?: return@mapNotNull null
        val id = (o["MatchID"] as? JsonPrimitive)?.content?.lowercase() ?: return@mapNotNull null
        EntradaHistorico(id, o.longo("GameStartTime"))
    }

/** `competitiveupdates` → `MatchID` (minúsculo) e `MatchStartTime`, mais novas primeiro. */
fun parseRrComInicio(json: JsonObject): List<Pair<String, Long?>> =
    (json["Matches"] as? JsonArray).orEmpty().mapNotNull { e ->
        val o = e as? JsonObject ?: return@mapNotNull null
        (o["MatchID"] as? JsonPrimitive)?.content?.lowercase()?.let { it to o.longo("MatchStartTime") }
    }

/**
 * Hora de parar de paginar: página vazia, ou a partida mais antiga dela já é anterior ao
 * começo do ato ([inicioAto] null = só para na página vazia).
 */
fun paginaTerminou(inicios: List<Long?>, inicioAto: Long?): Boolean {
    if (inicios.isEmpty()) return true
    val maisAntigo = inicios.filterNotNull().minOrNull() ?: return false
    return inicioAto != null && maisAntigo < inicioAto
}

/** O horário cai dentro do ato? Limite desconhecido (null) não corta; sem horário fica de fora. */
fun noAto(inicio: Long?, inicioAto: Long?, fimAto: Long?): Boolean =
    inicio != null && (inicioAto == null || inicio >= inicioAto) && (fimAto == null || inicio < fimAto)

/** Junta por id (minúsculo): [base] vence, [novas] só entram se o id não existir; mais novas primeiro. */
fun mesclarPartidas(base: List<PartidaStat>, novas: List<PartidaStat>): List<PartidaStat> {
    val porId = LinkedHashMap<String, PartidaStat>()
    for (p in base + novas) porId.putIfAbsent(p.id.lowercase(), p)
    return porId.values.sortedByDescending { it.inicio ?: 0L }
}
