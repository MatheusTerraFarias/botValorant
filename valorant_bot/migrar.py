"""Migracao unica: copia contas.json para a tabela contas do Supabase."""
import json
import logging
import os
import sys
from pathlib import Path

from dotenv import load_dotenv

from valorant_bot.contas import RepoContas


def migrar(contas_path: Path, repo) -> int:
    if repo.listar_ativas():
        print("A tabela já tem contas; nada feito.")
        return 0
    contas = json.loads(Path(contas_path).read_text(encoding="utf-8"))
    for c in contas:
        repo.inserir(c["nome"], c["ssid"])
    return len(contas)


def main() -> int:
    logging.basicConfig(level=logging.INFO, format="%(asctime)s %(levelname)s %(message)s")
    raiz = Path(__file__).resolve().parent.parent
    load_dotenv(raiz / ".env")
    url = os.environ.get("SUPABASE_URL")
    key = os.environ.get("SUPABASE_KEY")
    faltando = [n for n, v in (("SUPABASE_URL", url), ("SUPABASE_KEY", key)) if not v]
    if faltando:
        logging.error("Variaveis de ambiente ausentes: %s", ", ".join(faltando))
        return 2
    n = migrar(raiz / "contas.json", RepoContas(url, key))
    print(f"Inseridas {n} contas.")
    return 0


if __name__ == "__main__":
    sys.exit(main())
