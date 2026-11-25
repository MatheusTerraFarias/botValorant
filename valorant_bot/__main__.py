import logging
import os
import sys
from pathlib import Path

from dotenv import load_dotenv

from valorant_bot.main import rodar
from valorant_bot.whatsapp import Wuzapi


def main() -> int:
    logging.basicConfig(level=logging.INFO, format="%(asctime)s %(levelname)s %(message)s")
    raiz = Path(__file__).resolve().parent.parent
    load_dotenv(raiz / ".env")
    url = os.environ.get("WUZAPI_URL")
    token = os.environ.get("WUZAPI_TOKEN")
    grupo = os.environ.get("GRUPO_ID")
    faltando = [n for n, v in (("WUZAPI_URL", url), ("WUZAPI_TOKEN", token), ("GRUPO_ID", grupo)) if not v]
    if faltando:
        logging.error("Variaveis de ambiente ausentes: %s", ", ".join(faltando))
        return 2
    return rodar(raiz / "contas.json", Wuzapi(url, token), grupo)


if __name__ == "__main__":
    sys.exit(main())
