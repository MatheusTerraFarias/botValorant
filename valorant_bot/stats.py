"""Coleta de elo e partidas de cada conta (Riot) e gravação no Supabase (PostgREST, chave service_role)."""
import logging
import os
from datetime import datetime, timezone

import requests

log = logging.getLogger(__name__)

TIMEOUT = 15
PAGINA = 20  # tamanho da página do histórico/RR na Riot
MAX_PARTIDAS = 60  # teto de partidas olhadas por coleta
MAX_PARTIDAS_DESDE = 300  # teto na coleta com COLETA_DESDE (varre o histórico até essa data)


class RepoStats:
    def __init__(self, url: str, key: str):
        self._base = url.rstrip("/") + "/rest/v1/"
        self._s = requests.Session()
        self._s.headers.update({
            "apikey": key,
            "Authorization": f"Bearer {key}",
            "Content-Type": "application/json",
        })

    def ids_gravados(self, conta_id: str, ids: list[str]) -> set[str]:
        """Dos `ids`, os match_id já gravados da conta."""
        if not ids:
            return set()
        r = self._s.get(
            self._base + "partida_conta",
            params={
                "select": "match_id",
                "conta_id": f"eq.{conta_id}",
                "match_id": "in.(" + ",".join(ids) + ")",
            },
            timeout=TIMEOUT,
        )
        r.raise_for_status()
        return {linha["match_id"] for linha in r.json()}

    def _upsert(self, tabela: str, conflito: str, corpo) -> None:
        r = self._s.post(
            self._base + tabela,
            params={"on_conflict": conflito},
            json=corpo,
            headers={"Prefer": "resolution=merge-duplicates"},
            timeout=TIMEOUT,
        )
        r.raise_for_status()

    def gravar_elo(self, linha: dict) -> None:
        """Upsert do elo do dia (conta_id, data)."""
        self._upsert("elo_conta", "conta_id,data", linha)

    def gravar_partidas(self, linhas: list[dict]) -> None:
        """Upsert das partidas (conta_id, match_id)."""
        if linhas:
            self._upsert("partida_conta", "conta_id,match_id", linhas)

    def gravar_puuid(self, conta_id: str, puuid: str) -> None:
        """Preenche contas.puuid só se ainda estiver vazio."""
        r = self._s.patch(
            self._base + "contas",
            params={"id": f"eq.{conta_id}", "puuid": "is.null"},
            json={"puuid": puuid},
            headers={"Prefer": "return=minimal"},
            timeout=TIMEOUT,
        )
        r.raise_for_status()


def parse_mmr(mmr: dict) -> tuple[int | None, int | None]:
    """(tier, rr) da última atualização competitiva."""
    ultima = mmr.get("LatestCompetitiveUpdate") or {}
    return ultima.get("TierAfterUpdate"), ultima.get("RankedRatingAfterUpdate")


def parse_rr_por_partida(updates: dict) -> dict[str, int]:
    return {
        m["MatchID"]: m.get("RankedRatingEarned")
        for m in updates.get("Matches") or []
        if m.get("MatchID")
    }


def parse_hs(detalhe: dict, puuid: str) -> tuple[int | None, int | None]:
    """(tiros na cabeça, tiros que acertaram) do jogador, somando o damage[] de cada round."""
    rounds = detalhe.get("roundResults")
    if not rounds:
        return None, None
    cabeca = total = 0
    for rnd in rounds:
        for ps in rnd.get("playerStats") or []:
            if ps.get("subject") != puuid:
                continue
            for dano in ps.get("damage") or []:
                h = dano.get("headshots") or 0
                cabeca += h
                total += h + (dano.get("bodyshots") or 0) + (dano.get("legshots") or 0)
    return cabeca, total


def parse_dano(detalhe: dict, puuid: str) -> int | None:
    """Dano total causado pelo jogador na partida (None sem roundResults)."""
    rounds = detalhe.get("roundResults")
    if not rounds:
        return None
    return sum(
        d.get("damage") or 0
        for rnd in rounds
        for ps in rnd.get("playerStats") or []
        if ps.get("subject") == puuid
        for d in ps.get("damage") or []
    )


def parse_extra(detalhe: dict, puuid: str, time_id) -> dict:
    """{armas: {uuid: {abates, rounds, roundsGanhos}}, aliados: [puuid], adversarios: [puuid]}."""
    armas: dict[str, dict] = {}

    def arma(uuid: str) -> dict:
        return armas.setdefault(uuid.lower(), {"abates": 0, "rounds": 0, "roundsGanhos": 0})

    rounds = detalhe.get("roundResults") or []
    abates = detalhe.get("kills")
    if abates is None:  # formato antigo: abates dentro de cada playerStats
        abates = [k for rnd in rounds for ps in rnd.get("playerStats") or [] for k in ps.get("kills") or []]
    for rnd in rounds:
        for ps in rnd.get("playerStats") or []:
            uuid = (ps.get("economy") or {}).get("weapon")
            if ps.get("subject") == puuid and uuid:
                a = arma(uuid)
                a["rounds"] += 1
                if time_id and rnd.get("winningTeam") == time_id:
                    a["roundsGanhos"] += 1
    for k in abates:
        fim = k.get("finishingDamage") or {}
        if k.get("killer") == puuid and fim.get("damageType") == "Weapon" and fim.get("damageItem"):
            arma(fim["damageItem"])["abates"] += 1

    outros = [p for p in detalhe.get("players") or [] if p.get("subject") and p.get("subject") != puuid]
    return {
        "armas": armas,
        "aliados": [p["subject"] for p in outros if time_id and p.get("teamId") == time_id],
        "adversarios": [p["subject"] for p in outros if not time_id or p.get("teamId") != time_id],
    }


def parse_partida(detalhe: dict, puuid: str, conta_id: str, rr_por_partida: dict) -> dict | None:
    """Linha de partida_conta para o jogador, ou None se ele não estiver na partida."""
    jogador = next((p for p in detalhe.get("players") or [] if p.get("subject") == puuid), None)
    if jogador is None:
        return None
    info = detalhe.get("matchInfo") or {}
    match_id = info.get("matchId")
    st = jogador.get("stats") or {}
    time_ = next((t for t in detalhe.get("teams") or [] if t.get("teamId") == jogador.get("teamId")), None)
    venceu = time_.get("won") if time_ is not None else None
    rounds = (time_ or {}).get("roundsPlayed") or len(detalhe.get("roundResults") or []) or None
    inicio_ms = info.get("gameStartMillis")
    inicio = datetime.fromtimestamp(inicio_ms / 1000, timezone.utc).isoformat() if inicio_ms else None
    cabeca, total = parse_hs(detalhe, puuid)
    return {
        "conta_id": conta_id,
        "match_id": match_id,
        "inicio": inicio,
        "fila": info.get("queueID"),
        "mapa": info.get("mapId"),
        "agente": jogador.get("characterId"),
        "venceu": venceu,
        "k": st.get("kills"),
        "d": st.get("deaths"),
        "a": st.get("assists"),
        "score": st.get("score"),
        "rounds": rounds,
        "hs_cabeca": cabeca,
        "hs_total": total,
        "rr": rr_por_partida.get(match_id),
        "dano": parse_dano(detalhe, puuid),
        "duracao_ms": info.get("gameLengthMillis"),
        "temporada": info.get("seasonId"),
        "extra": parse_extra(detalhe, puuid, jogador.get("teamId")),
    }


def _card(sessao) -> str | None:
    try:
        loadout = sessao.get(f"/personalization/v3/players/{sessao.puuid}/playerloadout")
        return (loadout.get("Identity") or {}).get("PlayerCardID")
    except Exception:
        return None  # sem card não impede o resto


def _desde_ms(desde: str | None) -> int | None:
    """"AAAA-MM-DD" (UTC) → ms; vazio ou inválido → None (coleta normal)."""
    if not desde:
        return None
    try:
        return int(datetime.strptime(desde.strip(), "%Y-%m-%d").replace(tzinfo=timezone.utc).timestamp() * 1000)
    except ValueError:
        log.warning("COLETA_DESDE inválida: use AAAA-MM-DD")
        return None


def coletar(sessao, conta_id: str, repo, data: str, desde: str | None = None) -> None:
    """Grava o elo do dia e as partidas novas da conta. Erros propagam (quem chama isola).

    Normal: para ao achar uma partida já gravada (só as novas). Com `desde` (ou COLETA_DESDE=AAAA-MM-DD
    no ambiente, ex.: o início do ato) varre o histórico que a Riot guarda até essa data, pulando as já
    gravadas: serve para recuperar o ato atual. Rodar uma vez e depois remover a variável.
    """
    corte = _desde_ms(desde if desde is not None else os.environ.get("COLETA_DESDE"))
    limite = MAX_PARTIDAS if corte is None else MAX_PARTIDAS_DESDE
    puuid = sessao.puuid
    nick = (sessao.userinfo.get("acct") or {}).get("game_name")
    tier, rr = parse_mmr(sessao.get(f"/mmr/v1/players/{puuid}"))
    repo.gravar_elo({"conta_id": conta_id, "data": data, "tier": tier, "rr": rr, "nick": nick, "card": _card(sessao)})

    ids: list[str] = []
    gravados: set[str] = set()
    inicio = 0
    while inicio < limite:
        try:
            historico = sessao.get(f"/match-history/v1/history/{puuid}?startIndex={inicio}&endIndex={inicio + PAGINA}")
        except Exception:
            # Passou do histórico que a Riot guarda (ela responde erro): na varredura por data é o fim.
            if corte is not None and inicio > 0:
                break
            raise
        entradas = [h for h in historico.get("History") or [] if h.get("MatchID")]
        pagina = [h["MatchID"] for h in entradas]
        novos = [
            h["MatchID"] for h in entradas
            if h["MatchID"] not in ids and (corte is None or (h.get("GameStartTime") or corte) >= corte)
        ]
        novos = list(dict.fromkeys(novos))
        ids += novos
        gravados |= repo.ids_gravados(conta_id, novos)
        # O histórico vem da mais nova para a mais velha: passou da data, acabou o ato.
        passou = corte is not None and any(0 < (h.get("GameStartTime") or 0) < corte for h in entradas)
        # Normal: para numa partida já gravada, numa página curta/vazia ou sem nada novo.
        # Por data: segue pelas já gravadas até passar da data ou acabar o histórico.
        if passou or len(pagina) < PAGINA or (corte is None and (not novos or gravados)):
            break
        inicio += PAGINA

    rr_por_partida: dict[str, int] = {}
    for inicio in range(0, max(len(ids), 1), PAGINA):
        updates = sessao.get(
            f"/mmr/v1/players/{puuid}/competitiveupdates?startIndex={inicio}&endIndex={inicio + PAGINA}&queue=competitive"
        )
        if not updates.get("Matches"):
            break
        rr_por_partida.update(parse_rr_por_partida(updates))
    linhas = []
    for match_id in ids:
        if match_id in gravados:
            continue
        try:
            linha = parse_partida(
                sessao.get(f"/match-details/v1/matches/{match_id}"), puuid, conta_id, rr_por_partida
            )
        except Exception as e:
            # Uma partida com erro nao trava as outras; so o tipo (a mensagem pode trazer URL).
            log.warning("Falha ao ler uma partida: %s", type(e).__name__)
            continue
        if linha is not None and linha["match_id"]:
            linhas.append(linha)
    repo.gravar_partidas(linhas)
