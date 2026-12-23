package br.lojavava.historico

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import br.lojavava.dados.FonteHistorico
import br.lojavava.loja.Oferta
import br.lojavava.loja.OfertaAcessorio
import br.lojavava.loja.OfertaNoturna
import br.lojavava.painel.ContaNaoEncontrada
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.time.LocalDate
import java.time.temporal.ChronoUnit

const val MSG_ERRO_HISTORICO = "Não deu para carregar o histórico"
const val MSG_HISTORICO_VAZIO = "O histórico começa a aparecer a partir do próximo envio do bot"

/** Uma loja guardada pelo bot; [data] é `YYYY-MM-DD`. Ids em minúsculas (diária/mercado = nível 1). */
data class DiaHistorico(
    val data: String,
    val diaria: List<Oferta>,
    val mercado: List<OfertaNoturna>?,
    val acessorios: List<OfertaAcessorio>?,
)

private fun JsonObject.texto(chave: String): String = getValue(chave).jsonPrimitive.content
private fun JsonObject.inteiro(chave: String): Int = getValue(chave).jsonPrimitive.int
private fun JsonObject.lista(chave: String): JsonArray? = this[chave]?.takeUnless { it is JsonNull }?.jsonArray

/** Lê a resposta de `/api/app/historico` (mais novo primeiro). Lança se o JSON vier fora do formato. */
fun parseHistorico(json: JsonObject): List<DiaHistorico> =
    json.getValue("dias").jsonArray.map { e ->
        val d = e.jsonObject
        DiaHistorico(
            data = d.texto("data"),
            diaria = d.getValue("diaria").jsonArray.map {
                val o = it.jsonObject
                Oferta(o.texto("id").lowercase(), o.inteiro("preco"))
            },
            mercado = d.lista("mercado")?.map {
                val o = it.jsonObject
                OfertaNoturna(o.texto("id").lowercase(), o.inteiro("preco"), o.inteiro("preco_original"), o.inteiro("desconto"))
            },
            acessorios = d.lista("acessorios")?.map {
                val o = it.jsonObject
                OfertaAcessorio(o.texto("id").lowercase(), o.texto("tipo").lowercase(), o.inteiro("preco"))
            },
        )
    }

/**
 * Skins que mais apareceram (diária + mercado), mais vezes primeiro; empate pelo id.
 * O mercado noturno dura vários dias com as mesmas skins: cada uma conta só 1 vez,
 * no primeiro dia em que apareceu naquele mercado ([dias] vem do mais novo para o mais velho).
 */
fun maisApareceram(dias: List<DiaHistorico>, n: Int = 5): List<Pair<String, Int>> =
    dias.withIndex().flatMap { (i, d) ->
        val ontem = dias.getOrNull(i + 1)?.mercado.orEmpty().map { it.id }.toSet()
        d.diaria.map { it.id } + d.mercado.orEmpty().map { it.id }.filter { it !in ontem }
    }
        .groupingBy { it }
        .eachCount()
        .toList()
        .sortedWith(compareByDescending<Pair<String, Int>> { it.second }.thenBy { it.first })
        .take(n)

private fun DiaHistorico.veio(id: String) = diaria.any { it.id == id } || mercado.orEmpty().any { it.id == id }

private fun haQuanto(data: String, hoje: String): String {
    val n = ChronoUnit.DAYS.between(LocalDate.parse(data), LocalDate.parse(hoje))
    return if (n <= 0) "hoje" else if (n == 1L) "ontem" else "há $n dias"
}

/** "01/12, há 22 dias" */
fun quandoFoi(data: String, hoje: String): String = "${dataCurta(data)}, ${haQuanto(data, hoje)}"

/** A vez anterior de uma skin que está na loja agora: os dias seguidos até hoje com ela são esta mesma vez. */
fun vezAnterior(dias: List<DiaHistorico>, id: String, hoje: String): String? {
    if (dias.isEmpty()) return null
    val antes = dias.dropWhile { it.veio(id) }.firstOrNull { it.veio(id) }
    return if (antes != null) "Última vez ${haQuanto(antes.data, hoje)}" else "Primeira vez desde ${dataCurta(dias.last().data)}"
}

data class JaVeio(val id: String, val vezes: Int, val ultima: String)

/** Toda skin que já veio, da vista mais recentemente à mais antiga. */
fun jaVieram(dias: List<DiaHistorico>): List<JaVeio> =
    maisApareceram(dias, Int.MAX_VALUE).map { (id, vezes) -> JaVeio(id, vezes, dias.first { it.veio(id) }.data) }
        .sortedByDescending { it.ultima }

/** `2026-12-02` → `02/12`; outro formato volta como veio. */
fun dataCurta(data: String): String {
    val p = data.split("-")
    return if (p.size == 3) "${p[2]}/${p[1]}" else data
}

sealed interface EstadoHistorico {
    data object Carregando : EstadoHistorico
    data class Pronto(val dias: List<DiaHistorico>) : EstadoHistorico
    data object Erro : EstadoHistorico
}

/**
 * Lê o histórico do painel uma vez por abertura do app (e de novo só se a sessão de
 * login mudar, ex.: conta reconectada). Falha fica só nesta aba;
 * 404 (conta fora do painel) chama [aoContaRemovida].
 */
class HistoricoViewModel(
    private val fonte: FonteHistorico,
    private val lerChave: () -> String?,
    private val aoContaRemovida: () -> Unit,
) : ViewModel() {
    private val _estado = MutableStateFlow<EstadoHistorico>(EstadoHistorico.Carregando)
    val estado: StateFlow<EstadoHistorico> = _estado.asStateFlow()

    private var sessaoCarregada: Int? = null
    private var trabalho: Job? = null

    fun carregar(sessao: Int) {
        if (sessao == sessaoCarregada) return
        sessaoCarregada = sessao
        recarregar()
    }

    /** Cancela e esquece o que foi lido (ex.: ao desconectar ou conta removida). */
    fun parar() {
        trabalho?.cancel()
        trabalho = null
        sessaoCarregada = null
        _estado.value = EstadoHistorico.Carregando
    }

    fun recarregar() {
        trabalho?.cancel()
        _estado.value = EstadoHistorico.Carregando
        trabalho = viewModelScope.launch {
            val chave = lerChave()
            _estado.value = if (chave == null) EstadoHistorico.Erro else try {
                fonte.historico(chave)?.let { EstadoHistorico.Pronto(it) } ?: EstadoHistorico.Erro
            } catch (e: CancellationException) {
                throw e
            } catch (_: ContaNaoEncontrada) {
                aoContaRemovida()
                EstadoHistorico.Erro
            } catch (_: Exception) {
                EstadoHistorico.Erro
            }
        }
    }
}
