import json

import pytest
import requests
import responses

from valorant_bot.contas import RepoContas

URL = "https://proj.supabase.co"
KEY = "chave-secreta"
BASE = f"{URL}/rest/v1/contas"


@responses.activate
def test_listar_ativas_filtra_e_envia_chave():
    responses.add(responses.GET, BASE, json=[{"id": "1", "nome": "a", "ssid": "s"}])
    r = RepoContas(URL, KEY).listar_ativas()
    assert r == [{"id": "1", "nome": "a", "ssid": "s"}]
    req = responses.calls[0].request
    assert "select=id%2Cnome%2Cssid%2Cacessorios_enviados%2Cpuuid" in req.url or "select=id,nome,ssid,acessorios_enviados,puuid" in req.url
    assert "ativo=eq.true" in req.url
    assert "order=criado_em.asc" in req.url
    assert req.headers["apikey"] == KEY
    assert req.headers["Authorization"] == f"Bearer {KEY}"


@responses.activate
def test_atualizar_faz_patch_por_id():
    responses.add(responses.PATCH, BASE, status=204)
    RepoContas(URL + "/", KEY).atualizar("abc", {"status": "ok"})
    req = responses.calls[0].request
    assert "id=eq.abc" in req.url
    assert json.loads(req.body) == {"status": "ok"}
    assert req.headers["Prefer"] == "return=minimal"


@responses.activate
def test_inserir_posta_nome_e_ssid():
    responses.add(responses.POST, BASE, status=201)
    RepoContas(URL, KEY).inserir("n", "s")
    req = responses.calls[0].request
    assert json.loads(req.body) == {"nome": "n", "ssid": "s"}


@responses.activate
def test_erro_http_levanta():
    responses.add(responses.GET, BASE, status=401, json={"message": "x"})
    with pytest.raises(requests.HTTPError) as e:
        RepoContas(URL, KEY).listar_ativas()
    assert KEY not in str(e.value)
