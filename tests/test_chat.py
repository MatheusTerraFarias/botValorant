import responses

from valorant_bot import chat

URL = "https://abc.supabase.co"
KEY = "chave-secreta"


@responses.activate
def test_chat_avisa_uma_vez_cada_conta_que_o_banco_devolver():
    from types import SimpleNamespace

    responses.add(responses.POST, f"{URL}/rest/v1/rpc/rodar_chat", json=["a", "b"])
    enviados = []
    chat.avisar_chat(URL, KEY, SimpleNamespace(empurrar=lambda tipo, conta: enviados.append((tipo, conta))))
    assert enviados == [("chat", "a"), ("chat", "b")]
    assert responses.calls[0].request.headers["apikey"] == KEY


@responses.activate
def test_chat_fora_do_ar_nao_derruba_o_bot(caplog):
    responses.add(responses.POST, f"{URL}/rest/v1/rpc/rodar_chat", status=404)
    chat.avisar_chat(URL, KEY, None)
    assert "HTTPError" in caplog.text and URL not in caplog.text


def test_fica_um_minuto_olhando_de_5_em_5_segundos(monkeypatch):
    from types import SimpleNamespace

    relogio, vezes = [0.0], []
    monkeypatch.setattr(chat, "carregar", lambda: SimpleNamespace(sb_url=URL, sb_key=KEY))
    monkeypatch.setattr(chat, "criar_push", lambda *a: object())
    monkeypatch.setattr(chat, "avisar_chat", lambda *a: vezes.append(relogio[0]))
    monkeypatch.setattr(chat.time, "monotonic", lambda: relogio[0])
    monkeypatch.setattr(chat.time, "sleep", lambda s: relogio.__setitem__(0, relogio[0] + s))
    assert chat.main() == 0
    assert vezes == [float(s) for s in range(0, 55, 5)]  # sai antes do minuto seguinte, quando o cron abre outro
