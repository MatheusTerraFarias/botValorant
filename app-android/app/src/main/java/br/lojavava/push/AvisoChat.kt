package br.lojavava.push

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Path
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.Person
import androidx.core.app.RemoteInput
import androidx.core.content.ContextCompat
import androidx.core.graphics.createBitmap
import androidx.core.graphics.drawable.IconCompat
import androidx.core.graphics.drawable.toBitmap
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import br.lojavava.MainActivity
import br.lojavava.R
import br.lojavava.dados.Guardado
import br.lojavava.galera.AvisoChat
import br.lojavava.galera.Mensagem
import br.lojavava.galera.limitarMensagem
import br.lojavava.galera.motivoDaFalha
import br.lojavava.galera.textoDoAviso
import br.lojavava.painel.ContaNaoEncontrada
import br.lojavava.painel.PainelCliente
import coil.imageLoader
import coil.request.ImageRequest
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.OkHttpClient
import java.io.IOException
import java.util.UUID
import java.util.concurrent.TimeUnit

private const val CANAL = "conversa"
private const val CANAL_ANTIGO = "chat"
private const val RESPOSTA = "resposta"
private const val GALERA = "galera"
private const val NOME = "nome"
private const val DESDE = "desde"
private const val ENVIO = "envio"
private const val TRABALHO = "resposta-chat"
private const val NO_AVISO = 8
private const val LADO_FOTO = 192

/** A notificação abre direto a conversa desta galera ("" = a principal). */
const val EXTRA_CONVERSA = "abrir_conversa"

/** A conversa que está na tela ("" = a principal; null = nenhuma): as mensagens dela não viram notificação. */
@Volatile
var conversaNaTela: String? = null

private fun etiqueta(galera: String?) = "chat:" + galera.orEmpty()

/** Tira a notificação de uma conversa que a pessoa abriu. */
fun tirarAvisoDoChat(ctx: Context, galera: String?) = NotificationManagerCompat.from(ctx).cancel(etiqueta(galera), 0)

/** Saiu da conta: nada da conversa dela pode ficar na barra nem ser enviado depois. */
fun esquecerAvisosDoChat(ctx: Context) {
    WorkManager.getInstance(ctx).cancelAllWorkByTag(TRABALHO)
    NotificationManagerCompat.from(ctx).cancelAll()
}

/**
 * O servidor avisou que há mensagem nova, sem dizer qual (o aviso passa pelo Google): o app busca as não lidas e mostra
 * uma notificação por galera, com quem falou e o que disse.
 */
suspend fun avisarConversas(ctx: Context, painel: PainelCliente) {
    val guardado = Guardado(ctx)
    val chave = guardado.chave ?: return
    val avisos = try {
        painel.avisosDoChat(chave)
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        return publicar(ctx, guardado.galera, base(ctx, guardado.galera).setContentTitle("HavenHub").setContentText("Mensagem nova na sua galera"))
    }
    val vistas = ctx.getSharedPreferences("chat", Context.MODE_PRIVATE)
    for (a in avisos) {
        val ultima = a.mensagens.last().id
        val marca = "avisada:" + a.galera.orEmpty()
        // A mesma de antes (o aviso novo é de outra galera): não toca de novo.
        if (a.galera.orEmpty() == conversaNaTela || ultima <= vistas.getLong(marca, 0)) continue
        // Fica guardado para a foto continuar lá quando a pessoa responde pela notificação.
        vistas.edit().apply { a.mensagens.forEach { m -> m.agente?.let { putString("agente:${m.conta}", it) } } }.apply()
        mostrar(ctx, a, tocar = true)
        vistas.edit().putLong(marca, ultima).apply()
    }
}

/** Conta → foto redonda do agente que ela mais joga no ato. Sem internet ou demorando, fica a letra do nome. */
private suspend fun fotos(ctx: Context, mensagens: List<Mensagem>): Map<String, IconCompat> = coroutineScope {
    val vistas = ctx.getSharedPreferences("chat", Context.MODE_PRIVATE)
    mensagens.filter { !it.voce }.map { it.conta }.distinct().map { conta ->
        async {
            val agente = vistas.getString("agente:$conta", null) ?: return@async null
            val pedido = ImageRequest.Builder(ctx).data("https://media.valorant-api.com/agents/$agente/displayicon.png").size(LADO_FOTO).allowHardware(false).build()
            withTimeoutOrNull(4_000) { ctx.imageLoader.execute(pedido).drawable }?.let { conta to IconCompat.createWithBitmap(redonda(it.toBitmap(LADO_FOTO, LADO_FOTO))) }
        }
    }.awaitAll().filterNotNull().toMap()
}

/** O desenho do agente tem fundo transparente: vai num círculo escuro. */
private fun redonda(agente: Bitmap): Bitmap = createBitmap(LADO_FOTO, LADO_FOTO).also {
    Canvas(it).run {
        clipPath(Path().apply { addCircle(LADO_FOTO / 2f, LADO_FOTO / 2f, LADO_FOTO / 2f, Path.Direction.CW) })
        drawColor(0xFF1F2B37.toInt())
        drawBitmap(agente, 0f, 0f, null)
    }
}

private suspend fun mostrar(ctx: Context, a: AvisoChat, tocar: Boolean) {
    val fotos = fotos(ctx, a.mensagens)
    val estilo = NotificationCompat.MessagingStyle(Person.Builder().setName("Você").setKey("voce").build())
        .setConversationTitle((a.nome ?: "Chat da galera") + if (a.mensagens.any { it.cita }) ": marcaram você" else "")
        .setGroupConversation(true)
    a.mensagens.forEach { m ->
        estilo.addMessage(textoDoAviso(m), m.em, if (m.voce) null else Person.Builder().setName(m.nome).setKey(m.conta).setIcon(fotos[m.conta]).build())
    }
    val aviso = base(ctx, a.galera).setStyle(estilo).setSilent(!tocar).setNumber(a.mensagens.count { !it.voce })
    // Antes da primeira mensagem a pessoa lê, no app, quem consegue ver a conversa; até lá, responder só por ele.
    if (ctx.getSharedPreferences("chat", Context.MODE_PRIVATE).getBoolean("aviso_visto", false)) {
        val responder = PendingIntent.getBroadcast(
            ctx,
            etiqueta(a.galera).hashCode(),
            Intent(ctx, RespostaChat::class.java).putExtra(GALERA, a.galera).putExtra(NOME, a.nome).putExtra(DESDE, a.mensagens.first().id),
            // O Android precisa escrever a resposta dentro dele.
            PendingIntent.FLAG_UPDATE_CURRENT or if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0,
        )
        aviso.addAction(
            NotificationCompat.Action.Builder(R.drawable.ic_conversa, "Responder", responder)
                .addRemoteInput(RemoteInput.Builder(RESPOSTA).setLabel("Mensagem").build())
                .setSemanticAction(NotificationCompat.Action.SEMANTIC_ACTION_REPLY)
                .setShowsUserInterface(false)
                .setAuthenticationRequired(true) // com a tela bloqueada, ninguém responde no lugar da pessoa
                .build(),
        )
    }
    publicar(ctx, a.galera, aviso)
}

private fun base(ctx: Context, galera: String?): NotificationCompat.Builder {
    val abrir = PendingIntent.getActivity(
        ctx,
        etiqueta(galera).hashCode(), // número próprio: senão todas abririam a mesma conversa
        Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP).putExtra(EXTRA_CONVERSA, galera.orEmpty()),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )
    return NotificationCompat.Builder(ctx, CANAL)
        .setSmallIcon(R.drawable.ic_conversa)
        .setColor(0xFF2EE6C5.toInt())
        .setCategory(NotificationCompat.CATEGORY_MESSAGE)
        .setPriority(NotificationCompat.PRIORITY_HIGH)
        .setContentIntent(abrir)
        .setAutoCancel(true)
}

private fun publicar(ctx: Context, galera: String?, aviso: NotificationCompat.Builder) {
    if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
    val gerente = NotificationManagerCompat.from(ctx)
    gerente.deleteNotificationChannel(CANAL_ANTIGO) // era discreto, e o Android não deixa o app mudar isso depois
    gerente.createNotificationChannel(NotificationChannel(CANAL, "Mensagens da galera", NotificationManager.IMPORTANCE_HIGH))
    try {
        gerente.notify(etiqueta(galera), 0, aviso.build())
    } catch (_: SecurityException) {
        // Permissão retirada no meio do caminho: sem aviso.
    }
}

/** A pessoa respondeu pela notificação. O envio vai para a fila do Android, que espera a internet voltar se preciso. */
class RespostaChat : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        val texto = RemoteInput.getResultsFromIntent(intent)?.getCharSequence(RESPOSTA)?.toString()?.trim().orEmpty()
        val galera = intent.getStringExtra(GALERA)
        if (texto.isEmpty()) return
        val pedido = OneTimeWorkRequestBuilder<EnviarResposta>()
            .setInputData(
                workDataOf(
                    GALERA to galera, NOME to intent.getStringExtra(NOME), DESDE to intent.getLongExtra(DESDE, 1),
                    RESPOSTA to limitarMensagem(texto), ENVIO to UUID.randomUUID().toString(),
                ),
            )
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .setBackoffCriteria(BackoffPolicy.LINEAR, 10, TimeUnit.SECONDS)
            .addTag(TRABALHO)
            .build()
        // Uma de cada vez em cada galera, para chegarem na ordem.
        WorkManager.getInstance(ctx).enqueueUniqueWork("$TRABALHO:${galera.orEmpty()}", ExistingWorkPolicy.APPEND_OR_REPLACE, pedido)
    }
}

/** Manda a resposta, marca a conversa como lida e atualiza a notificação com ela. Repetir não duplica a mensagem. */
class EnviarResposta(contexto: Context, params: WorkerParameters) : CoroutineWorker(contexto, params) {
    override suspend fun doWork(): Result {
        val ctx = applicationContext
        val galera = inputData.getString(GALERA)
        val texto = inputData.getString(RESPOSTA) ?: return Result.success()
        val envio = inputData.getString(ENVIO) ?: return Result.success()
        val chave = Guardado(ctx).chave ?: return Result.success()
        val painel = PainelCliente(OkHttpClient())
        try {
            painel.enviarNoChat(chave, galera, envio, mapOf("texto" to texto))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (e is IOException && runAttemptCount < 3) return Result.retry()
            val motivo = if (e is ContaNaoEncontrada) "Entre na sua conta de novo." else motivoDaFalha(e)
            publicar(
                ctx, galera,
                base(ctx, galera).setContentTitle("Resposta não enviada").setContentText(motivo)
                    .setStyle(NotificationCompat.BigTextStyle().bigText("$motivo\nVocê escreveu: $texto")),
            )
            return Result.success()
        }
        try {
            // Quem respondeu já leu: a leitura marca como lida e traz também o que chegou enquanto a pessoa escrevia.
            val mensagens = painel.lerChat(chave, galera, depois = inputData.getLong(DESDE, 1) - 1).mensagens.filter { it.tipo != "sistema" }.takeLast(NO_AVISO)
            if (mensagens.isEmpty()) tirarAvisoDoChat(ctx, galera) else mostrar(ctx, AvisoChat(galera, inputData.getString(NOME), mensagens), tocar = false)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            tirarAvisoDoChat(ctx, galera) // já foi enviada: só não deu para atualizar o aviso
        }
        return Result.success()
    }
}
