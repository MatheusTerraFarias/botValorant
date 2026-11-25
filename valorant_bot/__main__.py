import sys

from valorant_bot.config import carregar, configurar_logging
from valorant_bot.main import rodar


def main() -> int:
    configurar_logging()
    cfg = carregar()
    if cfg is None:
        return 2
    wpp, repo, grupo, _, _ = cfg
    return rodar(repo, wpp, grupo)


if __name__ == "__main__":
    sys.exit(main())
