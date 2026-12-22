package br.lojavava.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import br.lojavava.dados.CacheDaLoja
import br.lojavava.dados.Cofre
import br.lojavava.dados.FonteCatalogo
import br.lojavava.dados.FonteEstado
import br.lojavava.dados.FonteRiot
import br.lojavava.loja.Carteira
import br.lojavava.loja.Item
import br.lojavava.loja.Loja
import br.lojavava.loja.TIPOS
import br.lojavava.loja.parseCarteira
import br.lojavava.loja.parseLoja
import br.lojavava.loja.quantasCabem
import br.lojavava.painel.ContaNaoEncontrada
import br.lojavava.riot.CookieExpirado
import br.lojavava.riot.SessaoRiot
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import java.util.Locale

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
        /** Saldo da conta; null = ainda carregando ou falhou (ver [carteiraFalhou]). */
        val carteira: Carteira? = null,
        /** A carteira não veio; a loja aparece mesmo assim. */
        val carteiraFalhou: Boolean = false,
        /** Veio do cache (a loja do dia lida antes); a Riot ainda vai confirmar. */
        val doCache: Boolean = false,
    ) : EstadoLoja

    data object LoginExpirou : EstadoLoja

    data class Erro(val msg: String) : EstadoLoja
}

/**
 * Carrega a loja com o ssid guardado e, em paralelo, pergunta ao painel o estado
 * da conta. O ssid renovado pela Riot fica só no aparelho; o painel só recebe a chave.
 */
class LojaViewModel(
    private val riot: FonteRiot,
    private val catalogo: FonteCatalogo,
    private val painel: FonteEstado,
    private val guardado: Cofre,
    private val aoContaRemovida: () -> Unit,
    private val agora: () -> Long = System::currentTimeMillis,
    /** Recebe cada loja carregada (ex.: guardar para o widget). Falha aqui nunca afeta a loja. */
    private val aoLojaPronta: suspend (EstadoLoja.Pronta) -> Unit = {},
    /** A última loja lida: aparece na hora na abertura, até a Riot responder. Null = sem cache. */
    private val cache: CacheDaLoja? = null,
) : ViewModel() {
    private val _estado = MutableStateFlow<EstadoLoja>(EstadoLoja.Carregando)
    val estado: StateFlow<EstadoLoja> = _estado.asStateFlow()

    /** Login aberto na Riot da última carga, para as outras telas reaproveitarem. */
    var sessao: SessaoRiot? = null
        private set

    private var sessaoCarregada: Int? = null
    private var trabalho: Job? = null
    private var primeiraCarga = true

    /** Carrega uma vez por sessão de login (a sessão muda a cada conectar/atualizar). */
    fun carregar(sessao: Int) {
        if (sessao == sessaoCarregada) return
        sessaoCarregada = sessao
        recarregar()
    }

    fun recarregar() {
        trabalho?.cancel()
        _estado.value = EstadoLoja.Carregando
        trabalho = viewModelScope.launch { carregarTudo() }
    }

    /** Cancela o que estiver carregando (ex.: ao desconectar deste celular). */
    fun parar() {
        trabalho?.cancel()
        trabalho = null
        sessaoCarregada = null
        sessao = null
        _estado.value = EstadoLoja.Carregando
    }

    /**
     * A loja aparece assim que Riot + catálogo respondem; o estado do painel corre
     * ao lado e só liga o aviso depois (ou trata o 404), sem nunca segurar a loja.
     */
    private suspend fun carregarTudo() = coroutineScope {
        val ssid = guardado.ssid
        if (ssid == null) {
            _estado.value = EstadoLoja.LoginExpirou
            return@coroutineScope
        }
        val chave = guardado.chave
        if (chave == null) {
            contaRemovida()
            return@coroutineScope
        }
        // Só na primeira carga do app: a loja do dia que já foi lida aparece na hora, a Riot confirma por trás.
        if (primeiraCarga) {
            primeiraCarga = false
            lojaDoCache()?.let { _estado.value = it }
        }
        var botPerdeuLogin = false
        val loja = launch {
            val novo = buscarLoja(ssid) { botPerdeuLogin }
            val atual = _estado.value
            // Falha qualquer com a loja do cache na tela: fica a do cache (melhor que um erro); login expirado não.
            _estado.value = if (novo is EstadoLoja.Erro && atual is EstadoLoja.Pronta && atual.doCache) atual else novo
            (_estado.value as? EstadoLoja.Pronta)?.takeIf { !it.doCache }?.let { pronta -> launch { avisarLojaPronta(pronta) } }
            val s = sessao
            if (s != null && _estado.value is EstadoLoja.Pronta) carregarCarteira(s)
        }
        try {
            botPerdeuLogin = painel.estado(chave)?.status == "expirado"
            _estado.update { if (it is EstadoLoja.Pronta) it.copy(botPerdeuLogin = botPerdeuLogin) else it }
        } catch (e: CancellationException) {
            throw e
        } catch (_: ContaNaoEncontrada) {
            loja.cancel()
            contaRemovida()
        } catch (_: Exception) {
            // estado() já devolve null nas falhas; qualquer outra coisa também não afeta a loja.
        }
    }

    /** A loja guardada, se ainda é a do dia (não virou); sem cache, expirada ou ilegível, null. */
    private suspend fun lojaDoCache(): EstadoLoja.Pronta? {
        val c = cache ?: return null
        val texto = c.lojaJson ?: return null
        val em = c.lojaEm
        return try {
            val loja = parseLoja(Json.parseToJsonElement(texto).jsonObject)
            if (em + loja.diariaSegundos * 1000L <= agora()) return null
            coroutineScope {
                val skins = async { catalogo.skins() }
                val acessorios = async { catalogo.acessorios() }
                EstadoLoja.Pronta(loja, skins.await(), acessorios.await(), botPerdeuLogin = false, carregadaEm = em, doCache = true)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
    }

    private suspend fun buscarLoja(ssid: String, botPerdeuLogin: () -> Boolean): EstadoLoja = try {
        coroutineScope {
            val skins = async { catalogo.skins() }
            val acessorios = async { catalogo.acessorios() }
            sessao = null
            val s = riot.abrirSessao(ssid)
            if (s.ssid != ssid) guardado.ssid = s.ssid
            val json = riot.loja(s)
            val loja = parseLoja(json)
            sessao = s
            cache?.let { it.lojaJson = json.toString(); it.lojaEm = agora() }
            EstadoLoja.Pronta(
                loja = loja,
                skins = skins.await(),
                acessorios = acessorios.await(),
                botPerdeuLogin = botPerdeuLogin(),
                carregadaEm = agora(),
            )
        }
    } catch (e: CancellationException) {
        throw e
    } catch (_: CookieExpirado) {
        EstadoLoja.LoginExpirou
    } catch (_: Exception) {
        // Não loga a exceção: a mensagem pode carregar dados sensíveis.
        EstadoLoja.Erro(MSG_ERRO_LOJA)
    }

    private suspend fun avisarLojaPronta(pronta: EstadoLoja.Pronta) {
        try {
            aoLojaPronta(pronta)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // Widget é extra: não mexe na loja.
        }
    }

    /** Corre depois da loja aparecer; falha só apaga o saldo, nunca a loja. */
    private suspend fun carregarCarteira(s: SessaoRiot) {
        val carteira = try {
            parseCarteira(riot.carteira(s))
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
        _estado.update {
            if (it !is EstadoLoja.Pronta) it
            else if (carteira == null) it.copy(carteiraFalhou = true)
            else it.copy(carteira = carteira, carteiraFalhou = false)
        }
    }

    /** O painel respondeu 404: quem decide apagar o login é o Fluxo, depois de conferir de novo. */
    private fun contaRemovida() {
        sessaoCarregada = null
        sessao = null
        aoContaRemovida()
    }
}

/** "1.775" — ponto como separador de milhar, igual a `_preco` do bot. */
internal fun milhar(n: Int): String = String.format(Locale.US, "%,d", n).replace(',', '.')

fun precoVp(n: Int): String = "${milhar(n)} VP"

fun precoCr(n: Int): String = "${milhar(n)} CR"

/** "VP 1.234 · Radianita 20 · CR 3.000"; com [taxaVp], "VP 260 ≈ R$ 9,72 · …". */
fun textoSaldo(c: Carteira, taxaVp: Double? = null): String =
    "${br.lojavava.loja.textoVpReais(c.vp, taxaVp)} · Radianita ${milhar(c.radianita)} · CR ${milhar(c.kc)}"

/** "Dá para comprar 2 de 4 skins de hoje" */
fun textoQuantasCabem(vp: Int, precos: List<Int>): String =
    "Dá para comprar ${quantasCabem(vp, precos)} de ${precos.size} skins de hoje"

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
