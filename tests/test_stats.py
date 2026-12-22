import json
import logging
from datetime import datetime, timezone

import pytest
import responses

from valorant_bot import main, riot, stats
from valorant_bot.skins import Oferta
from valorant_bot.stats import RepoStats

from tests.test_main import GRUPO, FakeRepo, FakeWpp
from tests.test_main import setup as preparar

PUUID = "PUUID-1"
PD = "https://pd.na.a.pvp.net"
URL = "https://proj.supabase.co"
KEY = "chave-secreta"


@pytest.fixture(autouse=True)
def _sem_pausa(monkeypatch):
    monkeypatch.setattr(main, "PAUSA_ENTRE_ENVIOS", 0)


def _sessao():
    return riot.Sessao(
        "TOKEN", "SSID", "ENT", {"sub": PUUID, "acct": {"game_name": "Zeus", "tag_line": "BR1"}}, "v1"
    )


MMR = {"LatestCompetitiveUpdate": {"TierAfterUpdate": 18, "RankedRatingAfterUpdate": 47}}


def _detalhe(match_id="m1", com_rounds=True, venceu=True):
    det = {
        "matchInfo": {
            "matchId": match_id,
            "mapId": "/Game/Maps/Ascent/Ascent",
            "queueID": "competitive",
            "gameStartMillis": 1764720000000,
            "gameLengthMillis": 1800000,
            "seasonId": "ato-1",
        },
        "players": [
            {
                "subject": PUUID,
                "characterId": "agente-uuid",
                "teamId": "Blue",
                "stats": {"score": 5400, "roundsPlayed": 20, "kills": 22, "deaths": 15, "assists": 6},
            },
            {
                "subject": "amigo",
                "characterId": "y",
                "teamId": "Blue",
                "stats": {"score": 1, "roundsPlayed": 20, "kills": 1, "deaths": 1, "assists": 1},
            },
            {
                "subject": "outro",
                "characterId": "x",
                "teamId": "Red",
                "stats": {"score": 1, "roundsPlayed": 20, "kills": 1, "deaths": 1, "assists": 1},
            },
        ],
        "teams": [
            {"teamId": "Blue", "won": venceu, "roundsPlayed": 20},
            {"teamId": "Red", "won": not venceu, "roundsPlayed": 20},
        ],
    }
    if com_rounds:
        det["roundResults"] = [
            {"roundNum": 0, "winningTeam": "Blue", "playerStats": [
                {"subject": PUUID, "economy": {"weapon": "VANDAL-UUID"}, "damage": [
                    {"damage": 50, "headshots": 2, "bodyshots": 3, "legshots": 1},
                    {"damage": 30, "headshots": 1, "bodyshots": 0, "legshots": 0},
                ]},
                {"subject": "outro", "economy": {"weapon": "x"},
                 "damage": [{"damage": 999, "headshots": 9, "bodyshots": 9, "legshots": 9}]},
            ]},
            {"roundNum": 1, "winningTeam": "Red", "playerStats": [
                {"subject": PUUID, "economy": {"weapon": "sheriff-uuid"},
                 "damage": [{"damage": 40, "headshots": 0, "bodyshots": 2, "legshots": 1}]},
            ]},
        ]
        det["kills"] = [
            {"round": 0, "killer": PUUID, "victim": "outro",
             "finishingDamage": {"damageType": "Weapon", "damageItem": "VANDAL-UUID"}},
            {"round": 1, "killer": PUUID, "victim": "outro",
             "finishingDamage": {"damageType": "Ability", "damageItem": "Ultimate"}},
            {"round": 1, "killer": "outro", "victim": PUUID,
             "finishingDamage": {"damageType": "Weapon", "damageItem": "x"}},
        ]
    return det


# --- parse ---

def test_parse_mmr():
    assert stats.parse_mmr(MMR) == (18, 47)
    assert stats.parse_mmr({}) == (None, None)
    assert stats.parse_mmr({"LatestCompetitiveUpdate": None}) == (None, None)


def test_parse_rr_por_partida():
    upd = {"Matches": [{"MatchID": "m1", "RankedRatingEarned": 18}, {"MatchID": "m2", "RankedRatingEarned": -15}]}
    assert stats.parse_rr_por_partida(upd) == {"m1": 18, "m2": -15}
    assert stats.parse_rr_por_partida({}) == {}


def test_parse_hs_soma_so_o_jogador():
    assert stats.parse_hs(_detalhe(), PUUID) == (3, 10)
    assert stats.parse_hs(_detalhe(com_rounds=False), PUUID) == (None, None)


def test_parse_partida():
    linha = stats.parse_partida(_detalhe(), PUUID, "c1", {"m1": 18})
    assert linha == {
        "conta_id": "c1",
        "match_id": "m1",
        "inicio": datetime.fromtimestamp(1764720000, timezone.utc).isoformat(),
        "fila": "competitive",
        "mapa": "/Game/Maps/Ascent/Ascent",
        "agente": "agente-uuid",
        "venceu": True,
        "k": 22,
        "d": 15,
        "a": 6,
        "score": 5400,
        "rounds": 20,
        "hs_cabeca": 3,
        "hs_total": 10,
        "rr": 18,
        "dano": 120,
        "duracao_ms": 1800000,
        "temporada": "ato-1",
        "extra": {
            "armas": {
                "vandal-uuid": {"abates": 1, "rounds": 1, "roundsGanhos": 1},
                "sheriff-uuid": {"abates": 0, "rounds": 1, "roundsGanhos": 0},
            },
            "aliados": ["amigo"],
            "adversarios": ["outro"],
        },
    }


def test_parse_partida_sem_rounds_fica_sem_dano_e_armas():
    linha = stats.parse_partida(_detalhe(com_rounds=False), PUUID, "c1", {})
    assert linha["dano"] is None
    assert linha["extra"] == {"armas": {}, "aliados": ["amigo"], "adversarios": ["outro"]}


def test_parse_partida_abates_pelo_playerstats_quando_sem_kills():
    det = _detalhe()
    del det["kills"]
    det["roundResults"][1]["playerStats"][0]["kills"] = [
        {"killer": PUUID, "victim": "outro", "finishingDamage": {"damageType": "Weapon", "damageItem": "SHERIFF-UUID"}},
    ]
    armas = stats.parse_partida(det, PUUID, "c1", {})["extra"]["armas"]
    assert armas["sheriff-uuid"]["abates"] == 1 and armas["vandal-uuid"]["abates"] == 0


def test_parse_partida_deathmatch_todos_adversarios():
    det = _detalhe(com_rounds=False)
    del det["teams"]
    for p in det["players"]:
        p["teamId"] = p["subject"]  # no mata-mata cada um é um time
    extra = stats.parse_partida(det, PUUID, "c1", {})["extra"]
    assert extra["aliados"] == [] and extra["adversarios"] == ["amigo", "outro"]
    for p in det["players"]:
        del p["teamId"]
    extra = stats.parse_partida(det, PUUID, "c1", {})["extra"]
    assert extra["aliados"] == [] and extra["adversarios"] == ["amigo", "outro"]


def test_parse_partida_derrota_sem_rr_e_rounds_pelo_round_results():
    det = _detalhe(venceu=False)
    del det["teams"]
    linha = stats.parse_partida(det, PUUID, "c1", {})
    assert linha["venceu"] is None
    assert linha["rounds"] == 2
    assert linha["rr"] is None
    det = _detalhe(venceu=False)
    assert stats.parse_partida(det, PUUID, "c1", {})["venceu"] is False


def test_parse_partida_sem_o_jogador_devolve_none():
    assert stats.parse_partida(_detalhe(), "ninguem", "c1", {}) is None


# --- coleta ---

class FakeRepoStats:
    def __init__(self, existentes=()):
        self.existentes = set(existentes)
        self.elos = []
        self.partidas = []
        self.puuids = []

    def ids_gravados(self, conta_id, ids):
        return set(self.existentes) & set(ids)

    def gravar_elo(self, linha):
        self.elos.append(linha)

    def gravar_partidas(self, linhas):
        self.partidas.extend(linhas)

    def gravar_puuid(self, conta_id, puuid):
        self.puuids.append((conta_id, puuid))


def _mock_riot(ids=("m1", "m2")):
    responses.add(
        responses.GET, f"{PD}/personalization/v3/players/{PUUID}/playerloadout",
        json={"Identity": {"PlayerCardID": "card-1"}},
    )
    responses.add(responses.GET, f"{PD}/mmr/v1/players/{PUUID}", json=MMR)
    responses.add(
        responses.GET, f"{PD}/mmr/v1/players/{PUUID}/competitiveupdates",
        json={"Matches": [{"MatchID": "m2", "RankedRatingEarned": 12}]},
    )
    responses.add(
        responses.GET, f"{PD}/match-history/v1/history/{PUUID}",
        json={"History": [{"MatchID": i, "GameStartTime": 1, "QueueID": "competitive"} for i in ids]},
    )
    for i in ids:
        responses.add(responses.GET, f"{PD}/match-details/v1/matches/{i}", json=_detalhe(i))


@responses.activate
def test_coletar_grava_elo_e_so_partidas_novas():
    _mock_riot()
    repo = FakeRepoStats(existentes={"m1"})
    stats.coletar(_sessao(), "c1", repo, "2026-12-03")
    assert repo.elos == [{"conta_id": "c1", "data": "2026-12-03", "tier": 18, "rr": 47, "nick": "Zeus", "card": "card-1"}]
    assert [p["match_id"] for p in repo.partidas] == ["m2"]
    assert repo.partidas[0]["rr"] == 12
    urls = [c.request.url for c in responses.calls]
    assert not any("matches/m1" in u for u in urls)
    assert any("matches/m2" in u for u in urls)
    cab = responses.calls[0].request.headers
    assert cab["Authorization"] == "Bearer TOKEN" and cab["X-Riot-Entitlements-JWT"] == "ENT"
    hist = next(c.request.url for c in responses.calls if "match-history" in c.request.url)
    assert "endIndex=20" in hist


@responses.activate
def test_coletar_pagina_ate_achar_partida_ja_gravada():
    responses.add(responses.GET, f"{PD}/personalization/v3/players/{PUUID}/playerloadout", json={})
    responses.add(responses.GET, f"{PD}/mmr/v1/players/{PUUID}", json=MMR)
    responses.add(responses.GET, f"{PD}/mmr/v1/players/{PUUID}/competitiveupdates", json={"Matches": []})
    ids = [f"m{n}" for n in range(45)]

    def historico(request):
        ini = int(request.url.split("startIndex=")[1].split("&")[0])
        return 200, {}, json.dumps({"History": [{"MatchID": i} for i in ids[ini:ini + 20]]})

    responses.add_callback(responses.GET, f"{PD}/match-history/v1/history/{PUUID}", callback=historico)
    for i in ids:
        responses.add(responses.GET, f"{PD}/match-details/v1/matches/{i}", json=_detalhe(i))
    repo = FakeRepoStats(existentes={"m25"})  # na 2a pagina: nao pede a 3a
    stats.coletar(_sessao(), "c1", repo, "2026-12-03")
    assert len(repo.partidas) == 39  # m0..m39 menos a gravada (m25)
    assert not any("startIndex=40" in c.request.url for c in responses.calls)


@responses.activate
def test_coletar_respeita_o_teto():
    responses.add(responses.GET, f"{PD}/personalization/v3/players/{PUUID}/playerloadout", json={})
    responses.add(responses.GET, f"{PD}/mmr/v1/players/{PUUID}", json=MMR)
    responses.add(responses.GET, f"{PD}/mmr/v1/players/{PUUID}/competitiveupdates", json={"Matches": []})

    def historico(request):
        ini = int(request.url.split("startIndex=")[1].split("&")[0])
        return 200, {}, json.dumps({"History": [{"MatchID": f"m{ini + n}"} for n in range(20)]})

    responses.add_callback(responses.GET, f"{PD}/match-history/v1/history/{PUUID}", callback=historico)
    # detalhes nao mockados: cada partida falha sozinha e so conta o paginamento
    repo = FakeRepoStats()
    stats.coletar(_sessao(), "c1", repo, "2026-12-03")
    hist = [c.request.url for c in responses.calls if "match-history" in c.request.url]
    assert len(hist) == 3  # 60 partidas = teto


@responses.activate
def test_coletar_desde_passa_das_gravadas_e_para_ao_sair_do_ato():
    responses.add(responses.GET, f"{PD}/personalization/v3/players/{PUUID}/playerloadout", json={})
    responses.add(responses.GET, f"{PD}/mmr/v1/players/{PUUID}", json=MMR)
    responses.add(responses.GET, f"{PD}/mmr/v1/players/{PUUID}/competitiveupdates", json={"Matches": []})
    inicio_ato = 1_699_920_000_000  # 2023-11-14 00:00 UTC
    # 45 partidas, da mais nova para a mais velha; as 30 primeiras são do ato, as demais são anteriores.
    ids = [f"m{n}" for n in range(45)]
    quando = {i: inicio_ato + (30 - n) * 1000 if n < 30 else inicio_ato - (n - 29) * 1000 for n, i in enumerate(ids)}

    def historico(request):
        ini = int(request.url.split("startIndex=")[1].split("&")[0])
        return 200, {}, json.dumps({"History": [{"MatchID": i, "GameStartTime": quando[i]} for i in ids[ini:ini + 20]]})

    responses.add_callback(responses.GET, f"{PD}/match-history/v1/history/{PUUID}", callback=historico)
    for i in ids:
        responses.add(responses.GET, f"{PD}/match-details/v1/matches/{i}", json=_detalhe(i))
    repo = FakeRepoStats(existentes={"m5"})  # gravada na 1a pagina: a coleta normal pararia aqui
    stats.coletar(_sessao(), "c1", repo, "2026-12-03", desde="2023-11-14")
    # m0..m29 são do ato (GameStartTime >= início); m30.. são anteriores e ficam de fora.
    assert sorted(p["match_id"] for p in repo.partidas) == sorted(f"m{n}" for n in range(30) if n != 5)
    assert not any("matches/m35" in c.request.url for c in responses.calls)


@responses.activate
def test_coletar_desde_termina_quando_a_riot_responde_erro():
    responses.add(responses.GET, f"{PD}/personalization/v3/players/{PUUID}/playerloadout", json={})
    responses.add(responses.GET, f"{PD}/mmr/v1/players/{PUUID}", json=MMR)
    responses.add(responses.GET, f"{PD}/mmr/v1/players/{PUUID}/competitiveupdates", json={"Matches": []})
    ids = [f"m{n}" for n in range(20)]

    def historico(request):
        ini = int(request.url.split("startIndex=")[1].split("&")[0])
        if ini >= 20:  # além do que a Riot guarda
            return 400, {}, "{}"
        return 200, {}, json.dumps({"History": [{"MatchID": i, "GameStartTime": 2_000_000_000_000} for i in ids]})

    responses.add_callback(responses.GET, f"{PD}/match-history/v1/history/{PUUID}", callback=historico)
    for i in ids:
        responses.add(responses.GET, f"{PD}/match-details/v1/matches/{i}", json=_detalhe(i))
    repo = FakeRepoStats()
    stats.coletar(_sessao(), "c1", repo, "2026-12-03", desde="2026-10-14")
    assert len(repo.partidas) == 20


@responses.activate
def test_coletar_desde_pelo_ambiente(monkeypatch):
    monkeypatch.setenv("COLETA_DESDE", "1970-01-01")
    _mock_riot(ids=("m1", "m2"))
    repo = FakeRepoStats(existentes={"m1"})
    stats.coletar(_sessao(), "c1", repo, "2026-12-03")
    assert [p["match_id"] for p in repo.partidas] == ["m2"]


@responses.activate
def test_coletar_sem_card_ainda_grava_elo():
    _mock_riot(ids=())
    responses.replace(
        responses.GET, f"{PD}/personalization/v3/players/{PUUID}/playerloadout", status=404
    )
    repo = FakeRepoStats()
    stats.coletar(_sessao(), "c1", repo, "2026-12-03")
    assert repo.elos[0]["card"] is None and repo.elos[0]["tier"] == 18
    assert repo.partidas == []


@responses.activate
def test_partida_com_erro_nao_trava_as_outras(caplog):
    _mock_riot(ids=("m1", "m2", "m3"))
    responses.replace(responses.GET, f"{PD}/match-details/v1/matches/m2", status=500)
    repo = FakeRepoStats()
    with caplog.at_level(logging.WARNING):
        stats.coletar(_sessao(), "c1", repo, "2026-12-03")
    assert [p["match_id"] for p in repo.partidas] == ["m1", "m3"]
    avisos = [r for r in caplog.records if r.levelno == logging.WARNING]
    assert len(avisos) == 1 and "HTTPError" in avisos[0].getMessage()
    assert "pvp.net" not in caplog.text


# --- RepoStats ---

@responses.activate
def test_repo_stats_upserts_e_consulta():
    responses.add(responses.GET, f"{URL}/rest/v1/partida_conta", json=[{"match_id": "m1"}, {"match_id": "m9"}])
    responses.add(responses.POST, f"{URL}/rest/v1/elo_conta", status=201)
    responses.add(responses.POST, f"{URL}/rest/v1/partida_conta", status=201)
    repo = RepoStats(URL + "/", KEY)
    assert repo.ids_gravados("c1", ["m1", "m9"]) == {"m1", "m9"}
    assert repo.ids_gravados("c1", []) == set()
    assert len(responses.calls) == 1
    get = responses.calls[0].request
    assert "conta_id=eq.c1" in get.url and get.headers["apikey"] == KEY
    assert "match_id=in.%28m1%2Cm9%29" in get.url or "match_id=in.(m1,m9)" in get.url
    repo.gravar_elo({"conta_id": "c1", "data": "2026-12-03"})
    repo.gravar_partidas([{"conta_id": "c1", "match_id": "m2"}])
    repo.gravar_partidas([])  # nada a gravar: nenhuma chamada
    assert len(responses.calls) == 3
    elo, part = responses.calls[1].request, responses.calls[2].request
    assert elo.headers["Prefer"] == "resolution=merge-duplicates"
    assert "conta_id" in elo.url and "data" in elo.url
    assert part.headers["Prefer"] == "resolution=merge-duplicates"
    assert "match_id" in part.url
    assert json.loads(part.body) == [{"conta_id": "c1", "match_id": "m2"}]


# --- integração com o envio ---

class FakeSessao:
    puuid = PUUID


def test_rodar_coleta_apos_envio_com_a_mesma_sessao(monkeypatch):
    preparar(monkeypatch, {"a": ([Oferta("s1", 875)], "a")})
    ordem = []
    wpp = FakeWpp()
    orig = wpp.imagem_bytes

    def imagem(*a):
        ordem.append("envio")
        orig(*a)

    wpp.imagem_bytes = imagem
    monkeypatch.setattr(stats, "coletar", lambda s, cid, repo, data: ordem.append(("coleta", s, cid)))
    repo_stats = FakeRepoStats()
    assert main.rodar(FakeRepo([{"nome": "A", "ssid": "a"}]), wpp, GRUPO, stats=repo_stats) == 0
    assert ordem[0] == "envio"
    assert ordem[1][0] == "coleta" and ordem[1][2] == "id-A"
    assert ordem[1][1] is not None


def test_rodar_envia_todas_as_lojas_antes_de_coletar_as_estatisticas(monkeypatch):
    preparar(monkeypatch, {"a": ([Oferta("s1", 875)], "a"), "b": ([Oferta("s2", 875)], "b")})
    ordem = []
    wpp = FakeWpp()
    orig = wpp.imagem_bytes

    def imagem(*a):
        ordem.append("envio")
        orig(*a)

    wpp.imagem_bytes = imagem
    monkeypatch.setattr(stats, "coletar", lambda s, cid, repo, data: ordem.append("coleta"))
    repo = FakeRepo([{"nome": "A", "ssid": "a"}, {"nome": "B", "ssid": "b"}])
    assert main.rodar(repo, wpp, GRUPO, stats=FakeRepoStats()) == 0
    assert ordem == ["envio", "envio", "coleta", "coleta"]


def test_rodar_registra_no_log_inicio_envios_e_fim(monkeypatch, caplog):
    preparar(monkeypatch, {"a": ([Oferta("s1", 875)], "a")})
    monkeypatch.setattr(stats, "coletar", lambda *a: None)
    with caplog.at_level(logging.INFO):
        assert main.rodar(FakeRepo([{"nome": "A", "ssid": "a"}]), FakeWpp(), GRUPO, stats=FakeRepoStats()) == 0
    msgs = [r.getMessage() for r in caplog.records]
    assert "Rodada iniciada: 1 conta(s)" in msgs
    assert "Loja de A enviada" in msgs
    assert any(m.startswith("Lojas enviadas em ") for m in msgs)
    assert any(m.startswith("Rodada concluida em ") for m in msgs)
    assert msgs.index("Loja de A enviada") < next(i for i, m in enumerate(msgs) if m.startswith("Rodada concluida"))


class FakePush:
    def __init__(self, ordem=None, quebra=False):
        self.tipos = []
        self.ordem = ordem if ordem is not None else []
        self.quebra = quebra

    def empurrar(self, tipo):
        self.tipos.append(tipo)
        self.ordem.append("push")
        if self.quebra:
            raise RuntimeError("segredo")
        return 1, 0


def test_rodar_empurra_o_aviso_da_loja_depois_das_imagens_e_antes_da_coleta(monkeypatch):
    preparar(monkeypatch, {"a": ([Oferta("s1", 875)], "a")})
    ordem = []
    wpp = FakeWpp()
    orig = wpp.imagem_bytes

    def imagem(*a):
        ordem.append("envio")
        orig(*a)

    wpp.imagem_bytes = imagem
    monkeypatch.setattr(stats, "coletar", lambda *a: ordem.append("coleta"))
    push = FakePush(ordem)
    assert main.rodar(FakeRepo([{"nome": "A", "ssid": "a"}]), wpp, GRUPO, stats=FakeRepoStats(), push=push) == 0
    assert push.tipos == ["loja"]
    assert ordem == ["envio", "push", "coleta"]


def test_rodar_sem_nenhuma_loja_enviada_nao_empurra(monkeypatch):
    preparar(monkeypatch, {})
    push = FakePush()
    main.rodar(FakeRepo([]), FakeWpp(), GRUPO, push=push)
    assert push.tipos == []


def test_falha_ao_empurrar_nao_derruba_a_rodada(monkeypatch, caplog):
    preparar(monkeypatch, {"a": ([Oferta("s1", 875)], "a")})
    monkeypatch.setattr(stats, "coletar", lambda *a: None)
    wpp = FakeWpp()
    with caplog.at_level(logging.WARNING):
        assert main.rodar(FakeRepo([{"nome": "A", "ssid": "a"}]), wpp, GRUPO, stats=FakeRepoStats(), push=FakePush(quebra=True)) == 0
    assert ("imagem_bytes", GRUPO, b"JPG", "A") in wpp.chamadas
    assert "segredo" not in caplog.text


def test_falha_da_coleta_nao_impede_envio(monkeypatch, caplog):
    preparar(monkeypatch, {"a": ([Oferta("s1", 875)], "a")})

    def quebra(*a):
        raise RuntimeError("segredo-token")

    monkeypatch.setattr(stats, "coletar", quebra)
    wpp = FakeWpp()
    repo = FakeRepo([{"nome": "A", "ssid": "a"}])
    with caplog.at_level(logging.WARNING):
        assert main.rodar(repo, wpp, GRUPO, stats=FakeRepoStats()) == 0
    assert ("imagem_bytes", GRUPO, b"JPG", "A") in wpp.chamadas
    assert repo.atualizacoes[0][1]["status"] == "ok"
    avisos = [r for r in caplog.records if r.levelno == logging.WARNING and "estatísticas" in r.getMessage()]
    assert len(avisos) == 1 and "RuntimeError" in avisos[0].getMessage()
    assert "segredo-token" not in caplog.text


def test_sem_repo_stats_nao_coleta(monkeypatch):
    preparar(monkeypatch, {"a": ([Oferta("s1", 875)], "a")})
    chamou = []
    monkeypatch.setattr(stats, "coletar", lambda *a: chamou.append(a))
    assert main.rodar(FakeRepo([{"nome": "A", "ssid": "a"}]), FakeWpp(), GRUPO) == 0
    assert chamou == []


# --- puuid da conta ---

@responses.activate
def test_repo_stats_gravar_puuid_so_quando_vazio():
    responses.add(responses.PATCH, f"{URL}/rest/v1/contas", status=204)
    RepoStats(URL, KEY).gravar_puuid("c1", PUUID)
    req = responses.calls[0].request
    assert "id=eq.c1" in req.url and "puuid=is.null" in req.url
    assert json.loads(req.body) == {"puuid": PUUID}
    assert req.headers["Prefer"] == "return=minimal"


class SessaoComPuuid:
    puuid = PUUID


def test_coleta_grava_puuid_quando_conta_sem_puuid(monkeypatch):
    monkeypatch.setattr(stats, "coletar", lambda *a: None)
    repo = FakeRepoStats()
    main._coletar_stats(repo, SessaoComPuuid(), {"id": "c1", "nome": "A", "puuid": None})
    assert repo.puuids == [("c1", PUUID)]


def test_coleta_nao_regrava_puuid_existente(monkeypatch):
    monkeypatch.setattr(stats, "coletar", lambda *a: None)
    repo = FakeRepoStats()
    main._coletar_stats(repo, SessaoComPuuid(), {"id": "c1", "nome": "A", "puuid": PUUID})
    assert repo.puuids == []


def test_falha_ao_gravar_puuid_nao_impede_coleta(monkeypatch, caplog):
    coletou = []
    monkeypatch.setattr(stats, "coletar", lambda *a: coletou.append(a))

    class Quebra(FakeRepoStats):
        def gravar_puuid(self, conta_id, puuid):
            raise RuntimeError("segredo-chave")

    with caplog.at_level(logging.WARNING):
        main._coletar_stats(Quebra(), SessaoComPuuid(), {"id": "c1", "nome": "A"})
    assert len(coletou) == 1
    avisos = [r for r in caplog.records if r.levelno == logging.WARNING]
    assert len(avisos) == 1 and "RuntimeError" in avisos[0].getMessage()
    assert "segredo-chave" not in caplog.text
