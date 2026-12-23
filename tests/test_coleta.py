from datetime import datetime, timezone
from types import SimpleNamespace

import responses

from valorant_bot import coleta, riot
from valorant_bot.contas import RepoContas


def utc(*a):
    return datetime(*a, tzinfo=timezone.utc)


def test_dia_da_loja_vira_as_21h():
    # 10h de Brasília do dia 23: a loja ainda é a do dia 22; 21h03 já é a do 23.
    assert coleta.virada(utc(2026, 12, 23, 13)) == (utc(2026, 12, 23, 0), "2026-12-22")
    assert coleta.virada(utc(2026, 12, 24, 0, 3)) == (utc(2026, 12, 24, 0), "2026-12-23")


@responses.activate
def test_busca_so_quem_esta_em_galera_e_fora_da_principal():
    responses.add(responses.GET, "https://x.co/rest/v1/contas", json=[])
    RepoContas("https://x.co", "K").para_coletar(utc(2026, 12, 23, 0), utc(2026, 12, 23, 12), 10)
    p = responses.calls[0].request.params
    assert "galera_membros!inner(galera_id)" in p["select"]
    assert p["ativo"] == "eq.false" and p["status"] == "neq.expirado" and p["limit"] == "10"
    assert p["or"] == (
        '(status.eq.novo,coletada_em.is.null,coletada_em.lt."2026-12-23T00:00:00+00:00",'
        'and(status.eq.erro,coletada_em.lt."2026-12-23T12:00:00+00:00"))'
    )


class Repo:
    def __init__(self, contas):
        self.contas, self.gravado = contas, {}

    def para_coletar(self, *a):
        return self.contas

    def atualizar(self, id, campos):
        self.gravado.setdefault(id, []).append(campos)


def rodar(monkeypatch, abrir, contas):
    repo, avisos, lojas = Repo(contas), [], []
    monkeypatch.setattr(coleta.riot, "abrir_sessao", abrir)
    monkeypatch.setattr(coleta.skins, "parse_loja", lambda s: [])
    monkeypatch.setattr(coleta, "_coletar_stats", lambda *a: None)
    monkeypatch.setattr(coleta.time, "sleep", lambda s: None)
    historico = SimpleNamespace(gravar=lambda *a: lojas.append(a))
    push = SimpleNamespace(empurrar=lambda *a: avisos.append(a))
    coleta.coletar(repo, historico, None, push, utc(2026, 12, 23, 13))
    return repo.gravado, avisos, lojas


def conta(id):
    return {"id": id, "nome": id, "ssid": "velho", "puuid": "p"}


def test_grava_a_loja_no_dia_certo_e_o_login_renovado(monkeypatch):
    sessao = SimpleNamespace(ssid="renovado", puuid="p", loja=lambda: {})
    gravado, avisos, lojas = rodar(monkeypatch, lambda s: sessao, [conta("a")])
    assert "coletada_em" in gravado["a"][0]  # marcada antes: se travar, não vira laço
    assert gravado["a"][1] == {"ssid": "renovado", "status": "ok", "status_msg": None}
    assert lojas[0][:2] == ("a", "2026-12-22")
    assert avisos == []


def test_login_vencido_avisa_a_pessoa_e_segue_para_a_proxima(monkeypatch):
    def abrir(s):
        raise riot.CookieExpirado()

    gravado, avisos, _ = rodar(monkeypatch, abrir, [conta("a"), conta("b")])
    assert gravado["a"][1]["status"] == "expirado" and gravado["b"][1]["status"] == "expirado"
    assert avisos == [("login", "a"), ("login", "b")]


def test_outro_erro_guarda_o_login_renovado_e_nao_avisa(monkeypatch):
    def loja():
        raise RuntimeError("https://riot/segredo")

    sessao = SimpleNamespace(ssid="renovado", puuid="p", loja=loja)
    gravado, avisos, _ = rodar(monkeypatch, lambda s: sessao, [conta("a")])
    assert gravado["a"][1] == {"ssid": "renovado", "status": "erro", "status_msg": "RuntimeError"}
    assert avisos == []


def test_riot_barrando_para_o_lote(monkeypatch):
    def abrir(s):
        raise riot.RiotBloqueou()

    gravado, _, _ = rodar(monkeypatch, abrir, [conta("a"), conta("b")])
    assert "b" not in gravado
