package br.lojavava.perfil

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull

const val MOEDA_KC = "85ca954a-41f2-ce94-9b45-8ca3dd39a00d"
const val MOEDA_RADIANITA = "e59aa87c-4cbf-517a-5983-6e81511be9b7"

/**
 * Um nível do contrato de agente: XP para chegar nele, custo em Créditos do Reino
 * ([custoKc] null = não se compra) e o prêmio ([tipo]/[uuid] da valorant-api, [quantidade] para moedas).
 */
data class NivelMaestria(val xp: Int, val custoKc: Int?, val tipo: String, val uuid: String, val quantidade: Int)

/** Contrato de agente da valorant-api; [agente] = uuid do agente em minúsculas; níveis de todos os capítulos em ordem. */
data class ContratoAgente(val agente: String, val niveis: List<NivelMaestria>)

/** Progresso na Riot: níveis já liberados e XP acumulado rumo ao próximo. */
data class ProgressoContrato(val nivel: Int, val xpNoNivel: Int)

/** Maestria de um agente: [xpFalta] null = completa; [faltando] = prêmios acima do nível atual. */
data class Maestria(
    val agente: String,
    val nivel: Int,
    val total: Int,
    val xpFalta: Int?,
    val liberados: List<NivelMaestria>,
    val faltando: List<NivelMaestria>,
) {
    val completa: Boolean get() = nivel >= total
    val kcFalta: Int get() = faltando.sumOf { it.custoKc ?: 0 }
}

/** `contracts` da valorant-api → contratos com `relationType == "Agent"`, pelo uuid (minúsculo). */
fun parseContratosAgente(contratos: List<JsonObject>): Map<String, ContratoAgente> = contratos.mapNotNull { c ->
    val conteudo = c["content"] as? JsonObject ?: return@mapNotNull null
    if (conteudo.texto("relationType") != "Agent") return@mapNotNull null
    val id = c.texto("uuid")?.lowercase() ?: return@mapNotNull null
    val agente = conteudo.texto("relationUuid")?.lowercase() ?: return@mapNotNull null
    val niveis = conteudo.lista("chapters").flatMap { it.lista("levels") }.mapNotNull { n ->
        val premio = n["reward"] as? JsonObject ?: return@mapNotNull null
        NivelMaestria(
            xp = n.inteiro("xp") ?: 0,
            custoKc = if ((n["isPurchasableWithDough"] as? JsonPrimitive)?.booleanOrNull == true) n.inteiro("doughCost") else null,
            tipo = premio.texto("type") ?: "",
            uuid = premio.texto("uuid")?.lowercase() ?: "",
            quantidade = premio.inteiro("amount") ?: 1,
        )
    }
    id to ContratoAgente(agente, niveis)
}.toMap()

/** `contracts/v1/contracts/{puuid}` → progresso por `ContractDefinitionID` (minúsculo). */
fun parseProgressoContratos(json: JsonObject): Map<String, ProgressoContrato> =
    (json["Contracts"] as? JsonArray).orEmpty().mapNotNull { it as? JsonObject }.mapNotNull { c ->
        val id = c.texto("ContractDefinitionID")?.lowercase() ?: return@mapNotNull null
        id to ProgressoContrato(c.inteiro("ProgressionLevelReached") ?: 0, c.inteiro("ProgressionTowardsNextLevel") ?: 0)
    }.toMap()

/**
 * Uma maestria por agente do catálogo (sem progresso = nível 0), do nível mais alto ao mais baixo.
 * Agente com mais de um contrato fica com o de maior nível. Contrato da Riot fora do catálogo é ignorado.
 */
fun montarMaestria(contratos: Map<String, ContratoAgente>, progresso: Map<String, ProgressoContrato>): List<Maestria> =
    contratos.entries.groupBy { it.value.agente }.map { (agente, lista) ->
        val (id, contrato) = lista.maxBy { progresso[it.key]?.nivel ?: -1 }
        val p = progresso[id]
        val total = contrato.niveis.size
        val nivel = (p?.nivel ?: 0).coerceIn(0, total)
        Maestria(
            agente = agente,
            nivel = nivel,
            total = total,
            xpFalta = if (nivel < total) (contrato.niveis[nivel].xp - (p?.xpNoNivel ?: 0)).coerceAtLeast(0) else null,
            liberados = contrato.niveis.take(nivel),
            faltando = contrato.niveis.drop(nivel),
        )
    }.sortedWith(compareByDescending<Maestria> { it.nivel }.thenBy { it.agente })

/** Nome pt-BR do tipo de prêmio. */
fun tipoRecompensa(tipo: String, uuid: String): String = when (tipo) {
    "Spray" -> "Spray"
    "PlayerCard" -> "Card"
    "Title" -> "Título"
    "EquippableCharmLevel" -> "Chaveiro"
    "EquippableSkinLevel" -> "Skin"
    "Currency" -> when (uuid.lowercase()) {
        MOEDA_KC -> "Créditos do Reino"
        MOEDA_RADIANITA -> "Radianita"
        else -> "Moeda"
    }
    else -> tipo
}

private fun JsonObject.lista(chave: String): List<JsonObject> =
    (this[chave] as? JsonArray)?.mapNotNull { it as? JsonObject } ?: emptyList()
