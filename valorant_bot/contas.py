"""Repositório de contas no Supabase (PostgREST, chave service_role)."""
import requests

TIMEOUT = 15


class RepoContas:
    def __init__(self, url: str, key: str):
        self._base = url.rstrip("/") + "/rest/v1/contas"
        self._s = requests.Session()
        self._s.headers.update({
            "apikey": key,
            "Authorization": f"Bearer {key}",
            "Content-Type": "application/json",
        })

    def listar_ativas(self) -> list[dict]:
        r = self._s.get(
            self._base,
            params={"select": "id,nome,ssid,acessorios_enviados,puuid", "ativo": "eq.true", "order": "criado_em.asc"},
            timeout=TIMEOUT,
        )
        r.raise_for_status()
        return r.json()

    def atualizar(self, id: str, campos: dict) -> None:
        r = self._s.patch(
            self._base,
            params={"id": f"eq.{id}"},
            json=campos,
            headers={"Prefer": "return=minimal"},
            timeout=TIMEOUT,
        )
        r.raise_for_status()

    def inserir(self, nome: str, ssid: str) -> None:
        r = self._s.post(self._base, json={"nome": nome, "ssid": ssid}, timeout=TIMEOUT)
        r.raise_for_status()
