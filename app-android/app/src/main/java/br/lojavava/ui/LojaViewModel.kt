package br.lojavava.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import br.lojavava.loja.Item
import br.lojavava.loja.Loja
import br.lojavava.loja.TIPOS
import br.lojavava.loja.parseLoja
import br.lojavava.painel.ContaNaoEncontrada
import br.lojavava.painel.Estado
import br.lojavava.riot.CookieExpirado
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonObject
import java.util.Locale

/** Quem busca a loja na Riot ([br.lojavava.riot.RiotCliente]). */
interface FonteLoja {
    suspend fun buscarLoja(ssid: String): Pair<JsonObject, String>
}

/** Nomes e imagens dos itens ([br.lojavava.loja.Catalogo]). */
interface FonteCatalogo {
    suspend fun skins(): Map<String, Item>
    suspend fun acessorios(): Map<String, Item>
}

/** Estado da conta no painel ([br.lojavava.painel.PainelCliente]). */
interface FonteEstado {
    suspend fun estado(chave: String): Estado?
}

/** O que fica guardado no aparelho ([br.lojavava.dados.Guardado]). */
interface Cofre {
    var ssid: String?
    val chave: String?
    fun limpar()
}

const val MSG_ERRO_LOJA = "Não deu para carregar a loja. Confira a internet e tente de novo."

sealed interface EstadoLoja {
    data object Carregando : EstadoLoja

    data class Pronta(
        val loja: Loja,
        val skins: Map<String, Item>,
        val acessorios: Map<String, Item>,
        /** O painel diz que o login do bot expirou (o app pode reenviar o ssid). */
        val botPerdeuLogin: Boolean,
        /** Quando a loja foi lida (ms), base dos contadores. */
        val carregadaEm: Long = 0L,
    ) : EstadoLoja

    data object LoginExpirou : EstadoLoja

    data class Erro(val msg: String) : EstadoLoja
}

/**
 * Carrega a loja com o ssid guardado e, em paralelo, pergunta ao painel o estado
 * da conta. O ssid renovado pela Riot fica só no aparelho; o painel só recebe a chave.
 */
class LojaViewModel(
    private val riot: FonteLoja,
    private val catalogo: FonteCatalogo,
    private val painel: FonteEstado,
    private val guardado: Cofre,
    private val aoContaRemovida: () -> Unit,
    private val agora: () -> Long = System::currentTimeMillis,
) : ViewModel() {
    private val _estado = MutableStateFlow<EstadoLoja>(EstadoLoja.Carregando)
    val estado: StateFlow<EstadoLoja> = _estado.asStateFlow()

    private var sessaoCarregada: Int? = null
    private var trabalho: Job? = null

    /** Carrega uma vez por sessão de login (a sessão muda a cada conectar/atualizar). */
    fun carregar(sessao: Int) {
        if (sessao == sessaoCarregada) return
        sessaoCarregada = sessao
        recarregar()
    }

    fun recarregar() {
        trabalho?.cancel()
        _estado.value = EstadoLoja.Carregando
        trabalho = viewModelScope.launch { _estado.value = buscar() }
    }

    private suspend fun buscar(): EstadoLoja {
        val ssid = guardado.ssid ?: return EstadoLoja.LoginExpirou
        val chave = guardado.chave
        if (chave == null) {
            contaRemovida()
            return EstadoLoja.Carregando
        }
        return try {
            coroutineScope {
                val estadoPainel = async { painel.estado(chave) }
                val skins = async { catalogo.skins() }
                val acessorios = async { catalogo.acessorios() }
                val (json, renovado) = riot.buscarLoja(ssid)
                if (renovado != ssid) guardado.ssid = renovado
                val loja = parseLoja(json)
                EstadoLoja.Pronta(
                    loja = loja,
                    skins = skins.await(),
                    acessorios = acessorios.await(),
                    botPerdeuLogin = estadoPainel.await()?.status == "expirado",
                    carregadaEm = agora(),
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: ContaNaoEncontrada) {
            contaRemovida()
            EstadoLoja.Carregando
        } catch (_: CookieExpirado) {
            EstadoLoja.LoginExpirou
        } catch (_: Exception) {
            // Não loga a exceção: a mensagem pode carregar dados sensíveis.
            EstadoLoja.Erro(MSG_ERRO_LOJA)
        }
    }

    private fun contaRemovida() {
        guardado.limpar()
        sessaoCarregada = null
        aoContaRemovida()
    }
}

/** "1.775" — ponto como separador de milhar, igual a `_preco` do bot. */
private fun milhar(n: Int): String = String.format(Locale.US, "%,d", n).replace(',', '.')

fun precoVp(n: Int): String = "${milhar(n)} VP"

fun precoCr(n: Int): String = "${milhar(n)} CR"

fun nomeSkin(item: Item?): String = item?.nome?.takeIf { it.isNotBlank() } ?: "Skin nova"

fun nomeAcessorio(item: Item?): String = item?.nome?.takeIf { it.isNotBlank() } ?: "Item novo"

fun tipoAcessorio(tipoId: String): String = TIPOS[tipoId.lowercase()] ?: "Item"

/** Tempo restante como "HH:MM:SS" (ou "Nd HH:MM:SS"). */
fun contador(segundos: Long): String {
    val s = segundos.coerceAtLeast(0)
    val dias = s / 86_400
    val hms = String.format(
        Locale.US,
        "%02d:%02d:%02d",
        (s % 86_400) / 3600, (s % 3600) / 60, s % 60)
    return if (dias > 0) "${dias}d $hms" else hms
}
