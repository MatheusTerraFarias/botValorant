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
    data class Prontas(
        val ids: List<String>,
        val detalhes: Map<String, Partida?>,
        /** Ids das últimas partidas de cada modo (fila da Riot), buscados quando o filtro de modo é usado. */
        val idsPorModo: Map<String, List<String>> = emptyMap(),
    ) : EstadoPartidas
    data object LoginExpirou : EstadoPartidas
    data object Erro : EstadoPartidas
}

sealed interface EstadoMaestria {
    data object Carregando : EstadoMaestria
    data class Pronta(val lista: List<Maestria>) : EstadoMaestria
    data object LoginExpirou : EstadoMaestria
    data object Erro : EstadoMaestria
}

/** Partidas do ato lidas direto da Riot (só as que o servidor/Perfil não tinham); [total] 0 = nada a baixar. */
data class EstadoAto(
    val partidas: List<PartidaStat> = emptyList(),
    val carregando: Boolean = false,
    val feito: Int = 0,
    val total: Int = 0,
    val aviso: String? = null,
)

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

    /** Histórico completo de um ato (Temporada): fica em memória até o recarregar/parar. */
    private val _ato = MutableStateFlow(EstadoAto())
    val ato: StateFlow<EstadoAto> = _ato.asStateFlow()
    private val buscadas = LinkedHashMap<String, PartidaStat>()
    private val atosCompletos = mutableSetOf<String>()
    private var trabalhoAto: Job? = null
    private var atoEmCarga: String? = null

    private val trava = Mutex()
    private var sessao: SessaoRiot? = null
    private var reabriu = false
    private var falhaLogin: Exception? = null

    private var eloLido: Elo? = null
    private var rrLido = false
    private var ultimoRr: Int? = null

    /** RR das últimas competitivas (id → RR), para as partidas lidas depois pelo filtro de modo. */
    private var rrConhecido: Map<String, Int> = emptyMap()
    private var trabalhoModo: Job? = null

    fun carregar(sessao: Int) {
        if (sessao == sessaoCarregada) return
        sessaoCarregada = sessao
        recarregar()
    }

    fun recarregar() {
        trabalhos.forEach { it.cancel() }
        trabalhoModo?.cancel()
        trabalhoModo = null
        rrConhecido = emptyMap()
        esquecerMaestria()
        esquecerAto()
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
        trabalhoModo?.cancel()
        trabalhoModo = null
        esquecerMaestria()
        esquecerAto()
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
                val bloomline = semFalha(emptyMap()) { parseBloomline(comSessao { riot.get(it, "bloomline/v0/players/${it.puuid}") }) }
                val posse = TIPOS_POSSE.flatMap { t -> semFalha(emptySet()) { parsePosse(comSessao { riot.get(it, "store/v1/entitlements/${it.puuid}/$t") }) } }.toSet()
                EstadoMaestria.Pronta(comBloomline(comPosse(montarMaestria(contratos, progresso), posse), bloomline))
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

    private fun esquecerAto() {
        trabalhoAto?.cancel()
        trabalhoAto = null
        atoEmCarga = null
        buscadas.clear()
        atosCompletos.clear()
        _ato.value = EstadoAto()
    }

    /**
     * Baixa da Riot as partidas do ato [uuid] (null = o ato atual) que não estão em [conhecidos]
     * (ids minúsculos do servidor/Perfil): pagina o histórico até passar do começo do ato e lê os
     * detalhes um a um, com o RR das competitivas. Ato já completo ou em andamento não refaz.
     * Falhas mantêm o que já veio e deixam um [EstadoAto.aviso]; 429 para na hora.
     */
    fun carregarAto(uuid: String?, conhecidos: Set<String>) {
        if (uuid != null && (uuid == atoEmCarga || uuid in atosCompletos)) return
        if (uuid == null && trabalhoAto?.isActive == true) return
        trabalhoAto?.cancel()
        trabalhoAto = viewModelScope.launch {
            val alvo = uuid ?: semFalha(null) { catalogo.temporadaAtual() }?.lowercase() ?: return@launch
            if (alvo in atosCompletos) return@launch
            atoEmCarga = alvo
            _ato.update { it.copy(carregando = true, feito = 0, total = 0, aviso = null) }
            var aviso: String? = null
            try {
                val limites = semFalha(null) { catalogo.atos()[alvo] }
                aviso = baixarAto(limites?.inicio, limites?.fim, conhecidos)
            } catch (e: CancellationException) {
                throw e
            } catch (e: RiotHttp) {
                aviso = if (e.codigo == 429) "A Riot limitou, tente mais tarde." else "Não deu para carregar todas as partidas do ato."
            } catch (_: CookieExpirado) {
                aviso = "O login expirou; entre de novo para ver todas as partidas."
            } catch (_: Exception) {
                aviso = "Não deu para carregar todas as partidas do ato."
            } finally {
                if (atoEmCarga == alvo) atoEmCarga = null
            }
            if (aviso == null) atosCompletos += alvo
            _ato.update { it.copy(carregando = false, aviso = aviso) }
        }
    }

    /** Devolve o aviso (falhas isoladas) ou null; erros de página/429 sobem como exceção. */
    private suspend fun baixarAto(inicioAto: Long?, fimAto: Long?, conhecidos: Set<String>): String? {
        var dono = ""
        val entradas = mutableListOf<EntradaHistorico>()
        var i = 0
        while (i < LIMITE_PARTIDAS_ATO) {
            // A Riot responde 400 ao pedir além do histórico que guarda: fim da busca, fica o que veio.
            val pagina = try {
                parseHistoricoComInicio(comSessao {
                    dono = it.puuid
                    riot.get(it, "match-history/v1/history/${it.puuid}?startIndex=$i&endIndex=${i + PAGINA_RIOT}")
                })
            } catch (e: RiotHttp) {
                if (e.codigo == 400 && i > 0) break else throw e
            }
            entradas += pagina.filter { noAto(it.inicio, inicioAto, fimAto) }
            if (paginaTerminou(pagina.map { it.inicio }, inicioAto)) break
            i += PAGINA_RIOT
        }
        val faltam = entradas.map { it.id }.distinct().filter { it !in conhecidos && it !in buscadas }
        _ato.update { it.copy(feito = 0, total = faltam.size) }
        if (faltam.isEmpty()) return null

        val rr = HashMap<String, Int>()
        var r = 0
        while (r < LIMITE_PARTIDAS_ATO) {
            val json = try {
                comSessao {
                    riot.get(it, "mmr/v1/players/${it.puuid}/competitiveupdates?startIndex=$r&endIndex=${r + PAGINA_RIOT}&queue=competitive")
                }
            } catch (e: RiotHttp) {
                if (e.codigo == 400 && r > 0) break else throw e
            }
            rr += parseRr(json)
            if (paginaTerminou(parseRrComInicio(json).map { it.second }, inicioAto)) break
            r += PAGINA_RIOT
        }
        val mapas = semFalha(emptyMap()) { catalogo.mapas() }
        val agentes = semFalha(emptyMap()) { catalogo.agentes() }
        var falhas = 0
        for ((n, id) in faltam.withIndex()) {
            try {
                val p = parsePartida(comSessao { riot.get(it, "match-details/v1/matches/$id") }, dono, mapas, agentes)
                buscadas[id] = doApp(comRr(p.copy(id = id), id, rr))
            } catch (e: RiotHttp) {
                if (e.codigo == 429) throw e
                falhas++
            } catch (e: CancellationException) {
                throw e
            } catch (e: CookieExpirado) {
                throw e
            } catch (_: Exception) {
                falhas++
            }
            _ato.update { it.copy(partidas = buscadas.values.toList(), feito = n + 1) }
        }
        return if (falhas > 0) "$falhas partida(s) não carregaram." else null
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
        rrConhecido = rr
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
     * Filtro de modo na aba Partidas: busca na Riot as últimas [PAGINA_RIOT] partidas daquela fila
     * (`queue=`) e lê os detalhes das que ainda não vieram, uma a uma. Já buscado não refaz; trocar de
     * modo cancela a leitura em andamento (o que chegou fica). Falha na lista deixa o filtro como estava.
     */
    fun carregarModo(modo: String) {
        val inicial = _estado.value.partidas as? EstadoPartidas.Prontas ?: return
        trabalhoModo?.cancel()
        trabalhoModo = viewModelScope.launch {
            var dono = ""
            val ids = inicial.idsPorModo[modo] ?: try {
                val json = comSessao {
                    dono = it.puuid
                    riot.get(it, "match-history/v1/history/${it.puuid}?startIndex=0&endIndex=$PAGINA_RIOT&queue=${if (modo == MODO_PERSONALIZADAS) "custom" else modo}")
                }
                parseHistorico(json)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                return@launch
            }
            _estado.update { e ->
                val p = e.partidas as? EstadoPartidas.Prontas ?: return@update e
                e.copy(partidas = p.copy(idsPorModo = p.idsPorModo + (modo to ids)))
            }
            val mapas = semFalha(emptyMap()) { catalogo.mapas() }
            val agentes = semFalha(emptyMap()) { catalogo.agentes() }
            for (id in ids) {
                val atual = _estado.value.partidas as? EstadoPartidas.Prontas ?: return@launch
                if (id in atual.detalhes) continue
                val partida = semFalha(null) {
                    comRr(
                        parsePartida(comSessao { if (dono.isEmpty()) dono = it.puuid; detalheComNomes(it, id) }, dono, mapas, agentes),
                        id,
                        rrConhecido,
                    )
                }
                _estado.update { e ->
                    val p = e.partidas as? EstadoPartidas.Prontas ?: return@update e
                    e.copy(partidas = p.copy(detalhes = p.detalhes + (id to partida)))
                }
            }
        }
    }

    /**
     * Placar de uma partida qualquer (aberta das estatísticas): usa a já carregada no Perfil,
     * senão baixa o detalhe; [rr] vem da linha das estatísticas. null se falhar.
     */
    suspend fun partida(id: String, rr: Int?, puuidDe: String? = null): Partida? {
        // Partida de um amigo: o placar é do ponto de vista dele, então nada de cache do Perfil.
        if (puuidDe == null) {
            (_estado.value.partidas as? EstadoPartidas.Prontas)?.detalhes?.entries
                ?.firstOrNull { it.key.equals(id, ignoreCase = true) }?.value?.let { return it }
        }
        return semFalha(null) {
            var dono = ""
            val json = comSessao {
                dono = it.puuid
                detalheComNomes(it, id)
            }
            val p = parsePartida(json, puuidDe ?: dono, semFalha(emptyMap()) { catalogo.mapas() }, semFalha(emptyMap()) { catalogo.agentes() })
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
