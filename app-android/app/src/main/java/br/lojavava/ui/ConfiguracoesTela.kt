package br.lojavava.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.ui.semantics.Role
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import br.lojavava.desejos.AvisosConfig
import br.lojavava.loja.TAXA_PADRAO
import br.lojavava.loja.campoMil
import br.lojavava.loja.taxaDoCampoMil
import br.lojavava.loja.textoReais

/**
 * Configurações (menu ⋮ da Loja). Por ora: o valor de 1.000 VP em R$, usado para mostrar
 * "≈ R$" ao lado do VP (estimativa). Vazio ou zero esconde os reais.
 * [maisSecoes] recebe outras seções (ex.: tema), abaixo da de reais.
 */
@Composable
fun ConfiguracoesTela(
    taxaVp: Double?,
    aoMudarTaxa: (Double?) -> Unit,
    aoVoltar: () -> Unit,
    maisSecoes: @Composable ColumnScope.() -> Unit = {},
) {
    var campo by rememberSaveable { mutableStateOf(campoMil(taxaVp)) }
    Column(Modifier.fillMaxSize().background(Fundo)) {
        Row(
            Modifier.fillMaxWidth().padding(start = 4.dp, end = 16.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = aoVoltar) {
                Text("←", color = Texto, fontSize = 22.sp, fontWeight = FontWeight.Bold)
            }
            Text(
                "Configurações",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = Texto,
            )
        }
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Surface(color = Cartao, shape = RoundedCornerShape(8.dp)) {
                Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Reais", color = Texto, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                    OutlinedTextField(
                        value = campo,
                        onValueChange = {
                            campo = it
                            aoMudarTaxa(taxaDoCampoMil(it))
                        },
                        label = { Text("Valor de 1.000 VP em R$") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = Texto,
                            unfocusedTextColor = Texto,
                            focusedBorderColor = Destaque,
                            unfocusedBorderColor = TextoFraco,
                            focusedLabelColor = Destaque,
                            unfocusedLabelColor = TextoFraco,
                            cursorColor = Destaque,
                        ),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    val exemplo = textoReais(1775, taxaDoCampoMil(campo))
                    Text(
                        if (exemplo != null) "Estimativa: uma skin de 1.775 VP sai $exemplo."
                        else "Reais escondidos (valor vazio ou zero).",
                        color = TextoFraco,
                        fontSize = 13.sp,
                    )
                    Text(
                        "É só uma estimativa (padrão: R$ 199,90 por 5.350 VP). Deixe vazio ou 0 para esconder os reais.",
                        color = TextoFraco,
                        fontSize = 12.sp,
                    )
                    TextButton(onClick = {
                        campo = campoMil(TAXA_PADRAO)
                        aoMudarTaxa(TAXA_PADRAO)
                    }) { Text("Voltar ao padrão", color = Destaque) }
                }
            }
            maisSecoes()
        }
    }
}

/** Seção "Tema" das configurações: Sistema, Claro ou Escuro. */
@Composable
fun SecaoTema(modo: ModoTema, aoEscolher: (ModoTema) -> Unit) {
    Surface(color = Cartao, shape = RoundedCornerShape(8.dp)) {
        Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("Tema", color = Texto, fontWeight = FontWeight.Bold, fontSize = 16.sp)
            ModoTema.entries.forEach { m ->
                Row(
                    Modifier.fillMaxWidth().selectable(selected = m == modo, role = Role.RadioButton) { aoEscolher(m) },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    RadioButton(
                        selected = m == modo,
                        onClick = null,
                        colors = RadioButtonDefaults.colors(selectedColor = Destaque, unselectedColor = TextoFraco),
                        modifier = Modifier.padding(vertical = 12.dp, horizontal = 4.dp),
                    )
                    Text(m.rotulo, color = Texto, modifier = Modifier.padding(start = 8.dp))
                }
            }
        }
    }
}

/** Seção "Avisos": liga ou desliga cada notificação (a da lista de desejos fica sempre ligada). */
@Composable
fun SecaoAvisos(config: AvisosConfig) {
    var lojaNova by rememberSaveable { mutableStateOf(config.lojaNova) }
    var mercado by rememberSaveable { mutableStateOf(config.mercado) }
    var login by rememberSaveable { mutableStateOf(config.login) }
    var atualizacao by rememberSaveable { mutableStateOf(config.atualizacao) }
    Surface(color = Cartao, shape = RoundedCornerShape(8.dp)) {
        Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Avisos", color = Texto, fontWeight = FontWeight.Bold, fontSize = 16.sp)
            LinhaAviso("Loja nova do dia", lojaNova) { lojaNova = it; config.lojaNova = it }
            LinhaAviso("Mercado noturno (abre e fecha)", mercado) { mercado = it; config.mercado = it }
            LinhaAviso("Login expirado", login) { login = it; config.login = it }
            LinhaAviso("Atualização do app", atualizacao) { atualizacao = it; config.atualizacao = it }
            Text(
                "Os avisos chegam uma vez por dia, depois que a loja nova sai. O da lista de desejos fica sempre ligado.",
                color = TextoFraco,
                fontSize = 12.sp,
            )
        }
    }
}

@Composable
private fun LinhaAviso(titulo: String, ligado: Boolean, aoMudar: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(titulo, color = Texto, fontSize = 14.sp, modifier = Modifier.weight(1f))
        Switch(
            checked = ligado,
            onCheckedChange = aoMudar,
            colors = SwitchDefaults.colors(checkedTrackColor = Destaque),
        )
    }
}
