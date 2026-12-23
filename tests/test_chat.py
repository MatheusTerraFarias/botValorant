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


def test_olha_de_2_em_2_segundos_sem_parar(monkeypatch):
    """Parar e esperar o cron abrir outro deixava minutos inteiros sem ninguém olhando."""
    from types import SimpleNamespace

    import pytest

    relogio, vezes = [0.0], []

    def dormir(s):
        relogio[0] += s
        if relogio[0] >= 600:
            raise KeyboardInterrupt

    monkeypatch.setattr(chat, "carregar", lambda: SimpleNamespace(sb_url=URL, sb_key=KEY))
    monkeypatch.setattr(chat, "criar_push", lambda *a: object())
    monkeypatch.setattr(chat, "avisar_chat", lambda *a: vezes.append(relogio[0]))
    monkeypatch.setattr(chat.time, "monotonic", lambda: relogio[0])
    monkeypatch.setattr(chat.time, "sleep", dormir)
    with pytest.raises(KeyboardInterrupt):
        chat.main()
    assert vezes == [float(s) for s in range(0, 600, 2)]
