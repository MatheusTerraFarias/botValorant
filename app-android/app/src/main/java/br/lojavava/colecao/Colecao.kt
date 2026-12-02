package br.lojavava.colecao

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import br.lojavava.dados.FonteRiot
import br.lojavava.desejos.normalizar
import br.lojavava.loja.SkinDetalhe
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
        _estado.value = EstadoColecao.Carregando
        trabalho = viewModelScope.launch { _estado.value = buscar() }
    }

    fun parar() {
        trabalho?.cancel()
        trabalho = null
        sessaoCarregada = null
        _estado.value = EstadoColecao.Carregando
    }

    private suspend fun buscar(): EstadoColecao = try {
        EstadoColecao.Pronta(parseColecao(lerComRetentativa()))
    } catch (e: CancellationException) {
        throw e
    } catch (_: CookieExpirado) {
        EstadoColecao.LoginExpirou
    } catch (_: Exception) {
        // Não loga: a mensagem pode carregar dados sensíveis.
        EstadoColecao.Erro(MSG_ERRO_COLECAO)
    }

    private suspend fun lerComRetentativa(): JsonObject {
        val s = sessaoAtual()
        if (s != null) {
            try {
                return riot.get(s, caminho(s))
            } catch (e: RiotHttp) {
                if (e.codigo != 400 && e.codigo != 401) throw e
            }
        }
        val ssid = lerSsid() ?: throw CookieExpirado()
        val nova = riot.abrirSessao(ssid)
        if (nova.ssid != ssid) guardarSsid(nova.ssid)
        return riot.get(nova, caminho(nova))
    }

    private fun caminho(s: SessaoRiot) = "store/v1/entitlements/${s.puuid}/$TIPO_SKIN"
}
