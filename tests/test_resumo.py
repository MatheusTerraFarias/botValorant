import io
import logging
from datetime import date, datetime, timezone

import pytest
import responses
from PIL import Image

from valorant_bot import grade, resumo
from valorant_bot.resumo import RepoResumo

from tests.test_main import GRUPO, FakeWpp

URL = "https://proj.supabase.co"
KEY = "chave-secreta"
TIERS_URL = "https://valorant-api.com/v1/competitivetiers?language=pt-BR"

# Domingo 21:10 em Brasília = segunda 00:10 UTC
AGORA = datetime(2026, 12, 7, 0, 10, tzinfo=timezone.utc)


def _p(conta, k=10, d=10, cab=5, tot=20, fila="competitive", rr=None, inicio="2026-12-02T20:00:00+00:00"):
    return {"conta_id": conta, "inicio": inicio, "fila": fila, "k": k, "d": d,
            "hs_cabeca": cab, "hs_total": tot, "rr": rr}


CONTAS = [{"id": "a", "nome": "Ana"}, {"id": "b", "nome": "Beto"}, {"id": "c", "nome": "Caio"}]
TIERS = {0: "Sem classificação", 18: "Ouro 1", 24: "Imortal 1"}


def test_semana_do_domingo_em_brasilia():
    ini, fim = resumo.semana(AGORA)
    assert ini == datetime(2026, 11, 30, 3, 0, tzinfo=timezone.utc)
    assert fim == datetime(2026, 12, 7, 3, 0, tzinfo=timezone.utc)
    assert resumo.titulo_semana(ini) == "Resumo da semana · 30/11–06/12"


def test_calcular_destaques_e_ranking():
    partidas = (
        [_p("a", k=20, d=10, cab=10, tot=20, rr=20) for _ in range(3)]  # K/D 2, HS 50%, +60
        + [_p("b", k=10, d=10, cab=15, tot=20, rr=-5) for _ in range(4)]  # 4 partidas, HS 75%
        + [_p("c", k=50, d=1, cab=20, tot=20, rr=30)]  # 1 partida: fora de HS/KD
        + [_p("c", fila="unrated", rr=None)]
    )
    elos = {"a": {"tier": 18, "rr": 40, "nick": "AnaNick"}, "b": {"tier": 24, "rr": 10, "nick": None}}
    r = resumo.calcular(CONTAS, partidas, elos, TIERS)
    d = {x.titulo: (x.nome, x.valor) for x in r.destaques}
    assert d["Quem mais jogou"] == ("Beto", "4 partidas")
    assert d["Maior HS%"] == ("Beto", "75%")
    assert d["Maior K/D"] == ("AnaNick", "2.00")
    assert d["Quem mais subiu"] == ("AnaNick", "+60 RR")
    assert [(x.nome, x.elo, x.rr) for x in r.ranking] == [
        ("Beto", "Imortal 1", 10), ("AnaNick", "Ouro 1", 40), ("Caio", "Sem elo", None),
    ]
    assert {x.nome: x.partidas for x in r.ranking} == {"Beto": 4, "AnaNick": 3, "Caio": 2}


def test_partidas_zero_e_singular_no_ranking():
    r = resumo.calcular(CONTAS, [_p("a")], {}, TIERS)
    assert {x.nome: x.partidas for x in r.ranking} == {"Ana": 1, "Beto": 0, "Caio": 0}
    img = Image.open(io.BytesIO(grade.montar_resumo("t", r.destaques, r.ranking)))
    assert img.width == 1200


def test_calcular_sem_minimo_de_partidas_esconde_hs_e_kd():
    r = resumo.calcular(CONTAS, [_p("a"), _p("a")], {}, TIERS)
    titulos = [x.titulo for x in r.destaques]
    assert "Maior HS%" not in titulos and "Maior K/D" not in titulos
    assert "Quem mais jogou" in titulos


def test_ninguem_subiu_esconde_destaque_de_rr():
    r = resumo.calcular(CONTAS, [_p("a", rr=-10)] * 3, {}, TIERS)
    assert "Quem mais subiu" not in [x.titulo for x in r.destaques]


def test_montar_resumo_gera_imagem_1200():
    r = resumo.calcular(CONTAS, [_p("a", rr=10)] * 3, {}, TIERS)
    dados = grade.montar_resumo("Resumo da semana · 30/11–06/12", r.destaques, r.ranking)
    img = Image.open(io.BytesIO(dados))
    assert img.width == 1200


class FakeRepo:
    def __init__(self, partidas, falha=False):
        self._partidas = partidas
        self.falha = falha
        self.intervalo = None

    def contas_ativas(self):
        if self.falha:
            raise RuntimeError("supabase caiu")
        return CONTAS

    def partidas(self, ini, fim):
        self.intervalo = (ini, fim)
        return self._partidas

    def ultimo_elo(self, conta_id):
        return {"a": {"tier": 18, "rr": 40, "nick": "AnaNick"}}.get(conta_id)


def test_rodar_envia_imagem():
    wpp, repo = FakeWpp(), FakeRepo([_p("a")] * 3)
    assert resumo.rodar(repo, wpp, GRUPO, lambda: TIERS, AGORA) == 0
    assert repo.intervalo == resumo.semana(AGORA)
    [(tipo, destino, dados, legenda)] = wpp.chamadas
    assert (tipo, destino, legenda) == ("imagem_bytes", GRUPO, "📊 Resumo da semana")
    assert Image.open(io.BytesIO(dados)).width == 1200


def test_rodar_semana_sem_partidas():
    wpp = FakeWpp()
    assert resumo.rodar(FakeRepo([]), wpp, GRUPO, lambda: TIERS, AGORA) == 0
    assert wpp.chamadas == [("texto", GRUPO, "Ninguém jogou essa semana 😴")]


def test_falha_no_desenho_manda_texto(monkeypatch):
    def quebra(*a, **k):
        raise OSError("fonte")

    monkeypatch.setattr(grade, "montar_resumo", quebra)
    wpp = FakeWpp()
    assert resumo.rodar(FakeRepo([_p("a")] * 3), wpp, GRUPO, lambda: TIERS, AGORA) == 0
    [(tipo, destino, msg)] = wpp.chamadas
    assert tipo == "texto" and destino == GRUPO
    assert msg.startswith("📊 Resumo da semana · 30/11–06/12")
    assert "Quem mais jogou: AnaNick (3 partidas)" in msg
    assert "1. AnaNick — Ouro 1 (40 RR)" in msg


def test_falha_no_supabase_nao_envia(caplog):
    wpp = FakeWpp()
    with caplog.at_level(logging.WARNING):
        assert resumo.rodar(FakeRepo([], falha=True), wpp, GRUPO, lambda: TIERS, AGORA) == 1
    assert wpp.chamadas == []
    assert "RuntimeError" in caplog.text and "supabase caiu" not in caplog.text


def test_falha_no_catalogo_nao_envia():
    def quebra():
        raise ValueError("catalogo")

    wpp = FakeWpp()
    assert resumo.rodar(FakeRepo([_p("a")]), wpp, GRUPO, quebra, AGORA) == 1
    assert wpp.chamadas == []


@responses.activate
def test_carregar_tiers_usa_ultimo_episodio():
    responses.get(TIERS_URL, json={"data": [
        {"tiers": [{"tier": 18, "tierName": "VELHO"}]},
        {"tiers": [{"tier": 0, "tierName": "SEM CLASSIFICAÇÃO"}, {"tier": 18, "tierName": "OURO 1"}]},
    ]})
    assert resumo.carregar_tiers() == {0: "Sem Classificação", 18: "Ouro 1"}


@responses.activate
def test_repo_partidas_pagina_e_filtra_semana():
    ini, fim = resumo.semana(AGORA)
    base = f"{URL}/rest/v1/partida_conta"
    responses.get(base, json=[_p("a")] * 1000)
    responses.get(base, json=[_p("b")])
    linhas = RepoResumo(URL, KEY, pagina=1000).partidas(ini, fim)
    assert len(linhas) == 1001
    q = responses.calls[0].request.url
    assert "inicio=gte.2026-11-30T03%3A00%3A00%2B00%3A00" in q
    assert "inicio=lt.2026-12-07T03%3A00%3A00%2B00%3A00" in q
    assert "offset=1000" in responses.calls[1].request.url


@responses.activate
def test_repo_ultimo_elo_e_contas():
    responses.get(f"{URL}/rest/v1/elo_conta", json=[{"tier": 18, "rr": 3, "nick": "X"}])
    responses.get(f"{URL}/rest/v1/contas", json=CONTAS)
    repo = RepoResumo(URL, KEY)
    assert repo.ultimo_elo("a") == {"tier": 18, "rr": 3, "nick": "X"}
    assert "order=data.desc" in responses.calls[0].request.url
    assert repo.contas_ativas() == CONTAS
    assert "ativo=eq.true" in responses.calls[1].request.url
