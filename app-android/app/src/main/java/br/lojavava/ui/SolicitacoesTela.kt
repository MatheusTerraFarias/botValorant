package br.lojavava.ui

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import br.lojavava.painel.ContaNova
import kotlinx.coroutines.launch

/** Galera > ⋮ > Solicitações (só para quem administra): quem pediu para entrar. [aoDecidir] salva e devolve o texto do resultado. */
@Composable
internal fun SolicitacoesTela(pedidos: List<ContaNova>, aoDecidir: suspend (ContaNova, aprovar: Boolean) -> String, aoVoltar: () -> Unit) {
    BackHandler(onBack = aoVoltar)
    val ctx = LocalContext.current
    val escopo = rememberCoroutineScope()
    var salvando by remember { mutableStateOf(false) }
    fun decidir(conta: ContaNova, aprovar: Boolean) {
        salvando = true
        escopo.launch {
            val msg = aoDecidir(conta, aprovar)
            salvando = false
            Toast.makeText(ctx, msg, Toast.LENGTH_LONG).show()
        }
    }
    Column(Modifier.fillMaxSize().background(Fundo).padding(horizontal = 16.dp)) {
        TopoSubtela("Solicitações", "Quem pediu para entrar na Galera", aoVoltar)
        if (pedidos.isEmpty()) {
            Text("Nenhum pedido agora", color = TextoFraco, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(24.dp))
            return@Column
        }
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(top = 8.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item(key = "explicacao") {
                Text(
                    "Quem você aprovar vê os dados da galera, entra no ranking e tem a loja enviada no grupo do WhatsApp. O nick pode ser igual ao de alguém: confirme com a pessoa antes.",
                    color = TextoFraco,
                    fontSize = 13.sp,
                )
            }
            items(pedidos, key = { it.id }) { conta ->
                Surface(color = Cartao, shape = FormaCartaoPequeno) {
                    Row(Modifier.fillMaxWidth().padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(conta.nome, color = Texto, fontWeight = FontWeight.Bold, fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                        TextButton({ decidir(conta, false) }, enabled = !salvando) { Text("Recusar", color = AcentoVal) }
                        TextButton({ decidir(conta, true) }, enabled = !salvando) { Text("Aprovar", color = Destaque) }
                    }
                }
            }
        }
    }
}
