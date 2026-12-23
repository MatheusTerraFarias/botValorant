package br.lojavava.galera

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import br.lojavava.painel.ContaNaoEncontrada
import br.lojavava.painel.MuitosPedidos
import br.lojavava.painel.Recusado
import br.lojavava.painel.SemPermissao
import java.time.Instant
import java.time.LocalDate
import java.time.OffsetDateTime
import java.time.ZoneId
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
import kotlinx.serialization.json.longOrNull

const val MAX_MENSAGEM = 300
private const val PAGINA = 50

/** Uma mensagem do chat; [tipo] "sistema" tem [texto] "entrou" ou "saiu"; os cartões vêm em [cartao]. */
data class Mensagem(
    val id: Long,
    val conta: String,
    val nome: String,
    val voce: Boolean,
    val tipo: String,
    val texto: String?,
    val cartao: JsonObject?,
    /** Hora do servidor, em ms. */
    val em: Long,
    /** Marca você com "@"; só vem preenchido nos avisos. */
    val cita: Boolean = false,
    /** O agente que a pessoa mais joga no ato, para a foto; só vem nos avisos. */
    val agente: String? = null,
    /** A mensagem que esta responde. */
    val resposta: Resposta? = null,
) {
    fun comoResposta() = Resposta(id, nome, voce, tipo, texto)
}

/** A mensagem respondida; [tipo] null = apagada. */
data class Resposta(val id: Long, val nome: String?, val voce: Boolean, val tipo: String?, val texto: String?)

/** O que aparece da mensagem respondida. */
fun trecho(r: Resposta): String = when (r.tipo) {
    null -> "Mensagem apagada"
    "texto" -> r.texto.orEmpty()
    "partida" -> "Partida"
    "numeros" -> "Números da semana"
    "maestria" -> "Maestria"
    "loja" -> "Skin da loja"
    else -> "Mensagem"
}

/** As não lidas de uma galera ([galera] null = a principal, sem [nome]), para a notificação. */
data class AvisoChat(val galera: String?, val nome: String?, val mensagens: List<Mensagem>)

/** O que a notificação mostra no lugar de um cartão. */
fun textoDoAviso(m: Mensagem): String = when (m.tipo) {
    "texto" -> m.texto.orEmpty()
    "partida" -> "Mandou uma partida"
    "numeros" -> "Mandou os números da semana"
    "maestria" -> "Mandou uma maestria"
    "loja" -> "Mandou uma skin da loja"
    else -> "Mandou uma mensagem"
}

data class PaginaChat(val mensagens: List<Mensagem>, val apagadas: Set<Long>, val modera: Boolean)

/** Não lidas e silêncio de uma galera ([galera] null = a principal). */
data class ResumoChat(val galera: String?, val naoLidas: Int, val silenciada: Boolean)

interface FonteChat {
    /** Lança [SemPermissao] se a conta não está (mais) na galera. */
    suspend fun lerChat(chave: String, galera: String?, depois: Long? = null, antes: Long? = null): PaginaChat

    /** [envio]: sorteado aqui; mandar de novo com o mesmo não repete a mensagem. Devolve o id dela. */
    suspend fun enviarNoChat(chave: String, galera: String?, envio: String, campos: Map<String, Any>): Long

    suspend fun apagarDoChat(chave: String, galera: String?, id: Long): Boolean
}

/** Mensagem que não dá para ler (formato novo) é pulada, sem derrubar a conversa. */
fun parsePaginaChat(o: JsonObject): PaginaChat = PaginaChat(
    mensagens = o.mensagens(),
    apagadas = (o["apagadas"] as? JsonArray).orEmpty().mapNotNull { (it as? JsonPrimitive)?.longOrNull }.toSet(),
    modera = (o["modera"] as? JsonPrimitive)?.booleanOrNull == true,
)

/** Galera sem nenhuma mensagem que dê para ler fica de fora. */
fun parseAvisosChat(o: JsonObject): List<AvisoChat> = (o["galeras"] as? JsonArray).orEmpty().mapNotNull { g ->
    val galera = g as? JsonObject ?: return@mapNotNull null
    AvisoChat(galera.textoDe("galera"), galera.textoDe("nome"), galera.mensagens()).takeIf { it.mensagens.isNotEmpty() }
}

private fun JsonObject.mensagens() = (this["mensagens"] as? JsonArray).orEmpty().mapNotNull { runCatching { it.jsonObject.mensagem() }.getOrNull() }

private fun JsonObject.mensagem() = Mensagem(
    id = getValue("id").jsonPrimitive.long,
    conta = getValue("conta").jsonPrimitive.content,
    nome = getValue("nome").jsonPrimitive.content,
    voce = getValue("voce").jsonPrimitive.boolean,
    tipo = getValue("tipo").jsonPrimitive.content,
    texto = (this["texto"] as? JsonPrimitive)?.contentOrNull,
    cartao = this["cartao"] as? JsonObject,
    em = OffsetDateTime.parse(getValue("em").jsonPrimitive.content).toInstant().toEpochMilli(),
    cita = simDe("cita") == true,
    agente = textoDe("agente"),
    resposta = (this["resposta"] as? JsonObject)?.let { r ->
        r.primitivo("id")?.longOrNull?.let { Resposta(it, r.textoDe("nome"), r.simDe("voce") == true, r.textoDe("tipo"), r.textoDe("texto")) }
    },
)

/** Corta no limite do servidor, que conta letras (um emoji é uma), sem partir um emoji ao meio. */
fun limitarMensagem(t: String): String =
    if (t.codePointCount(0, t.length) <= MAX_MENSAGEM) t else t.substring(0, t.offsetByCodePoints(0, MAX_MENSAGEM))

/** O que a pessoa mandou e ainda não voltou do servidor. [erro] null = a caminho. */
data class Envio(val chave: String, val galera: String?, val campos: Map<String, Any>, val erro: String? = null, val id: Long? = null, val resposta: Resposta? = null) {
    val texto: String? get() = campos["texto"] as? String
}

data class EstadoChat(
    val galera: String? = null,
    val carregado: Boolean = false,
    val mensagens: List<Mensagem> = emptyList(),
    val envios: List<Envio> = emptyList(),
    val temMais: Boolean = false,
    val modera: Boolean = false,
    val semConexao: Boolean = false,
    /** Saiu ou foi removida com o chat aberto. */
    val fora: Boolean = false,
)

fun motivoDaFalha(e: Exception): String = when (e) {
    is Recusado -> e.message ?: "Não enviada."
    is MuitosPedidos -> "Muitas mensagens seguidas. Espere meio minuto."
    is SemPermissao -> "Você não está mais nesta galera."
    else -> "Não enviada. Confira a internet."
}

/** A conversa da galera aberta. Só pergunta ao servidor enquanto [acompanhar] roda, isto é, com o chat na tela. */
class ChatViewModel(
    private val fonte: FonteChat,
    private val lerChave: () -> String?,
    private val aoContaRemovida: () -> Unit,
    private val agora: () -> Long = System::currentTimeMillis,
) : ViewModel() {
    private val _estado = MutableStateFlow(EstadoChat())
    val estado: StateFlow<EstadoChat> = _estado.asStateFlow()

    /** O que está escrito e ainda não foi enviado; sobrevive a abrir o perfil de alguém. */
    var rascunho by mutableStateOf("")

    /** A próxima mensagem responde esta. */
    var respondendo by mutableStateOf<Mensagem?>(null)

    private var guardados = emptyList<Envio>() // os envios das outras galeras
    private val leitura = Mutex()
    private val envio = Mutex() // um de cada vez, para saírem na ordem em que foram escritos
    private var movimentoEm = 0L

    fun parar() {
        guardados = emptyList()
        rascunho = ""
        respondendo = null
        _estado.value = EstadoChat()
    }

    /** Lê as últimas e segue perguntando até ser cancelada (chat fora da tela) ou a pessoa não estar mais na galera. */
    suspend fun acompanhar(galera: String?) {
        abrir(galera)
        movimentoEm = agora()
        buscar(tudo = true)
        while (!_estado.value.fora) {
            delay(if (agora() - movimentoEm >= 120_000) 15_000 else 4_000)
            buscar()
        }
    }

    private fun abrir(galera: String?) {
        val e = _estado.value
        if (e.galera == galera) {
            _estado.value = e.copy(fora = false)
            return
        }
        guardados = guardados + e.envios
        rascunho = ""
        respondendo = null
        _estado.value = EstadoChat(galera, envios = guardados.filter { it.galera == galera })
        guardados = guardados.filter { it.galera != galera }
    }

    private suspend fun buscar(tudo: Boolean = false) = leitura.withLock {
        val e = _estado.value
        val chave = lerChave() ?: return@withLock
        try {
            val ultima = e.mensagens.lastOrNull()?.id
            val entregues = e.envios.filter { it.id != null }.map { it.chave }
            val p = fonte.lerChat(chave, e.galera, depois = ultima.takeUnless { tudo })
            if (p.mensagens.any { it.id > (ultima ?: 0) }) movimentoEm = agora()
            mudar(e.galera) { atual ->
                val base = if (tudo) emptyList() else atual.mensagens
                val lista = (base + p.mensagens).distinctBy { it.id }.filter { it.id !in p.apagadas }.sortedBy { it.id }
                    .map { m -> if (m.resposta != null && m.resposta.id in p.apagadas) m.copy(resposta = Resposta(m.resposta.id, null, false, null, null)) else m }
                atual.copy(
                    carregado = true,
                    mensagens = lista,
                    // Já estava no servidor antes desta leitura: a de verdade está na lista (ou alguém já apagou).
                    envios = atual.envios.filter { it.chave !in entregues },
                    temMais = if (tudo || ultima == null) p.mensagens.size == PAGINA else atual.temMais,
                    modera = p.modera,
                    semConexao = false,
                )
            }
        } catch (ex: CancellationException) {
            throw ex
        } catch (_: SemPermissao) {
            mudar(e.galera) { EstadoChat(it.galera, fora = true) }
        } catch (_: ContaNaoEncontrada) {
            aoContaRemovida()
        } catch (_: Exception) {
            mudar(e.galera) { it.copy(semConexao = true) }
        }
    }

    suspend fun carregarAntigas() {
        val e = _estado.value
        val chave = lerChave() ?: return
        val primeira = e.mensagens.firstOrNull()?.id ?: return
        if (!e.temMais) return
        try {
            val p = fonte.lerChat(chave, e.galera, antes = primeira)
            mudar(e.galera) { atual ->
                atual.copy(mensagens = (p.mensagens + atual.mensagens).distinctBy { it.id }.sortedBy { it.id }, temMais = p.mensagens.size == PAGINA)
            }
        } catch (ex: CancellationException) {
            throw ex
        } catch (_: Exception) {
            mudar(e.galera) { it.copy(semConexao = true) } // a próxima busca que der certo tira o aviso; rolar de novo tenta outra vez
        }
    }

    fun enviar(texto: String) = enviar(mapOf("texto" to texto.trim()))

    fun enviar(campos: Map<String, Any>) {
        val resposta = respondendo?.comoResposta()
        respondendo = null
        val novo = Envio(UUID.randomUUID().toString(), _estado.value.galera, if (resposta == null) campos else campos + ("responde" to resposta.id), resposta = resposta)
        _estado.update { it.copy(envios = it.envios + novo) }
        mandar(novo)
    }

    /** De outra tela: manda um cartão para a [galera]; devolve o texto do erro, ou null se deu certo. */
    suspend fun compartilhar(galera: String?, campos: Map<String, Any>): String? {
        val chave = lerChave() ?: return "Entre na sua conta primeiro."
        return try {
            fonte.enviarNoChat(chave, galera, UUID.randomUUID().toString(), campos)
            null
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            motivoDaFalha(e)
        }
    }

    fun tentar(chave: String) {
        val e = _estado.value.envios.firstOrNull { it.chave == chave } ?: return
        trocar(chave) { it.copy(erro = null) }
        mandar(e)
    }

    fun descartar(chave: String) = _estado.update { e -> e.copy(envios = e.envios.filter { it.chave != chave }) }

    private fun mandar(e: Envio) {
        val chave = lerChave() ?: return
        movimentoEm = agora()
        viewModelScope.launch {
            envio.withLock {
                try {
                    val id = fonte.enviarNoChat(chave, e.galera, e.chave, e.campos)
                    trocar(e.chave) { it.copy(id = id) }
                    if (_estado.value.galera == e.galera) buscar()
                } catch (ex: CancellationException) {
                    throw ex
                } catch (ex: Exception) {
                    trocar(e.chave) { it.copy(erro = motivoDaFalha(ex)) }
                }
            }
        }
    }

    /** Apaga no servidor e tira da tela; devolve o texto do erro, ou null se deu certo. */
    suspend fun apagar(id: Long): String? {
        val e = _estado.value
        val chave = lerChave() ?: return "Entre na sua conta primeiro."
        return try {
            if (!fonte.apagarDoChat(chave, e.galera, id)) return "Essa mensagem não pode mais ser apagada."
            mudar(e.galera) { atual -> atual.copy(mensagens = atual.mensagens.filter { it.id != id }) }
            null
        } catch (ex: CancellationException) {
            throw ex
        } catch (_: Exception) {
            "Não deu para apagar agora. Tente de novo."
        }
    }

    /** Muda o estado só se a galera aberta ainda é a mesma de quando o pedido saiu. */
    private fun mudar(galera: String?, bloco: (EstadoChat) -> EstadoChat) = _estado.update { if (it.galera == galera) bloco(it) else it }

    private fun trocar(chave: String, bloco: (Envio) -> Envio) {
        val muda = { l: List<Envio> -> l.map { if (it.chave == chave) bloco(it) else it } }
        guardados = muda(guardados)
        _estado.update { it.copy(envios = muda(it.envios)) }
    }
}

private fun JsonObject.primitivo(chave: String) = this[chave] as? JsonPrimitive
fun JsonObject.textoDe(chave: String): String? = primitivo(chave)?.takeIf { it.isString }?.content
fun JsonObject.inteiroDe(chave: String): Int? = primitivo(chave)?.intOrNull
fun JsonObject.decimalDe(chave: String): Double? = primitivo(chave)?.doubleOrNull
fun JsonObject.simDe(chave: String): Boolean? = primitivo(chave)?.booleanOrNull

private fun dia(em: Long, zona: ZoneId): LocalDate = Instant.ofEpochMilli(em).atZone(zona).toLocalDate()

fun mesmoDia(a: Long, b: Long, zona: ZoneId = ZoneId.systemDefault()): Boolean = dia(a, zona) == dia(b, zona)

/** "Hoje", "Ontem" ou "21/12". */
fun rotuloDoDia(em: Long, agora: Long, zona: ZoneId = ZoneId.systemDefault()): String = when (dia(em, zona)) {
    dia(agora, zona) -> "Hoje"
    dia(agora, zona).minusDays(1) -> "Ontem"
    else -> dia(em, zona).let { "%02d/%02d".format(it.dayOfMonth, it.monthValue) }
}

fun horaDaMensagem(em: Long, zona: ZoneId = ZoneId.systemDefault()): String =
    Instant.ofEpochMilli(em).atZone(zona).let { "%02d:%02d".format(it.hour, it.minute) }

/** Mostra o nome e a foto: outra pessoa, outro dia ou mais de 5 minutos desde a anterior. */
fun abreBloco(anterior: Mensagem?, m: Mensagem, zona: ZoneId = ZoneId.systemDefault()): Boolean =
    anterior == null || anterior.tipo == "sistema" || anterior.conta != m.conta || m.em - anterior.em > 5 * 60_000 || !mesmoDia(anterior.em, m.em, zona)
