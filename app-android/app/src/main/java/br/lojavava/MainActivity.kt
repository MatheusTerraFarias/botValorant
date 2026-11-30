package br.lojavava

import android.app.Application
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import br.lojavava.dados.Guardado
import br.lojavava.painel.ContaNaoEncontrada
import br.lojavava.painel.ConviteInvalido
import br.lojavava.painel.PainelCliente
import br.lojavava.riot.CookieExpirado
import br.lojavava.riot.RiotCliente
import br.lojavava.ui.ConviteTela
import br.lojavava.ui.LoginTela
import br.lojavava.ui.TemaLoja
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient

const val MSG_CONVITE_INVALIDO = "Código inválido ou vencido. Peça outro ao Matheus."
const val MSG_CONTA_REMOVIDA = "Sua conta não está mais no painel. Peça um convite novo ao Matheus."
const val MSG_LOGIN_RECUSADO = "A Riot não aceitou o login. Tente de novo."
const val MSG_FALHA = "Não deu para falar com o servidor. Confira a internet e tente de novo."

/** Telas do app. A Task 6 troca o conteúdo de [Loja] pela `LojaTela`. */
sealed interface Tela {
    data class Convite(val erro: String? = null) : Tela
    data class Login(val erro: String? = null) : Tela
    data object Carregando : Tela
    data class Loja(val nome: String) : Tela
}

/**
 * Navegação e regras do fluxo convite → login → painel.
 * Sem chave guardada: Convite → Login → buscarLoja (teste) → conectar → Loja.
 * Com chave: Loja direto; [reconectar] → Login → buscarLoja → atualizar → Loja.
 */
class Fluxo(app: Application) : AndroidViewModel(app) {
    val guardado = Guardado(app)
    val http = OkHttpClient()
    val riot = RiotCliente(http)
    val painel = PainelCliente(http)

    var tela: Tela by mutableStateOf(
        if (guardado.chave != null) Tela.Loja(guardado.nome ?: "") else Tela.Convite(),
    )
        private set

    /** Código digitado, guardado só em memória até o `conectar`; null = reconexão. */
    private var codigo: String? = null

    fun aoCodigo(c: String) {
        codigo = c
        tela = Tela.Login()
    }

    /** Pede login de novo para quem já tem chave (cookie expirou). Usado pela Task 6. */
    fun reconectar() {
        codigo = null
        tela = Tela.Login()
    }

    /** O painel não reconhece mais a chave (404): apaga tudo e volta ao convite. */
    fun contaRemovida() {
        guardado.limpar()
        codigo = null
        tela = Tela.Convite(MSG_CONTA_REMOVIDA)
    }

    fun voltar() {
        tela = when {
            codigo != null -> Tela.Convite().also { codigo = null }
            guardado.chave != null -> Tela.Loja(guardado.nome ?: "")
            else -> Tela.Convite()
        }
    }

    fun aoSsid(ssid: String) {
        tela = Tela.Carregando
        viewModelScope.launch {
            tela = try {
                val (_, renovado) = riot.buscarLoja(ssid)
                val c = codigo
                val chave = guardado.chave
                when {
                    c != null -> {
                        val r = painel.conectar(c, renovado)
                        guardado.chave = r.chave
                        guardado.nome = r.nome
                        guardado.ssid = renovado
                        codigo = null
                        Tela.Loja(r.nome)
                    }
                    chave != null -> {
                        val nome = painel.atualizar(chave, renovado)
                        guardado.nome = nome
                        guardado.ssid = renovado
                        Tela.Loja(nome)
                    }
                    else -> Tela.Convite()
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: CookieExpirado) {
                Tela.Login(MSG_LOGIN_RECUSADO)
            } catch (_: ConviteInvalido) {
                codigo = null
                Tela.Convite(MSG_CONVITE_INVALIDO)
            } catch (_: ContaNaoEncontrada) {
                guardado.limpar()
                codigo = null
                Tela.Convite(MSG_CONTA_REMOVIDA)
            } catch (_: Exception) {
                // Não loga a exceção: a mensagem pode carregar dados sensíveis.
                Tela.Login(MSG_FALHA)
            }
        }
    }
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            TemaLoja {
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    Box(Modifier.safeDrawingPadding()) { App(viewModel()) }
                }
            }
        }
    }
}

@Composable
fun App(fluxo: Fluxo) {
    when (val t = fluxo.tela) {
        is Tela.Convite -> ConviteTela(t.erro, fluxo::aoCodigo)
        is Tela.Login -> {
            BackHandler { fluxo.voltar() }
            LoginTela(fluxo::aoSsid, t.erro)
        }
        Tela.Carregando -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
        }
        is Tela.Loja -> ConectadoTemporario(t.nome, fluxo::reconectar)
    }
}

/** Provisório até a Task 6 trazer a `LojaTela`. */
@Composable
private fun ConectadoTemporario(nome: String, aoReconectar: () -> Unit) {
    Column(
        Modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text("Conectado como $nome", style = MaterialTheme.typography.titleLarge)
        Button(onClick = aoReconectar) { Text("Entrar de novo na Riot") }
    }
}
