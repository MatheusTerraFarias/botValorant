import json
from urllib.parse import parse_qs, urlparse

import responses

from valorant_bot.pedidos import RepoPedidos, processar

URL = "https://proj.supabase.co"
KEY = "chave-secreta"
BASE = f"{URL}/rest/v1/pedidos_envio"


@responses.activate
def test_proximo_pendente_consulta_mais_antigo():
    responses.add(responses.GET, BASE, json=[{"id": 7, "status": "pendente"}])
    assert RepoPedidos(URL, KEY).proximo_pendente() == {"id": 7, "status": "pendente"}
    req = responses.calls[0].request
    q = parse_qs(urlparse(req.url).query)
    assert q["status"] == ["eq.pendente"]
    assert q["order"] == ["criado_em.asc"]
    assert q["limit"] == ["1"]
    assert req.headers["apikey"] == KEY
    assert req.headers["Authorization"] == f"Bearer {KEY}"


@responses.activate
def test_proximo_pendente_vazio():
    responses.add(responses.GET, BASE, json=[])
    assert RepoPedidos(URL, KEY).proximo_pendente() is None


@responses.activate
def test_reivindicar_condicional():
    responses.add(responses.PATCH, BASE, json=[{"id": 7}])
    assert RepoPedidos(URL, KEY).reivindicar(7) is True
    req = responses.calls[0].request
    q = parse_qs(urlparse(req.url).query)
    assert q["id"] == ["eq.7"]
    assert q["status"] == ["eq.pendente"]
    assert req.headers["Prefer"] == "return=representation"
    body = json.loads(req.body)
    assert body["status"] == "rodando"
    assert body["iniciado_em"]


@responses.activate
def test_reivindicar_perdida():
    responses.add(responses.PATCH, BASE, json=[])
    assert RepoPedidos(URL, KEY).reivindicar(7) is False


@responses.activate
def test_concluir():
    responses.add(responses.PATCH, BASE, status=204)
    RepoPedidos(URL, KEY).concluir(7, False, "falhou")
    req = responses.calls[0].request
    assert parse_qs(urlparse(req.url).query)["id"] == ["eq.7"]
    body = json.loads(req.body)
    assert body["status"] == "erro"
    assert body["msg"] == "falhou"
    assert body["terminado_em"]


class FakeRepo:
    def __init__(self, pedido=None, ganha=True, falha_concluir=False, falha_em=None):
        self.pedido, self.ganha, self.falha_concluir = pedido, ganha, falha_concluir
        self.falha_em = falha_em
        self.concluidos = []

    def proximo_pendente(self):
        if self.falha_em == 'proximo':
            raise ConnectionError('segredo')
        return self.pedido

    def reivindicar(self, id):
        if self.falha_em == 'reivindicar':
            raise ConnectionError('segredo')
        return self.ganha

    def concluir(self, id, ok, msg):
        if self.falha_concluir:
            raise RuntimeError("fora do ar")
        self.concluidos.append((id, ok, msg))


def test_processar_sem_pendente(caplog):
    chamado = []
    repo = FakeRepo()
    with caplog.at_level("INFO"):
        assert processar(repo, lambda: chamado.append(1) or 0) is False
    assert not chamado and not caplog.records


def test_processar_reivindicacao_perdida():
    chamado = []
    repo = FakeRepo({"id": 1}, ganha=False)
    assert processar(repo, lambda: chamado.append(1) or 0) is False
    assert not chamado and not repo.concluidos


def test_processar_sucesso():
    repo = FakeRepo({"id": 1})
    assert processar(repo, lambda: 0) is True
    assert repo.concluidos == [(1, True, None)]


def test_processar_rc_erro():
    repo = FakeRepo({"id": 1})
    assert processar(repo, lambda: 1) is True
    assert repo.concluidos == [(1, False, "Alguma conta falhou — veja o painel.")]


def test_processar_excecao():
    def boom():
        raise ValueError("x" * 500)

    repo = FakeRepo({"id": 1})
    assert processar(repo, boom) is True
    (id, ok, msg), = repo.concluidos
    assert id == 1 and ok is False
    assert msg.startswith("ValueError: xxx") and len(msg) == 300


def test_processar_concluir_falha_nao_propaga():
    repo = FakeRepo({"id": 1}, falha_concluir=True)
    assert processar(repo, lambda: 0) is True


import pytest


@pytest.mark.parametrize("onde", ["proximo", "reivindicar"])
def test_processar_tolera_falha_do_supabase(onde, caplog):
    chamado = []
    repo = FakeRepo({"id": 1}, falha_em=onde)
    with caplog.at_level("INFO"):
        assert processar(repo, lambda: chamado.append(1) or 0) is False
    assert not chamado and not repo.concluidos
    assert len(caplog.records) == 1
    assert caplog.records[0].levelname == "WARNING"
    assert "ConnectionError" in caplog.text and "segredo" not in caplog.text
