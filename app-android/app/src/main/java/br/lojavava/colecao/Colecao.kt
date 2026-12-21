package br.lojavava.colecao

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import br.lojavava.dados.FonteRiot
import br.lojavava.desejos.normalizar
import br.lojavava.loja.ArmaCatalogo
import br.lojavava.loja.CATEGORIA_OUTRAS
import br.lojavava.loja.ORDEM_CATEGORIAS
import br.lojavava.loja.SkinDetalhe
import br.lojavava.loja.TierConteudo
import br.lojavava.perfil.Loadout
import br.lojavava.riot.CookieExpirado
import br.lojavava.riot.RiotHttp
import br.lojavava.riot.SessaoRiot
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/** Tipo de entitlement "nível de skin" da Riot. */
const val TIPO_SKIN = "e7c63390-eda7-46e0-bb7a-a6abdacd2433"

const val GRUPO_OUTRAS = "Outras"

const val MSG_ERRO_COLECAO = "Não deu para carregar sua coleção."

/** `Entitlements[].ItemID` em minúsculas. */
fun parseColecao(json: JsonObject): Set<String> =
    json["Entitlements"]?.jsonArray.orEmpty().mapNotNull {
        it.jsonObject["ItemID"]?.jsonPrimitive?.content?.lowercase()
    }.toSet()

/**
 * Skins da coleção por arma (armas em ordem alfabética, "Outras" no fim; skins por nome).
 * Níveis 2+ contam como a skin do nível 1; ids sem detalhe vão para [GRUPO_OUTRAS].
 */
fun agruparPorArma(ids: Set<String>, detalhes: Map<String, SkinDetalhe>): Map<String, List<SkinDetalhe>> {
    val porNivel = HashMap<String, SkinDetalhe>()
    for (s in detalhes.values) {
        porNivel[s.nivel1.lowercase()] = s
        s.outrosNiveis.forEach { porNivel[it.lowercase()] = s }
    }
    val conhecidas = LinkedHashMap<String, SkinDetalhe>()
    val outras = mutableListOf<SkinDetalhe>()
    for (id in ids.map { it.lowercase() }.toSortedSet()) {
        val s = porNivel[id]
        if (s != null) conhecidas[s.nivel1] = s
        else outras += SkinDetalhe(id, "", null, emptyList(), emptyList(), GRUPO_OUTRAS)
    }
    val grupos = conhecidas.values
        .groupBy { it.arma.ifBlank { GRUPO_OUTRAS } }
        .mapValues { (_, l) -> l.sortedBy { it.nome } }
    val resultado = LinkedHashMap<String, List<SkinDetalhe>>()
    grupos.keys.filter { it != GRUPO_OUTRAS }.sorted().forEach { resultado[it] = grupos.getValue(it) }
    val resto = grupos[GRUPO_OUTRAS].orEmpty() + outras
    if (resto.isNotEmpty()) resultado[GRUPO_OUTRAS] = resto
    return resultado
}

/** Raridades da mais alta à mais baixa (`devName` do tier) e o nome pt-BR de cada. */
val NOMES_TIER = linkedMapOf("Ultra" to "Ultra", "Exclusive" to "Exclusiva", "Premium" to "Premium", "Deluxe" to "Deluxe", "Select" to "Select")

/** Skins por raridade, na ordem de [NOMES_TIER]; chave null = sem tier conhecido ("Outras"), por último. */
fun agruparPorTier(skins: List<SkinDetalhe>, tiers: Map<String, TierConteudo>): List<Pair<String?, List<SkinDetalhe>>> {
    val porDev = skins.groupBy { tiers[it.tierConteudo.lowercase()]?.devName?.takeIf { d -> d in NOMES_TIER } }
    return NOMES_TIER.keys.mapNotNull { d -> porDev[d]?.let { d to it } } + listOfNotNull(porDev[null]?.let { null to it })
}

fun contarSkins(grupos: Map<String, List<SkinDetalhe>>): Int = grupos.values.sumOf { it.size }

fun possui(colecao: Set<String>, nivel1: String): Boolean = nivel1.lowercase() in colecao

/** Mantém só as skins cujo nome ou arma contém [termo] (sem acento/maiúscula). */
fun filtrarColecao(grupos: Map<String, List<SkinDetalhe>>, termo: String): Map<String, List<SkinDetalhe>> {
    val t = normalizar(termo)
    if (t.isBlank()) return grupos
    val r = LinkedHashMap<String, List<SkinDetalhe>>()
    for ((arma, skins) in grupos) {
        val achadas = if (normalizar(arma).contains(t)) skins
        else skins.filter { normalizar(it.nome).contains(t) }
        if (achadas.isNotEmpty()) r[arma] = achadas
    }
    return r
}

/**
 * Uma arma na grade da Coleção. [imagemEquipada]/[nomeEquipada] vêm da skin equipada
 * (com a cor equipada); sem ela, da padrão com a imagem da arma. [skins] são as que a
 * pessoa tem dessa arma, a padrão primeiro. [nivelEquipada] abre a tela da equipada;
 * [skinPadrao] é o nível 1 da padrão; [imagemPadrao] é a imagem da arma.
 */
data class ArmaColecao(
    val armaId: String,
    val nome: String,
    val categoria: String,
    val imagemEquipada: String?,
    val nomeEquipada: String,
    val skins: List<SkinDetalhe>,
    val nivelEquipada: String? = null,
    val skinPadrao: String? = null,
    val imagemPadrao: String? = null,
)

const val NOME_PADRAO = "Padrão"

/**
 * Grade da Coleção: armas por categoria (na ordem de [ORDEM_CATEGORIAS], desconhecidas no
 * fim; armas por nome). [loadout] null (falhou/carregando) → cada arma mostra a padrão.
 */
fun montarColecao(
    ids: Set<String>,
    detalhes: Map<String, SkinDetalhe>,
    armas: Map<String, ArmaCatalogo>,
    loadout: Loadout?,
): List<Pair<String, List<ArmaColecao>>> {
    val porNivel = HashMap<String, SkinDetalhe>()
    val porSkin = HashMap<String, SkinDetalhe>()
    for (s in detalhes.values) {
        porNivel[s.nivel1.lowercase()] = s
        s.outrosNiveis.forEach { porNivel[it.lowercase()] = s }
        if (s.skinId.isNotEmpty()) porSkin[s.skinId] = s
    }
    val donas = ids.mapNotNull { porNivel[it.lowercase()] }.distinctBy { it.nivel1 }.groupBy { it.armaId }

    val lista = armas.values.map { arma ->
        val padrao = arma.skinPadrao?.let { porSkin[it] }
        val eq = loadout?.armas?.get(arma.armaId)
        val skinEq = eq?.let { porSkin[it.skinId] }?.takeIf { it.armaId == arma.armaId || it.armaId.isEmpty() }
        val ehPadrao = skinEq == null || skinEq.skinId == arma.skinPadrao
        val mostrada = skinEq ?: padrao
        val imagem = if (ehPadrao) {
            arma.imagem ?: mostrada?.imagem
        } else {
            val i = skinEq!!.coresIds.indexOf(eq.chromaId ?: "")
            (if (i > 0) skinEq.cores.getOrNull(i)?.imagem else null) ?: skinEq.imagem ?: arma.imagem
        }
        val outras = (donas[arma.armaId].orEmpty() + listOfNotNull(skinEq))
            .filter { it.nivel1 != padrao?.nivel1 }
            .distinctBy { it.nivel1 }
            .sortedBy { it.nome }
        ArmaColecao(
            armaId = arma.armaId,
            nome = arma.nome,
            categoria = arma.categoria,
            imagemEquipada = imagem,
            nomeEquipada = mostrada?.nome?.takeIf { it.isNotBlank() } ?: NOME_PADRAO,
            skins = listOfNotNull(padrao) + outras,
            nivelEquipada = mostrada?.nivel1,
            skinPadrao = padrao?.nivel1,
            imagemPadrao = arma.imagem,
        )
    }
    val grupos = lista.groupBy { it.categoria }
    val ordem = ORDEM_CATEGORIAS + grupos.keys.filter { it !in ORDEM_CATEGORIAS && it != CATEGORIA_OUTRAS }.sorted() +
        CATEGORIA_OUTRAS
    return ordem.mapNotNull { c -> grupos[c]?.let { c to it.sortedBy { a -> a.nome } } }
}

/** Skins que a pessoa tem na grade (sem contar as padrão). */
fun contarSkinsColecao(categorias: List<Pair<String, List<ArmaColecao>>>): Int =
    categorias.sumOf { (_, armas) -> armas.sumOf { a -> a.skins.count { it.nivel1 != a.skinPadrao } } }

sealed interface EstadoColecao {
    data object Carregando : EstadoColecao
    data class Pronta(val ids: Set<String>) : EstadoColecao
    data object LoginExpirou : EstadoColecao
    data class Erro(val msg: String) : EstadoColecao
}

/**
 * Lê a coleção uma vez por sessão de login, reaproveitando o login da Loja.
 * Se o token venceu (400/401) ou não há sessão, abre uma nova com o ssid guardado (uma vez).
 * Falhas ficam só aqui: a Loja nunca espera nem cai por causa da coleção.
 */
class ColecaoViewModel(
    private val riot: FonteRiot,
    private val lerSsid: () -> String?,
    private val guardarSsid: (String) -> Unit,
    private val sessaoAtual: () -> SessaoRiot?,
) : ViewModel() {
    private val _estado = MutableStateFlow<EstadoColecao>(EstadoColecao.Carregando)
    val estado: StateFlow<EstadoColecao> = _estado.asStateFlow()

    private var sessaoCarregada: Int? = null
    private var trabalho: Job? = null

    fun carregar(sessao: Int) {
        if (sessao == sessaoCarregada) return
        sessaoCarregada = sessao
        recarregar()
    }

    fun recarregar() {
        trabalho?.cancel()
        porTipo.clear()
        _estado.value = EstadoColecao.Carregando
        trabalho = viewModelScope.launch { _estado.value = buscar() }
    }

    fun parar() {
        trabalho?.cancel()
        trabalho = null
        sessaoCarregada = null
        porTipo.clear()
        _estado.value = EstadoColecao.Carregando
    }

    private suspend fun buscar(): EstadoColecao = try {
        EstadoColecao.Pronta(parseColecao(lerComRetentativa(TIPO_SKIN)))
    } catch (e: CancellationException) {
        throw e
    } catch (_: CookieExpirado) {
        EstadoColecao.LoginExpirou
    } catch (_: Exception) {
        // Não loga: a mensagem pode carregar dados sensíveis.
        EstadoColecao.Erro(MSG_ERRO_COLECAO)
    }

    /** Os ids (minúsculos) que a pessoa tem de um tipo de item (chaveiro, card, título), guardados até a coleção recarregar. */
    suspend fun lerTipo(tipo: TipoItem): Set<String> =
        porTipo[tipo] ?: parseColecao(lerComRetentativa(tipo.id)).also { porTipo[tipo] = it }

    private val porTipo = HashMap<TipoItem, Set<String>>()

    private suspend fun lerComRetentativa(tipo: String): JsonObject {
        val s = sessaoAtual()
        if (s != null) {
            try {
                return riot.get(s, caminho(s, tipo))
            } catch (e: RiotHttp) {
                if (e.codigo != 400 && e.codigo != 401) throw e
            }
        }
        val ssid = lerSsid() ?: throw CookieExpirado()
        val nova = riot.abrirSessao(ssid)
        if (nova.ssid != ssid) guardarSsid(nova.ssid)
        return riot.get(nova, caminho(nova, tipo))
    }

    private fun caminho(s: SessaoRiot, tipo: String) = "store/v1/entitlements/${s.puuid}/$tipo"
}
