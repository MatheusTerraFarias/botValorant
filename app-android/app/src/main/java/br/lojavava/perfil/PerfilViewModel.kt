package br.lojavava.perfil

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import br.lojavava.dados.FonteCatalogoPerfil
import br.lojavava.dados.FonteRiot
import br.lojavava.loja.Carteira
import br.lojavava.loja.parseCarteira
import br.lojavava.riot.CookieExpirado
import br.lojavava.riot.RiotHttp
import br.lojavava.riot.SessaoRiot
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.serialization.json.JsonObject
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

sealed interface EstadoElo {
    data object Carregando : EstadoElo

    /** [elo] null = sem elo nesta temporada. */
    data class Pronto(val elo: Elo?) : EstadoElo
    data object LoginExpirou : EstadoElo
    data object Erro : EstadoElo
}

sealed interface EstadoPartidas {
    data object Carregando : EstadoPartidas

    /** [detalhes]: id ausente = carregando; valor null = não deu para ler aquela partida. */
    data class Prontas(val ids: List<String>, val detalhes: Map<String, Partida?>) : EstadoPartidas
    data object LoginExpirou : EstadoPartidas
    data object Erro : EstadoPartidas
}

sealed interface EstadoMaestria {
    data object Carregando : EstadoMaestria
    data class Pronta(val lista: List<Maestria>) : EstadoMaestria
    data object LoginExpirou : EstadoMaestria
    data object Erro : EstadoMaestria
}

data class EstadoPerfil(
    val elo: EstadoElo = EstadoElo.Carregando,
    val partidas: EstadoPartidas = EstadoPartidas.Carregando,
    /** Saldo lido aqui quando a Loja não tinha; a tela prefere o da Loja. */
    val carteira: Carteira? = null,
    val carteiraFalhou: Boolean = false,
    val tiers: Map<Int, Tier> = emptyMap(),
)

/**
 * Elo, últimas 10 partidas (com HS e, nas competitivas, RR) e (se a Loja não tiver) o saldo, uma vez por sessão de login.
 * Reaproveita o login da Loja; com 400/401 ou sem sessão abre uma nova com o ssid guardado
 * (uma vez por carga, compartilhada entre as partes). Cada parte falha sozinha.
 */
class PerfilViewModel(
    private val riot: FonteRiot,
    private val catalogo: FonteCatalogoPerfil,
    private val lerSsid: () -> String?,
    private val guardarSsid: (String) -> Unit,
    private val sessaoAtual: () -> SessaoRiot?,
    private val carteiraDaLoja: () -> Carteira?,
    /** Chamado com o elo e a última variação de RR (widget). Falha aqui não afeta a tela. */
    private val aoLerElo: (suspend (Elo, Map<Int, Tier>, Int?) -> Unit)? = null,
) : ViewModel() {
    private val _estado = MutableStateFlow(EstadoPerfil())
    val estado: StateFlow<EstadoPerfil> = _estado.asStateFlow()

    private var sessaoCarregada: Int? = null
    private var trabalhos: List<Job> = emptyList()

    /** Maestria dos agentes: só quando a tela abre ([carregarMaestria]); volta a Carregando no recarregar. */
    private val _maestria = MutableStateFlow<EstadoMaestria>(EstadoMaestria.Carregando)
    val maestria: StateFlow<EstadoMaestria> = _maestria.asStateFlow()
    private var trabalhoMaestria: Job? = null

    private val trava = Mutex()
    private var sessao: SessaoRiot? = null
    private var reabriu = false
    private var falhaLogin: Exception? = null

    private var eloLido: Elo? = null
    private var rrLido = false
    private var ultimoRr: Int? = null

    fun carregar(sessao: Int) {
        if (sessao == sessaoCarregada) return
        sessaoCarregada = sessao
        recarregar()
    }

    fun recarregar() {
        trabalhos.forEach { it.cancel() }
        esquecerMaestria()
        reabriu = false
        falhaLogin = null
        eloLido = null
        rrLido = false
        ultimoRr = null
        _estado.value = EstadoPerfil()
        trabalhos = listOf(
            viewModelScope.launch { carregarElo() },
            viewModelScope.launch { carregarPartidas() },
            viewModelScope.launch { carregarCarteira() },
        )
    }

    fun parar() {
        trabalhos.forEach { it.cancel() }
        esquecerMaestria()
        trabalhos = emptyList()
        sessaoCarregada = null
        sessao = null
        _estado.value = EstadoPerfil()
    }

    /** Uma vez até o próximo recarregar; chamar de novo enquanto carrega ou depois não refaz. */
    fun carregarMaestria() {
        if (trabalhoMaestria != null) return
        trabalhoMaestria = viewModelScope.launch {
            _maestria.value = try {
                val contratos = catalogo.contratosAgente()
                val progresso = parseProgressoContratos(comSessao { riot.get(it, "contracts/v1/contracts/${it.puuid}") })
                EstadoMaestria.Pronta(montarMaestria(contratos, progresso))
            } catch (e: CancellationException) {
                throw e
            } catch (_: CookieExpirado) {
                EstadoMaestria.LoginExpirou
            } catch (_: Exception) {
                // Não loga: a mensagem pode carregar dados sensíveis.
                EstadoMaestria.Erro
            }
        }
    }

    fun recarregarMaestria() {
        esquecerMaestria()
        carregarMaestria()
    }

    private fun esquecerMaestria() {
        trabalhoMaestria?.cancel()
        trabalhoMaestria = null
        _maestria.value = EstadoMaestria.Carregando
    }

    private suspend fun carregarElo() {
        val temporada = semFalha(null) { catalogo.temporadaAtual() }
        val tiers = semFalha(emptyMap()) { catalogo.tiers() }
        _estado.update { it.copy(tiers = tiers) }
        val elo = try {
            EstadoElo.Pronto(parseElo(comSessao { riot.get(it, "mmr/v1/players/${it.puuid}") }, temporada))
        } catch (e: CancellationException) {
            throw e
        } catch (_: CookieExpirado) {
            EstadoElo.LoginExpirou
        } catch (_: Exception) {
            // Não loga: a mensagem pode carregar dados sensíveis.
            EstadoElo.Erro
        }
        _estado.update { it.copy(elo = elo) }
        eloLido = (elo as? EstadoElo.Pronto)?.elo
        publicarWidget()
    }

    private suspend fun carregarPartidas() {
        val (ids, puuid) = try {
            var dono = ""
            val json = comSessao {
                dono = it.puuid
                riot.get(it, "match-history/v1/history/${it.puuid}?startIndex=0&endIndex=10")
            }
            parseHistorico(json).take(10) to dono
        } catch (e: CancellationException) {
            throw e
        } catch (_: CookieExpirado) {
            _estado.update { it.copy(partidas = EstadoPartidas.LoginExpirou) }
            rrLido = true
            publicarWidget()
            return
        } catch (_: Exception) {
            _estado.update { it.copy(partidas = EstadoPartidas.Erro) }
            rrLido = true
            publicarWidget()
            return
        }
        _estado.update { it.copy(partidas = EstadoPartidas.Prontas(ids, emptyMap())) }
        val mapas = semFalha(emptyMap()) { catalogo.mapas() }
        val agentes = semFalha(emptyMap()) { catalogo.agentes() }
        // RR das competitivas; se falhar, as partidas aparecem sem RR.
        val rr = semFalha(emptyMap()) {
            parseRr(
                comSessao {
                    riot.get(it, "mmr/v1/players/${it.puuid}/competitiveupdates?startIndex=0&endIndex=20&queue=competitive")
                },
            )
        }
        ultimoRr = rr.values.firstOrNull() // a API devolve a mais recente primeiro
        rrLido = true
        publicarWidget()
        // Uma de cada vez (os detalhes são grandes); cada uma aparece assim que chega.
        for (id in ids) {
            val partida = semFalha(null) {
                comRr(parsePartida(comSessao { detalheComNomes(it, id) }, puuid, mapas, agentes), id, rr)
            }
            _estado.update { e ->
                val p = e.partidas as? EstadoPartidas.Prontas ?: return@update e
                e.copy(partidas = p.copy(detalhes = p.detalhes + (id to partida)))
            }
        }
    }

    /**
     * Placar de uma partida qualquer (aberta das estatísticas): usa a já carregada no Perfil,
     * senão baixa o detalhe; [rr] vem da linha das estatísticas. null se falhar.
     */
    suspend fun partida(id: String, rr: Int?): Partida? {
        (_estado.value.partidas as? EstadoPartidas.Prontas)?.detalhes?.entries
            ?.firstOrNull { it.key.equals(id, ignoreCase = true) }?.value?.let { return it }
        return semFalha(null) {
            var dono = ""
            val json = comSessao {
                dono = it.puuid
                detalheComNomes(it, id)
            }
            val p = parsePartida(json, dono, semFalha(emptyMap()) { catalogo.mapas() }, semFalha(emptyMap()) { catalogo.agentes() })
            if (rr == null) p else comRr(p, id, mapOf(id.lowercase() to rr))
        }
    }

    /** Quando elo e RR já chegaram (ou o RR não vai chegar), entrega ao widget. */
    private suspend fun publicarWidget() {
        val elo = eloLido ?: return
        val chamar = aoLerElo ?: return
        if (!rrLido) return
        try {
            chamar(elo, _estado.value.tiers, ultimoRr)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // Widget é extra.
        }
    }

    private suspend fun carregarCarteira() {
        if (carteiraDaLoja() != null) {
            _estado.update { it.copy(carteira = carteiraDaLoja()) }
            return
        }
        val c = semFalha(null) { parseCarteira(comSessao { riot.carteira(it) }) }
        _estado.update { if (c == null) it.copy(carteiraFalhou = true) else it.copy(carteira = c) }
    }

    /** Roda [bloco] com a sessão; se ela venceu (400/401) ou não existe, reabre uma vez e tenta de novo. */
    private suspend fun <T> comSessao(bloco: suspend (SessaoRiot) -> T): T {
        val s = sessao ?: sessaoAtual()
        if (s != null) {
            try {
                return bloco(s)
            } catch (e: RiotHttp) {
                if (e.codigo != 400 && e.codigo != 401) throw e
                return bloco(sessaoNova(s, e))
            }
        }
        return bloco(sessaoNova(null, null))
    }

    private suspend fun sessaoNova(velha: SessaoRiot?, erro: Exception?): SessaoRiot = trava.withLock {
        sessao?.let { if (it !== velha) return@withLock it }
        falhaLogin?.let { throw it }
        if (reabriu && erro != null) throw erro
        reabriu = true
        try {
            val ssid = lerSsid() ?: throw CookieExpirado()
            val nova = riot.abrirSessao(ssid)
            if (nova.ssid != ssid) guardarSsid(nova.ssid)
            sessao = nova
            nova
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            falhaLogin = e
            throw e
        }
    }

    /** Detalhe da partida com os nicks que faltam buscados no name-service (falha = fica sem). */
    private suspend fun detalheComNomes(s: SessaoRiot, id: String): JsonObject {
        val json = riot.get(s, "match-details/v1/matches/$id")
        return comNomes(json, semFalha(emptyMap()) { riot.nomes(s, semNome(json)) })
    }

    private suspend fun <T> semFalha(padrao: T, bloco: suspend () -> T): T = try {
        bloco()
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        padrao
    }
}
