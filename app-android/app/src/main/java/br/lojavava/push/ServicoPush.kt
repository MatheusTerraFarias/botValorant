package br.lojavava.push

import android.content.Context
import br.lojavava.dados.Guardado
import br.lojavava.desejos.AVISO_ATUALIZACAO
import br.lojavava.desejos.AVISO_CHAT
import br.lojavava.desejos.AVISO_CONTA_NOVA
import br.lojavava.desejos.AVISO_GALERA_ENTROU
import br.lojavava.desejos.AVISO_LOGIN
import br.lojavava.desejos.AVISO_LOJA
import br.lojavava.desejos.enfileirarAvisoAgora
import br.lojavava.painel.PainelCliente
import com.google.firebase.FirebaseApp
import com.google.firebase.messaging.FirebaseMessaging
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.suspendCancellableCoroutine
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume

/**
 * Recebe as mensagens do servidor (sem texto, só o `tipo`) e manda o app fazer o aviso certo na hora; o token novo do
 * celular vai para o painel, para o bot saber para onde empurrar.
 */
class ServicoPush : FirebaseMessagingService() {
    override fun onMessageReceived(mensagem: RemoteMessage) {
        when (val tipo = mensagem.data["tipo"]) {
            AVISO_LOJA, AVISO_ATUALIZACAO, AVISO_LOGIN, AVISO_CONTA_NOVA, AVISO_GALERA_ENTROU -> enfileirarAvisoAgora(applicationContext, tipo)
            // Aqui mesmo, sem fila: conversa tem pressa, e o Android dá uns 10 segundos para isto.
            AVISO_CHAT -> runBlocking { avisarConversas(applicationContext, PainelCliente(OkHttpClient.Builder().callTimeout(8, TimeUnit.SECONDS).build())) }
        }
    }

    override fun onNewToken(token: String) {
        val ctx = applicationContext
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val chave = Guardado(ctx).chave ?: return@launch
                PainelCliente(OkHttpClient()).registrarDispositivo(chave, token)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // Tenta de novo na próxima abertura do app.
            }
        }
    }
}

/** Pede o token deste celular ao Firebase; null se o Firebase não está configurado ou falhou. */
suspend fun tokenDoDispositivo(ctx: Context): String? {
    if (FirebaseApp.getApps(ctx).isEmpty()) return null
    return suspendCancellableCoroutine { cont ->
        FirebaseMessaging.getInstance().token.addOnCompleteListener { tarefa ->
            cont.resume(if (tarefa.isSuccessful) tarefa.result else null)
        }
    }
}

/** Registra este celular no painel (a cada abertura do app, para o token nunca ficar velho). Nunca levanta. */
suspend fun registrarDispositivo(ctx: Context, painel: PainelCliente, chave: String) {
    try {
        val token = tokenDoDispositivo(ctx) ?: return
        painel.registrarDispositivo(chave, token)
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        // Sem rede agora: o próximo login ou abertura tenta de novo.
    }
}
