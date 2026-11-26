import json
from datetime import datetime, timedelta, timezone

import pytest

from valorant_bot import grade, main, migrar, riot, skins
from valorant_bot.skins import Acessorio, Oferta, OfertaAcessorio, OfertaNoturna, Skin

GRUPO = "grupo@g.us"
MSG_CATALOGO = "⚠️ Não consegui carregar o catálogo de skins hoje. Tento de novo amanhã."


@pytest.fixture(autouse=True)
def _sem_pausa(monkeypatch):
    monkeypatch.setattr(main, "PAUSA_ENTRE_ENVIOS", 0)


class FakeWpp:
    def __init__(self, falha_em=None):
        self.chamadas = []
        self.falha_em = falha_em

    def texto(self, destino, msg):
        self.chamadas.append(("texto", destino, msg))
        if self.falha_em and self.falha_em in msg:
            raise RuntimeError("wuzapi caiu")

    def imagem(self, destino, url, legenda):
        self.chamadas.append(("imagem", destino, url, legenda))

    def imagem_bytes(self, destino, dados, legenda):
        self.chamadas.append(("imagem_bytes", destino, dados, legenda))
        if self.falha_em and self.falha_em in legenda:
            raise RuntimeError("wuzapi caiu")


CAT = {
    "s1": Skin("Vandal Prime", "http://img/1.png"),
    "s2": Skin("Phantom Oni", "http://img/2.png"),
    "s3": Skin("Sem Imagem", None),
}


class FakeRepo:
    def __init__(self, contas, falha_listar=False, falha_atualizar_em=None):
        self.contas = [{"id": f"id-{c['nome']}", **c} for c in contas]
        self.falha_listar = falha_listar
        self.falha_atualizar_em = falha_atualizar_em
        self.atualizacoes = []
        self.inseridas = []

    def listar_ativas(self):
        if self.falha_listar:
            raise RuntimeError("supabase caiu")
        return [dict(c) for c in self.contas]

    def atualizar(self, id, campos):
        if self.falha_atualizar_em == id:
            raise RuntimeError("patch falhou")
        self.atualizacoes.append((id, campos))

    def inserir(self, nome, ssid):
        self.inseridas.append((nome, ssid))


GRADES = []


CAT_AC = {
    "b1": Acessorio("Chaveiro Lua", "http://img/b1.png", "Chaveiro"),
    "b2": Acessorio("Spray Fogo", "http://img/b2.png", "Spray"),
    "b3": Acessorio("Mestre", None, "Título"),
}
TIPO_CHAVEIRO = "dd3bf334-87f3-40bd-b043-682a57a8dc3a"
TIPO_DESCONHECIDO = "00000000-0000-0000-0000-000000000000"


def setup(monkeypatch, lojas, cat=CAT, mercados=None, acessorios=None, cat_ac=CAT_AC):
    """lojas: ssid -> (lista de ofertas | Exception, ssid_novo)
    mercados: ssid -> (lista, segundos) | Exception (sem a chave = sem mercado)
    acessorios: ssid -> (lista, segundos) | Exception (sem a chave = sem AccessoryStore)
    cat_ac: dict do catalogo de acessorios | Exception (falha ao carregar)"""
    mercados = mercados or {}
    acessorios = acessorios or {}
    GRADES.clear()

    def fake_grade(titulo, itens, colunas=2):
        GRADES.append((titulo, itens) if colunas == 2 else (titulo, itens, colunas))
        return b"JPG"

    monkeypatch.setattr(grade, "montar_grade", fake_grade)
    monkeypatch.setattr(skins, "catalogo", lambda: cat)

    def fake_buscar(ssid):
        r, novo = lojas[ssid]
        if isinstance(r, Exception):
            raise r
        return {"ofertas": r, "mercado": mercados.get(ssid), "acessorios": acessorios.get(ssid)}, novo

    def fake_mercado(sf):
        m = sf["mercado"]
        if isinstance(m, Exception):
            raise m
        return m

    def fake_acessorios(sf):
        a = sf["acessorios"]
        if isinstance(a, Exception):
            raise a
        return a

    def fake_cat_ac():
        if isinstance(cat_ac, Exception):
            raise cat_ac
        return cat_ac

    monkeypatch.setattr(skins, "parse_acessorios", fake_acessorios)
    monkeypatch.setattr(skins, "catalogo_acessorios", fake_cat_ac)
    monkeypatch.setattr(riot, "buscar_loja", fake_buscar)
    monkeypatch.setattr(skins, "parse_loja", lambda sf: sf["ofertas"])
    monkeypatch.setattr(skins, "parse_mercado", fake_mercado)


def test_formatar_legenda():
    assert main.formatar_legenda(Skin("Vandal Prime", None), 1775) == "Vandal Prime — 1.775 VP"
    assert main.formatar_legenda(Skin("X", None), 875) == "X — 875 VP"
    assert main.formatar_legenda(Skin("X", None), 10000) == "X — 10.000 VP"
    assert main.formatar_legenda(None, 1775) == "Skin nova (sem nome ainda) — 1.775 VP"


LEGENDA_B = "🛒 Loja do B\n• Vandal Prime — 875 VP"


def test_rodar_envia_uma_grade_por_conta(monkeypatch):
    ofertas = [Oferta("s1", 1775), Oferta("s2", 875), Oferta("s1", 10000), Oferta("s2", 100)]
    setup(monkeypatch, {"a": (ofertas, "a")})
    repo = FakeRepo([{"nome": "Matheus", "ssid": "a"}])
    wpp = FakeWpp()
    assert main.rodar(repo, wpp, GRUPO) == 0
    assert wpp.chamadas == [(
        "imagem_bytes", GRUPO, b"JPG",
        "🛒 Loja do Matheus\n• Vandal Prime — 1.775 VP\n• Phantom Oni — 875 VP\n"
        "• Vandal Prime — 10.000 VP\n• Phantom Oni — 100 VP",
    )]
    titulo, itens = GRADES[0]
    assert titulo.startswith("Loja do Matheus · ")
    assert itens[0] == grade.ItemGrade("Vandal Prime", "1.775 VP", "http://img/1.png")
    assert len(itens) == 4


def test_cookie_expirado_avisa_e_continua_outra_conta(monkeypatch):
    monkeypatch.delenv("PAINEL_URL", raising=False)
    setup(monkeypatch, {"a": (riot.CookieExpirado("x"), "a"), "b": ([Oferta("s1", 875)], "b")})
    repo = FakeRepo([{"nome": "A", "ssid": "a"}, {"nome": "B", "ssid": "b"}])
    wpp = FakeWpp()
    assert main.rodar(repo, wpp, GRUPO) == 1
    assert ("texto", GRUPO, "⚠️ O login de A expirou. Troque o cookie dessa conta no painel.") in wpp.chamadas
    assert ("imagem_bytes", GRUPO, b"JPG", LEGENDA_B) in wpp.chamadas


def test_erro_inesperado_nao_para_outras_contas_e_retorna_1(monkeypatch, caplog):
    setup(monkeypatch, {"a": (ValueError("boom"), "a"), "b": ([Oferta("s1", 875)], "b")})
    repo = FakeRepo([{"nome": "A", "ssid": "a"}, {"nome": "B", "ssid": "b"}])
    wpp = FakeWpp()
    assert main.rodar(repo, wpp, GRUPO) == 1
    assert ("imagem_bytes", GRUPO, b"JPG", LEGENDA_B) in wpp.chamadas
    assert "A" in caplog.text and "ValueError" in caplog.text and "boom" in caplog.text


def test_erro_wuzapi_nao_para_outras_contas(monkeypatch):
    setup(monkeypatch, {"a": ([Oferta("s1", 875)], "a"), "b": ([Oferta("s1", 875)], "b")})
    repo = FakeRepo([{"nome": "A", "ssid": "a"}, {"nome": "B", "ssid": "b"}])
    wpp = FakeWpp(falha_em="Loja do A")
    assert main.rodar(repo, wpp, GRUPO) == 1
    assert ("imagem_bytes", GRUPO, b"JPG", LEGENDA_B) in wpp.chamadas


def test_skin_desconhecida_entra_na_grade_e_legenda(monkeypatch):
    setup(monkeypatch, {"a": ([Oferta("zzz", 1775), Oferta("s3", 875)], "a")})
    repo = FakeRepo([{"nome": "A", "ssid": "a"}])
    wpp = FakeWpp()
    assert main.rodar(repo, wpp, GRUPO) == 0
    assert wpp.chamadas[0][3] == (
        "🛒 Loja do A\n• Skin nova (sem nome ainda) — 1.775 VP\n• Sem Imagem — 875 VP"
    )
    _, itens = GRADES[0]
    assert itens == [
        grade.ItemGrade("Skin nova", "1.775 VP", None),
        grade.ItemGrade("Sem Imagem", "875 VP", None),
    ]


def test_falha_na_grade_manda_so_texto(monkeypatch, caplog):
    setup(monkeypatch, {"a": ([Oferta("s1", 875)], "a")})

    def quebra(titulo, itens):
        raise OSError("fonte")

    monkeypatch.setattr(grade, "montar_grade", quebra)
    repo = FakeRepo([{"nome": "B", "ssid": "a"}])
    wpp = FakeWpp()
    assert main.rodar(repo, wpp, GRUPO) == 0
    assert wpp.chamadas == [("texto", GRUPO, LEGENDA_B)]
    assert "OSError" in caplog.text


def test_catalogo_falha_avisa_e_retorna_1(monkeypatch):
    def falha():
        raise RuntimeError("sem rede")

    monkeypatch.setattr(skins, "catalogo", falha)
    chamou = []
    monkeypatch.setattr(riot, "buscar_loja", lambda s: chamou.append(s))
    repo = FakeRepo([{"nome": "A", "ssid": "a"}])
    wpp = FakeWpp()
    assert main.rodar(repo, wpp, GRUPO) == 1
    assert wpp.chamadas == [("texto", GRUPO, MSG_CATALOGO)]
    assert chamou == []


def test_main_importavel():
    import valorant_bot.__main__  # noqa: F401


def test_pausa_entre_envios(monkeypatch):
    ofertas = [Oferta("s1", 1775), Oferta("s2", 875)]
    setup(monkeypatch, {"a": (ofertas, "a")})
    pausas = []
    monkeypatch.setattr(main.time, "sleep", pausas.append)
    repo = FakeRepo([{"nome": "Matheus", "ssid": "a"}])
    wpp = FakeWpp()
    assert main.rodar(repo, wpp, GRUPO) == 0
    assert len(pausas) == 1  # uma pausa depois da mensagem de cada conta


def test_pausa_extra_com_mercado(monkeypatch):
    setup(monkeypatch, {"a": ([Oferta("s1", 875)], "a")},
          mercados={"a": ([OfertaNoturna("s1", 1154, 1775, 35)], 3600)})
    pausas = []
    monkeypatch.setattr(main.time, "sleep", pausas.append)
    assert main.rodar(FakeRepo([{"nome": "A", "ssid": "a"}]), FakeWpp(), GRUPO) == 0
    assert len(pausas) == 2


def test_sucesso_grava_status_ok_e_ssid(monkeypatch):
    setup(monkeypatch, {"a": ([Oferta("s1", 875)], "novo")})
    repo = FakeRepo([{"nome": "A", "ssid": "a"}])
    antes = datetime.now(timezone.utc)
    assert main.rodar(repo, FakeWpp(), GRUPO) == 0
    assert len(repo.atualizacoes) == 1
    id_, campos = repo.atualizacoes[0]
    assert id_ == "id-A"
    assert set(campos) == {"ssid", "status", "status_msg", "ultimo_envio"}
    assert campos["ssid"] == "novo"
    assert campos["status"] == "ok" and campos["status_msg"] is None
    assert datetime.fromisoformat(campos["ultimo_envio"]) >= antes


def test_expirado_grava_status_expirado(monkeypatch):
    setup(monkeypatch, {"a": (riot.CookieExpirado("x"), "a")})
    repo = FakeRepo([{"nome": "A", "ssid": "a"}])
    assert main.rodar(repo, FakeWpp(), GRUPO) == 1
    assert repo.atualizacoes == [("id-A", {"status": "expirado", "status_msg": "Login expirou"})]


def test_erro_grava_status_erro_com_msg(monkeypatch):
    setup(monkeypatch, {"a": (ValueError("boom"), "a")})
    repo = FakeRepo([{"nome": "A", "ssid": "a"}])
    assert main.rodar(repo, FakeWpp(), GRUPO) == 1
    assert repo.atualizacoes == [("id-A", {"status": "erro", "status_msg": "ValueError: boom"})]


def test_erro_apos_renovar_ssid_inclui_ssid(monkeypatch):
    setup(monkeypatch, {"a": ([Oferta("s1", 875)], "novo")})
    repo = FakeRepo([{"nome": "A", "ssid": "a"}])
    wpp = FakeWpp(falha_em="Loja do A")
    assert main.rodar(repo, wpp, GRUPO) == 1
    id_, campos = repo.atualizacoes[0]
    assert campos["status"] == "erro" and campos["ssid"] == "novo"


def test_erro_msg_truncada_em_300(monkeypatch):
    setup(monkeypatch, {"a": (ValueError("x" * 1000), "a")})
    repo = FakeRepo([{"nome": "A", "ssid": "a"}])
    main.rodar(repo, FakeWpp(), GRUPO)
    assert len(repo.atualizacoes[0][1]["status_msg"]) == 300


def test_falha_ao_gravar_status_nao_para_outras(monkeypatch, caplog):
    setup(monkeypatch, {"a": ([Oferta("s1", 875)], "a"), "b": ([Oferta("s1", 875)], "b")})
    repo = FakeRepo([{"nome": "A", "ssid": "a"}, {"nome": "B", "ssid": "b"}], falha_atualizar_em="id-A")
    wpp = FakeWpp()
    assert main.rodar(repo, wpp, GRUPO) == 1
    assert ("imagem_bytes", GRUPO, b"JPG", LEGENDA_B) in wpp.chamadas
    assert [i for i, _ in repo.atualizacoes] == ["id-B"]
    assert "A" in caplog.text and "RuntimeError" in caplog.text and "patch falhou" in caplog.text


def test_falha_ao_listar_avisa_e_retorna_1(monkeypatch):
    chamou = []
    monkeypatch.setattr(skins, "catalogo", lambda: chamou.append(1) or CAT)
    repo = FakeRepo([], falha_listar=True)
    wpp = FakeWpp()
    assert main.rodar(repo, wpp, GRUPO) == 1
    assert wpp.chamadas == [("texto", GRUPO, "⚠️ Não consegui ler as contas hoje.")]
    assert chamou == []


def test_cookie_expirado_inclui_url_do_painel(monkeypatch):
    monkeypatch.setenv("PAINEL_URL", "https://painel.exemplo.com")
    setup(monkeypatch, {"a": (riot.CookieExpirado("x"), "a")})
    wpp = FakeWpp()
    assert main.rodar(FakeRepo([{"nome": "A", "ssid": "a"}]), wpp, GRUPO) == 1
    assert ("texto", GRUPO, "⚠️ O login de A expirou. Troque o cookie dessa conta no painel: https://painel.exemplo.com.") in wpp.chamadas


def test_sem_contas_ativas_retorna_0_sem_enviar(monkeypatch):
    setup(monkeypatch, {})
    wpp = FakeWpp()
    assert main.rodar(FakeRepo([]), wpp, GRUPO) == 0
    assert wpp.chamadas == []


def test_migrar_insere_contas_do_json(tmp_path):
    p = tmp_path / "contas.json"
    p.write_text(json.dumps([{"nome": "Irmão", "ssid": "a"}, {"nome": "B", "ssid": "b"}], ensure_ascii=False), encoding="utf-8")
    repo = FakeRepo([])
    assert migrar.migrar(p, repo) == 2
    assert repo.inseridas == [("Irmão", "a"), ("B", "b")]


def test_migrar_nao_faz_nada_se_tabela_ja_tem_contas(tmp_path, capsys):
    p = tmp_path / "contas.json"
    p.write_text(json.dumps([{"nome": "B", "ssid": "b"}]), encoding="utf-8")
    repo = FakeRepo([{"id": "x", "nome": "A", "ssid": "a"}])
    assert migrar.migrar(p, repo) == 0
    assert repo.inseridas == []
    assert "A tabela já tem contas; nada feito." in capsys.readouterr().out


MERCADO = [OfertaNoturna("s1", 1154, 1775, 35), OfertaNoturna("zzz", 600, 1000, 40)]
LEGENDA_A = "🛒 Loja do A\n• Vandal Prime — 875 VP"


def _ate(segundos):
    return (datetime.now(main.BRASILIA) + timedelta(seconds=segundos)).strftime("%d/%m")


def test_formatar_legenda_mercado():
    assert main.formatar_legenda_mercado(Skin("Vandal Prime", None), MERCADO[0]) == (
        "Vandal Prime — 1.775 → 1.154 VP (-35%)"
    )
    assert main.formatar_legenda_mercado(None, MERCADO[1]) == (
        "Skin nova (sem nome ainda) — 1.000 → 600 VP (-40%)"
    )


def test_mercado_ativo_envia_segunda_imagem(monkeypatch):
    setup(monkeypatch, {"a": ([Oferta("s1", 875)], "a")}, mercados={"a": (MERCADO, 172800)})
    wpp = FakeWpp()
    assert main.rodar(FakeRepo([{"nome": "A", "ssid": "a"}]), wpp, GRUPO) == 0
    ate = _ate(172800)
    assert len(wpp.chamadas) == 2
    assert wpp.chamadas[0] == ("imagem_bytes", GRUPO, b"JPG", LEGENDA_A)
    assert wpp.chamadas[1] == (
        "imagem_bytes", GRUPO, b"JPG",
        f"🌙 Mercado noturno de A (até {ate})\n"
        "• Vandal Prime — 1.775 → 1.154 VP (-35%)\n"
        "• Skin nova (sem nome ainda) — 1.000 → 600 VP (-40%)",
    )
    titulo, itens, colunas = GRADES[1]
    assert titulo == f"Mercado noturno · A · até {ate}"
    assert colunas == 3
    assert itens == [
        grade.ItemGrade("Vandal Prime", "1.154 VP", "http://img/1.png", "1.775 VP", "-35%"),
        grade.ItemGrade("Skin nova", "600 VP", None, "1.000 VP", "-40%"),
    ]


def test_sem_mercado_envia_uma_imagem(monkeypatch):
    setup(monkeypatch, {"a": ([Oferta("s1", 875)], "a")})
    wpp = FakeWpp()
    assert main.rodar(FakeRepo([{"nome": "A", "ssid": "a"}]), wpp, GRUPO) == 0
    assert len(wpp.chamadas) == 1


def test_erro_no_mercado_nao_marca_conta_erro(monkeypatch, caplog):
    setup(monkeypatch, {"a": ([Oferta("s1", 875)], "a")}, mercados={"a": KeyError("BonusStoreOffers")})
    repo = FakeRepo([{"nome": "A", "ssid": "a"}])
    wpp = FakeWpp()
    assert main.rodar(repo, wpp, GRUPO) == 0
    assert len(wpp.chamadas) == 1
    assert repo.atualizacoes[0][1]["status"] == "ok"
    assert "KeyError" in caplog.text


def test_falha_na_grade_do_mercado_manda_legenda_em_texto(monkeypatch, caplog):
    setup(monkeypatch, {"a": ([Oferta("s1", 875)], "a")}, mercados={"a": (MERCADO, 3600)})

    def quebra(titulo, itens, colunas=2):
        if colunas == 3:
            raise OSError("fonte")
        return b"JPG"

    monkeypatch.setattr(grade, "montar_grade", quebra)
    repo = FakeRepo([{"nome": "A", "ssid": "a"}])
    wpp = FakeWpp()
    assert main.rodar(repo, wpp, GRUPO) == 0
    assert wpp.chamadas[1][0] == "texto" and wpp.chamadas[1][2].startswith("🌙 Mercado noturno de A")
    assert "OSError" in caplog.text


def test_wuzapi_falha_no_mercado_marca_erro(monkeypatch):
    setup(monkeypatch, {"a": ([Oferta("s1", 875)], "a")}, mercados={"a": (MERCADO, 3600)})
    repo = FakeRepo([{"nome": "A", "ssid": "a"}])
    assert main.rodar(repo, FakeWpp(falha_em="Mercado noturno"), GRUPO) == 1
    assert repo.atualizacoes[0][1]["status"] == "erro"


OFERTAS_AC = [
    OfertaAcessorio("b2", "d5f120f8-ff8c-4aac-92ea-f2b5acbe9475", 2000),
    OfertaAcessorio("b1", TIPO_CHAVEIRO, 4000),
    OfertaAcessorio("b3", "de7caa6b-adf7-4588-bbd1-143831e786c6", 6500),
    OfertaAcessorio("zzz", TIPO_DESCONHECIDO, 1000),
]
ASSINATURA = "b1,b2,b3,zzz"


def _setup_ac(monkeypatch, **kw):
    setup(monkeypatch, {"a": ([Oferta("s1", 875)], "a")}, acessorios={"a": (OFERTAS_AC, 604800)}, **kw)


def test_acessorios_primeira_vez_envia_e_grava_assinatura(monkeypatch):
    _setup_ac(monkeypatch)
    repo = FakeRepo([{"nome": "A", "ssid": "a"}])
    wpp = FakeWpp()
    assert main.rodar(repo, wpp, GRUPO) == 0
    ate = _ate(604800)
    assert len(wpp.chamadas) == 2
    assert wpp.chamadas[1] == (
        "imagem_bytes", GRUPO, b"JPG",
        f"🎁 Loja de acessórios de A (até {ate}) — preços em Créditos do Reino\n"
        "• Spray — Spray Fogo — 2.000 CR\n"
        "• Chaveiro — Chaveiro Lua — 4.000 CR\n"
        "• Título — Mestre — 6.500 CR\n"
        "• Item — Item novo — 1.000 CR",
    )
    titulo, itens = GRADES[1]
    assert titulo == f"Acessórios · A · até {ate}"
    assert itens[1] == grade.ItemGrade("Chaveiro Lua", "4.000 CR", "http://img/b1.png", selo="Chaveiro")
    assert itens[2] == grade.ItemGrade("Mestre", "6.500 CR", None, selo="Título")
    assert itens[3] == grade.ItemGrade("Item novo", "1.000 CR", None, selo="Item")
    assert repo.atualizacoes[0][1]["acessorios_enviados"] == ASSINATURA


def test_acessorios_iguais_nao_reenvia_nem_regrava(monkeypatch):
    _setup_ac(monkeypatch)
    repo = FakeRepo([{"nome": "A", "ssid": "a", "acessorios_enviados": ASSINATURA}])
    wpp = FakeWpp()
    assert main.rodar(repo, wpp, GRUPO) == 0
    assert len(wpp.chamadas) == 1
    assert "acessorios_enviados" not in repo.atualizacoes[0][1]


def test_acessorios_mudaram_reenvia(monkeypatch):
    _setup_ac(monkeypatch)
    repo = FakeRepo([{"nome": "A", "ssid": "a", "acessorios_enviados": "x,y"}])
    wpp = FakeWpp()
    assert main.rodar(repo, wpp, GRUPO) == 0
    assert len(wpp.chamadas) == 2
    assert repo.atualizacoes[0][1]["acessorios_enviados"] == ASSINATURA


def test_acessorios_iguais_reenvia_com_forcar(monkeypatch):
    _setup_ac(monkeypatch)
    repo = FakeRepo([{"nome": "A", "ssid": "a", "acessorios_enviados": ASSINATURA}])
    wpp = FakeWpp()
    assert main.rodar(repo, wpp, GRUPO, forcar_acessorios=True) == 0
    assert len(wpp.chamadas) == 2
    assert repo.atualizacoes[0][1]["acessorios_enviados"] == ASSINATURA


def test_acessorios_vem_depois_do_mercado(monkeypatch):
    setup(monkeypatch, {"a": ([Oferta("s1", 875)], "a")}, mercados={"a": (MERCADO, 3600)},
          acessorios={"a": (OFERTAS_AC, 3600)})
    wpp = FakeWpp()
    assert main.rodar(FakeRepo([{"nome": "A", "ssid": "a"}]), wpp, GRUPO) == 0
    legendas = [c[3] for c in wpp.chamadas]
    assert legendas[0].startswith("🛒") and legendas[1].startswith("🌙") and legendas[2].startswith("🎁")


def test_sem_loja_de_acessorios_nada_e_coluna_intacta(monkeypatch):
    setup(monkeypatch, {"a": ([Oferta("s1", 875)], "a")})
    repo = FakeRepo([{"nome": "A", "ssid": "a", "acessorios_enviados": "antigo"}])
    wpp = FakeWpp()
    assert main.rodar(repo, wpp, GRUPO, forcar_acessorios=True) == 0
    assert len(wpp.chamadas) == 1
    assert repo.atualizacoes[0][1]["status"] == "ok"
    assert "acessorios_enviados" not in repo.atualizacoes[0][1]


def test_catalogo_de_acessorios_falha_loja_diaria_segue(monkeypatch, caplog):
    _setup_ac(monkeypatch, cat_ac=RuntimeError("sem rede"))
    repo = FakeRepo([{"nome": "A", "ssid": "a"}])
    wpp = FakeWpp()
    assert main.rodar(repo, wpp, GRUPO) == 0
    assert len(wpp.chamadas) == 1
    assert repo.atualizacoes[0][1]["status"] == "ok"
    assert "acessorios_enviados" not in repo.atualizacoes[0][1]
    assert "RuntimeError" in caplog.text and "WARNING" in caplog.text


def test_erro_ao_ler_acessorios_nao_marca_erro(monkeypatch, caplog):
    setup(monkeypatch, {"a": ([Oferta("s1", 875)], "a")}, acessorios={"a": KeyError("Rewards")})
    repo = FakeRepo([{"nome": "A", "ssid": "a"}])
    wpp = FakeWpp()
    assert main.rodar(repo, wpp, GRUPO) == 0
    assert len(wpp.chamadas) == 1
    assert repo.atualizacoes[0][1]["status"] == "ok"
    assert "acessorios_enviados" not in repo.atualizacoes[0][1]
    assert "KeyError" in caplog.text


def test_falha_na_grade_de_acessorios_manda_texto_e_grava(monkeypatch, caplog):
    _setup_ac(monkeypatch)

    def quebra(titulo, itens, colunas=2):
        if titulo.startswith("Acessórios"):
            raise OSError("fonte")
        return b"JPG"

    monkeypatch.setattr(grade, "montar_grade", quebra)
    repo = FakeRepo([{"nome": "A", "ssid": "a"}])
    wpp = FakeWpp()
    assert main.rodar(repo, wpp, GRUPO) == 0
    assert wpp.chamadas[1][0] == "texto" and wpp.chamadas[1][2].startswith("🎁 Loja de acessórios de A")
    assert repo.atualizacoes[0][1]["acessorios_enviados"] == ASSINATURA
    assert "OSError" in caplog.text


def test_wuzapi_falha_nos_acessorios_marca_erro_sem_gravar_assinatura(monkeypatch):
    _setup_ac(monkeypatch)
    repo = FakeRepo([{"nome": "A", "ssid": "a"}])
    assert main.rodar(repo, FakeWpp(falha_em="Loja de acessórios"), GRUPO) == 1
    campos = repo.atualizacoes[0][1]
    assert campos["status"] == "erro" and "acessorios_enviados" not in campos
