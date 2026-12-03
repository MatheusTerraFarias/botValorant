package br.lojavava.ui

import android.content.Context
import android.content.SharedPreferences

/** Preferência de tema: acompanha o sistema (padrão), sempre claro ou sempre escuro. */
enum class ModoTema(val chave: String, val rotulo: String) {
    Sistema("sistema", "Sistema"),
    Claro("claro", "Claro"),
    Escuro("escuro", "Escuro"),
}

/** Valor guardado → modo; ausente ou desconhecido cai em [ModoTema.Sistema]. */
fun modoDaChave(chave: String?): ModoTema =
    ModoTema.entries.firstOrNull { it.chave == chave } ?: ModoTema.Sistema

/** Resolve se o tema fica escuro; [sistemaEscuro] só conta no modo Sistema. */
fun temaEscuro(modo: ModoTema, sistemaEscuro: Boolean): Boolean = when (modo) {
    ModoTema.Sistema -> sistemaEscuro
    ModoTema.Claro -> false
    ModoTema.Escuro -> true
}

/** Preferência do tema em prefs comuns (nada sensível aqui). */
class PreferenciaTema(private val prefs: SharedPreferences) {
    var modo: ModoTema
        get() = modoDaChave(prefs.getString(CHAVE, null))
        set(v) = prefs.edit().putString(CHAVE, v.chave).apply()

    private companion object {
        const val CHAVE = "tema"
    }
}

fun prefsTema(ctx: Context): SharedPreferences =
    ctx.getSharedPreferences("tema", Context.MODE_PRIVATE)
