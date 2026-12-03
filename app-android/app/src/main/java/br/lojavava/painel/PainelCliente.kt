package br.lojavava.painel

import br.lojavava.BuildConfig
import br.lojavava.dados.FonteEstado
import br.lojavava.dados.FonteHistorico
import br.lojavava.historico.DiaHistorico
import br.lojavava.historico.parseHistorico
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException

data class Conectado(val nome: String, val chave: String)

data class Estado(val nome: String, val status: String, val ativo: Boolean)

/** O painel não aceitou o login na Riot (403 em `entrar`). */
class LoginInvalido : Exception("Login inválido")

/** O painel não conhece mais esta chave do app (404 com `{"erro":"conta não encontrada"}`). */
class ContaNaoEncontrada : Exception("Conta não encontrada")

/**
 * Rotas `/api/app/...` do painel. As mensagens de erro nunca incluem
 * ssid ou chave — só a rota e o status HTTP.
 */
class PainelCliente(
    private val http: OkHttpClient,
    private val base: String = BuildConfig.PAINEL_URL,
) : FonteEstado, FonteHistorico {
    /**
     * Login livre: o painel valida o ssid na Riot e acha (ou cria) a conta pelo puuid.
     * Devolve (nome, chave). Lança [LoginInvalido] no 403; outras falhas viram IOException.
     */
    suspend fun entrar(ssid: String): Conectado {
        val r = postar("entrar", "ssid" to ssid)
        return Conectado(r.texto("nome"), r.texto("chave"))
    }

    /** Manda o ssid novo; devolve o nome. Lança [ContaNaoEncontrada] no 404. */
    suspend fun atualizar(chave: String, ssid: String): String =
        postar("atualizar", "chave" to chave, "ssid" to ssid).texto("nome")

    /**
     * Estado da conta; null em qualquer falha (rede, 5xx, resposta malformada).
     * Só o 404 é diferente: lança [ContaNaoEncontrada].
     */
    override suspend fun estado(chave: String): Estado? = try {
        val r = postar("estado", "chave" to chave)
        Estado(r.texto("nome"), r.texto("status"), r.getValue("ativo").jsonPrimitive.boolean)
    } catch (e: CancellationException) {
        throw e
    } catch (e: ContaNaoEncontrada) {
        throw e
    } catch (_: Exception) {
        null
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

    private suspend fun postar(rota: String, vararg campos: Pair<String, String>): JsonObject =
        withContext(Dispatchers.IO) {
            val corpo = JsonObject(campos.associate { (k, v) -> k to JsonPrimitive(v) }).toString()
            val pedido = Request.Builder()
                .url("$base/api/app/$rota")
                .post(corpo.toRequestBody("application/json".toMediaType()))
                .build()
            http.newCall(pedido).execute().use { resp ->
                when {
                    resp.code == 403 && rota == "entrar" -> throw LoginInvalido()
                    resp.code == 404 && ehContaNaoEncontrada(resp.body?.string()) -> throw ContaNaoEncontrada()
                    !resp.isSuccessful -> throw IOException("Painel respondeu HTTP ${resp.code} em $rota")
                }
                try {
                    Json.parseToJsonElement(resp.body!!.string()).jsonObject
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
    private fun ehContaNaoEncontrada(corpo: String?): Boolean = try {
        val erro = Json.parseToJsonElement(corpo ?: "").jsonObject["erro"]
        (erro as? JsonPrimitive)?.takeIf { it.isString }?.content == "conta não encontrada"
    } catch (_: Exception) {
        false
    }

    private fun JsonObject.texto(chave: String): String = getValue(chave).jsonPrimitive.content
}
