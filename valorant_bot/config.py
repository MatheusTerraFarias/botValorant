"""Carrega o .env e monta os clientes usados pelo bot."""
import logging
import os
from typing import NamedTuple
from pathlib import Path

from dotenv import load_dotenv

from valorant_bot.contas import RepoContas
from valorant_bot.whatsapp import Wuzapi


class Config(NamedTuple):
    wpp: Wuzapi
    repo: RepoContas
    grupo: str
    sb_url: str
    sb_key: str


def configurar_logging() -> None:
    logging.basicConfig(level=logging.INFO, format="%(asctime)s %(levelname)s %(message)s")


def carregar() -> Config | None:
    """Retorna a Config, ou None se faltar variavel."""
    raiz = Path(__file__).resolve().parent.parent
    load_dotenv(raiz / ".env")
    url = os.environ.get("WUZAPI_URL")
    token = os.environ.get("WUZAPI_TOKEN")
    grupo = os.environ.get("GRUPO_ID")
    sb_url = os.environ.get("SUPABASE_URL")
    sb_key = os.environ.get("SUPABASE_KEY")
    obrigatorias = (
        ("WUZAPI_URL", url), ("WUZAPI_TOKEN", token), ("GRUPO_ID", grupo),
        ("SUPABASE_URL", sb_url), ("SUPABASE_KEY", sb_key),
    )
    faltando = [n for n, v in obrigatorias if not v]
    if faltando:
        logging.error("Variaveis de ambiente ausentes: %s", ", ".join(faltando))
        return None
    return Config(Wuzapi(url, token), RepoContas(sb_url, sb_key), grupo, sb_url, sb_key)

