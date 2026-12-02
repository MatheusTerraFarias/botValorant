package br.lojavava.perfil

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import br.lojavava.dados.FonteCards
import br.lojavava.dados.FonteRiot
import br.lojavava.riot.CookieExpirado
import br.lojavava.riot.RiotHttp
import br.lojavava.riot.SessaoRiot
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

/** Skin equipada numa arma (ids em minúsculas; nível/cor null se a Riot não mandou). */
data class ArmaEquipada(val armaId: String, val skinId: String, val nivelId: String?, val chromaId: String?)

/** O que o jogador tem equipado: card e skin de cada arma (chave = id da arma). */
data class Loadout(val cardId: String?, val armas: Map<String, ArmaEquipada>)

/** `playerloadout`: `Identity.PlayerCardID` e `Guns[].ID/SkinID/SkinLevelID/ChromaID`. */
fun parseLoadout(json: JsonObject): Loadout {
    val card = (json["Identity"] as? JsonObject)?.idLoadout("PlayerCardID")
    val armas = (json["Guns"] as? JsonArray).orEmpty().mapNotNull { g ->
        val o = g as? JsonObject ?: return@mapNotNull null
        val arma = o.idLoadout("ID") ?: return@mapNotNull null
        val skin = o.idLoadout("SkinID") ?: return@mapNotNull null
        arma to ArmaEquipada(arma, skin, o.idLoadout("SkinLevelID"), o.idLoadout("ChromaID"))
    }.toMap()
    return Loadout(card, armas)
}

private fun JsonObject.idLoadout(chave: String): String? =
    (this[chave] as? JsonPrimitive)?.contentOrNull?.trim()?.lowercase()?.takeIf { it.isNotEmpty() }

fun caminhoLoadout(puuid: String) = "personalization/v3/players/$puuid/playerloadout"
fun caminhoLoadoutV2(puuid: String) = "personalization/v2/players/$puuid/playerloadout"

/** A Riot moveu o loadout para a v3 (a v2 responde 404); a v2 fica de reserva. */
private suspend fun lerLoadout(riot: FonteRiot, s: SessaoRiot): JsonObject = try {
    riot.get(s, caminhoLoadout(s.puuid))
} catch (e: RiotHttp) {
    if (e.codigo != 404) throw e
    riot.get(s, caminhoLoadoutV2(s.puuid))
}

/** Loadout lido e a sessão usada (pode ser nova, com o nick dela). */
data class LoadoutLido(val sessao: SessaoRiot, val loadout: Loadout)

/**
 * Lê o loadout reaproveitando [sessaoAtual]; se ela venceu (400/401) ou não existe,
 * abre uma sessão nova com o ssid guardado (uma vez) e tenta de novo.
 * Lança [CookieExpirado] se não houver ssid ou a Riot recusar.
 */
suspend fun carregarLoadout(
    riot: FonteRiot,
    sessaoAtual: SessaoRiot?,
    lerSsid: () -> String?,
    guardarSsid: (String) -> Unit,
): LoadoutLido {
    if (sessaoAtual != null) {
        try {
            return LoadoutLido(sessaoAtual, parseLoadout(lerLoadout(riot, sessaoAtual)))
        } catch (e: RiotHttp) {
            if (e.codigo != 400 && e.codigo != 401) throw e
        }
    }
    val ssid = lerSsid() ?: throw CookieExpirado()
    val nova = riot.abrirSessao(ssid)
    if (nova.ssid != ssid) guardarSsid(nova.ssid)
    return LoadoutLido(nova, parseLoadout(lerLoadout(riot, nova)))
}

sealed interface EstadoLoadout {
    data object Carregando : EstadoLoadout
    data class Pronto(val loadout: Loadout) : EstadoLoadout
    data object LoginExpirou : EstadoLoadout
    data object Erro : EstadoLoadout
}

/** [nick] null → o topo usa o nome do convite; [cardUrl] null → sem quadrado. */
data class EstadoJogador(
    val nick: String? = null,
    val cardUrl: String? = null,
    val loadout: EstadoLoadout = EstadoLoadout.Carregando,
)

/**
 * Nick e loadout (card + skins equipadas) uma vez por sessão de login, para o topo
 * (Loja/Perfil) e a Coleção. Cada falha fica só aqui: nunca segura a Loja.
 */
class JogadorViewModel(
    private val riot: FonteRiot,
    private val cards: FonteCards,
    private val lerSsid: () -> String?,
    private val guardarSsid: (String) -> Unit,
    private val sessaoAtual: () -> SessaoRiot?,
) : ViewModel() {
    private val _estado = MutableStateFlow(EstadoJogador())
    val estado: StateFlow<EstadoJogador> = _estado.asStateFlow()

    private var sessaoCarregada: Int? = null
    private var trabalho: Job? = null

    fun carregar(sessao: Int) {
        if (sessao == sessaoCarregada) return
        sessaoCarregada = sessao
        recarregar()
    }

    fun recarregar() {
        trabalho?.cancel()
        _estado.value = EstadoJogador(nick = sessaoAtual()?.nick)
        trabalho = viewModelScope.launch { buscar() }
    }

    fun parar() {
        trabalho?.cancel()
        trabalho = null
        sessaoCarregada = null
        _estado.value = EstadoJogador()
    }

    private suspend fun buscar() {
        val lido = try {
            carregarLoadout(riot, sessaoAtual(), lerSsid, guardarSsid)
        } catch (e: CancellationException) {
            throw e
        } catch (_: CookieExpirado) {
            _estado.update { it.copy(loadout = EstadoLoadout.LoginExpirou) }
            return
        } catch (_: Exception) {
            // Não loga: a mensagem pode carregar dados sensíveis.
            _estado.update { it.copy(loadout = EstadoLoadout.Erro) }
            return
        }
        _estado.update {
            it.copy(nick = lido.sessao.nick ?: it.nick, loadout = EstadoLoadout.Pronto(lido.loadout))
        }
        val cardId = lido.loadout.cardId ?: return
        val url = try {
            cards.cards()[cardId]
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
        _estado.update { it.copy(cardUrl = url) }
    }
}

/** Nick do jogo; sem ele, o nome do convite; sem nada, [padrao]. */
fun nomeTopo(nick: String?, nomeConvite: String, padrao: String = "Loja"): String =
    nick?.takeIf { it.isNotBlank() } ?: nomeConvite.takeIf { it.isNotBlank() } ?: padrao

/** "Loja de hoje · vira em 5h 12m"; sem a loja ainda, só "Loja de hoje". */
fun subtituloLoja(segundosRestantes: Long?): String {
    if (segundosRestantes == null) return "Loja de hoje"
    val s = segundosRestantes.coerceAtLeast(0)
    return "Loja de hoje · vira em ${s / 3600}h ${(s % 3600) / 60}m"
}
