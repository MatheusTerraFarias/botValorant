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
data class NivelMaestria(val xp: Int, val custoKc: Int?, val tipo: String, val uuid: String, val quantidade: Int, val numero: Int = 0)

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
    /** Maestria nova da Riot (bloomline): nível total e do ato atual; null = sem dado. */
    val maestria: Int? = null,
    val maestriaAto: Int? = null,
) {
    val completa: Boolean get() = nivel >= total
    val kcFalta: Int get() = faltando.sumOf { it.custoKc ?: 0 }

    /** Todos os prêmios na ordem do contrato, com "já tem". */
    val premios: List<Pair<NivelMaestria, Boolean>> get() = (liberados.map { it to true } + faltando.map { it to false }).sortedBy { it.first.numero }
}

enum class OrdemMaestria(val rotulo: String) { Maestria("Maestria"), Ato("Neste ato"), Partidas("Mais jogados"), Premios("Prêmios") }

/** Só os da [classe] (null = todos), do maior para o menor; empate mantém a ordem da [lista]. [partidas]: quantas com cada agente. */
fun ordenarMaestria(lista: List<Maestria>, ordem: OrdemMaestria, classe: String?, agentes: Map<String, AgenteInfo>, partidas: Map<String, Int>): List<Maestria> =
    lista.filter { classe == null || agentes[it.agente]?.classe == classe }.sortedByDescending {
        when (ordem) {
            OrdemMaestria.Maestria -> it.maestria ?: 0
            OrdemMaestria.Ato -> it.maestriaAto ?: 0
            OrdemMaestria.Partidas -> partidas[it.agente] ?: 0
            OrdemMaestria.Premios -> it.liberados.size
        }
    }

/** `contracts` da valorant-api → contratos com `relationType == "Agent"`, pelo uuid (minúsculo). */
fun parseContratosAgente(contratos: List<JsonObject>): Map<String, ContratoAgente> = contratos.mapNotNull { c ->
    val conteudo = c["content"] as? JsonObject ?: return@mapNotNull null
    if (conteudo.texto("relationType") != "Agent") return@mapNotNull null
    val id = c.texto("uuid")?.lowercase() ?: return@mapNotNull null
    val agente = conteudo.texto("relationUuid")?.lowercase() ?: return@mapNotNull null
    val niveis = conteudo.lista("chapters").flatMap { it.lista("levels") }.mapIndexedNotNull { i, n ->
        val premio = n["reward"] as? JsonObject ?: return@mapNotNull null
        NivelMaestria(
            xp = n.inteiro("xp") ?: 0,
            custoKc = if ((n["isPurchasableWithDough"] as? JsonPrimitive)?.booleanOrNull == true) n.inteiro("doughCost") else null,
            tipo = premio.texto("type") ?: "",
            uuid = premio.texto("uuid")?.lowercase() ?: "",
            quantidade = premio.inteiro("amount") ?: 1,
            numero = i + 1,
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

/** Nível de maestria (total, do ato) por agente (uuid minúsculo). */
data class NivelBloomline(val total: Int, val ato: Int?)

/**
 * `bloomline/v0/players/{puuid}` → `Bonsais[]{BonsaiID = agente, Flourish{LongLevel, ShortLevel}}`.
 * shortcut: formato vem da comunidade (techchrism/valorant-api-docs#71), sem doc oficial; revisar se a Riot mudar.
 */
fun parseBloomline(json: JsonObject): Map<String, NivelBloomline> =
    (json["Bonsais"] as? JsonArray).orEmpty().mapNotNull { it as? JsonObject }.mapNotNull { b ->
        val agente = b.texto("BonsaiID")?.lowercase() ?: return@mapNotNull null
        val f = b["Flourish"] as? JsonObject ?: return@mapNotNull null
        val total = f.inteiro("LongLevel") ?: return@mapNotNull null
        agente to NivelBloomline(total, f.inteiro("ShortLevel"))
    }.toMap()

/** Junta a maestria nova e ordena pela maestria (depois pelos itens liberados). */
fun comBloomline(lista: List<Maestria>, niveis: Map<String, NivelBloomline>): List<Maestria> =
    lista.map { m -> niveis[m.agente]?.let { m.copy(maestria = it.total, maestriaAto = it.ato) } ?: m }
        .sortedWith(compareByDescending<Maestria> { it.maestria ?: 0 }.thenByDescending { it.nivel }.thenBy { it.agente })

/** Tipos de entitlement da Riot dos prêmios de agente (spray, card, título, chaveiro, skin). */
val TIPOS_POSSE = listOf(
    "d5f120f8-ff8c-4aac-92ea-f2b5acbe9475", "3f296c07-64c3-494c-923b-fe692a4fa1bd",
    "de7caa6b-adf7-4588-bbd1-143831e786c6", "dd3bf334-87f3-40bd-b043-682a57a8dc3a",
    "e7c63390-eda7-46e0-bb7a-a6abdacd2433",
)

/** `store/v1/entitlements/{puuid}/{tipo}` → ItemIDs (minúsculos). */
fun parsePosse(json: JsonObject): Set<String> =
    (json["Entitlements"] as? JsonArray).orEmpty().mapNotNull { (it as? JsonObject)?.texto("ItemID")?.lowercase() }.toSet()

/** Prêmio que você já tem (comprado fora da ordem do contrato) conta como liberado. Moedas seguem o nível. */
fun comPosse(lista: List<Maestria>, posse: Set<String>): List<Maestria> = if (posse.isEmpty()) lista else lista.map { m ->
    val (tem, falta) = m.faltando.partition { it.uuid in posse }
    m.copy(liberados = (m.liberados + tem).sortedBy { it.numero }, faltando = falta)
}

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
