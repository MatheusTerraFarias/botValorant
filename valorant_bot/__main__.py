import sys
from pathlib import Path

from valorant_bot.config import carregar, configurar_logging
from valorant_bot.historico import RepoHistorico
from valorant_bot.main import rodar
from valorant_bot.push import criar_push
from valorant_bot.stats import RepoStats


def main() -> int:
    configurar_logging()
    cfg = carregar()
    if cfg is None:
        return 2
    return rodar(
        cfg.repo, cfg.wpp, cfg.grupo,
        historico=RepoHistorico(cfg.sb_url, cfg.sb_key),
        stats=RepoStats(cfg.sb_url, cfg.sb_key),
        push=criar_push(Path(__file__).resolve().parent.parent, cfg.sb_url, cfg.sb_key),
    )


if __name__ == "__main__":
    sys.exit(main())
