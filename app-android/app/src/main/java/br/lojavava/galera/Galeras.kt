package br.lojavava.galera

/** Uma galera criada por alguém. A principal (a do WhatsApp) não é uma destas: aparece como null. */
data class Galera(
    val id: String,
    val nome: String,
    /** Quem está no app criou esta galera. */
    val minha: Boolean,
    /** Código do convite; o servidor só manda para quem criou. */
    val codigo: String? = null,
)

/** O que se vê antes de aceitar um convite. */
data class ConviteGalera(val codigo: String, val nome: String, val dono: String, val pessoas: Int, val jaEsta: Boolean)

/** Qual galera mostrar: a [salva], se a pessoa ainda está nela; senão a principal (null); senão a primeira dela. */
fun escolherGalera(salva: String?, naPrincipal: Boolean, galeras: List<Galera>): Galera? =
    galeras.firstOrNull { it.id == salva } ?: if (naPrincipal) null else galeras.firstOrNull()

private val LINK_CONVITE = Regex("^havenhub://convite/([A-Za-z0-9]{8})/?$")

/** O código de um link `havenhub://convite/CODIGO`; null para qualquer outro. */
fun codigoDoLink(link: String?): String? = link?.let { LINK_CONVITE.find(it)?.groupValues?.get(1)?.uppercase() }

/** "ABCD-2345", mais fácil de ditar. */
fun formatarCodigo(c: String): String = if (c.length == 8) c.take(4) + "-" + c.drop(4) else c

/** O texto que vai para o WhatsApp ao tocar em Convidar. */
fun textoDoConvite(g: Galera, site: String): String =
    "Entra na minha galera \"${g.nome}\" no HavenHub:\n$site/convite/${g.codigo}\n\nSe o link não abrir o app, o código é ${formatarCodigo(g.codigo.orEmpty())}"
