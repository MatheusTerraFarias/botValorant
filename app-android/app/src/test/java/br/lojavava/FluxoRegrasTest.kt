package br.lojavava

import br.lojavava.painel.LoginInvalido
import br.lojavava.painel.OutraContaRiot
import br.lojavava.riot.CookieExpirado
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.IOException

class FluxoRegrasTest {
    @Test
    fun semChaveAbreDiretoNoLoginSemConvite() {
        assertEquals(Tela.Login(), telaInicial(chave = null, nome = null))
    }

    @Test
    fun comChaveAbreALoja() {
        assertEquals(Tela.Loja("Zeus"), telaInicial(chave = "CHAVE", nome = "Zeus"))
        assertEquals(Tela.Loja(""), telaInicial(chave = "CHAVE", nome = null))
    }

    @Test
    fun loginRecusadoPeloPainelVoltaAoLoginComAviso() {
        assertEquals(
            Tela.Login("Não deu para entrar com essa conta. Tente de novo."),
            telaDeErroNoLogin(LoginInvalido(), novoLogin = true),
        )
    }

    @Test
    fun outraFalhaNoLoginNovoEhSemConexao() {
        assertEquals(
            Tela.Login("Sem conexão com o servidor, tente de novo"),
            telaDeErroNoLogin(IOException("x"), novoLogin = true),
        )
    }

    @Test
    fun riotRecusandoOCookieContinuaIgual() {
        assertEquals(Tela.Login(MSG_LOGIN_RECUSADO), telaDeErroNoLogin(CookieExpirado(), novoLogin = true))
        assertEquals(Tela.Login(MSG_LOGIN_RECUSADO), telaDeErroNoLogin(CookieExpirado(), novoLogin = false))
    }

    @Test
    fun falhaNaReconexaoMantemAMensagemDeSempre() {
        assertEquals(Tela.Login(MSG_FALHA), telaDeErroNoLogin(IOException("x"), novoLogin = false))
    }

    @Test
    fun reconectarComOutraContaRiotPedeAContaCerta() {
        assertEquals(
            Tela.Login("Essa é outra conta Riot. Entre com a conta Ana."),
            telaDeErroNoLogin(OutraContaRiot("Ana"), novoLogin = false),
        )
    }
}
