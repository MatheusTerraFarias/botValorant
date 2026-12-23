package br.lojavava.novidades

import android.content.Context

/** Uma versão nas notas de atualização ("patch notes"): [secoes] = título da seção e os itens dela. */
data class Novidade(
    val codigo: Int,
    val versao: String,
    val titulo: String,
    val secoes: List<Pair<String, List<String>>>,
)

/**
 * As notas de cada versão, da mais nova para a mais velha. Ao publicar uma versão nova, acrescente a nota dela
 * no topo (com o mesmo `versionCode` do build.gradle): o app a mostra uma vez para quem atualizou.
 */
val NOVIDADES: List<Novidade> = listOf(
    Novidade(
        codigo = 41,
        versao = "1.19.2",
        titulo = "O agente de cada um",
        secoes = listOf(
            "Novo" to listOf("Na notificação do chat, a foto de quem falou é o agente que a pessoa mais joga no ato."),
        ),
    ),
    Novidade(
        codigo = 40,
        versao = "1.19.1",
        titulo = "Arraste para responder",
        secoes = listOf(
            "Novo" to listOf("No chat, arraste uma mensagem para a direita para responder a ela."),
            "Correções" to listOf("O menu de baixo não some mais em alguns celulares."),
        ),
    ),
    Novidade(
        codigo = 39,
        versao = "1.19.0",
        titulo = "Responda e marque no chat",
        secoes = listOf(
            "Chat" to listOf(
                "As mensagens chegam como notificação, com o nome de quem falou e o texto. Dá para responder por ela, sem abrir o app.",
                "Dois toques numa mensagem respondem a ela. Segurar também mostra o Responder.",
                "Digite @ para marcar alguém da galera. Quem é marcado recebe o aviso mesmo com o chat silenciado.",
            ),
            "Loja e Perfil" to listOf(
                "O histórico da loja tem busca, e cada skin mostra a última vez que veio.",
                "No Perfil, escolha o ato nas abas de partidas e estatísticas.",
                "A Maestria está de cara nova, com o seu desempenho em cada agente.",
            ),
        ),
    ),
    Novidade(
        codigo = 38,
        versao = "1.18.0",
        titulo = "Chat da galera",
        secoes = listOf(
            "Novo" to listOf(
                "Cada galera tem o seu chat: abra a Galera e toque em Chat.",
                "No + do chat, mande uma partida, os seus números da semana, a maestria de um agente ou uma skin da sua loja.",
                "A partida, a maestria e a loja também têm o Mandar no chat.",
                "Um aviso chega quando há mensagem nova. Para desligar, use Silenciar o chat, em ⋮ na Galera.",
            ),
        ),
    ),
    Novidade(
        codigo = 37,
        versao = "1.17.1",
        titulo = "Abertura no lugar certo",
        secoes = listOf(
            "Correções" to listOf(
                "A animação de abertura vem primeiro: as telas não piscam mais antes dela.",
                "As imagens dos mapas, em Miras > Pixels, carregam bem mais rápido.",
            ),
        ),
    ),
    Novidade(
        codigo = 36,
        versao = "1.17.0",
        titulo = "Sua galera no site",
        secoes = listOf(
            "Novo" to listOf(
                "As galeras que você criou ou em que entrou agora aparecem também no site, na aba Galera.",
                "Quem criou uma galera pode passá-la para outra pessoa, em ⋮ > Passar para outra pessoa.",
                "Quem criou recebe uma notificação quando alguém entra na galera.",
            ),
        ),
    ),
    Novidade(
        codigo = 35,
        versao = "1.16.0",
        titulo = "Crie a sua galera",
        secoes = listOf(
            "Novo" to listOf(
                "Na aba Galera, em ⋮, dá para criar a sua própria galera e convidar até 9 amigos por link ou código.",
                "Quem está em mais de uma galera troca tocando no nome dela, no topo.",
                "As outras galeras não vão para o grupo do WhatsApp.",
            ),
        ),
    ),
    Novidade(
        codigo = 33,
        versao = "1.15.0",
        titulo = "Pedir para entrar na Galera",
        secoes = listOf(
            "Novo" to listOf(
                "Quem ainda não está na Galera pode tocar em Pedir para entrar. Os administradores recebem uma notificação e respondem na Galera, em ⋮ > Solicitações.",
                "Quem foi aceito vê a Galera assim que voltar ao app.",
            ),
        ),
    ),
    Novidade(
        codigo = 32,
        versao = "1.14.0",
        titulo = "Replay no mapa",
        secoes = listOf(
            "Novo" to listOf(
                "Ao abrir uma partida, toque em Replay no mapa: dá para rever cada round visto de cima, abate por abate, com quem matou quem, de onde, com qual arma e onde a spike foi plantada.",
            ),
        ),
    ),
    Novidade(
        codigo = 31,
        versao = "1.13.1",
        titulo = "Aviso de login vencido",
        secoes = listOf(
            "Novo" to listOf(
                "Quando o bot perde o seu login da Riot, chega uma notificação para você entrar de novo. Dá para desligar em Configurações, Avisos.",
            ),
            "Segurança" to listOf(
                "Muitas tentativas de código seguidas no Entrar no site agora esperam 10 minutos.",
            ),
        ),
    ),
    Novidade(
        codigo = 30,
        versao = "1.13.0",
        titulo = "Galera por modo de jogo",
        secoes = listOf(
            "Novo" to listOf(
                "Na Galera dá para escolher o modo de jogo: o ranking, o perfil de cada um e o Comparar comigo mostram só as partidas dele.",
            ),
            "Correções" to listOf(
                "Os números do ato na Galera e o Hall da fama contavam só os últimos 30 dias. Agora contam até 120.",
            ),
        ),
    ),
    Novidade(
        codigo = 29,
        versao = "1.12.1",
        titulo = "Conta nova precisa de aprovação",
        secoes = listOf(
            "Segurança" to listOf(
                "Quem entra no app pela primeira vez agora espera a aprovação de um administrador para ver a Galera e aparecer no ranking e no grupo do WhatsApp.",
            ),
        ),
    ),
    Novidade(
        codigo = 28,
        versao = "1.12.0",
        titulo = "Seu perfil no computador",
        secoes = listOf(
            "Novo" to listOf(
                "O site do HavenHub agora mostra o seu perfil: elo, partidas com o placar dos dois times, agentes, mapas, armas, temporada e maestria.",
                "Para entrar, abra o site e leia o QR code em Configurações > Entrar no site. Também dá para digitar o código.",
                "No site dá para pesquisar quem já jogou com você e ver o elo, o K/D e as partidas da pessoa.",
                "Em Configurações > Sobre está o e-mail de suporte.",
            ),
            "Melhorias" to listOf(
                "O card no topo da Loja e do Perfil não tem mais o contorno verde.",
                "Os filtros da tela Miras têm o mesmo espaço entre uma fileira e outra.",
            ),
        ),
    ),
    Novidade(
        codigo = 27,
        versao = "1.11.1",
        titulo = "Busca da Coleção consertada",
        secoes = listOf(
            "Correções" to listOf(
                "A barra de busca de Chaveiros, Cards e Títulos ficava atrás dos itens e não dava para tocar. Agora ela fica em cima da lista e funciona.",
            ),
        ),
    ),
    Novidade(
        codigo = 26,
        versao = "1.11.0",
        titulo = "Notificações na hora",
        secoes = listOf(
            "Novo" to listOf(
                "A notificação de loja nova agora chega na hora (por volta das 21h02), empurrada pelo servidor, e não depende mais do celular lembrar de checar.",
                "Quem for wmxz ou Zeeus vê em Configurações o botão \"Avisar atualização\": ao apertar, todos os celulares do grupo recebem a notificação de que há versão nova.",
            ),
            "Melhorias" to listOf(
                "O aviso de atualização só aparece para quem está com a versão mais antiga e só quando você aperta o botão, para não encher de notificação a cada ajuste.",
            ),
        ),
    ),
    Novidade(
        codigo = 25,
        versao = "1.10.3",
        titulo = "Abertura mais rápida e login mais seguro",
        secoes = listOf(
            "Novo" to listOf(
                "A abertura animada toca toda vez que você entra no app (e quando volta depois de mais de 30 segundos fora).",
                "Enquanto a abertura toca, o app já carrega: a loja do dia aparece na hora (a de ontem some sozinha quando vira) e Perfil, Galera e Coleção já abrem prontos.",
            ),
            "Melhorias" to listOf(
                "Um erro passageiro do painel não derruba mais o seu login: o app confere de novo antes de pedir entrada.",
                "Configurações > Diagnóstico mostra por que o login foi apagado, se isso acontecer.",
            ),
        ),
    ),
    Novidade(
        codigo = 24,
        versao = "1.10.2",
        titulo = "Abertura animada e transições",
        secoes = listOf(
            "Novo" to listOf(
                "Abertura animada: a logo é desenhada quando você abre o app pela primeira vez no dia (toque para pular).",
                "As telas agora deslizam ao trocar: abas de baixo, chips da Coleção, Miras e Pixels, e ao abrir uma arma, skin, partida ou a tela do amigo.",
            ),
            "Melhorias" to listOf(
                "Tudo isso respeita Configurações > Efeitos: com ele desligado, nada é animado.",
            ),
        ),
    ),
    Novidade(
        codigo = 23,
        versao = "1.10.1",
        titulo = "Chaveiros, cards e títulos",
        secoes = listOf(
            "Novo" to listOf(
                "Coleção: agora também mostra os seus chaveiros, cards e títulos, com busca. Toque num item para ver em detalhe.",
                "Pixels: cada vídeo ganhou a miniatura, e os agentes que têm vídeo no mapa aparecem primeiro.",
            ),
            "Melhorias" to listOf(
                "Dá para entrar na Riot em mais de um aparelho (até 5) sem derrubar o login dos outros.",
                "O aviso de loja nova chega mais cedo (a partir das 21h02) e olha de novo a cada 2 minutos se a Riot ainda não trocou a loja.",
            ),
        ),
    ),
    Novidade(
        codigo = 22,
        versao = "1.10.0",
        titulo = "Miras, Pixels e visual novo",
        secoes = listOf(
            "Novo" to listOf(
                "Aba Miras: códigos de mira dos pros do VCT (por região e time), as formas mais usadas e as suas, com prévia e botão de copiar.",
                "Pixels: escolha o mapa, o agente e o lado (ataque ou defesa), veja mais de 350 vídeos de lineups (ProLineups e outros canais) tocando no próprio app, e guarde os seus pixels com título e link.",
                "Perfil em abas: Resumo, Partidas, Precisão, Agentes, Mapas, Armas e Aliados, com filtro de modo.",
                "Resumo do ato inteiro, calendário de atividade e as últimas 15 partidas.",
                "Precisão: onde você acerta (cabeça, corpo e pernas) e o HS% por partida.",
                "Hall da fama na Galera: os campeões de cada mês.",
                "Coleção > Linhas: o progresso de cada linha de skins (4 de 6 skins).",
                "Os Desejos agora ficam dentro da Coleção.",
            ),
            "Galera" to listOf(
                "Pódio dos 3 primeiros, ordenação por elo, RR da semana, K/D ou partidas e o cartão \"Da semana\".",
                "A tela do amigo ganhou abas (Resumo, Partidas e Loja de hoje).",
            ),
            "Visual" to listOf(
                "Estilo de cantos cortados, menu de baixo novo e abas numeradas.",
                "Brilho nas skins raras, contadores e barras animadas. Dá para desligar em Configurações > Efeitos.",
                "Busca mais compacta.",
            ),
            "Melhorias" to listOf(
                "Os filtros Mata-mata em equipe e Personalizadas deixaram de cair em \"Outros\".",
                "Escolher um modo mostra muito mais partidas, com o histórico que o bot guardou.",
                "O app pede a permissão de notificações ao abrir a loja.",
            ),
        ),
    ),
    Novidade(
        codigo = 21,
        versao = "1.9.0",
        titulo = "Perfil em abas e Galera nova",
        secoes = listOf(
            "Novo" to listOf(
                "Perfil em abas com Agentes, Classes, Armas e Aliados.",
                "Galera com pódio e tela do amigo em abas.",
            ),
        ),
    ),
)

/** A nota mais nova que a pessoa ainda não viu e que já existe nesta versão do app; null se não há. */
fun novidadeNaoVista(vistaAte: Int, atual: Int): Novidade? =
    NOVIDADES.filter { it.codigo > vistaAte && it.codigo <= atual }.maxByOrNull { it.codigo }

private fun prefs(ctx: Context) = ctx.getSharedPreferences("novidades", Context.MODE_PRIVATE)

/** Até qual `versionCode` as notas já foram mostradas (0 = nunca). */
fun novidadesVistasAte(ctx: Context): Int = prefs(ctx).getInt("vista", 0)

fun marcarNovidadesVistas(ctx: Context, codigo: Int) {
    prefs(ctx).edit().putInt("vista", codigo).apply()
}
