package br.lojavava.desejos

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import br.lojavava.BuildConfig
import br.lojavava.MainActivity
import br.lojavava.atualizacao.Versao
import br.lojavava.dados.Cofre
import br.lojavava.dados.FonteLoja
import br.lojavava.dados.Guardado
import br.lojavava.loja.Catalogo
import br.lojavava.loja.Loja
import br.lojavava.loja.parseLoja
import br.lojavava.riot.CookieExpirado
import br.lojavava.riot.RiotCliente
import br.lojavava.widget.LojaWidget
import br.lojavava.widget.ViradaWidget
import br.lojavava.widget.guardarParaWidget
import br.lojavava.atualizacao.AtualizacaoCliente
import kotlinx.coroutines.CancellationException
import okhttp3.OkHttpClient
import java.time.Instant
import java.util.concurrent.TimeUnit

private const val NOME_TRABALHO = "aviso_desejos"
private const val CANAL = "desejos"
private const val CANAL_MERCADO = "mercado_noturno"
private const val CANAL_LOJA = "loja_nova"
private const val CANAL_LOGIN = "login"
private const val CANAL_CONTA_NOVA = "conta_nova"
private const val CANAL_GALERA_ENTROU = "galera_entrou"
private const val CANAL_CHAT = "chat"
private const val CANAL_ATUALIZACAO = "atualizacao"
private const val NOME_GENERICO = "Uma skin da sua lista"

fun textoAviso(nome: String): String = "⭐ $nome está na sua loja hoje!"

/** Lembra qual loja já foi avisada, para nunca avisar a mesma loja duas vezes. */
interface MemoriaAviso {
    /** [chaveDaLoja] da última loja avisada (0 = nenhuma). */
    var ultimaLojaAvisada: Long

    /** [chaveDaLoja] (fim) do último mercado noturno avisado (0 = nenhum). */
    var ultimoMercadoAvisado: Long

    /** [chaveDaLoja] da última loja avisada como "loja nova" (0 = nenhuma). */
    var ultimaLojaNovaAvisada: Long

    /** [chaveDaLoja] (fim) do último mercado cujo "fecha em breve" já foi avisado. */
    var ultimoFimMercadoAvisado: Long

    /** versionCode da última atualização do app avisada (0 = nenhuma). */
    var ultimaVersaoAvisada: Int

    /** Já avisou que o login expirou; volta a false quando a loja é lida de novo. */
    var loginAvisado: Boolean
}

private class MemoriaSoNestaExecucao : MemoriaAviso {
    override var ultimaLojaAvisada: Long = 0L
    override var ultimoMercadoAvisado: Long = 0L
    override var ultimaLojaNovaAvisada: Long = 0L
    override var ultimoFimMercadoAvisado: Long = 0L
    override var ultimaVersaoAvisada: Int = 0
    override var loginAvisado: Boolean = false
}

const val MSG_LOGIN_EXPIROU = "🔒 Seu login da Riot expirou. Entre de novo no app para ver a loja."

/** "🛍️ Sua loja de hoje chegou: A, B, C e D." (sem nomes: texto genérico). */
fun textoLojaNova(nomes: List<String>): String {
    val lista = nomes.filter { it.isNotBlank() }
    return when {
        lista.isEmpty() -> "🛍️ Sua loja de hoje chegou."
        lista.size == 1 -> "🛍️ Sua loja de hoje chegou: ${lista[0]}."
        else -> "🛍️ Sua loja de hoje chegou: ${lista.dropLast(1).joinToString(", ")} e ${lista.last()}."
    }
}

/** Lembrete de que o mercado fecha em até 24 h; null se fechado, longe do fim ou já lembrado. */
fun avisoFimDoMercado(loja: Loja, agoraSegundos: Long, ultimaChave: Long, nomes: Map<String, String>): AvisoMercado? {
    val ofertas = loja.mercado?.takeIf { it.isNotEmpty() && loja.mercadoSegundos in 1..86_400 } ?: return null
    val chave = chaveDaLoja(agoraSegundos, loja.mercadoSegundos)
    if (chave == ultimaChave) return null
    val melhor = ofertas.maxByOrNull { it.desconto } ?: return null
    val nome = nomes[melhor.id]?.takeIf { it.isNotBlank() } ?: "uma skin"
    val horas = (loja.mercadoSegundos + 3599) / 3600
    return AvisoMercado(chave, "🌙 Mercado noturno fecha em ${horas}h — maior desconto: $nome (-${melhor.desconto}%)")
}

/** Avisa uma única vez cada versão nova do app; falha ao checar não avisa. */
suspend fun avisarAtualizacao(
    verificar: suspend () -> Versao?,
    memoria: MemoriaAviso,
    notificar: (String) -> Unit,
) {
    val versao = try {
        verificar()
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        null
    } ?: return
    if (versao.versionCode == memoria.ultimaVersaoAvisada) return
    notificar("⬇️ HavenHub ${versao.versionName} disponível. Abra o app para atualizar.")
    memoria.ultimaVersaoAvisada = versao.versionCode
}

/** O aviso do mercado noturno: [chave] identifica aquele mercado (hora em que acaba). */
data class AvisoMercado(val chave: Long, val texto: String)

/**
 * Decide o aviso do mercado noturno: null se ele está fechado, se este mercado já foi
 * avisado ([ultimaChave]) ou se não há oferta. Destaca a de maior desconto.
 */
fun avisoDoMercado(loja: Loja, agoraSegundos: Long, ultimaChave: Long, nomes: Map<String, String>): AvisoMercado? {
    val ofertas = loja.mercado?.takeIf { it.isNotEmpty() && loja.mercadoSegundos > 0 } ?: return null
    val chave = chaveDaLoja(agoraSegundos, loja.mercadoSegundos)
    if (chave == ultimaChave) return null
    val melhor = ofertas.maxByOrNull { it.desconto } ?: return null
    val nome = nomes[melhor.id]?.takeIf { it.isNotBlank() } ?: "uma skin"
    return AvisoMercado(chave, "🌙 Mercado noturno aberto — maior desconto: $nome (-${melhor.desconto}%)")
}

/**
 * Identifica a loja pela hora em que ela vira (epoch s), arredondada para a hora
 * cheia: ler a mesma loja alguns minutos antes ou depois dá a mesma chave.
 */
fun chaveDaLoja(agoraSegundos: Long, restaSegundos: Long): Long =
    Math.round((agoraSegundos + restaSegundos) / 3600.0) * 3600L

/**
 * Lê a loja com o ssid guardado e chama [notificar] para cada desejo que apareceu.
 * Login vencido, falta de rede ou qualquer erro terminam quietos (sem aviso falso).
 * O ssid renovado pela Riot volta para o [cofre]. A mesma loja (ver [chaveDaLoja])
 * nunca é avisada duas vezes. [aoLerLoja] (widget) recebe a loja lida; se for null
 * e não houver desejos, nem chama a Riot. Falha nele não atrapalha o aviso.
 */
suspend fun avisarDesejos(
    riot: FonteLoja,
    cofre: Cofre,
    desejos: Set<String>,
    nomes: suspend () -> Map<String, String>,
    memoria: MemoriaAviso = MemoriaSoNestaExecucao(),
    agoraSegundos: () -> Long = { System.currentTimeMillis() / 1000 },
    aoLerLoja: (suspend (Loja) -> Unit)? = null,
    notificarMercado: ((String) -> Unit)? = null,
    notificarLojaNova: ((String) -> Unit)? = null,
    notificarLogin: ((String) -> Unit)? = null,
    notificar: (String) -> Unit,
): Boolean {
    if (desejos.isEmpty() && aoLerLoja == null && notificarMercado == null && notificarLojaNova == null && notificarLogin == null) return false
    val ssid = cofre.ssid ?: return false
    val loja = try {
        val (json, renovado) = riot.buscarLoja(ssid)
        if (renovado != ssid) cofre.ssid = renovado
        parseLoja(json)
    } catch (e: CancellationException) {
        throw e
    } catch (_: CookieExpirado) {
        if (notificarLogin != null && !memoria.loginAvisado) {
            notificarLogin(MSG_LOGIN_EXPIROU)
            memoria.loginAvisado = true
        }
        return false
    } catch (_: Exception) {
        // CookieExpirado, rede ou JSON estranho: tenta de novo amanhã. Não loga (dados sensíveis).
        return false
    }
    memoria.loginAvisado = false
    if (aoLerLoja != null) {
        try {
            aoLerLoja(loja)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // Widget é extra: o aviso segue.
        }
    }
    if (notificarMercado != null) {
        val aviso = avisoDoMercado(loja, agoraSegundos(), memoria.ultimoMercadoAvisado, nomesOuVazio(nomes))
        if (aviso != null) {
            notificarMercado(aviso.texto)
            memoria.ultimoMercadoAvisado = aviso.chave
        }
        // Mercado visto pela primeira vez já no fim: o "aberto" já serve, sem avisar duas vezes.
        val fim = if (aviso != null) null
        else avisoFimDoMercado(loja, agoraSegundos(), memoria.ultimoFimMercadoAvisado, nomesOuVazio(nomes))
        if (fim != null) {
            notificarMercado(fim.texto)
            memoria.ultimoFimMercadoAvisado = fim.chave
        }
    }
    val chave = chaveDaLoja(agoraSegundos(), loja.diariaSegundos)
    // Ainda é a loja que já foi avisada (a Riot pode demorar uns minutos para trocar): quem agendou tenta de novo.
    val lojaVelha = chave == memoria.ultimaLojaAvisada || chave == memoria.ultimaLojaNovaAvisada
    val achados = if (desejos.isEmpty() || chave == memoria.ultimaLojaAvisada) emptyList() else desejosNaLoja(desejos, loja)
    // Com desejo na loja, o aviso do desejo já é o "loja nova" do dia.
    if (notificarLojaNova != null && achados.isEmpty() && chave != memoria.ultimaLojaNovaAvisada && chave != memoria.ultimaLojaAvisada) {
        val mapa = nomesOuVazio(nomes)
        notificarLojaNova(textoLojaNova(loja.diaria.map { mapa[it.id].orEmpty() }))
        memoria.ultimaLojaNovaAvisada = chave
    }
    if (achados.isEmpty()) return lojaVelha
    val mapa = nomesOuVazio(nomes)
    achados.forEach { id -> notificar(textoAviso(mapa[id]?.takeIf { it.isNotBlank() } ?: NOME_GENERICO)) }
    memoria.ultimaLojaAvisada = chave
    return false
}

private suspend fun nomesOuVazio(nomes: suspend () -> Map<String, String>): Map<String, String> = try {
    nomes()
} catch (e: CancellationException) {
    throw e
} catch (_: Exception) {
    emptyMap()
}

/** Roda uma vez por dia (00:02 UTC) e se reagenda para o próximo dia ao terminar. */
class AvisoDesejos(contexto: Context, params: WorkerParameters) : CoroutineWorker(contexto, params) {
    override suspend fun doWork(): Result {
        val ctx = applicationContext
        val tentativa = inputData.getInt(CHAVE_TENTATIVA, 0)
        var lojaVelha = false
        try {
            verificarAtualizacao(ctx)
            lojaVelha = verificarLoja(ctx)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // Ex.: falha ao abrir o Guardado. Nada a avisar; tenta amanhã.
        }
        // Só reagenda quando terminou de verdade: se o sistema interromper, o WorkManager
        // roda esta mesma tarefa de novo e ela reagenda no fim (sem duplicar).
        if (lojaVelha && tentativa < MAX_TENTATIVAS) {
            // A Riot ainda não trocou a loja: tenta de novo daqui a pouco, em vez de esperar o dia seguinte.
            agendarRetentativaAviso(ctx, tentativa + 1)
        } else {
            agendarAvisoDesejos(ctx, depoisDeRodar = true)
        }
        return Result.success()
    }
}

/** O aviso de versão nova do app (respeita Configurações > Avisos > Atualização do app). */
internal suspend fun verificarAtualizacao(ctx: Context) {
    if (!avisosConfig(ctx).atualizacao) return
    avisarAtualizacao(
        verificar = { AtualizacaoCliente(OkHttpClient()).verificar(BuildConfig.VERSION_CODE) },
        memoria = MemoriaPrefs(prefsDesejos(ctx)),
        notificar = { mostrarAviso(ctx, it, CANAL_ATUALIZACAO, "Atualização do app") },
    )
}

/**
 * Confere a loja na Riot e mostra os avisos (loja nova, desejos, mercado noturno, login). Devolve true se a loja
 * ainda é a que já foi avisada (a Riot pode demorar uns minutos para trocar).
 */
internal suspend fun verificarLoja(ctx: Context): Boolean {
    val http = OkHttpClient()
    val catalogo = Catalogo(http, ctx.cacheDir)
    val guardado = Guardado(ctx)
    val temWidget = try {
        val gerente = GlanceAppWidgetManager(ctx)
        gerente.getGlanceIds(LojaWidget::class.java).isNotEmpty() ||
            gerente.getGlanceIds(ViradaWidget::class.java).isNotEmpty()
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        false
    }
    val config = avisosConfig(ctx)
    val memoria = MemoriaPrefs(prefsDesejos(ctx))
    return avisarDesejos(
        riot = RiotCliente(http),
        cofre = guardado,
        desejos = Desejos(prefsDesejos(ctx)).lista(),
        memoria = memoria,
        aoLerLoja = if (!temWidget) null else { loja ->
            // Sem catálogo o widget ainda mostra preços e a virada ("Skin nova").
            val skins = try {
                catalogo.skins()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                emptyMap()
            }
            guardarParaWidget(ctx, guardado.nome ?: "", loja, skins)
        },
        nomes = {
            val detalhes = catalogo.detalhes().mapValues { it.value.nome }
            val skins = try {
                catalogo.skins().mapValues { it.value.nome }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                emptyMap()
            }
            skins + detalhes
        },
        notificarMercado = if (!config.mercado) null else { { mostrarAviso(ctx, it, CANAL_MERCADO, "Mercado noturno") } },
        notificarLojaNova = if (!config.lojaNova) null else { { mostrarAviso(ctx, it, CANAL_LOJA, "Loja nova") } },
        notificarLogin = if (!config.login) null else { { mostrarAviso(ctx, it, CANAL_LOGIN, "Login") } },
        notificar = { mostrarAviso(ctx, it) },
    )
}

private const val CHAVE_TIPO = "tipo"

/** A notificação do chat abre direto a aba Galera. */
const val EXTRA_GALERA = "abrir_galera"

/** Tipos de aviso que o servidor empurra (o `tipo` da mensagem do Firebase). */
const val AVISO_LOJA = "loja"
const val AVISO_ATUALIZACAO = "atualizacao"
const val AVISO_LOGIN = "login"
const val AVISO_CONTA_NOVA = "conta_nova"
const val AVISO_GALERA_ENTROU = "galera_entrou"
const val AVISO_CHAT = "chat"

/**
 * Roda na hora, empurrado pelo servidor: "loja" confere a loja e avisa (o bot já mandou as imagens, então a loja
 * nova já está na Riot); "atualizacao" avisa se há versão mais nova que a instalada; "login" avisa que o bot perdeu o login desta conta;
 * "conta_nova" (só para quem administra) avisa que alguém pediu para entrar na Galera;
 * "galera_entrou" (só para quem criou a galera) avisa que alguém aceitou o convite.
 */
class AvisoAgora(contexto: Context, params: WorkerParameters) : CoroutineWorker(contexto, params) {
    override suspend fun doWork(): Result {
        val ctx = applicationContext
        try {
            when (inputData.getString(CHAVE_TIPO)) {
                AVISO_LOJA -> verificarLoja(ctx)
                AVISO_ATUALIZACAO -> verificarAtualizacao(ctx)
                // Mesmo texto do aviso local: se os dois saírem na mesma noite, um substitui o outro.
                AVISO_LOGIN -> if (avisosConfig(ctx).login) mostrarAviso(ctx, MSG_LOGIN_EXPIROU, CANAL_LOGIN, "Login")
                AVISO_CONTA_NOVA -> mostrarAviso(ctx, "👋 Alguém pediu para entrar na Galera. Responda na Galera, em ⋮ > Solicitações.", CANAL_CONTA_NOVA, "Pedidos para entrar")
                AVISO_GALERA_ENTROU -> mostrarAviso(ctx, "🎉 Alguém entrou na sua galera. Veja quem é na aba Galera.", CANAL_GALERA_ENTROU, "Entraram na sua galera")
                AVISO_CHAT -> mostrarAviso(ctx, "💬 Mensagem nova na sua galera", CANAL_CHAT, "Chat da galera", naGalera = true)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // Sem rede ou sem login: o aviso diário da noite ainda cobre.
        }
        return Result.success()
    }
}

/** Pede o aviso agora (chamado quando chega a mensagem do servidor). */
fun enfileirarAvisoAgora(ctx: Context, tipo: String) {
    val pedido = OneTimeWorkRequestBuilder<AvisoAgora>()
        .setInputData(androidx.work.workDataOf(CHAVE_TIPO to tipo))
        .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
        .build()
    WorkManager.getInstance(ctx).enqueueUniqueWork("aviso-agora-$tipo", ExistingWorkPolicy.REPLACE, pedido)
}

fun prefsDesejos(ctx: Context) = ctx.getSharedPreferences("desejos", Context.MODE_PRIVATE)

private class MemoriaPrefs(private val prefs: SharedPreferences) : MemoriaAviso {
    override var ultimaLojaAvisada: Long
        get() = prefs.getLong("loja_avisada", 0L)
        set(v) = prefs.edit().putLong("loja_avisada", v).apply()
    override var ultimoMercadoAvisado: Long
        get() = prefs.getLong("mercado_avisado", 0L)
        set(v) = prefs.edit().putLong("mercado_avisado", v).apply()
    override var ultimaLojaNovaAvisada: Long
        get() = prefs.getLong("loja_nova_avisada", 0L)
        set(v) = prefs.edit().putLong("loja_nova_avisada", v).apply()
    override var ultimoFimMercadoAvisado: Long
        get() = prefs.getLong("fim_mercado_avisado", 0L)
        set(v) = prefs.edit().putLong("fim_mercado_avisado", v).apply()
    override var ultimaVersaoAvisada: Int
        get() = prefs.getInt("versao_avisada", 0)
        set(v) = prefs.edit().putInt("versao_avisada", v).apply()
    override var loginAvisado: Boolean
        get() = prefs.getBoolean("login_avisado", false)
        set(v) = prefs.edit().putBoolean("login_avisado", v).apply()
}

/** Quais avisos ficam ligados (todos começam ligados); lista de desejos fica sempre ligada. */
class AvisosConfig(private val prefs: SharedPreferences) {
    var lojaNova: Boolean
        get() = prefs.getBoolean("aviso_loja_nova", true)
        set(v) = prefs.edit().putBoolean("aviso_loja_nova", v).apply()
    var mercado: Boolean
        get() = prefs.getBoolean("aviso_mercado", true)
        set(v) = prefs.edit().putBoolean("aviso_mercado", v).apply()
    var login: Boolean
        get() = prefs.getBoolean("aviso_login", true)
        set(v) = prefs.edit().putBoolean("aviso_login", v).apply()
    var atualizacao: Boolean
        get() = prefs.getBoolean("aviso_atualizacao", true)
        set(v) = prefs.edit().putBoolean("aviso_atualizacao", v).apply()
}

fun avisosConfig(ctx: Context) = AvisosConfig(prefsDesejos(ctx))

/**
 * Agenda a próxima execução às 00:10 UTC com rede. Ao abrir o app mantém o que já
 * estiver agendado; ao fim de uma execução encadeia a do dia seguinte.
 */
fun agendarAvisoDesejos(ctx: Context, depoisDeRodar: Boolean = false) {
    val pedido = OneTimeWorkRequestBuilder<AvisoDesejos>()
        .setInitialDelay(proximaExecucao(Instant.now()).toMillis(), TimeUnit.MILLISECONDS)
        .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
        .build()
    val politica = if (depoisDeRodar) ExistingWorkPolicy.APPEND_OR_REPLACE else ExistingWorkPolicy.KEEP
    WorkManager.getInstance(ctx).enqueueUniqueWork(NOME_TRABALHO, politica, pedido)
}

private const val CHAVE_TENTATIVA = "tentativa"

/** Quantas vezes, de 2 em 2 minutos, o aviso volta a olhar a loja quando ela ainda não trocou. */
private const val MAX_TENTATIVAS = 6

private fun agendarRetentativaAviso(ctx: Context, tentativa: Int) {
    val pedido = OneTimeWorkRequestBuilder<AvisoDesejos>()
        .setInitialDelay(2, TimeUnit.MINUTES)
        .setInputData(androidx.work.workDataOf(CHAVE_TENTATIVA to tentativa))
        .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
        .build()
    WorkManager.getInstance(ctx).enqueueUniqueWork(NOME_TRABALHO, ExistingWorkPolicy.APPEND_OR_REPLACE, pedido)
}

private fun mostrarAviso(ctx: Context, texto: String, canal: String = CANAL, nomeCanal: String = "Lista de desejos", naGalera: Boolean = false) {
    if (Build.VERSION.SDK_INT >= 33 &&
        ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) !=
        PackageManager.PERMISSION_GRANTED
    ) return
    val gerente = NotificationManagerCompat.from(ctx)
    if (!gerente.areNotificationsEnabled()) return
    gerente.createNotificationChannel(
        NotificationChannel(canal, nomeCanal, NotificationManager.IMPORTANCE_DEFAULT),
    )
    val abrir = PendingIntent.getActivity(
        ctx,
        if (naGalera) 1 else 0, // número próprio: senão todos os avisos abririam o mesmo lugar
        Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP).putExtra(EXTRA_GALERA, naGalera),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )
    val aviso = NotificationCompat.Builder(ctx, canal)
        .setSmallIcon(android.R.drawable.star_on)
        .setColor(0xFF2EE6C5.toInt())
        .setContentTitle("HavenHub")
        .setContentText(texto)
        .setContentIntent(abrir)
        .setAutoCancel(true)
        .build()
    try {
        gerente.notify(texto.hashCode(), aviso)
    } catch (_: SecurityException) {
        // Permissão retirada no meio do caminho: sem aviso.
    }
}
