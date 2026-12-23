import json
from urllib.parse import parse_qs, urlparse

import pytest
import responses

from valorant_bot.historico import RepoHistorico
from valorant_bot import pedidos
from valorant_bot.pedidos import RepoPedidos, processar

URL = "https://proj.supabase.co"
KEY = "chave-secreta"
BASE = f"{URL}/rest/v1/pedidos_envio"


@responses.activate
def test_expirar_antigos():
    responses.add(responses.PATCH, BASE, status=204)
    RepoPedidos(URL, KEY).expirar_antigos("2026-01-01T00:00:00+00:00")
    req = responses.calls[0].request
    q = parse_qs(urlparse(req.url).query)
    assert q["status"] == ["eq.pendente"]
    assert q["criado_em"][0].startswith("lt.2026-01-01T00:00:00")
    assert req.headers["Prefer"] == "return=minimal"
    body = json.loads(req.body)
    assert body["status"] == "erro"
    assert body["terminado_em"]
    assert body["msg"] == "Expirou: o servidor não pegou o pedido a tempo."


@responses.activate
def test_reivindicar_todos_devolve_ids():
    responses.add(responses.PATCH, BASE, json=[{"id": 7}, {"id": 8}, {"id": 9}])
    assert RepoPedidos(URL, KEY).reivindicar_todos() == [7, 8, 9]
    req = responses.calls[0].request
    q = parse_qs(urlparse(req.url).query)
    assert q["status"] == ["eq.pendente"]
    assert "id" not in q
    assert req.headers["Prefer"] == "return=representation"
    body = json.loads(req.body)
    assert body["status"] == "rodando"
    assert body["iniciado_em"]


@responses.activate
def test_reivindicar_todos_vazio():
    responses.add(responses.PATCH, BASE, json=[])
    assert RepoPedidos(URL, KEY).reivindicar_todos() == []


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
    def __init__(self, ids=(), falha_concluir=False, falha_em=None):
        self.ids, self.falha_concluir, self.falha_em = list(ids), falha_concluir, falha_em
        self.concluidos = []
        self.limites = []

    def expirar_antigos(self, limite_iso):
        if self.falha_em == "expirar":
            raise ConnectionError("segredo")
        self.limites.append(limite_iso)

    def reivindicar_todos(self):
        if self.falha_em == "reivindicar":
            raise ConnectionError("segredo")
        return self.ids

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
    assert len(repo.limites) == 1


def test_processar_agrupa_varios_pedidos():
    chamado = []
    repo = FakeRepo([1, 2, 3])
    assert processar(repo, lambda: chamado.append(1) or 0) is True
    assert len(chamado) == 1
    assert repo.concluidos == [(1, True, None), (2, True, None), (3, True, None)]


def test_processar_sucesso():
    repo = FakeRepo([1])
    assert processar(repo, lambda: 0) is True
    assert repo.concluidos == [(1, True, None)]


def test_processar_rc_erro():
    repo = FakeRepo([1, 2])
    assert processar(repo, lambda: 1) is True
    msg = "Alguma conta falhou — veja o painel."
    assert repo.concluidos == [(1, False, msg), (2, False, msg)]


def test_processar_excecao():
    def boom():
        raise ValueError("x" * 500)

    repo = FakeRepo([1])
    assert processar(repo, boom) is True
    (id, ok, msg), = repo.concluidos
    assert id == 1 and ok is False
    assert msg.startswith("ValueError: xxx") and len(msg) == 300


def test_processar_concluir_falha_nao_propaga():
    repo = FakeRepo([1, 2], falha_concluir=True)
    assert processar(repo, lambda: 0) is True


@pytest.mark.parametrize("onde", ["expirar", "reivindicar"])
def test_processar_tolera_falha_do_supabase(onde, caplog):
    chamado = []
    repo = FakeRepo([1], falha_em=onde)
    with caplog.at_level("INFO"):
        assert processar(repo, lambda: chamado.append(1) or 0) is False
    assert not chamado and not repo.concluidos
    assert len(caplog.records) == 1
    assert caplog.records[0].levelname == "WARNING"
    assert "ConnectionError" in caplog.text and "segredo" not in caplog.text


def test_main_roda_forcando_acessorios(monkeypatch):
    from types import SimpleNamespace

    from valorant_bot import pedidos

    cfg = SimpleNamespace(sb_url=URL, sb_key=KEY, repo="repo", wpp="wpp", grupo="g")
    chamadas = []
    monkeypatch.setattr(pedidos, "configurar_logging", lambda: None)
    monkeypatch.setattr(pedidos, "carregar", lambda: cfg)
    monkeypatch.setattr(pedidos, "rodar", lambda *a, **kw: chamadas.append((a, kw)) or 0)
    monkeypatch.setattr(pedidos, "processar", lambda repo, executar: executar())
    assert pedidos.main() == 0
    (args, kw), = chamadas
    assert args == ("repo", "wpp", "g")
    assert kw["forcar_acessorios"] is True
    assert isinstance(kw["historico"], RepoHistorico)


def test_executar_push_ok_quando_alguem_recebeu():
    class Push:
        class dispositivos:
            @staticmethod
            def tokens():
                return ["a"]

        @staticmethod
        def empurrar(tipo):
            assert tipo == "atualizacao"
            return 1, 0

    assert pedidos.executar_push(Push) == 0


def test_executar_push_erro_quando_ninguem_recebeu_mas_havia_celulares():
    class Push:
        class dispositivos:
            @staticmethod
            def tokens():
                return ["a"]

        @staticmethod
        def empurrar(tipo):
            return 0, 0

    assert pedidos.executar_push(Push) == 1


@responses.activate
def test_fila_com_tipo_so_mexe_nos_pedidos_dele():
    responses.add(responses.PATCH, BASE, json=[])
    repo = RepoPedidos(URL, KEY, tipo="conta_nova")
    repo.expirar_antigos("2026-01-01T00:00:00+00:00")
    repo.reivindicar_todos()
    for c in responses.calls:
        assert parse_qs(urlparse(c.request.url).query)["tipo"] == ["eq.conta_nova"]


def test_main_empurra_cada_tipo_para_a_sua_fila(monkeypatch):
    from types import SimpleNamespace

    cfg = SimpleNamespace(sb_url=URL, sb_key=KEY, repo="repo", wpp="wpp", grupo="g")
    enviados = []
    push = SimpleNamespace(empurrar=lambda tipo: enviados.append(tipo) or (1, 0))
    filas = []
    monkeypatch.setattr(pedidos, "configurar_logging", lambda: None)
    monkeypatch.setattr(pedidos, "carregar", lambda: cfg)
    monkeypatch.setattr(pedidos, "rodar", lambda *a, **kw: 0)
    monkeypatch.setattr(pedidos, "criar_push", lambda *a: push)
    monkeypatch.setattr(pedidos, "processar", lambda repo, executar: filas.append(repo._tipo) or executar())
    monkeypatch.setattr(pedidos, "avisar_donos", lambda repo, p: filas.append(repo._tipo))
    monkeypatch.setattr(pedidos, "avisar_chat", lambda url, key, p: filas.append("chat"))
    assert pedidos.main() == 0
    assert filas == [{}, {"tipo": "eq.atualizacao"}, {"tipo": "eq.conta_nova"}, {"tipo": "eq.galera_entrou"}, "chat"]
    assert enviados == ["atualizacao", "conta_nova"]


def test_avisar_donos_uma_vez_por_dono_e_so_a_ele():
    from types import SimpleNamespace

    enviados, feitos = [], []
    repo = SimpleNamespace(
        expirar_antigos=lambda limite: None,
        reivindicar=lambda: [{"id": 1, "conta_id": "a"}, {"id": 2, "conta_id": "a"}, {"id": 3, "conta_id": "b"}, {"id": 4, "conta_id": None}],
        concluir=lambda id, ok, msg: feitos.append(id),
    )
    pedidos.avisar_donos(repo, SimpleNamespace(empurrar=lambda tipo, conta: enviados.append((tipo, conta))))
    assert sorted(enviados) == [("galera_entrou", "a"), ("galera_entrou", "b")]  # sem dono (None) iria para todos
    assert feitos == [1, 2, 3, 4]


@responses.activate
def test_chat_avisa_uma_vez_cada_conta_que_o_banco_devolver():
    from types import SimpleNamespace

    responses.add(responses.POST, f"{URL}/rest/v1/rpc/rodar_chat", json=["a", "b"])
    enviados = []
    pedidos.avisar_chat(URL, KEY, SimpleNamespace(empurrar=lambda tipo, conta: enviados.append((tipo, conta))))
    assert enviados == [("chat", "a"), ("chat", "b")]
    assert responses.calls[0].request.headers["apikey"] == KEY


@responses.activate
def test_chat_fora_do_ar_nao_derruba_o_bot(caplog):
    responses.add(responses.POST, f"{URL}/rest/v1/rpc/rodar_chat", status=404)
    pedidos.avisar_chat(URL, KEY, None)
    assert "HTTPError" in caplog.text and URL not in caplog.text
