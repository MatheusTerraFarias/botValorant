"""Histórico diário da loja de cada conta no Supabase (PostgREST, chave service_role)."""
import requests

TIMEOUT = 15


class RepoHistorico:
    def __init__(self, url: str, key: str):
        self._base = url.rstrip("/") + "/rest/v1/historico_loja"
        self._s = requests.Session()
        self._s.headers.update({
            "apikey": key,
            "Authorization": f"Bearer {key}",
            "Content-Type": "application/json",
        })

    def gravar(
        self,
        conta_id: str,
        data: str,
        diaria: list[dict],
        mercado: list[dict] | None,
        acessorios: list[dict] | None,
    ) -> None:
        """Upsert da loja do dia (conta_id, data); regrava se já existir."""
        r = self._s.post(
            self._base,
            params={"on_conflict": "conta_id,data"},
            json={
                "conta_id": conta_id,
                "data": data,
                "diaria": diaria,
                "mercado": mercado,
                "acessorios": acessorios,
            },
            headers={"Prefer": "resolution=merge-duplicates"},
            timeout=TIMEOUT,
        )
        r.raise_for_status()
