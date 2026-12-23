package br.lojavava.painel

import br.lojavava.BuildConfig
import br.lojavava.dados.FonteEstado
import br.lojavava.dados.FonteGrupo
import br.lojavava.dados.FonteHistorico
import br.lojavava.galera.ConviteGalera
import br.lojavava.galera.Galera
import br.lojavava.galera.ResumoChat
import br.lojavava.galera.PaginaChat
import br.lojavava.galera.FonteChat
import br.lojavava.galera.parsePaginaChat
import br.lojavava.galera.AvisoChat
import br.lojavava.galera.parseAvisosChat
import br.lojavava.galera.Membro
import br.lojavava.galera.PartidaMembro
import br.lojavava.galera.parseGrupo
import br.lojavava.galera.parsePartidasMembro
import br.lojavava.historico.DiaHistorico
import br.lojavava.historico.parseHistorico
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException

data class Conectado(val nome: String, val chave: String)

data class Estado(
    val nome: String, val status: String, val ativo: Boolean, val podeNotificar: Boolean = false,
    /** Pediu para entrar na Galera e ainda não teve resposta. */
    val pediu: Boolean = false,
    /** Quem pediu para entrar; o servidor só manda para quem administra. */
    val esperando: List<ContaNova> = emptyList(),
    /** As galeras próprias em que a pessoa está (a principal é [ativo]). */
    val galeras: List<Galera> = emptyList(),
    /** Não lidas do chat de cada galera, a principal também. */
    val chats: List<ResumoChat> = emptyList(),
)

data class ContaNova(val id: String, val nome: String)

/** O painel não aceitou o login na Riot (403 em `entrar`). */
class LoginInvalido : Exception("Login inválido")

/** Reconexão com uma conta Riot diferente da conta da chave (403 em `atualizar`); [nome] = conta certa. */
class OutraContaRiot(val nome: String) : Exception("Outra conta Riot")

private val ROTAS_COM_PERMISSAO = setOf("avisar-atualizacao", "decidir-conta", "login-site", "galera", "chat")

/** A conta não administra o grupo ou, em `login-site`, não está em galera nenhuma (403 em [ROTAS_COM_PERMISSAO]). */
class SemPermissao : Exception("Sem permissão")

/** O servidor não aceitou por uma regra (409, ex.: galera cheia); a mensagem já vem pronta para mostrar. */
class Recusado(message: String) : Exception(message)

/** Tentativas demais em pouco tempo (429). */
class MuitosPedidos : Exception("Aguarde um minuto")

/** O código do site venceu ou já foi usado (410 em `login-site`). */
class CodigoVencido : Exception("Código vencido")

/** O painel não conhece mais esta chave do app (404 com `{"erro":"conta não encontrada"}`). */
class ContaNaoEncontrada : Exception("Conta não encontrada")

/**
 * Rotas `/api/app/...` do painel. As mensagens de erro nunca incluem
 * ssid ou chave — só a rota e o status HTTP.
 */
class PainelCliente(
    private val http: OkHttpClient,
    private val base: String = BuildConfig.PAINEL_URL,
) : FonteEstado, FonteHistorico, FonteGrupo, FonteChat {
    /**
     * Login livre: o painel valida o ssid na Riot e acha (ou cria) a conta pelo puuid.
     * Devolve (nome, chave). Lança [LoginInvalido] no 403; outras falhas viram IOException.
     */
    suspend fun entrar(ssid: String): Conectado {
        val r = postar("entrar", "ssid" to ssid)
        return Conectado(r.texto("nome"), r.texto("chave"))
    }

    /**
     * Manda o ssid novo; devolve o nome. Lança [ContaNaoEncontrada] no 404,
     * [OutraContaRiot] se o ssid é de outra conta Riot e [LoginInvalido] se a Riot recusou.
     */
    suspend fun atualizar(chave: String, ssid: String): String =
        postar("atualizar", "chave" to chave, "ssid" to ssid).texto("nome")

    /**
     * Estado da conta; null em qualquer falha (rede, 5xx, resposta malformada).
     * Só o 404 é diferente: lança [ContaNaoEncontrada].
     */
    override suspend fun estado(chave: String): Estado? = try {
        val r = postar("estado", "chave" to chave)
        Estado(
            r.texto("nome"), r.texto("status"), r.getValue("ativo").jsonPrimitive.boolean,
            podeNotificar = (r["podeNotificar"] as? JsonPrimitive)?.booleanOrNull == true,
            pediu = (r["pediu"] as? JsonPrimitive)?.booleanOrNull == true,
            esperando = (r["esperando"] as? JsonArray).orEmpty().map { it.jsonObject.run { ContaNova(texto("id"), texto("nome")) } },
            galeras = (r["galeras"] as? JsonArray).orEmpty().map { it.jsonObject.galera() },
            chats = (r["chats"] as? JsonArray).orEmpty().map {
                it.jsonObject.run { ResumoChat((this["galera"] as? JsonPrimitive)?.contentOrNull, getValue("naoLidas").jsonPrimitive.int, getValue("silenciada").jsonPrimitive.boolean) }
            },
        )
    } catch (e: CancellationException) {
        throw e
    } catch (e: ContaNaoEncontrada) {
        throw e
    } catch (_: Exception) {
        null
    }

    /** Registra o token de notificação deste celular; qualquer falha vira exceção (quem chama ignora). */
    suspend fun registrarDispositivo(chave: String, token: String) {
        postar("dispositivo", "chave" to chave, "token" to token)
    }

    /**
     * O botão "Avisar atualização": pede ao servidor que empurre o aviso para todos. Lança [SemPermissao] (403),
     * [MuitosPedidos] (429) e [ContaNaoEncontrada] (404); outras falhas viram IOException.
     */
    suspend fun avisarAtualizacao(chave: String) {
        postar("avisar-atualizacao", "chave" to chave)
    }

    /** Pede para entrar na Galera. Lança [MuitosPedidos] (429); outras falhas viram exceção. */
    suspend fun pedirParaEntrar(chave: String) {
        postar("pedir-galera", "chave" to chave)
    }

    /** Aprova ou recusa quem pediu; false se alguém já decidiu. Lança [SemPermissao] (403); outras falhas viram exceção. */
    suspend fun decidirConta(chave: String, conta: String, aprovar: Boolean): Boolean =
        postar("decidir-conta", "chave" to chave, "conta" to conta, "decisao" to if (aprovar) "aprovar" else "recusar")
            .getValue("ok").jsonPrimitive.boolean

    /** Cria uma galera. Como todas as ações de galera, lança [Recusado] (409), [SemPermissao] (403) e [MuitosPedidos] (429). */
    suspend fun criarGalera(chave: String, nome: String): Galera =
        postar("galera", "chave" to chave, "acao" to "criar", "nome" to nome).galera()

    suspend fun verConvite(chave: String, codigo: String): ConviteGalera =
        postar("galera", "chave" to chave, "acao" to "ver", "codigo" to codigo).run {
            ConviteGalera(codigo, texto("nome"), texto("dono"), getValue("pessoas").jsonPrimitive.int, getValue("jaEsta").jsonPrimitive.boolean)
        }

    /** Aceita o convite; devolve o id da galera. */
    suspend fun entrarGalera(chave: String, codigo: String): String =
        postar("galera", "chave" to chave, "acao" to "entrar", "codigo" to codigo).texto("id")

    /** [acao]: "sair", "apagar" ou "trocar" (o código). */
    suspend fun mudarGalera(chave: String, acao: String, galera: String) {
        postar("galera", "chave" to chave, "acao" to acao, "galera" to galera)
    }

    suspend fun removerDaGalera(chave: String, galera: String, conta: String) {
        postar("galera", "chave" to chave, "acao" to "remover", "galera" to galera, "conta" to conta)
    }

    suspend fun passarGalera(chave: String, galera: String, conta: String) {
        postar("galera", "chave" to chave, "acao" to "passar", "galera" to galera, "conta" to conta)
    }

    /**
     * Libera o site, que mostra o [codigo], nesta conta. Lança [CodigoVencido] (410), [SemPermissao] (403), [MuitosPedidos] (429) e
     * [ContaNaoEncontrada] (404);     * outras falhas viram IOException.
     */
    suspend fun loginSite(chave: String, codigo: String) {
        postar("login-site", "chave" to chave, "codigo" to codigo)
    }

    /** Lojas guardadas pelo bot; null em qualquer falha, 404 lança [ContaNaoEncontrada]. */
    override suspend fun historico(chave: String): List<DiaHistorico>? = try {
        parseHistorico(postar("historico", "chave" to chave))
    } catch (e: CancellationException) {
        throw e
    } catch (e: ContaNaoEncontrada) {
        throw e
    } catch (_: Exception) {
        null
    }

    /** Ranking da galera; null em qualquer falha, 404 lança [ContaNaoEncontrada]. */
    override suspend fun grupo(chave: String, galera: String?): List<Membro>? = try {
        parseGrupo(postar("grupo", *daGalera(galera), "chave" to chave))
    } catch (e: CancellationException) {
        throw e
    } catch (e: ContaNaoEncontrada) {
        throw e
    } catch (_: Exception) {
        null
    }

    /**
     * Últimas partidas de um membro; null em qualquer falha. Aqui o 404 também vira null:
     * o painel usa o mesmo 404 para "membro não está mais ativo", e isso não pode deslogar ninguém.
     */
    override suspend fun partidasMembro(chave: String, conta: String, dias: Int, galera: String?): List<PartidaMembro>? = try {
        parsePartidasMembro(postar("partidas-membro", *daGalera(galera), "chave" to chave, "conta" to conta, "dias" to dias))
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        null
    }

    /** No chat, [SemPermissao] = não está nessa galera; enviar também lança [Recusado] e [MuitosPedidos]. */
    override suspend fun lerChat(chave: String, galera: String?, depois: Long?, antes: Long?): PaginaChat {
        val desde = listOfNotNull(depois?.let { "depois" to it }, antes?.let { "antes" to it }).toTypedArray()
        return parsePaginaChat(postar("chat", *daGalera(galera), *desde, "chave" to chave, "acao" to "ler"))
    }

    /** As não lidas de todas as galeras, para a notificação; não marca como lidas. */
    suspend fun avisosDoChat(chave: String): List<AvisoChat> = parseAvisosChat(postar("chat", "chave" to chave, "acao" to "avisos"))

    override suspend fun enviarNoChat(chave: String, galera: String?, envio: String, campos: Map<String, Any>): Long =
        postar("chat", *campos.toList().toTypedArray(), *daGalera(galera), "chave" to chave, "acao" to "enviar", "envio" to envio)
            .getValue("id").jsonPrimitive.long

    override suspend fun apagarDoChat(chave: String, galera: String?, id: Long): Boolean =
        postar("chat", *daGalera(galera), "chave" to chave, "acao" to "apagar", "id" to id).getValue("ok").jsonPrimitive.boolean

    suspend fun silenciarChat(chave: String, galera: String?, sim: Boolean) {
        postar("chat", *daGalera(galera), "chave" to chave, "acao" to if (sim) "silenciar" else "ouvir")
    }

    /** Sem o campo, o servidor responde pela principal. */
    private fun daGalera(id: String?): Array<Pair<String, Any>> = if (id == null) emptyArray() else arrayOf("galera" to id)

    /** Valores numéricos vão como número no JSON; o resto como texto. */
    private suspend fun postar(rota: String, vararg campos: Pair<String, Any>): JsonObject =
        withContext(Dispatchers.IO) {
            val corpo = JsonObject(campos.associate { (k, v) -> k to if (v is Number) JsonPrimitive(v) else JsonPrimitive(v.toString()) }).toString()
            val pedido = Request.Builder()
                .url("$base/api/app/$rota")
                .post(corpo.toRequestBody("application/json".toMediaType()))
                .build()
            http.newCall(pedido).execute().use { resp ->
                val texto = resp.body?.string()
                when {
                    resp.code == 403 && (rota == "entrar" || rota == "atualizar") -> throw erro403(texto)
                    resp.code == 403 && rota in ROTAS_COM_PERMISSAO -> throw SemPermissao()
                    resp.code == 409 && (rota == "galera" || rota == "chat") -> throw Recusado(textoDoErro(texto))
                    resp.code == 429 -> throw MuitosPedidos()
                    resp.code == 410 && rota == "login-site" -> throw CodigoVencido()
                    resp.code == 404 && ehContaNaoEncontrada(texto) -> throw ContaNaoEncontrada()
                    !resp.isSuccessful -> throw IOException("Painel respondeu HTTP ${resp.code} em $rota")
                }
                try {
                    Json.parseToJsonElement(texto ?: "").jsonObject
                } catch (e: IllegalArgumentException) {
                    throw IOException("Resposta inválida do painel em $rota")
                }
            }
        }

    /**
     * Só o 404 do próprio painel (`{"erro":"conta não encontrada"}`) quer dizer
     * conta removida. Um 404 genérico (rota ausente, HTML do Next/Vercel) vira
     * IOException — senão um deploy errado deslogaria todo mundo.
     */
    /** `{"erro":"outra conta Riot","nome":…}` → [OutraContaRiot]; qualquer outro 403 → [LoginInvalido]. */
    private fun erro403(corpo: String?): Exception = try {
        val o = Json.parseToJsonElement(corpo ?: "").jsonObject
        val erro = (o["erro"] as? JsonPrimitive)?.content
        val nome = (o["nome"] as? JsonPrimitive)?.takeIf { it.isString }?.content
        if (erro == "outra conta Riot" && nome != null) OutraContaRiot(nome) else LoginInvalido()
    } catch (_: Exception) {
        LoginInvalido()
    }

    private fun ehContaNaoEncontrada(corpo: String?): Boolean = try {
        val erro = Json.parseToJsonElement(corpo ?: "").jsonObject["erro"]
        (erro as? JsonPrimitive)?.takeIf { it.isString }?.content == "conta não encontrada"
    } catch (_: Exception) {
        false
    }

    private fun textoDoErro(corpo: String?): String = try {
        Json.parseToJsonElement(corpo ?: "").jsonObject.texto("erro")
    } catch (_: Exception) {
        "Não deu certo. Tente de novo."
    }

    private fun JsonObject.galera() =
        Galera(texto("id"), texto("nome"), getValue("minha").jsonPrimitive.boolean, (this["codigo"] as? JsonPrimitive)?.content)

    private fun JsonObject.texto(chave: String): String = getValue(chave).jsonPrimitive.content
}
