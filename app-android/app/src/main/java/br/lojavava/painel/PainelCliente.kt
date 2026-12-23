package br.lojavava.painel

import br.lojavava.BuildConfig
import br.lojavava.dados.FonteEstado
import br.lojavava.dados.FonteGrupo
import br.lojavava.dados.FonteHistorico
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
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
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
)

data class ContaNova(val id: String, val nome: String)

/** O painel não aceitou o login na Riot (403 em `entrar`). */
class LoginInvalido : Exception("Login inválido")

/** Reconexão com uma conta Riot diferente da conta da chave (403 em `atualizar`); [nome] = conta certa. */
class OutraContaRiot(val nome: String) : Exception("Outra conta Riot")

private val ROTAS_COM_PERMISSAO = setOf("avisar-atualizacao", "decidir-conta", "login-site")

/** A conta não administra o grupo ou, em `login-site`, ainda não entrou na Galera (403 em [ROTAS_COM_PERMISSAO]). */
class SemPermissao : Exception("Sem permissão")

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
) : FonteEstado, FonteHistorico, FonteGrupo {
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
    override suspend fun grupo(chave: String): List<Membro>? = try {
        parseGrupo(postar("grupo", "chave" to chave))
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
    override suspend fun partidasMembro(chave: String, conta: String, dias: Int): List<PartidaMembro>? = try {
        parsePartidasMembro(postar("partidas-membro", "chave" to chave, "conta" to conta, "dias" to dias))
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        null
    }

    /** Valores [Int] vão como número no JSON; o resto como texto. */
    private suspend fun postar(rota: String, vararg campos: Pair<String, Any>): JsonObject =
        withContext(Dispatchers.IO) {
            val corpo = JsonObject(campos.associate { (k, v) -> k to if (v is Int) JsonPrimitive(v) else JsonPrimitive(v.toString()) }).toString()
            val pedido = Request.Builder()
                .url("$base/api/app/$rota")
                .post(corpo.toRequestBody("application/json".toMediaType()))
                .build()
            http.newCall(pedido).execute().use { resp ->
                val texto = resp.body?.string()
                when {
                    resp.code == 403 && (rota == "entrar" || rota == "atualizar") -> throw erro403(texto)
                    resp.code == 403 && rota in ROTAS_COM_PERMISSAO -> throw SemPermissao()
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

    private fun JsonObject.texto(chave: String): String = getValue(chave).jsonPrimitive.content
}
