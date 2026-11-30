package br.lojavava.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp

private const val CODIGO_INVALIDO = "Código inválido. Confira e digite de novo."
private const val ALFABETO_CODIGO = "ABCDEFGHJKMNPQRSTUVWXYZ23456789"

/**
 * Mesma regra de `normalizarCodigo` do painel: maiúsculas, sem espaços nem
 * hífens, exatamente 8 caracteres do alfabeto. Devolve null se não servir.
 */
fun normalizarCodigo(entrada: String): String? {
    val c = entrada.uppercase().filter { !it.isWhitespace() && it != '-' }
    return c.takeIf { it.length == 8 && it.all { ch -> ch in ALFABETO_CODIGO } }
}

/** Pede o código de convite gerado no painel. */
@Composable
fun ConviteTela(erro: String?, aoContinuar: (String) -> Unit) {
    var codigo by rememberSaveable { mutableStateOf("") }
    var invalido by rememberSaveable { mutableStateOf(false) }
    val enviar = {
        val normalizado = normalizarCodigo(codigo)
        if (normalizado == null) invalido = true else aoContinuar(normalizado)
    }

    Column(
        Modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text("Loja do Grupo", style = MaterialTheme.typography.headlineMedium)
        Text("Digite o código de convite que o Matheus te mandou.")
        OutlinedTextField(
            value = codigo,
            onValueChange = {
                codigo = it
                invalido = false
            },
            label = { Text("Código de convite") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(
                capitalization = KeyboardCapitalization.Characters,
                autoCorrectEnabled = false,
                imeAction = ImeAction.Done,
            ),
            keyboardActions = KeyboardActions(onDone = { enviar() }),
            modifier = Modifier.fillMaxWidth(),
        )
        if (invalido) {
            Text(CODIGO_INVALIDO, color = MaterialTheme.colorScheme.error)
        } else if (erro != null) {
            Text(erro, color = MaterialTheme.colorScheme.error)
        }
        Button(onClick = enviar, enabled = codigo.isNotBlank(), modifier = Modifier.fillMaxWidth()) {
            Text("Continuar")
        }
    }
}
