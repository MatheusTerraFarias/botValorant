import json

import pytest

from valorant_bot import grade, main, riot, skins
from valorant_bot.skins import Oferta, Skin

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


def contas_json(tmp_path, contas):
    p = tmp_path / "contas.json"
    p.write_text(json.dumps(contas, ensure_ascii=False), encoding="utf-8")
    return p


GRADES = []


def setup(monkeypatch, lojas, cat=CAT):
    """lojas: ssid -> (lista de ofertas | Exception, ssid_novo)"""
    GRADES.clear()

    def fake_grade(titulo, itens):
        GRADES.append((titulo, itens))
        return b"JPG"

    monkeypatch.setattr(grade, "montar_grade", fake_grade)
    monkeypatch.setattr(skins, "catalogo", lambda: cat)

    def fake_buscar(ssid):
        r, novo = lojas[ssid]
        if isinstance(r, Exception):
            raise r
        return {"ofertas": r}, novo

    monkeypatch.setattr(riot, "buscar_loja", fake_buscar)
    monkeypatch.setattr(skins, "parse_loja", lambda sf: sf["ofertas"])


def test_formatar_legenda():
    assert main.formatar_legenda(Skin("Vandal Prime", None), 1775) == "Vandal Prime — 1.775 VP"
    assert main.formatar_legenda(Skin("X", None), 875) == "X — 875 VP"
    assert main.formatar_legenda(Skin("X", None), 10000) == "X — 10.000 VP"
    assert main.formatar_legenda(None, 1775) == "Skin nova (sem nome ainda) — 1.775 VP"


LEGENDA_B = "🛒 Loja do B\n• Vandal Prime — 875 VP"


def test_rodar_envia_uma_grade_por_conta(tmp_path, monkeypatch):
    ofertas = [Oferta("s1", 1775), Oferta("s2", 875), Oferta("s1", 10000), Oferta("s2", 100)]
    setup(monkeypatch, {"a": (ofertas, "a")})
    p = contas_json(tmp_path, [{"nome": "Matheus", "ssid": "a"}])
    wpp = FakeWpp()
    assert main.rodar(p, wpp, GRUPO) == 0
    assert wpp.chamadas == [(
        "imagem_bytes", GRUPO, b"JPG",
        "🛒 Loja do Matheus\n• Vandal Prime — 1.775 VP\n• Phantom Oni — 875 VP\n"
        "• Vandal Prime — 10.000 VP\n• Phantom Oni — 100 VP",
    )]
    titulo, itens = GRADES[0]
    assert titulo.startswith("Loja do Matheus · ")
    assert itens[0] == grade.ItemGrade("Vandal Prime", "1.775 VP", "http://img/1.png")
    assert len(itens) == 4


def test_cookie_expirado_avisa_e_continua_outra_conta(tmp_path, monkeypatch):
    setup(monkeypatch, {"a": (riot.CookieExpirado("x"), "a"), "b": ([Oferta("s1", 875)], "b")})
    p = contas_json(tmp_path, [{"nome": "A", "ssid": "a"}, {"nome": "B", "ssid": "b"}])
    wpp = FakeWpp()
    assert main.rodar(p, wpp, GRUPO) == 1
    assert ("texto", GRUPO, "⚠️ O login de A expirou. Faça login em https://auth.riotgames.com e mande o novo cookie ssid.") in wpp.chamadas
    assert ("imagem_bytes", GRUPO, b"JPG", LEGENDA_B) in wpp.chamadas


def test_erro_inesperado_nao_para_outras_contas_e_retorna_1(tmp_path, monkeypatch, caplog):
    setup(monkeypatch, {"a": (ValueError("boom"), "a"), "b": ([Oferta("s1", 875)], "b")})
    p = contas_json(tmp_path, [{"nome": "A", "ssid": "a"}, {"nome": "B", "ssid": "b"}])
    wpp = FakeWpp()
    assert main.rodar(p, wpp, GRUPO) == 1
    assert ("imagem_bytes", GRUPO, b"JPG", LEGENDA_B) in wpp.chamadas
    assert "A" in caplog.text and "ValueError" in caplog.text and "boom" in caplog.text


def test_erro_wuzapi_nao_para_outras_contas(tmp_path, monkeypatch):
    setup(monkeypatch, {"a": ([Oferta("s1", 875)], "a"), "b": ([Oferta("s1", 875)], "b")})
    p = contas_json(tmp_path, [{"nome": "A", "ssid": "a"}, {"nome": "B", "ssid": "b"}])
    wpp = FakeWpp(falha_em="Loja do A")
    assert main.rodar(p, wpp, GRUPO) == 1
    assert ("imagem_bytes", GRUPO, b"JPG", LEGENDA_B) in wpp.chamadas


def test_skin_desconhecida_entra_na_grade_e_legenda(tmp_path, monkeypatch):
    setup(monkeypatch, {"a": ([Oferta("zzz", 1775), Oferta("s3", 875)], "a")})
    p = contas_json(tmp_path, [{"nome": "A", "ssid": "a"}])
    wpp = FakeWpp()
    assert main.rodar(p, wpp, GRUPO) == 0
    assert wpp.chamadas[0][3] == (
        "🛒 Loja do A\n• Skin nova (sem nome ainda) — 1.775 VP\n• Sem Imagem — 875 VP"
    )
    _, itens = GRADES[0]
    assert itens == [
        grade.ItemGrade("Skin nova", "1.775 VP", None),
        grade.ItemGrade("Sem Imagem", "875 VP", None),
    ]


def test_falha_na_grade_manda_so_texto(tmp_path, monkeypatch, caplog):
    setup(monkeypatch, {"a": ([Oferta("s1", 875)], "a")})

    def quebra(titulo, itens):
        raise OSError("fonte")

    monkeypatch.setattr(grade, "montar_grade", quebra)
    p = contas_json(tmp_path, [{"nome": "B", "ssid": "a"}])
    wpp = FakeWpp()
    assert main.rodar(p, wpp, GRUPO) == 0
    assert wpp.chamadas == [("texto", GRUPO, LEGENDA_B)]
    assert "OSError" in caplog.text


def test_ssid_novo_e_salvo_no_json(tmp_path, monkeypatch):
    setup(monkeypatch, {"a": ([Oferta("s1", 875)], "novo"), "b": ([Oferta("s1", 875)], "b")})
    p = contas_json(tmp_path, [{"nome": "Irmão", "ssid": "a", "extra": 1}, {"nome": "B", "ssid": "b"}])
    main.rodar(p, FakeWpp(), GRUPO)
    dados = json.loads(p.read_text(encoding="utf-8"))
    assert dados == [{"nome": "Irmão", "ssid": "novo", "extra": 1}, {"nome": "B", "ssid": "b"}]
    assert "Irmão" in p.read_text(encoding="utf-8")
    assert [f.name for f in tmp_path.iterdir()] == ["contas.json"]


def test_sem_mudanca_nao_reescreve(tmp_path, monkeypatch):
    setup(monkeypatch, {"a": ([Oferta("s1", 875)], "a")})
    p = contas_json(tmp_path, [{"nome": "A", "ssid": "a"}])
    antes = p.stat().st_mtime_ns
    main.rodar(p, FakeWpp(), GRUPO)
    assert p.stat().st_mtime_ns == antes


def test_catalogo_falha_avisa_e_retorna_1(tmp_path, monkeypatch):
    def falha():
        raise RuntimeError("sem rede")

    monkeypatch.setattr(skins, "catalogo", falha)
    chamou = []
    monkeypatch.setattr(riot, "buscar_loja", lambda s: chamou.append(s))
    p = contas_json(tmp_path, [{"nome": "A", "ssid": "a"}])
    wpp = FakeWpp()
    assert main.rodar(p, wpp, GRUPO) == 1
    assert wpp.chamadas == [("texto", GRUPO, MSG_CATALOGO)]
    assert chamou == []


def test_main_importavel():
    import valorant_bot.__main__  # noqa: F401


def test_pausa_entre_envios(tmp_path, monkeypatch):
    ofertas = [Oferta("s1", 1775), Oferta("s2", 875)]
    setup(monkeypatch, {"a": (ofertas, "a")})
    pausas = []
    monkeypatch.setattr(main.time, "sleep", pausas.append)
    p = contas_json(tmp_path, [{"nome": "Matheus", "ssid": "a"}])
    wpp = FakeWpp()
    assert main.rodar(p, wpp, GRUPO) == 0
    assert len(pausas) == 1  # uma pausa depois da mensagem de cada conta
