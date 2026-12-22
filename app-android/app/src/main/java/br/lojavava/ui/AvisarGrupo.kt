package br.lojavava.ui

import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch

/**
 * Configurações > Avisar o grupo (só aparece para quem tem permissão no servidor): o botão que empurra a notificação
 * "tem versão nova" para todos os celulares. [aoAvisar] faz o pedido e devolve o texto do resultado.
 */
@Composable
fun SecaoAvisarGrupo(aoAvisar: suspend () -> String) {
    val ctx = LocalContext.current
    val escopo = rememberCoroutineScope()
    var confirmando by remember { mutableStateOf(false) }
    var enviando by remember { mutableStateOf(false) }
    Surface(color = Cartao, shape = FormaCartaoPequeno) {
        Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Avisar o grupo", color = Texto, fontWeight = FontWeight.Bold, fontSize = 16.sp)
            Text(
                "Manda uma notificação para todos os celulares pedindo para atualizar o app. Só aparece para quem tem versão mais antiga.",
                color = TextoFraco,
                fontSize = 13.sp,
            )
            ChipCortado(if (enviando) "ENVIANDO…" else "AVISAR ATUALIZAÇÃO", !enviando) { if (!enviando) confirmando = true }
        }
    }
    if (confirmando) {
        AlertDialog(
            onDismissRequest = { confirmando = false },
            title = { Text("Avisar todo mundo?") },
            text = { Text("Todos os celulares do grupo vão receber a notificação de atualização do app.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmando = false
                    enviando = true
                    escopo.launch {
                        val msg = aoAvisar()
                        enviando = false
                        Toast.makeText(ctx, msg, Toast.LENGTH_LONG).show()
                    }
                }) { Text("Avisar", color = Destaque) }
            },
            dismissButton = { TextButton(onClick = { confirmando = false }) { Text("Cancelar", color = TextoFraco) } },
        )
    }
}
