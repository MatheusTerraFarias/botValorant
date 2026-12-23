package br.lojavava.dados

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey

/** ssid da Riot, chave do app e nome, cifrados no aparelho (Android Keystore). */
@Suppress("DEPRECATION") // security-crypto 1.1 marca a API como obsoleta, mas segue funcional.
class Guardado(context: Context) : Cofre {
    private val prefs: SharedPreferences = EncryptedSharedPreferences.create(
        context,
        "guardado",
        MasterKey.Builder(context).setKeyScheme(MasterKey.KeyScheme.AES256_GCM).build(),
        EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
        EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM,
    )

    override var ssid: String?
        get() = prefs.getString("ssid", null)
        set(v) = gravar("ssid", v)

    override var chave: String?
        get() = prefs.getString("chave", null)
        set(v) = gravar("chave", v)

    var nome: String?
        get() = prefs.getString("nome", null)
        set(v) = gravar("nome", v)

    /** Id da última galera aberta; null = a principal. */
    var galera: String?
        get() = prefs.getString("galera", null)
        set(v) = gravar("galera", v)

    override fun limpar() {
        prefs.edit().clear().apply()
    }

    private fun gravar(k: String, v: String?) {
        prefs.edit().apply { if (v == null) remove(k) else putString(k, v) }.apply()
    }
}
