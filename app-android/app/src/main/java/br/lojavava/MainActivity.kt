package br.lojavava

import android.Manifest
import android.app.Application
import android.content.pm.PackageManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import br.lojavava.atualizacao.AtualizacaoCliente
import br.lojavava.atualizacao.EstadoAtualizacao
import br.lojavava.atualizacao.MSG_FALHA_ATUALIZACAO
import br.lojavava.atualizacao.MSG_PERMITIR_INSTALAR
import br.lojavava.atualizacao.abrirInstalador
import br.lojavava.atualizacao.arquivoApk
import br.lojavava.atualizacao.pedirPermissaoInstalar
import br.lojavava.atualizacao.podeInstalar
import br.lojavava.dados.Guardado
import br.lojavava.desejos.Desejos
import br.lojavava.desejos.agendarAvisoDesejos
import br.lojavava.desejos.avisosConfig
import br.lojavava.desejos.prefsDesejos
import br.lojavava.desejos.todosMarcados
import br.lojavava.loja.Catalogo
import br.lojavava.loja.Configuracoes
import br.lojavava.loja.estimarGasto
import br.lojavava.loja.prefsConfiguracoes
import br.lojavava.loja.textoGasto
import br.lojavava.ui.ConfiguracoesTela
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import br.lojavava.painel.CodigoVencido
import br.lojavava.painel.ContaNaoEncontrada
import br.lojavava.painel.LoginInvalido
import br.lojavava.painel.OutraContaRiot
import br.lojavava.painel.PainelCliente
import br.lojavava.riot.CookieExpirado
import br.lojavava.riot.RiotCliente
import br.lojavava.colecao.ColecaoViewModel
import br.lojavava.colecao.EstadoColecao
import br.lojavava.push.EXTRA_CONVERSA
import br.lojavava.push.esquecerAvisosDoChat
import br.lojavava.galera.ChatViewModel
import br.lojavava.galera.ResumoChat
import br.lojavava.galera.eu
import br.lojavava.perfil.EstadoMaestria
import br.lojavava.perfil.doServidor
import br.lojavava.ui.AnexarAoChat
import br.lojavava.ui.ChatTela
import br.lojavava.ui.ComCompartilhar
import br.lojavava.ui.FontesDoAnexo
import br.lojavava.ui.Opcao
import br.lojavava.ui.nomeAgente
import br.lojavava.ui.opcaoPartida
import br.lojavava.ui.opcoesDaLoja
import br.lojavava.ui.Aba
import br.lojavava.ui.Abas
import br.lojavava.ui.ColecaoTela
import br.lojavava.ui.DesejosTela
import br.lojavava.ui.HistoricoTela
import br.lojavava.historico.EstadoHistorico
import br.lojavava.historico.HistoricoViewModel
import br.lojavava.galera.ConviteGalera
import br.lojavava.galera.EstadoGalera
import br.lojavava.galera.Galera
import br.lojavava.galera.codigoDoLink
import br.lojavava.galera.escolherGalera
import br.lojavava.galera.GaleraViewModel
import br.lojavava.galera.nicksDe
import br.lojavava.perfil.EstadoPartidas
import br.lojavava.perfil.PartidaStat
import br.lojavava.perfil.EstadoEstatisticas
import br.lojavava.perfil.EstatisticasViewModel
import br.lojavava.perfil.juntarPartidas
import br.lojavava.ui.EstatisticasTela
import br.lojavava.ui.TemporadaTela
import br.lojavava.ui.SemGalera
import br.lojavava.ui.GaleraTela
import br.lojavava.ui.PerfilTela
import br.lojavava.perfil.PerfilViewModel
import br.lojavava.perfil.JogadorViewModel
import br.lojavava.perfil.nomeTopo
import br.lojavava.ui.LoginTela
import br.lojavava.ui.SkinTela
import br.lojavava.ui.AcessorioTela
import br.lojavava.ui.LojaTela
import br.lojavava.ui.MaestriaTela
import br.lojavava.ui.LojaViewModel
import br.lojavava.widget.esquecerWidget
import br.lojavava.widget.guardarEloParaWidget
import br.lojavava.widget.guardarParaWidget
import br.lojavava.ui.EstadoLoja
import br.lojavava.ui.TemaLoja
import br.lojavava.ui.ModoTema
import br.lojavava.ui.PreferenciaTema
import br.lojavava.ui.SecaoAvisos
import br.lojavava.ui.MirasTela
import br.lojavava.miras.MirasSalvas
import br.lojavava.miras.PixelsSalvos
import br.lojavava.miras.lerVideosPixels
import br.lojavava.ui.PixelsTela
import br.lojavava.miras.lerPopulares
import br.lojavava.miras.lerPros
import br.lojavava.miras.prefsMiras
import br.lojavava.ui.SecaoEfeitos
import br.lojavava.ui.SecaoNovidades
import br.lojavava.dados.CacheDaLojaPrefs
import br.lojavava.dados.Diagnostico
import br.lojavava.ui.AberturaAoAbrir
import br.lojavava.painel.MuitosPedidos
import br.lojavava.painel.ContaNova
import br.lojavava.painel.Recusado
import br.lojavava.painel.SemPermissao
import br.lojavava.push.registrarDispositivo
import br.lojavava.ui.ConviteDialogo
import br.lojavava.ui.SecaoAvisarGrupo
import br.lojavava.ui.TopoGaleras
import br.lojavava.ui.SecaoEntrarNoSite
import br.lojavava.ui.SecaoDiagnostico
import br.lojavava.ui.NovidadesAoAbrir
import br.lojavava.ui.aberturaPedida
import br.lojavava.ui.pedirAbertura
import br.lojavava.ui.entradaLateral
import br.lojavava.ui.Raridade
import br.lojavava.ui.carregarEfeitos
import br.lojavava.ui.definirEfeitos
import br.lojavava.ui.efeitosLigados
import br.lojavava.ui.raridadeDe
import br.lojavava.ui.SecaoSobre
import br.lojavava.ui.SecaoTema
import br.lojavava.ui.prefsTema
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient

const val MSG_CONTA_REMOVIDA = "Sua conta não está mais no painel. Entre de novo com a Riot."
const val MSG_LOGIN_RECUSADO = "A Riot não aceitou o login. Tente de novo."
const val MSG_LOGIN_INVALIDO = "Não deu para entrar com essa conta. Tente de novo."
const val MSG_SEM_SERVIDOR = "Sem conexão com o servidor, tente de novo"
const val MSG_FALHA = "Não deu para falar com o servidor. Confira a internet e tente de novo."

/** Telas do app. */
sealed interface Tela {
    data class Login(val erro: String? = null) : Tela
    data object Carregando : Tela
    data class Loja(val nome: String) : Tela

    /** Detalhe de uma skin; [anterior] é para onde o "voltar" leva. */
    data class Skin(val nivel1: String, val anterior: Tela) : Tela

    /** Inspeção de um acessório ([tipo] = ItemTypeID; [preco] em CR quando veio da loja). */
    data class Acessorio(val id: String, val tipo: String, val preco: Int?, val anterior: Tela) : Tela

    /** Configurações (menu ⋮ da Loja); [anterior] é para onde o "voltar" leva. */
    data class Configuracoes(val anterior: Tela) : Tela
}

/** Primeira tela: com chave guardada, a loja; sem chave, direto o login da Riot (sem convite). */
fun telaInicial(chave: String?, nome: String?): Tela =
    if (chave != null) Tela.Loja(nome ?: "") else Tela.Login()

/** Tela depois de uma falha no login ([novoLogin] = sem chave guardada, rota `entrar`). */
fun telaDeErroNoLogin(e: Exception, novoLogin: Boolean): Tela = Tela.Login(
    when {
        e is CookieExpirado -> MSG_LOGIN_RECUSADO
        e is OutraContaRiot -> "Essa é outra conta Riot. Entre com a conta ${e.nome}."
        e is LoginInvalido -> MSG_LOGIN_INVALIDO
        novoLogin -> MSG_SEM_SERVIDOR
        else -> MSG_FALHA
    },
)

/**
 * Navegação e regras do fluxo login → painel.
 * Sem chave guardada: Login → buscarLoja (teste) → entrar → Loja.
 * Com chave: Loja direto; [reconectar] → Login → buscarLoja → atualizar → Loja.
 */
class Fluxo(app: Application) : AndroidViewModel(app) {
    val guardado = Guardado(app)
    val cacheLoja = CacheDaLojaPrefs(app.getSharedPreferences("cache_loja", Context.MODE_PRIVATE))
    val diagnostico = Diagnostico(app.getSharedPreferences("diagnostico", Context.MODE_PRIVATE))
    val http = OkHttpClient()
    val riot = RiotCliente(http)
    val painel = PainelCliente(http)
    val catalogo = Catalogo(http, app.cacheDir)
    private val atualizacao = AtualizacaoCliente(http)
    val desejos = Desejos(prefsDesejos(app))
    private val preferenciaTema = PreferenciaTema(prefsTema(app))

    /** Tema escolhido (Sistema/Claro/Escuro); vale na hora, sem reiniciar. */
    var modoTema: ModoTema by mutableStateOf(preferenciaTema.modo)
        private set

    fun mudarTema(modo: ModoTema) {
        preferenciaTema.modo = modo
        modoTema = modo
    }
    private val configuracoes = Configuracoes(prefsConfiguracoes(app))

    /** R$ por VP (estimativa); null → reais escondidos em todas as telas. */
    var taxaVp: Double? by mutableStateOf(configuracoes.taxaVp)
        private set

    fun mudarTaxa(taxa: Double?) {
        configuracoes.taxaVp = taxa
        taxaVp = configuracoes.taxaVp
    }

    fun abrirConfiguracoes() {
        tela = Tela.Configuracoes(tela)
    }

    fun fecharConfiguracoes() {
        (tela as? Tela.Configuracoes)?.let { tela = it.anterior }
    }

    /** Skins marcadas com ⭐ (uuid do nível 1); a tela recompõe quando muda. */
    var listaDesejos: Set<String> by mutableStateOf(desejos.lista())
        private set

    /** Aba aberta dentro da tela da loja. */
    var aba: Aba by mutableStateOf(Aba.Loja)
        private set

    fun escolherAba(a: Aba) {
        aba = a
    }

    fun alternarDesejo(nivel1: String) {
        desejos.alternar(nivel1)
        listaDesejos = desejos.lista()
    }

    /** "Desejar o pacote todo"; se já estão todas marcadas, tira o pacote. Devolve se marcou. */
    fun desejarPacote(ids: List<String>): Boolean {
        val tirar = todosMarcados(ids, listaDesejos)
        if (tirar) desejos.removerTodos(ids) else desejos.adicionarTodos(ids)
        listaDesejos = desejos.lista()
        return !tirar
    }

    /** Faixa "Atualização disponível" da tela da loja. */
    var estadoAtualizacao: EstadoAtualizacao by mutableStateOf(EstadoAtualizacao.Nenhuma)
        private set
    private var atualizacaoVerificada = false

    /** Muda a cada login novo; a `LojaTela` lê a loja de novo quando muda. */
    var sessaoLoja by mutableIntStateOf(0)
        private set

    var tela: Tela by mutableStateOf(telaInicial(guardado.chave, guardado.nome))
        private set

    /** Pede login de novo para quem já tem chave (cookie expirou). */
    fun reconectar() {
        tela = Tela.Login()
    }

    /**
     * Para as abas (Loja, Coleção, Perfil, Histórico) e esquece o que elas leram.
     * A tela registra isto ao criar os view models; até lá não há nada para parar.
     */
    var pararAbas: () -> Unit = {}

    /** Esta conta pode mandar o aviso de atualização para o grupo (o servidor confere de novo ao pedir). */
    var podeNotificar by mutableStateOf(false)
        private set

    /** A conta está ativa no grupo; quem não foi aceito não vê a Galera. */
    var contaAtiva by mutableStateOf(true)
        private set

    /** Já pediu para entrar na Galera e ainda não teve resposta. */
    var pediuGalera by mutableStateOf(false)
        private set

    /** Pede para entrar na Galera; devolve o texto para mostrar. */
    suspend fun pedirGalera(): String {
        val chave = guardado.chave ?: return "Entre na sua conta primeiro."
        return try {
            painel.pedirParaEntrar(chave)
            pediuGalera = true
            "Pedido enviado."
        } catch (e: CancellationException) {
            throw e
        } catch (_: MuitosPedidos) {
            "Você já pediu hoje. Tente de novo amanhã."
        } catch (_: Exception) {
            "Não deu para pedir agora. Tente de novo."
        }
    }

    /** As galeras próprias em que a pessoa está (criadas por ela ou por convite). */
    var galeras by mutableStateOf(emptyList<Galera>())
        private set

    /** Qual está aberta; null = a principal. */
    var galeraId: String? by mutableStateOf(guardado.galera)
        private set

    val galeraAtual: Galera? get() = galeras.firstOrNull { it.id == galeraId }

    fun abrirGalera(id: String?) {
        guardado.galera = id
        galeraId = id
    }

    /** Tocaram na notificação de uma mensagem: a aba Galera abre já no chat. */
    var conversaPedida by mutableStateOf(false)

    fun abrirConversa(galera: String?) {
        abrirGalera(galera)
        conversaPedida = true
        aba = Aba.Galera
    }

    /** Não lidas e silêncio do chat de cada galera. */
    private var chats by mutableStateOf(emptyList<ResumoChat>())

    private fun chatDe(galera: String?) = chats.firstOrNull { it.galera == galera }

    fun naoLidas(galera: String?): Int = chatDe(galera)?.naoLidas ?: 0

    val totalNaoLidas: Int get() = chats.sumOf { it.naoLidas }

    fun silenciada(galera: String?): Boolean = chatDe(galera)?.silenciada == true

    private fun mudarChat(galera: String?, muda: (ResumoChat) -> ResumoChat) {
        chats = chats.filter { it.galera != galera } + muda(chatDe(galera) ?: ResumoChat(galera, 0, false))
    }

    /** O chat está aberto: o servidor já marcou como lido. */
    fun chatLido(galera: String?) = mudarChat(galera) { it.copy(naoLidas = 0) }

    /** Liga ou desliga a notificação do chat; devolve o texto para mostrar. */
    suspend fun silenciar(galera: String?, sim: Boolean): String {
        val chave = guardado.chave ?: return "Entre na sua conta primeiro."
        return try {
            painel.silenciarChat(chave, galera, sim)
            mudarChat(galera) { it.copy(silenciada = sim) }
            if (sim) "Chat silenciado. As mensagens continuam chegando, sem notificação." else "Você volta a receber as notificações do chat."
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            "Não deu para mudar agora. Tente de novo."
        }
    }

    /** Código de um convite aberto por link, esperando a pessoa aceitar (sobrevive ao login). */
    var convite: String? by mutableStateOf(null)

    /**
     * Faz uma ação de galera e relê a conta; devolve o texto do erro, ou null se deu certo.
     * No escopo do ViewModel: a janela que chamou some assim que a galera muda, e não pode cancelar a releitura.
     */
    private suspend fun naGalera(acao: suspend (chave: String) -> Unit): String? = viewModelScope.async { fazerNaGalera(acao) }.await()

    private suspend fun fazerNaGalera(acao: suspend (chave: String) -> Unit): String? {
        val chave = guardado.chave ?: return "Entre na sua conta primeiro."
        try {
            acao(chave)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Recusado) {
            return e.message
        } catch (_: MuitosPedidos) {
            return "Muitas tentativas. Espere um pouco e tente de novo."
        } catch (_: SemPermissao) {
            return "Só quem criou a galera pode fazer isso."
        } catch (_: Exception) {
            return "Não deu para falar com o servidor. Tente de novo."
        }
        lerEstado(chave)
        return null
    }

    suspend fun criarGalera(nome: String): String? = naGalera { abrirGalera(painel.criarGalera(it, nome).id) }

    suspend fun entrarGalera(codigo: String): String? = naGalera { abrirGalera(painel.entrarGalera(it, codigo)) }

    suspend fun trocarCodigo(g: Galera): String? = naGalera { painel.mudarGalera(it, "trocar", g.id) }

    suspend fun removerDaGalera(g: Galera, conta: String): String? = naGalera { painel.removerDaGalera(it, g.id, conta) }

    suspend fun passarGalera(g: Galera, conta: String): String? = naGalera { painel.passarGalera(it, g.id, conta) }

    /** Sai da galera ou, se foi a pessoa que criou, apaga. */
    suspend fun largarGalera(g: Galera): String? = naGalera {
        painel.mudarGalera(it, if (g.minha) "apagar" else "sair", g.id)
        galeras = galeras - g
        abrirGalera(escolherGalera(null, contaAtiva, galeras)?.id)
    }

    /** O convite para mostrar antes de aceitar, ou o texto do erro. */
    suspend fun verConvite(codigo: String): Pair<ConviteGalera?, String?> {
        var visto: ConviteGalera? = null
        val erro = naGalera { visto = painel.verConvite(it, codigo) }
        return visto to erro
    }

    /** Quem pediu para entrar na Galera, para quem administra responder (vazio para os outros). */
    var esperando by mutableStateOf(emptyList<ContaNova>())
        private set

    /** Aprova ou recusa [conta]; devolve o texto para mostrar. Se falhar, ela continua na lista. */
    suspend fun decidir(conta: ContaNova, aprovar: Boolean): String {
        val chave = guardado.chave ?: return "Entre na sua conta primeiro."
        return try {
            val valeu = painel.decidirConta(chave, conta.id, aprovar)
            esperando = esperando - conta
            when {
                !valeu -> "Já tinham decidido sobre ${conta.nome}."
                aprovar -> "${conta.nome} entrou na Galera."
                else -> "${conta.nome} ficou de fora."
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: SemPermissao) {
            esperando = emptyList()
            "Sua conta não pode aprovar."
        } catch (_: Exception) {
            "Não deu para salvar agora. Tente de novo."
        }
    }

    /** Depois do login e a cada volta ao app: registra este celular no painel (para receber os avisos empurrados) e vê se a conta pode avisar. */
    fun prepararAvisos() {
        val chave = guardado.chave ?: return
        viewModelScope.launch {
            registrarDispositivo(getApplication(), painel, chave)
            lerEstado(chave)
        }
    }

    private suspend fun lerEstado(chave: String) {
        val estado = try {
            painel.estado(chave)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
        podeNotificar = estado?.podeNotificar == true
        if (estado != null) {
            contaAtiva = estado.ativo
            pediuGalera = estado.pediu
            esperando = estado.esperando
            galeras = estado.galeras
            chats = estado.chats
            abrirGalera(escolherGalera(galeraId, estado.ativo, estado.galeras)?.id)
        }
    }

    /** O botão "Avisar atualização": pede ao servidor o aviso para todos; devolve o texto para mostrar. */
    suspend fun avisarAtualizacaoAoGrupo(): String {
        val chave = guardado.chave ?: return "Entre na sua conta primeiro."
        return try {
            painel.avisarAtualizacao(chave)
            "Aviso enviado. Chega nos celulares em até 1 minuto."
        } catch (e: CancellationException) {
            throw e
        } catch (_: SemPermissao) {
            "Sua conta não pode mandar esse aviso."
        } catch (_: MuitosPedidos) {
            "Já pediram um aviso agora há pouco. Espere um minuto."
        } catch (_: Exception) {
            "Não deu para enviar agora. Tente de novo."
        }
    }

    /** "Entrar no site": libera o site que mostra o [codigo]; devolve o texto para mostrar. */
    suspend fun entrarNoSite(codigo: String): String {
        val chave = guardado.chave ?: return "Entre na sua conta primeiro."
        return try {
            painel.loginSite(chave, codigo)
            "Pronto! O site já abriu o seu perfil."
        } catch (e: CancellationException) {
            throw e
        } catch (_: CodigoVencido) {
            "Esse código venceu. Gere outro no site."
        } catch (_: SemPermissao) {
            "O QR code é só para quem já está em alguma galera. No site, use Entrar com a conta Riot."
        } catch (_: MuitosPedidos) {
            "Muitas tentativas. Espere 10 minutos."
        } catch (_: Exception) {
            "Não deu para entrar agora. Tente de novo."
        }
    }

    private var conferindo404 = false

    /**
     * O painel respondeu 404 para a chave. Um 404 passageiro não pode custar o login: confere de novo depois de um
     * instante e só apaga se continuar 404. Se a conferência der certo, recarrega as abas e nada se perde.
     */
    fun contaRemovida() {
        val chave = guardado.chave
        if (chave == null) {
            esquecerConta("sem chave guardada")
            tela = Tela.Login(MSG_CONTA_REMOVIDA)
            return
        }
        if (conferindo404) return
        conferindo404 = true
        viewModelScope.launch {
            try {
                delay(2_000)
                val continua = try {
                    painel.estado(chave)
                    false
                } catch (e: CancellationException) {
                    throw e
                } catch (_: ContaNaoEncontrada) {
                    true
                } catch (_: Exception) {
                    false
                }
                if (continua) {
                    esquecerConta("o painel não reconhece a chave (404 confirmado)")
                    tela = Tela.Login(MSG_CONTA_REMOVIDA)
                } else {
                    diagnostico.registrar("404 do painel ignorado: a conferência deu certo")
                    sessaoLoja++ // recarrega as abas
                }
            } finally {
                conferindo404 = false
            }
        }
    }

    /** "Desconectar deste celular": esquece tudo e volta ao login. */
    fun desconectar() {
        esquecerConta("você tocou em Desconectar deste celular")
        tela = Tela.Login()
    }

    /**
     * Caminho único de "esquecer a conta": para as abas (sessões da Riot em memória),
     * apaga ssid/chave/nome e a última loja do widget, e redesenha o widget vazio.
     * A lista de desejos fica: não é dado da conta.
     */
    private fun esquecerConta(motivo: String) {
        diagnostico.registrar("login apagado: $motivo")
        podeNotificar = false
        esperando = emptyList()
        pediuGalera = false
        contaAtiva = true
        galeras = emptyList()
        chats = emptyList()
        pararAbas()
        guardado.limpar()
        galeraId = null
        cacheLoja.limpar()
        aba = Aba.Loja
        val app = getApplication<Application>()
        esquecerAvisosDoChat(app)
        viewModelScope.launch {
            try {
                esquecerWidget(app)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // Sem conseguir apagar, o widget só mostra a loja velha; nada de sessão nele.
            }
        }
    }

    /** Abre a tela da skin ([nivel1] = uuid do nível 1); qualquer aba pode chamar. */
    fun aoAbrirSkin(nivel1: String) {
        val atual = tela
        tela = Tela.Skin(nivel1.lowercase(), if (atual is Tela.Skin) atual.anterior else atual)
    }

    /** Sai da tela da skin para a tela de onde veio. */
    fun fecharSkin() {
        (tela as? Tela.Skin)?.let { tela = it.anterior }
    }

    /** Abre a inspeção de um acessório da loja. */
    fun aoAbrirAcessorio(id: String, tipo: String, preco: Int?) {
        val atual = tela
        val anterior = when (atual) {
            is Tela.Skin -> atual.anterior
            is Tela.Acessorio -> atual.anterior
            else -> atual
        }
        tela = Tela.Acessorio(id.lowercase(), tipo.lowercase(), preco, anterior)
    }

    /** Sai da inspeção do acessório para a tela de onde veio. */
    fun fecharAcessorio() {
        (tela as? Tela.Acessorio)?.let { tela = it.anterior }
    }

    /** Voltar do login de reconexão para a loja (sem chave não há para onde voltar). */
    val podeVoltarDoLogin: Boolean get() = guardado.chave != null

    fun voltar() {
        tela = telaInicial(guardado.chave, guardado.nome)
    }

    /** Pergunta uma vez por abertura do app se há versão nova; falhas só deixam a faixa escondida. */
    fun verificarAtualizacao() {
        if (atualizacaoVerificada) return
        atualizacaoVerificada = true
        viewModelScope.launch {
            atualizacao.verificar(BuildConfig.VERSION_CODE)?.let {
                estadoAtualizacao = EstadoAtualizacao.Disponivel(it)
            }
        }
    }

    /**
     * Toque na faixa: sem permissão para instalar apps, abre a tela do Android para isso
     * (a pessoa volta e toca de novo); com permissão, baixa o APK e abre o instalador.
     */
    fun atualizar() {
        val versao = (estadoAtualizacao as? EstadoAtualizacao.Disponivel)?.versao ?: return
        val app = getApplication<Application>()
        if (!podeInstalar(app)) {
            estadoAtualizacao = EstadoAtualizacao.Disponivel(versao, MSG_PERMITIR_INSTALAR)
            try {
                pedirPermissaoInstalar(app)
            } catch (_: Exception) {
                // Sem a tela de permissão neste aparelho: a linha de aviso já explica o que fazer.
            }
            return
        }
        estadoAtualizacao = EstadoAtualizacao.Baixando(versao)
        viewModelScope.launch {
            estadoAtualizacao = try {
                val apk = atualizacao.baixar(arquivoApk(app))
                abrirInstalador(app, apk)
                EstadoAtualizacao.Disponivel(versao)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                EstadoAtualizacao.Disponivel(versao, MSG_FALHA_ATUALIZACAO)
            }
        }
    }

    fun aoSsid(ssid: String) {
        tela = Tela.Carregando
        val chave = guardado.chave
        viewModelScope.launch {
            tela = try {
                val (_, renovado) = riot.buscarLoja(ssid)
                if (chave == null) {
                    // Login livre: o painel acha (ou cria) a conta pelo puuid da Riot.
                    val r = painel.entrar(renovado)
                    guardado.chave = r.chave
                    guardado.nome = r.nome
                    guardado.ssid = renovado
                    sessaoLoja++
                    Tela.Loja(r.nome)
                } else {
                    val nome = painel.atualizar(chave, renovado)
                    guardado.nome = nome
                    guardado.ssid = renovado
                    sessaoLoja++
                    Tela.Loja(nome)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: ContaNaoEncontrada) {
                esquecerConta("404 ao entrar de novo na Riot")
                Tela.Login(MSG_CONTA_REMOVIDA)
            } catch (e: Exception) {
                // Não loga a exceção: a mensagem pode carregar dados sensíveis.
                telaDeErroNoLogin(e, novoLogin = chave == null)
            }
        }
    }
}

class MainActivity : ComponentActivity() {
    private val fluxo: Fluxo by viewModels()
    private var saiuEm = 0L

    private companion object {
        var jaAbriuNesteProcesso = false
    }

    /** O app já estava aberto quando a pessoa tocou no link do convite. */
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        abrirPeloIntent(intent)
    }

    /** Link de convite ou toque na notificação do chat. */
    private fun abrirPeloIntent(intent: Intent) {
        codigoDoLink(intent.dataString)?.let { fluxo.convite = it }
        intent.getStringExtra(EXTRA_CONVERSA)?.let { fluxo.abrirConversa(it.ifEmpty { null }) }
    }

    override fun onStart() {
        super.onStart()
        // Voltou depois de um tempo fora (mais de 30 s): a abertura toca de novo.
        if (saiuEm != 0L && SystemClock.elapsedRealtime() - saiuEm > 30_000L) pedirAbertura()
        // Ao voltar, o Android mostra uma foto da última tela antes de o app desenhar; sem ela, usa o fundo escuro do tema,
        // igual ao da abertura. shortcut: só do Android 13 em diante, antes disso não há como desligar a foto.
        if (Build.VERSION.SDK_INT >= 33) setRecentsScreenshotEnabled(!efeitosLigados)
    }

    override fun onStop() {
        super.onStop()
        saiuEm = SystemClock.elapsedRealtime()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        carregarEfeitos(this)
        if (savedInstanceState == null) abrirPeloIntent(intent)
        // Abertura animada na abertura do app (uma vez por processo; girar a tela não repete).
        if (!jaAbriuNesteProcesso) {
            jaAbriuNesteProcesso = true
            pedirAbertura()
        }
        try {
            agendarAvisoDesejos(this)
        } catch (_: Exception) {
            // Sem WorkManager não há aviso diário; o resto do app segue igual.
        }
        setContent {
            TemaLoja(fluxo.modoTema) {
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    Box(Modifier.safeDrawingPadding()) { App(fluxo) }
                    // Na mesma janela e por cima: numa janela separada (Dialog), as telas apareciam antes da animação.
                    if (aberturaPedida.value) AberturaAoAbrir { aberturaPedida.value = false }
                }
            }
        }
    }
}

@Composable
fun App(fluxo: Fluxo) {
    // Notas da versão: aparecem uma vez para quem acabou de atualizar.
    // A nota de novidades espera a abertura animada acabar.
    NovidadesAoAbrir(liberado = !aberturaPedida.value)
    // Os view models das abas vivem na Activity; criados aqui (fora do `when`) para o
    // "esquecer a conta" conseguir pará-los de qualquer tela.
    val loja: LojaViewModel = viewModel {
        LojaViewModel(
            fluxo.riot, fluxo.catalogo, fluxo.painel, fluxo.guardado, fluxo::contaRemovida,
            aoLojaPronta = { p ->
                guardarParaWidget(fluxo.getApplication<Application>(), fluxo.guardado.nome ?: "", p.loja, p.skins)
            },
            cache = fluxo.cacheLoja,
        )
    }
    val colecao: ColecaoViewModel = viewModel {
        ColecaoViewModel(
            fluxo.riot,
            lerSsid = { fluxo.guardado.ssid },
            guardarSsid = { fluxo.guardado.ssid = it },
            sessaoAtual = { loja.sessao },
        )
    }
    val historico: HistoricoViewModel = viewModel {
        HistoricoViewModel(fluxo.painel, lerChave = { fluxo.guardado.chave }, aoContaRemovida = fluxo::contaRemovida)
    }
    val galera: GaleraViewModel = viewModel {
        GaleraViewModel(fluxo.painel, lerChave = { fluxo.guardado.chave }, aoContaRemovida = fluxo::contaRemovida, lerGalera = { fluxo.galeraId })
    }
    val chat: ChatViewModel = viewModel {
        ChatViewModel(fluxo.painel, lerChave = { fluxo.guardado.chave }, aoContaRemovida = fluxo::contaRemovida)
    }
    val estatisticas: EstatisticasViewModel = viewModel {
        EstatisticasViewModel(
            fluxo.painel,
            lerChave = { fluxo.guardado.chave },
            membrosConhecidos = { (galera.estado.value as? EstadoGalera.Pronto)?.membros },
            lerGalera = { fluxo.galeraId },
        )
    }
    val perfil: PerfilViewModel = viewModel {
        PerfilViewModel(
            fluxo.riot,
            fluxo.catalogo,
            lerSsid = { fluxo.guardado.ssid },
            guardarSsid = { fluxo.guardado.ssid = it },
            sessaoAtual = { loja.sessao },
            carteiraDaLoja = { (loja.estado.value as? EstadoLoja.Pronta)?.carteira },
            aoLerElo = { elo, tiers, ultimoRr -> guardarEloParaWidget(fluxo.getApplication<Application>(), elo, tiers, ultimoRr) },
        )
    }
    // Nick + loadout (card e skins equipadas): uma vez por login, compartilhado pelas abas.
    val jogador: JogadorViewModel = viewModel {
        JogadorViewModel(
            fluxo.riot,
            fluxo.catalogo,
            lerSsid = { fluxo.guardado.ssid },
            guardarSsid = { fluxo.guardado.ssid = it },
            sessaoAtual = { loja.sessao },
        )
    }
    // Estado de cada aba (busca, rolagem) sobrevive à ida para a tela da skin e à troca de aba.
    val abasSalvas = rememberSaveableStateHolder()
    DisposableEffect(fluxo, loja, colecao, perfil, historico, galera, chat, estatisticas, jogador, abasSalvas) {
        fluxo.pararAbas = {
            loja.parar()
            colecao.parar()
            perfil.parar()
            historico.parar()
            galera.parar()
            chat.parar()
            estatisticas.parar()
            jogador.parar()
            Aba.entries.forEach { abasSalvas.removeState(it.name) }
        }
        onDispose { fluxo.pararAbas = {} }
    }
    when (val t = fluxo.tela) {
        is Tela.Login -> {
            BackHandler(enabled = fluxo.podeVoltarDoLogin) { fluxo.voltar() }
            LoginTela(fluxo::aoSsid, t.erro)
        }
        Tela.Carregando -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
        }
        is Tela.Loja -> {
            LaunchedEffect(Unit) { fluxo.verificarAtualizacao() }
            // Registra o celular para os avisos empurrados e vê o que mudou na conta (aprovada, ou com gente para aprovar).
            LifecycleResumeEffect(fluxo.sessaoLoja) {
                fluxo.prepararAvisos()
                onPauseOrDispose {}
            }
            if (!fluxo.contaAtiva) {
                // Acabou de ser aprovada: a Galera, recusada até agora, carrega sozinha.
                DisposableEffect(Unit) {
                    onDispose { if (fluxo.contaAtiva && fluxo.guardado.chave != null) galera.recarregar() }
                }
            }
            fluxo.convite?.let { codigo ->
                ConviteDialogo(codigo, fluxo::verConvite, fluxo::entrarGalera) { entrou ->
                    fluxo.convite = null
                    if (entrou) fluxo.escolherAba(Aba.Galera)
                }
            }
            val pedirAviso = lembrarPedidoDeAviso(fluxo)
            // Os avisos (loja, mercado, login, atualização) precisam da permissão: pede uma vez ao abrir a loja.
            LaunchedEffect(Unit) { pedirAviso() }
            BackHandler(enabled = fluxo.aba != Aba.Loja) { fluxo.escolherAba(Aba.Loja) }
            val estadoLoja by loja.estado.collectAsState()
            val estadoColecao by colecao.estado.collectAsState()
            // Coleção: uma vez por login, depois que a loja abriu a sessão (ou ao abrir a aba).
            val lojaPronta = estadoLoja is EstadoLoja.Pronta
            // A loja do cache já aparece, mas só a que a Riot confirmou tem a sessão aberta para as outras telas usarem.
            val sessaoViva = lojaPronta && (estadoLoja as EstadoLoja.Pronta).doCache.not()
            LaunchedEffect(fluxo.sessaoLoja, sessaoViva, fluxo.aba) {
                if (sessaoViva || fluxo.aba == Aba.Colecao) colecao.carregar(fluxo.sessaoLoja)
            }
            // Já na abertura, enquanto a animação toca: Perfil, Galera e estatísticas, para as abas abrirem prontas.
            LaunchedEffect(fluxo.sessaoLoja, sessaoViva) {
                if (sessaoViva) {
                    perfil.carregar(fluxo.sessaoLoja)
                    galera.carregar(fluxo.sessaoLoja)
                    estatisticas.carregar(fluxo.sessaoLoja)
                }
            }
            // Catálogo (nomes e imagens) aquecido em paralelo, para Coleção e Perfil não esperarem por ele.
            LaunchedEffect(Unit) {
                runCatching {
                    coroutineScope {
                        launch { fluxo.catalogo.detalhes() }
                        launch { fluxo.catalogo.armas() }
                        launch { fluxo.catalogo.acessorios() }
                        launch { fluxo.catalogo.tiers() }
                        launch { fluxo.catalogo.mapas() }
                        launch { fluxo.catalogo.agentes() }
                    }
                }
            }
            // Topo (nick + card): depois que a loja abriu a sessão, ou ao abrir outra aba que usa.
            LaunchedEffect(fluxo.sessaoLoja, sessaoViva, fluxo.aba) {
                if (sessaoViva || fluxo.aba != Aba.Loja) jogador.carregar(fluxo.sessaoLoja)
            }
            val estadoJogador by jogador.estado.collectAsState()
            val idsColecao = (estadoColecao as? EstadoColecao.Pronta)?.ids ?: emptySet()
            Abas(fluxo.aba, fluxo.totalNaoLidas, fluxo::escolherAba) { aba ->
                ComCompartilhar(fluxo, chat, pode = aba != Aba.Galera) {
                abasSalvas.SaveableStateProvider(aba.name) {
                    when (aba) {
                        Aba.Loja -> {
                            // Cor/brilho da raridade de cada skin da loja; falha deixa vazio (sem brilho).
                            val raridadesLoja by produceState(emptyMap<String, Raridade>()) {
                                value = try {
                                    val tiers = fluxo.catalogo.tiersConteudo()
                                    fluxo.catalogo.detalhes().mapNotNull { (id, s) -> raridadeDe(s, tiers)?.let { id.lowercase() to it } }.toMap()
                                } catch (e: CancellationException) {
                                    throw e
                                } catch (_: Exception) {
                                    emptyMap()
                                }
                            }
                            LaunchedEffect(fluxo.sessaoLoja) { historico.carregar(fluxo.sessaoLoja) }
                            val lojasGuardadas by historico.estado.collectAsState()
                            LojaTela(
                                t.nome,
                                loja,
                                fluxo.sessaoLoja,
                                fluxo.estadoAtualizacao,
                                fluxo::atualizar,
                                fluxo::reconectar,
                                fluxo::aoAbrirSkin,
                                { id, tipo, preco -> fluxo.aoAbrirAcessorio(id, tipo, preco) },
                                fluxo.listaDesejos,
                                idsColecao,
                                fluxo::desconectar,
                                nick = estadoJogador.nick,
                                cardUrl = estadoJogador.cardUrl,
                                taxaVp = fluxo.taxaVp,
                                aoConfiguracoes = fluxo::abrirConfiguracoes,
                                raridades = raridadesLoja,
                                historico = (lojasGuardadas as? EstadoHistorico.Pronto)?.dias.orEmpty(),
                            )
                        }
                        Aba.Miras -> {
                            val ctxMiras = LocalContext.current
                            val prosMiras = remember { lerPros(ctxMiras.assets.open("miras_pros.txt").bufferedReader().use { it.readText() }) }
                            val popularesMiras = remember { lerPopulares(ctxMiras.assets.open("miras_populares.txt").bufferedReader().use { it.readText() }) }
                            val guardaMiras = remember { MirasSalvas(prefsMiras(ctxMiras)) }
                            var salvasMiras by remember { mutableStateOf(guardaMiras.lista()) }
                            val guardaPixels = remember { PixelsSalvos(prefsMiras(ctxMiras)) }
                            var salvosPixels by remember { mutableStateOf(guardaPixels.lista()) }
                            val videosPixels = remember { lerVideosPixels(ctxMiras.assets.open("pixels_videos.txt").bufferedReader().use { it.readText() }) }
                            MirasTela(
                                prosMiras,
                                popularesMiras,
                                salvasMiras,
                                aoSalvar = { nome, codigo -> salvasMiras = guardaMiras.salvar(nome, codigo) },
                                aoRemover = { codigo -> salvasMiras = guardaMiras.remover(codigo) },
                                pixels = {
                                    PixelsTela(
                                        fluxo.catalogo,
                                        salvosPixels,
                                        aoSalvar = { p -> salvosPixels = guardaPixels.salvar(p) },
                                        aoRemover = { p -> salvosPixels = guardaPixels.remover(p) },
                                        videos = videosPixels,
                                    )
                                },
                            )
                        }
                        Aba.Colecao -> {
                            val pedirAviso = lembrarPedidoDeAviso(fluxo)
                            ColecaoTela(
                                estadoColecao,
                                estadoJogador.loadout,
                                fluxo.catalogo,
                                fluxo::aoAbrirSkin,
                                fluxo::reconectar,
                                { colecao.recarregar(); jogador.recarregar() },
                                fontePacotes = fluxo.catalogo,
                                carregarTipo = { tipo -> colecao.lerTipo(tipo) },
                                aoAbrirAcessorio = { id, tipoId -> fluxo.aoAbrirAcessorio(id, tipoId, null) },
                                // A lista de desejos agora é um chip da Coleção (Armas, Linhas, Desejos).
                                desejos = { cabecalho ->
                                    DesejosTela(
                                        fluxo.listaDesejos,
                                        fluxo.catalogo,
                                        fluxo.catalogo,
                                        fluxo::aoAbrirSkin,
                                        aoAlternar = { id ->
                                            val marcando = id.lowercase() !in fluxo.listaDesejos
                                            fluxo.alternarDesejo(id)
                                            if (marcando) pedirAviso()
                                        },
                                        aoDesejarPacote = { ids -> if (fluxo.desejarPacote(ids)) pedirAviso() },
                                        fontePrecos = fluxo.catalogo,
                                        taxaVp = fluxo.taxaVp,
                                        cabecalho = cabecalho,
                                    )
                                },
                            )
                        }
                        Aba.Galera -> Box(Modifier.fillMaxSize()) {
                            // Uma vez por abertura do app (ou login novo), quando a aba é aberta.
                            LaunchedEffect(fluxo.sessaoLoja, fluxo.galeraId) { galera.carregar(fluxo.sessaoLoja) }
                            // As não lidas também, para quem deixa o app aberto e vai e volta entre as abas.
                            LaunchedEffect(Unit) { fluxo.prepararAvisos() }
                            var anexando by remember { mutableStateOf(false) }
                            LifecycleResumeEffect(Unit) {
                                galera.atualizar()
                                onPauseOrDispose {}
                            }
                            val estadoGalera by galera.estado.collectAsState()
                            GaleraTela(
                                estadoGalera,
                                fluxo.catalogo,
                                fluxo.catalogo,
                                fluxo.catalogo,
                                fluxo::aoAbrirSkin,
                                {
                                    fluxo.prepararAvisos() // pode ter saído da galera
                                    galera.recarregar()
                                },
                                galera::partidasDe,
                                { id, rr, puuid -> perfil.partida(id, rr, puuid) },
                                solicitacoes = fluxo.esperando.takeIf { fluxo.podeNotificar },
                                aoDecidir = { conta, aprovar ->
                                    // Quem entrou aparece no ranking na hora.
                                    fluxo.decidir(conta, aprovar).also { if (aprovar) galera.recarregar() }
                                },
                                topo = { abrirSolicitacoes ->
                                    TopoGaleras(fluxo, (estadoGalera as? EstadoGalera.Pronto)?.membros.orEmpty(), galera::recarregar, abrirSolicitacoes)
                                },
                                naoLidas = fluxo.naoLidas(fluxo.galeraId),
                                abrirNoChat = fluxo.conversaPedida,
                                aoAbrirNoChat = { fluxo.conversaPedida = false },
                                chat = { cat, toques, voltarAoRanking ->
                                    val membros = (estadoGalera as? EstadoGalera.Pronto)?.membros.orEmpty()
                                    ChatTela(
                                        chat,
                                        fluxo.galeraId,
                                        membros,
                                        cat,
                                        toques,
                                        aoLer = { fluxo.chatLido(fluxo.galeraId) },
                                        aoSair = {
                                            voltarAoRanking()
                                            fluxo.prepararAvisos()
                                            galera.recarregar()
                                        },
                                        aoAnexar = { anexando = true },
                                    )
                                    if (anexando) {
                                        val maestria by perfil.maestria.collectAsState()
                                        AnexarAoChat(
                                            FontesDoAnexo(
                                                loja = (estadoLoja as? EstadoLoja.Pronta)?.let(::opcoesDaLoja).orEmpty(),
                                                maestria = when (val m = maestria) {
                                                    is EstadoMaestria.Pronta -> m.lista.filter { (it.maestria ?: 0) > 0 }.map {
                                                        Opcao(nomeAgente(cat.agentes[it.agente]), "Maestria ${it.maestria}", cat.agentes[it.agente]?.icone, mapOf("tipo" to "maestria", "agente" to it.agente, "nivel" to it.maestria!!))
                                                    }
                                                    EstadoMaestria.Carregando -> null
                                                    else -> emptyList()
                                                },
                                                aoPedirMaestria = perfil::carregarMaestria,
                                                partidas = {
                                                    eu(membros)?.let { galera.partidasDe(it.id) }.orEmpty().map(::doServidor).sortedByDescending { it.inicio ?: 0L }.take(15).map { opcaoPartida(it, cat) }
                                                },
                                            ),
                                            aoFechar = { anexando = false },
                                        ) { campos ->
                                            anexando = false
                                            chat.enviar(campos)
                                        }
                                    }
                                },
                            )
                            if (!fluxo.contaAtiva && fluxo.galeraId == null) SemGalera(fluxo)
                        }
                        Aba.Perfil -> {
                            // Só ao abrir a aba: são ~12 chamadas à Riot; uma vez por login.
                            LaunchedEffect(fluxo.sessaoLoja) { perfil.carregar(fluxo.sessaoLoja) }
                            val estadoPerfil by perfil.estado.collectAsState()
                            // Nicks do bot nas partidas: a galera carrega (uma vez por login) também por aqui.
                            LaunchedEffect(fluxo.sessaoLoja, fluxo.galeraId) { galera.carregar(fluxo.sessaoLoja) }
                            val estadoGaleraPerfil by galera.estado.collectAsState()
                            val nicksBot = remember(estadoGaleraPerfil) {
                                nicksDe((estadoGaleraPerfil as? EstadoGalera.Pronto)?.membros.orEmpty())
                            }
                            // "Quanto já gastei": só com a coleção carregada; falha esconde o cartão.
                            val gastoVp by produceState<Int?>(null, estadoColecao) {
                                val ids = (estadoColecao as? EstadoColecao.Pronta)?.ids
                                value = if (ids == null) null else try {
                                    // Sem a lista do passe não dá para excluir as skins dele: falha esconde o cartão.
                                    val passe = fluxo.catalogo.niveisDePasse()
                                    estimarGasto(ids, fluxo.catalogo.detalhes(), fluxo.catalogo.precos(), passe)
                                } catch (e: CancellationException) {
                                    throw e
                                } catch (_: Exception) {
                                    null
                                }
                            }
                            // Partidas do servidor: uma vez por login, assim que o Perfil abre (o Resumo e as abas usam).
                            LaunchedEffect(fluxo.sessaoLoja) { estatisticas.carregar(fluxo.sessaoLoja) }
                            val estadoEstatisticasPerfil by estatisticas.estado.collectAsState()
                            val partidasAppPerfil = (estadoPerfil.partidas as? EstadoPartidas.Prontas)
                                ?.detalhes?.values?.filterNotNull().orEmpty()
                            val partidasStat = remember(estadoEstatisticasPerfil, partidasAppPerfil) {
                                juntarPartidas(
                                    (estadoEstatisticasPerfil as? EstadoEstatisticas.Pronto)?.servidor.orEmpty(),
                                    partidasAppPerfil,
                                    System.currentTimeMillis(),
                                    dias = null,
                                )
                            }
                            val estadoAtoPerfil by perfil.ato.collectAsState()
                            // Nomes de atos, mapas e agentes para a lista de partidas por ato; falha deixa vazio.
                            val atosPerfil by produceState(emptyMap<String, br.lojavava.loja.Ato>()) {
                                value = try { fluxo.catalogo.atos() } catch (e: CancellationException) { throw e } catch (_: Exception) { emptyMap() }
                            }
                            val mapasPerfil by produceState(emptyMap<String, br.lojavava.perfil.MapaInfo>()) {
                                value = try { fluxo.catalogo.mapas() } catch (e: CancellationException) { throw e } catch (_: Exception) { emptyMap() }
                            }
                            val agentesPerfil by produceState(emptyMap<String, br.lojavava.perfil.AgenteInfo>()) {
                                value = try { fluxo.catalogo.agentes() } catch (e: CancellationException) { throw e } catch (_: Exception) { emptyMap() }
                            }
                            PerfilTela(
                                estadoPerfil,
                                (estadoLoja as? EstadoLoja.Pronta)?.carteira,
                                fluxo::reconectar,
                                perfil::recarregar,
                                nome = nomeTopo(estadoJogador.nick, t.nome, padrao = "Perfil"),
                                cardUrl = estadoJogador.cardUrl,
                                meuNick = estadoJogador.nick,
                                nicksBot = nicksBot,
                                historico = { aoVoltar ->
                                    // Uma vez por abertura do app (ou login novo), quando o histórico é aberto.
                                    LaunchedEffect(fluxo.sessaoLoja) { historico.carregar(fluxo.sessaoLoja) }
                                    val estadoHistorico by historico.estado.collectAsState()
                                    HistoricoTela(
                                        estadoHistorico,
                                        fluxo.catalogo,
                                        fluxo::aoAbrirSkin,
                                        historico::recarregar,
                                        aoVoltar,
                                    )
                                },
                                partidasStat = partidasStat,
                                aoEscolherModo = perfil::carregarModo,
                                ato = estadoAtoPerfil,
                                carregarAto = perfil::carregarAto,
                                atos = atosPerfil,
                                mapas = mapasPerfil,
                                agentes = agentesPerfil,
                                abrirPartida = perfil::partida,
                                estatisticas = { aba, modo, doAto, aoSubtela ->
                                    EstatisticasTela(
                                        estadoEstatisticasPerfil,
                                        partidasAppPerfil,
                                        fluxo.catalogo,
                                        aba,
                                        modo,
                                        doAto,
                                        aoSubtela,
                                        fonteLoja = fluxo.catalogo,
                                        fonteCards = fluxo.catalogo,
                                        abrirPartida = perfil::partida,
                                        meuNick = estadoJogador.nick,
                                        maestria = { agente, voltar -> Maestria(fluxo, perfil, partidasStat, agente, voltar) },
                                    )
                                },
                                temporada = { aoVoltar ->
                                    LaunchedEffect(fluxo.sessaoLoja) { estatisticas.carregar(fluxo.sessaoLoja) }
                                    val estadoEstatisticas by estatisticas.estado.collectAsState()
                                    val partidasApp = (estadoPerfil.partidas as? EstadoPartidas.Prontas)
                                        ?.detalhes?.values?.filterNotNull().orEmpty()
                                    val estadoAto by perfil.ato.collectAsState()
                                    TemporadaTela(estadoEstatisticas, partidasApp, fluxo.catalogo, estadoAto, perfil::carregarAto, aoVoltar)
                                },
                                gasto = gastoVp?.let { textoGasto(it, fluxo.taxaVp) },
                                maestria = { aoVoltar -> Maestria(fluxo, perfil, partidasStat, null, aoVoltar) },
                            )
                        }
                    }
                }
                }
            }
        }
        is Tela.Skin -> {
            BackHandler { fluxo.fecharSkin() }
            Box(Modifier.fillMaxSize().entradaLateral(t.nivel1)) {
            SkinTela(
                t.nivel1,
                fluxo.catalogo,
                t.nivel1 in fluxo.listaDesejos,
                alternarDesejo(fluxo, t.nivel1),
                fluxo::fecharSkin,
                fontePrecos = fluxo.catalogo,
                taxaVp = fluxo.taxaVp,
            )
            }
        }
        is Tela.Configuracoes -> {
            BackHandler { fluxo.fecharConfiguracoes() }
            Box(Modifier.fillMaxSize().entradaLateral("config")) {
            ConfiguracoesTela(fluxo.taxaVp, fluxo::mudarTaxa, fluxo::fecharConfiguracoes) {
                SecaoAvisos(avisosConfig(LocalContext.current))
                val ctxEfeitos = LocalContext.current
                SecaoEfeitos(efeitosLigados) { definirEfeitos(ctxEfeitos, it) }
                SecaoNovidades()
                SecaoEntrarNoSite(fluxo::entrarNoSite)
                if (fluxo.podeNotificar) SecaoAvisarGrupo(fluxo::avisarAtualizacaoAoGrupo)
                SecaoDiagnostico(fluxo.diagnostico.ultimo())
                SecaoTema(fluxo.modoTema, fluxo::mudarTema)
                SecaoSobre()
            }
            }
        }
        is Tela.Acessorio -> {
            BackHandler { fluxo.fecharAcessorio() }
            Box(Modifier.fillMaxSize().entradaLateral(t.id)) { AcessorioTela(t.id, t.tipo, t.preco, fluxo.catalogo, fluxo::fecharAcessorio) }
        }
    }
}


/** Maestria dos agentes (do Perfil ou, com [agente], da tela do agente). */
@Composable
private fun Maestria(fluxo: Fluxo, perfil: PerfilViewModel, partidas: List<PartidaStat>, agente: String?, aoVoltar: () -> Unit) {
    val estado by perfil.maestria.collectAsState()
    MaestriaTela(
        estado, partidas, fluxo.catalogo, fluxo.catalogo,
        aoCarregar = perfil::carregarMaestria,
        aoTentar = perfil::recarregarMaestria,
        aoReconectar = fluxo::reconectar,
        aoVoltar = aoVoltar,
        agenteInicial = agente,
    )
}

/**
 * Marca/desmarca a skin. Na 1ª estrela (Android 13+) pede a permissão de notificação;
 * se a pessoa negar, a lista funciona igual, só sem o aviso.
 */
@Composable
private fun alternarDesejo(fluxo: Fluxo, nivel1: String): () -> Unit {
    val pedirAviso = lembrarPedidoDeAviso(fluxo)
    return {
        val marcando = nivel1 !in fluxo.listaDesejos
        fluxo.alternarDesejo(nivel1)
        if (marcando) pedirAviso()
    }
}

/** Chamar depois de marcar algo: pede a permissão de notificação uma vez só (Android 13+). */
@Composable
private fun lembrarPedidoDeAviso(fluxo: Fluxo): () -> Unit {
    val ctx = LocalContext.current
    val pedir = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    return {
        if (Build.VERSION.SDK_INT >= 33 && !fluxo.desejos.pediuPermissao &&
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            fluxo.desejos.pediuPermissao = true
            pedir.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }
}
