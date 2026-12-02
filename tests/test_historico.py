import json
import logging

import pytest
import responses

from valorant_bot import main
from valorant_bot.historico import RepoHistorico
from valorant_bot.skins import Oferta, OfertaAcessorio, OfertaNoturna

from tests.test_main import GRUPO, FakeRepo, FakeWpp
from tests.test_main import setup as preparar

URL = "https://proj.supabase.co"
KEY = "chave-secreta"
BASE = f"{URL}/rest/v1/historico_loja"


@pytest.fixture(autouse=True)
def _sem_pausa(monkeypatch):
    monkeypatch.setattr(main, "PAUSA_ENTRE_ENVIOS", 0)


@responses.activate
def test_gravar_faz_upsert_com_payload_e_cabecalhos():
    responses.add(responses.POST, BASE, status=201)
    RepoHistorico(URL + "/", KEY).gravar(
        "c1",
        "2026-12-02",
        [{"id": "s1", "preco": 875}],
        [{"id": "s2", "preco": 500, "preco_original": 1000, "desconto": 50}],
        [{"id": "b1", "tipo": "t", "preco": 4000}],
    )
    req = responses.calls[0].request
    assert "on_conflict=conta_id%2Cdata" in req.url or "on_conflict=conta_id,data" in req.url
    assert req.headers["apikey"] == KEY
    assert req.headers["Authorization"] == f"Bearer {KEY}"
    assert req.headers["Prefer"] == "resolution=merge-duplicates"
    assert json.loads(req.body) == {
        "conta_id": "c1",
        "data": "2026-12-02",
        "diaria": [{"id": "s1", "preco": 875}],
        "mercado": [{"id": "s2", "preco": 500, "preco_original": 1000, "desconto": 50}],
        "acessorios": [{"id": "b1", "tipo": "t", "preco": 4000}],
    }


@responses.activate
def test_gravar_mercado_e_acessorios_ausentes_vao_null():
    responses.add(responses.POST, BASE, status=201)
    RepoHistorico(URL, KEY).gravar("c1", "2026-12-02", [], None, None)
    corpo = json.loads(responses.calls[0].request.body)
    assert corpo["mercado"] is None and corpo["acessorios"] is None


@responses.activate
def test_gravar_erro_http_levanta():
    responses.add(responses.POST, BASE, status=404)
    with pytest.raises(Exception):
        RepoHistorico(URL, KEY).gravar("c1", "2026-12-02", [], None, None)


class FakeHistorico:
    def __init__(self, falha=None):
        self.gravados = []
        self.falha = falha

    def gravar(self, conta_id, data, diaria, mercado, acessorios):
        if self.falha:
            raise self.falha
        self.gravados.append((conta_id, data, diaria, mercado, acessorios))


def test_rodar_grava_historico_com_data_de_brasilia(monkeypatch):
    preparar(
        monkeypatch,
        {"a": ([Oferta("s1", 875), Oferta("s2", 1775)], "a")},
        mercados={"a": ([OfertaNoturna("s2", 500, 1000, 50)], 3600)},
        acessorios={"a": ([OfertaAcessorio("b1", "tipo1", 4000)], 3600)},
    )
    hist = FakeHistorico()
    wpp = FakeWpp()
    assert main.rodar(FakeRepo([{"nome": "A", "ssid": "a"}]), wpp, GRUPO, historico=hist) == 0
    hoje = main.datetime.now(main.BRASILIA).strftime("%Y-%m-%d")
    assert hist.gravados == [(
        "id-A",
        hoje,
        [{"id": "s1", "preco": 875}, {"id": "s2", "preco": 1775}],
        [{"id": "s2", "preco": 500, "preco_original": 1000, "desconto": 50}],
        [{"id": "b1", "tipo": "tipo1", "preco": 4000}],
    )]


def test_sem_mercado_grava_null_e_acessorios_mesmo_fora_da_imagem(monkeypatch):
    preparar(
        monkeypatch,
        {"a": ([Oferta("s1", 875)], "a")},
        acessorios={"a": ([OfertaAcessorio("b1", "tipo1", 4000)], 3600)},
    )
    hist = FakeHistorico()
    # assinatura igual: acessorios nao entram na imagem, mas vao ao historico
    repo = FakeRepo([{"nome": "A", "ssid": "a", "acessorios_enviados": "b1"}])
    assert main.rodar(repo, FakeWpp(), GRUPO, historico=hist) == 0
    (_, _, _, mercado, acessorios), = hist.gravados
    assert mercado is None
    assert acessorios == [{"id": "b1", "tipo": "tipo1", "preco": 4000}]


def test_erro_ao_ler_mercado_grava_null(monkeypatch):
    preparar(monkeypatch, {"a": ([Oferta("s1", 875)], "a")}, mercados={"a": KeyError("x")})
    hist = FakeHistorico()
    assert main.rodar(FakeRepo([{"nome": "A", "ssid": "a"}]), FakeWpp(), GRUPO, historico=hist) == 0
    assert hist.gravados[0][3] is None


def test_erro_do_supabase_nao_impede_envio_e_gera_warning(monkeypatch, caplog):
    preparar(monkeypatch, {"a": ([Oferta("s1", 875)], "a")})
    hist = FakeHistorico(falha=RuntimeError("segredo-ssid"))
    wpp = FakeWpp()
    repo = FakeRepo([{"nome": "A", "ssid": "a"}])
    with caplog.at_level(logging.WARNING):
        assert main.rodar(repo, wpp, GRUPO, historico=hist) == 0
    assert ("imagem_bytes", GRUPO, b"JPG", "A") in wpp.chamadas
    avisos = [r for r in caplog.records if r.levelno == logging.WARNING and "histórico" in r.getMessage()]
    assert avisos and "RuntimeError" in avisos[0].getMessage()
    assert "segredo-ssid" not in caplog.text
    assert repo.atualizacoes[0][1]["status"] == "ok"


def test_historico_gravado_mesmo_se_envio_falha(monkeypatch):
    preparar(monkeypatch, {"a": ([Oferta("s1", 875)], "a")})
    hist = FakeHistorico()
    assert main.rodar(FakeRepo([{"nome": "A", "ssid": "a"}]), FakeWpp(falha_imagem=True), GRUPO, historico=hist) == 1
    assert len(hist.gravados) == 1


def test_sem_historico_nao_quebra(monkeypatch):
    preparar(monkeypatch, {"a": ([Oferta("s1", 875)], "a")})
    assert main.rodar(FakeRepo([{"nome": "A", "ssid": "a"}]), FakeWpp(), GRUPO) == 0
