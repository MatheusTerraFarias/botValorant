package br.lojavava.ui

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.webkit.WebSettingsCompat
import androidx.webkit.WebViewFeature
import br.lojavava.riot.RiotUrls
import java.net.URI

private const val AVISO = "Entre com usuário e senha da Riot e marque \"Manter login\" (login pelo Google/Apple não funciona aqui)"

/**
 * User-Agent do WebView sem as marcas de WebView ("; wv" e "Version/4.0"),
 * para a página da Riot se comportar como no Chrome do celular.
 */
fun uaDeNavegador(ua: String): String =
    ua.replace("; wv", "").replace(Regex("""Version/\d+(\.\d+)* """), "")
private const val SEM_SSID = "Não consegui ler o login da Riot. Tente de novo."

/** Valor do cookie `ssid` num cabeçalho de cookies (`a=1; ssid=X; b=2`), ou null. */
fun extrairSsid(cookies: String?): String? =
    cookies?.split(';')
        ?.map { it.trim() }
        ?.firstOrNull { it.startsWith("ssid=") }
        ?.removePrefix("ssid=")
        ?.takeIf { it.isNotEmpty() }

/** A Riot terminou o login e mandou de volta para playvalorant.com. */
fun ehRetornoRiot(url: String?): Boolean {
    val host = try {
        url?.let { URI(it).host }
    } catch (_: Exception) {
        null
    } ?: return false
    return host == "playvalorant.com" || host.endsWith(".playvalorant.com")
}

/**
 * Página oficial de login da Riot num WebView. Quando a Riot redireciona para
 * playvalorant.com, lê o cookie `ssid` de auth.riotgames.com e chama [aoObterSsid].
 * Nenhum script é injetado na página.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun LoginTela(aoObterSsid: (String) -> Unit, erro: String? = null) {
    val callback by rememberUpdatedState(aoObterSsid)
    var aviso by remember(erro) { mutableStateOf(erro) }
    // Conta tentativas para recriar o WebView limpo ao tentar de novo.
    var tentativa by remember { mutableStateOf(0) }

    Column(Modifier.fillMaxSize()) {
        Surface(color = MaterialTheme.colorScheme.surface, modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(AVISO, style = MaterialTheme.typography.bodyMedium)
                aviso?.let { msg ->
                    Text(msg, color = MaterialTheme.colorScheme.error)
                    Button(onClick = {
                        aviso = null
                        tentativa++
                    }) { Text("Tentar de novo") }
                }
            }
        }

        key(tentativa) {
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { ctx ->
                    WebView(ctx).apply {
                        // Sem isso o WebView fica com altura "wrap_content" e a página
                        // calcula 100vh = 0, cortando o formulário da Riot.
                        layoutParams = ViewGroup.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT,
                        )
                        settings.javaScriptEnabled = true
                        settings.domStorageEnabled = true
                        settings.databaseEnabled = true
                        settings.userAgentString = uaDeNavegador(settings.userAgentString)
                        // Não mandar o cabeçalho X-Requested-With (nome do app) para a Riot.
                        if (WebViewFeature.isFeatureSupported(WebViewFeature.REQUESTED_WITH_HEADER_ALLOW_LIST)) {
                            WebSettingsCompat.setRequestedWithHeaderOriginAllowList(settings, emptySet())
                        }
                        // Permite inspecionar a página pelo PC (chrome://inspect) com depuração USB.
                        WebView.setWebContentsDebuggingEnabled(true)
                        var terminou = false
                        fun verificar(view: WebView, url: String?): Boolean {
                            if (!ehRetornoRiot(url)) return false
                            if (!terminou) {
                                terminou = true
                                view.stopLoading()
                                val cm = CookieManager.getInstance()
                                val ssid = extrairSsid(cm.getCookie("https://auth.riotgames.com"))
                                // O ssid fica só no Guardado (cifrado), não no banco de cookies do WebView.
                                cm.removeAllCookies(null)
                                if (ssid == null) aviso = SEM_SSID else callback(ssid)
                            }
                            return true
                        }
                        webViewClient = object : WebViewClient() {
                            override fun shouldOverrideUrlLoading(
                                view: WebView,
                                request: WebResourceRequest,
                            ): Boolean = verificar(view, request.url.toString())

                            override fun onPageStarted(view: WebView, url: String?, favicon: Bitmap?) {
                                verificar(view, url)
                            }
                        }
                        val cookies = CookieManager.getInstance()
                        cookies.setAcceptCookie(true)
                        cookies.setAcceptThirdPartyCookies(this, true)
                        cookies.removeAllCookies { loadUrl(RiotUrls().authorize) }
                    }
                },
                onRelease = { it.destroy() },
            )
        }
    }
}
