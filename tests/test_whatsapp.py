import base64
import json

import pytest
import responses

from valorant_bot.whatsapp import Wuzapi

BASE = "http://wuzapi.test:8080"
GRUPO = "120363000000000000@g.us"
IMG = "https://media.valorant-api.com/skin.png"


def cliente():
    return Wuzapi(BASE + "/", "SEGREDO")


@responses.activate
def test_texto_envia_token_e_corpo():
    responses.add(responses.POST, f"{BASE}/chat/send/text",
                  json={"success": True}, status=200)
    cliente().texto(GRUPO, "ola")
    req = responses.calls[0].request
    assert req.headers["Token"] == "SEGREDO"
    assert json.loads(req.body) == {"Phone": GRUPO, "Body": "ola"}


@responses.activate
def test_imagem_envia_base64():
    responses.add(responses.GET, IMG, body=b"\x89PNGdata", status=200,
                  content_type="image/png")
    responses.add(responses.POST, f"{BASE}/chat/send/image",
                  json={"success": True}, status=200)
    cliente().imagem(GRUPO, IMG, "legenda")
    req = responses.calls[1].request
    assert req.headers["Token"] == "SEGREDO"
    corpo = json.loads(req.body)
    esperado = base64.b64encode(b"\x89PNGdata").decode()
    assert corpo == {"Phone": GRUPO,
                     "Image": f"data:image/png;base64,{esperado}",
                     "Caption": "legenda"}


@responses.activate
def test_imagem_cai_para_texto_se_download_falha():
    responses.add(responses.GET, IMG, status=404)
    responses.add(responses.POST, f"{BASE}/chat/send/text",
                  json={"success": True}, status=200)
    cliente().imagem(GRUPO, IMG, "legenda")
    urls = [c.request.url for c in responses.calls]
    assert urls == [IMG, f"{BASE}/chat/send/text"]
    assert json.loads(responses.calls[1].request.body) == {
        "Phone": GRUPO, "Body": "legenda"}


@responses.activate
def test_erro_wuzapi_levanta():
    responses.add(responses.POST, f"{BASE}/chat/send/text",
                  json={"success": False, "error": "no session"}, status=500)
    with pytest.raises(RuntimeError) as exc:
        cliente().texto(GRUPO, "ola")
    assert "500" in str(exc.value)
    assert "no session" in str(exc.value)
    assert "SEGREDO" not in str(exc.value)


@responses.activate
def test_success_false_com_status_200_levanta():
    responses.add(responses.POST, f"{BASE}/chat/send/text",
                  json={"success": False, "error": "boom"}, status=200)
    with pytest.raises(RuntimeError):
        cliente().texto(GRUPO, "ola")


@responses.activate
def test_imagem_bytes_envia_jpeg_base64():
    import base64 as b64
    import json as js

    responses.post(BASE + "/chat/send/image", json={"success": True})
    Wuzapi(BASE, "tok").imagem_bytes("g@g.us", b"\xff\xd8abc", "legenda")
    corpo = js.loads(responses.calls[0].request.body)
    assert corpo == {
        "Phone": "g@g.us",
        "Image": "data:image/jpeg;base64," + b64.b64encode(b"\xff\xd8abc").decode(),
        "Caption": "legenda",
    }
