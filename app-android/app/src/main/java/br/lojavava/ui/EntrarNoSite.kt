package br.lojavava.ui

import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.codescanner.GmsBarcodeScannerOptions
import com.google.mlkit.vision.codescanner.GmsBarcodeScanning
import kotlinx.coroutines.launch

/** Código de 8 letras do site, digitado ("abcd-2345") ou lido do QR (`…/entrar#ABCD2345`); null se não for um. */
fun codigoDoSite(texto: String): String? =
    texto.substringAfterLast('#').uppercase().filter { it != '-' && !it.isWhitespace() }
        .takeIf { Regex("[A-Z2-9]{8}").matches(it) }

/**
 * Configurações > Entrar no site: lê o QR code (ou o código digitado) e, depois da confirmação, [aoEntrar] libera o
 * site nesta conta e devolve o texto do resultado. O leitor é do Google Play Services e não pede permissão de câmera.
 */
@Composable
fun SecaoEntrarNoSite(aoEntrar: suspend (String) -> String) {
    val ctx = LocalContext.current
    val escopo = rememberCoroutineScope()
    var codigo by remember { mutableStateOf<String?>(null) } // null = janela fechada
    var enviando by remember { mutableStateOf(false) }
    var abrindo by remember { mutableStateOf(false) } // na primeira vez o Google baixa o leitor antes de abrir
    fun avisar(msg: String) = Toast.makeText(ctx, msg, Toast.LENGTH_LONG).show()

    Surface(color = Cartao, shape = FormaCartaoPequeno) {
        Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Entrar no site", color = Texto, fontWeight = FontWeight.Bold, fontSize = 16.sp)
            Text(
                "Veja seu perfil no computador. Abra o site do HavenHub e leia o QR code que aparece lá.",
                color = TextoFraco,
                fontSize = 13.sp,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ChipCortado(if (enviando) "ENTRANDO…" else if (abrindo) "ABRINDO…" else "LER QR CODE", !enviando && !abrindo) {
                    if (!enviando && !abrindo) {
                        abrindo = true
                        val soQr = GmsBarcodeScannerOptions.Builder().setBarcodeFormats(Barcode.FORMAT_QR_CODE).build()
                        GmsBarcodeScanning.getClient(ctx, soQr).startScan()
                            .addOnSuccessListener { lido ->
                                val c = codigoDoSite(lido.rawValue.orEmpty())
                                if (c == null) avisar("Esse QR code não é do site do HavenHub.") else codigo = c
                            }
                            .addOnFailureListener { avisar("O leitor ainda não está pronto neste celular. Tente em instantes ou digite o código.") }
                            .addOnCompleteListener { abrindo = false }
                    }
                }
                ChipCortado("DIGITAR CÓDIGO", false) { if (!enviando) codigo = "" }
            }
        }
    }
    codigo?.let { digitado ->
        val valido = codigoDoSite(digitado)
        AlertDialog(
            onDismissRequest = { codigo = null },
            title = { Text("Entrar no site?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Só confirme se VOCÊ abriu o site agora. Quem estiver com esse código aberto vai ver o seu perfil.")
                    OutlinedTextField(
                        value = digitado,
                        onValueChange = { codigo = it.take(9) },
                        label = { Text("Código do site") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters, autoCorrectEnabled = false),
                    )
                }
            },
            confirmButton = {
                TextButton(enabled = valido != null, onClick = {
                    codigo = null
                    enviando = true
                    escopo.launch {
                        val msg = aoEntrar(valido!!)
                        enviando = false
                        avisar(msg)
                    }
                }) { Text("Entrar", color = if (valido != null) Destaque else TextoFraco) }
            },
            dismissButton = { TextButton(onClick = { codigo = null }) { Text("Cancelar", color = TextoFraco) } },
        )
    }
}
