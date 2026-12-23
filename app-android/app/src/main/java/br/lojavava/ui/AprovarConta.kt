package br.lojavava.ui

import android.widget.Toast
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.launch

/** Pergunta a quem administra se [nome], que pediu para entrar, é aceito na Galera. [aoDecidir] salva e devolve o texto do resultado. */
@Composable
fun AprovarConta(nome: String, aoDeixarParaDepois: () -> Unit, aoDecidir: suspend (aprovar: Boolean) -> String) {
    val ctx = LocalContext.current
    val escopo = rememberCoroutineScope()
    var salvando by remember { mutableStateOf(false) }
    fun decidir(aprovar: Boolean) {
        salvando = true
        escopo.launch {
            val msg = aoDecidir(aprovar)
            salvando = false
            Toast.makeText(ctx, msg, Toast.LENGTH_LONG).show()
        }
    }
    AlertDialog(
        onDismissRequest = { if (!salvando) aoDeixarParaDepois() },
        title = { Text("$nome quer entrar na Galera") },
        text = {
            Text("Se aprovar, a pessoa vê os dados da galera, entra no ranking e a loja dela vai para o grupo do WhatsApp. O nick pode ser igual ao de alguém: confirme com a pessoa antes.")
        },
        confirmButton = { TextButton({ decidir(true) }, enabled = !salvando) { Text("Aprovar", color = Destaque) } },
        dismissButton = {
            Row {
                TextButton(aoDeixarParaDepois, enabled = !salvando) { Text("Depois", color = TextoFraco) }
                TextButton({ decidir(false) }, enabled = !salvando) { Text("Recusar", color = AcentoVal) }
            }
        },
    )
}
