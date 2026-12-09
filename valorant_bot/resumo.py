"""Resumo semanal do grupo no WhatsApp (cron domingo 21h10 Brasília).

Lê `partida_conta`/`elo_conta` da semana (segunda 00h → domingo 23h59, Brasília) e manda
uma imagem com os destaques e o ranking de elo.
"""
import logging
import sys
from dataclasses import dataclass
from datetime import datetime, timedelta, timezone

import requests

from valorant_bot import grade

log = logging.getLogger(__name__)

TIMEOUT = 15
BRASILIA = timezone(timedelta(hours=-3))
MIN_PARTIDAS = 3  # mínimo para HS% e K/D
TIERS_URL = "https://valorant-api.com/v1/competitivetiers?language=pt-BR"
LEGENDA = "📊 Resumo da semana"
SEM_PARTIDAS = "Ninguém jogou essa semana 😴"
SEM_ELO = "Sem elo"


@dataclass
class Destaque:
    titulo: str
    nome: str
    valor: str


@dataclass
class LinhaRanking:
    nome: str
    elo: str
    rr: int | None
    tier: int | None = None
    partidas: int = 0


@dataclass
class Resumo:
    destaques: list[Destaque]
    ranking: list[LinhaRanking]


class RepoResumo:
    def __init__(self, url: str, key: str, pagina: int = 1000):
        self._base = url.rstrip("/") + "/rest/v1/"
        self._pagina = pagina  # limite padrão de linhas do PostgREST
        self._s = requests.Session()
        self._s.headers.update({"apikey": key, "Authorization": f"Bearer {key}"})

    def _get(self, tabela: str, params) -> list[dict]:
        r = self._s.get(self._base + tabela, params=params, timeout=TIMEOUT)
        r.raise_for_status()
        return r.json()

    def contas_ativas(self) -> list[dict]:
        return self._get("contas", {"select": "id,nome", "ativo": "eq.true", "order": "criado_em.asc"})

    def partidas(self, ini: datetime, fim: datetime) -> list[dict]:
        """Todas as partidas com início em [ini, fim), em páginas até vir uma curta."""
        linhas: list[dict] = []
        offset = 0
        while True:
            pagina = self._get("partida_conta", [
                ("select", "conta_id,match_id,inicio,fila,k,d,hs_cabeca,hs_total,rr"),
                ("inicio", f"gte.{ini.isoformat()}"),
                ("inicio", f"lt.{fim.isoformat()}"),
                ("order", "inicio.asc,conta_id.asc,match_id.asc"),
                ("limit", str(self._pagina)),
                ("offset", str(offset)),
            ])
            linhas.extend(pagina)
            if len(pagina) < self._pagina:
                return linhas
            offset += self._pagina

    def ultimo_elo(self, conta_id: str) -> dict | None:
        linhas = self._get("elo_conta", {
            "select": "tier,rr,nick", "conta_id": f"eq.{conta_id}", "order": "data.desc", "limit": "1",
        })
        return linhas[0] if linhas else None


def carregar_tiers() -> dict[int, str]:
    """Nome pt-BR de cada tier no episódio mais recente do valorant-api."""
    r = requests.get(TIERS_URL, timeout=TIMEOUT)
    r.raise_for_status()
    ultimo = r.json()["data"][-1]
    return {t["tier"]: str(t["tierName"]).title() for t in ultimo["tiers"]}


def semana(agora: datetime) -> tuple[datetime, datetime]:
    """(segunda 00h, próxima segunda 00h) da semana de Brasília que contém `agora`, em UTC."""
    local = agora.astimezone(BRASILIA)
    segunda = (local - timedelta(days=local.weekday())).replace(hour=0, minute=0, second=0, microsecond=0)
    return segunda.astimezone(timezone.utc), (segunda + timedelta(days=7)).astimezone(timezone.utc)


def titulo_semana(ini: datetime) -> str:
    seg = ini.astimezone(BRASILIA)
    dom = seg + timedelta(days=6)
    return f"Resumo da semana · {seg:%d/%m}–{dom:%d/%m}"


def _melhor(valores: dict[str, float], nomes: dict[str, str]) -> str | None:
    if not valores:
        return None
    return min(valores, key=lambda c: (-valores[c], nomes[c].lower()))


def calcular(contas: list[dict], partidas: list[dict], elos: dict[str, dict | None],
             tiers: dict[int, str]) -> Resumo:
    nomes = {}
    for c in contas:
        elo = elos.get(c["id"]) or {}
        nomes[c["id"]] = elo.get("nick") or c.get("nome") or "?"
    por_conta: dict[str, list[dict]] = {}
    for p in partidas:
        if p.get("conta_id") in nomes:
            por_conta.setdefault(p["conta_id"], []).append(p)

    destaques = []
    jogos = {c: len(ps) for c, ps in por_conta.items()}
    if (c := _melhor(jogos, nomes)) is not None:
        n = jogos[c]
        destaques.append(Destaque("Quem mais jogou", nomes[c], f"{n} partida{'s' if n != 1 else ''}"))

    hs, kd, rr = {}, {}, {}
    for c, ps in por_conta.items():
        if len(ps) >= MIN_PARTIDAS:
            tot = sum(p.get("hs_total") or 0 for p in ps)
            if tot:
                hs[c] = sum(p.get("hs_cabeca") or 0 for p in ps) / tot
            kd[c] = sum(p.get("k") or 0 for p in ps) / max(sum(p.get("d") or 0 for p in ps), 1)
        comp = [p["rr"] for p in ps if p.get("fila") == "competitive" and p.get("rr") is not None]
        if comp:
            rr[c] = sum(comp)
    if (c := _melhor(hs, nomes)) is not None:
        destaques.append(Destaque("Maior HS%", nomes[c], f"{round(hs[c] * 100)}%"))
    if (c := _melhor(kd, nomes)) is not None:
        destaques.append(Destaque("Maior K/D", nomes[c], f"{kd[c]:.2f}"))
    if (c := _melhor(rr, nomes)) is not None and rr[c] > 0:
        destaques.append(Destaque("Quem mais subiu", nomes[c], f"+{rr[c]} RR"))

    ranking = []
    for c in contas:
        elo = elos.get(c["id"]) or {}
        tier = elo.get("tier")
        if tier and tier >= 3 and tier in tiers:
            ranking.append(LinhaRanking(nomes[c["id"]], tiers[tier], elo.get("rr"), tier, jogos.get(c["id"], 0)))
        else:
            ranking.append(LinhaRanking(nomes[c["id"]], SEM_ELO, None, None, jogos.get(c["id"], 0)))
    ranking.sort(key=lambda x: (-(x.tier or -1), -(x.rr or 0), x.nome.lower()))
    return Resumo(destaques, ranking)


def texto_resumo(titulo: str, r: Resumo) -> str:
    linhas = [f"📊 {titulo}", ""]
    linhas += [f"{d.titulo}: {d.nome} ({d.valor})" for d in r.destaques]
    linhas += ["", "Ranking de elo:"]
    for i, x in enumerate(r.ranking, 1):
        rr = f" ({x.rr} RR)" if x.rr is not None else ""
        linhas.append(f"{i}. {x.nome} — {x.elo}{rr}")
    return "\n".join(linhas)


def rodar(repo, wpp, grupo: str, tiers_fn=carregar_tiers, agora: datetime | None = None) -> int:
    ini, fim = semana(agora or datetime.now(timezone.utc))
    titulo = titulo_semana(ini)
    try:
        contas = repo.contas_ativas()
        ids = {c["id"] for c in contas}
        partidas = [p for p in repo.partidas(ini, fim) if p.get("conta_id") in ids]
        if partidas:
            elos = {c["id"]: repo.ultimo_elo(c["id"]) for c in contas}
            tiers = tiers_fn()
    except Exception as e:
        log.warning("Falha ao ler dados do resumo: %s", type(e).__name__)
        return 1
    try:
        if not partidas:
            wpp.texto(grupo, SEM_PARTIDAS)
            return 0
        r = calcular(contas, partidas, elos, tiers)
        try:
            imagem = grade.montar_resumo(titulo, r.destaques, r.ranking)
        except Exception as e:
            log.warning("Falha ao desenhar o resumo: %s", type(e).__name__)
            wpp.texto(grupo, texto_resumo(titulo, r))
            return 0
        wpp.imagem_bytes(grupo, imagem, LEGENDA)
        return 0
    except Exception as e:
        log.warning("Falha ao enviar o resumo: %s", type(e).__name__)
        return 1


def main() -> int:
    from valorant_bot.config import carregar, configurar_logging

    configurar_logging()
    cfg = carregar()
    if cfg is None:
        return 2
    return rodar(RepoResumo(cfg.sb_url, cfg.sb_key), cfg.wpp, cfg.grupo)


if __name__ == "__main__":
    sys.exit(main())
