import logging
from pathlib import Path

from valorant_bot import push as p


class FakeCred:
    valid = True
    token = "TOK-OAUTH"


class FakeResp:
    def __init__(self, status, corpo=None):
        self.status_code = status
        self._corpo = corpo or {}

    def json(self):
        return self._corpo


class FakeSessao:
    def __init__(self, resposta=None, erro=None):
        self.resposta = resposta or FakeResp(200)
        self.erro = erro
        self.chamadas = []

    def post(self, url, json=None, headers=None, timeout=None):
        self.chamadas.append((url, json, headers))
        if self.erro:
            raise self.erro
        return self.resposta


def fcm(sessao):
    return p.Fcm(FakeCred(), "havenhub-x", sessao)


def test_enviar_manda_dado_sem_texto_com_prioridade_alta():
    s = FakeSessao()
    assert fcm(s).enviar("tok-1", "loja") == p.OK
    url, corpo, headers = s.chamadas[0]
    assert url == "https://fcm.googleapis.com/v1/projects/havenhub-x/messages:send"
    assert corpo == {"message": {"token": "tok-1", "data": {"tipo": "loja"}, "android": {"priority": "HIGH"}}}
    assert headers["Authorization"] == "Bearer TOK-OAUTH"


def test_token_morto_vira_invalido():
    s = FakeSessao(FakeResp(404, {"error": {"status": "NOT_FOUND"}}))
    assert fcm(s).enviar("tok", "loja") == p.INVALIDO
    s = FakeSessao(FakeResp(400, {"error": {"status": "INVALID_ARGUMENT"}}))
    assert fcm(s).enviar("tok", "loja") == p.INVALIDO


def test_erro_do_servidor_ou_de_rede_nao_apaga_o_token():
    assert fcm(FakeSessao(FakeResp(500))).enviar("tok", "loja") == p.ERRO
    assert fcm(FakeSessao(erro=RuntimeError("sem rede"))).enviar("tok", "loja") == p.ERRO
    # 400 que não é de token (ex.: payload) também não apaga
    assert fcm(FakeSessao(FakeResp(400, {"error": {"status": "FAILED_PRECONDITION"}}))).enviar("tok", "loja") == p.ERRO


class FakeFcm:
    def __init__(self, resultados):
        self.resultados = resultados
        self.enviados = []

    def enviar(self, token, tipo):
        self.enviados.append((token, tipo))
        return self.resultados[token]


class FakeDispositivos:
    def __init__(self, tokens, quebra=False):
        self._tokens = tokens
        self.removidos = []
        self.quebra = quebra

    def tokens(self, conta_id=None, so_admins=False):
        self.so_admins = so_admins
        if self.quebra:
            raise RuntimeError("segredo-do-banco")
        return list(self._tokens)

    def remover(self, token):
        self.removidos.append(token)


def test_empurrar_conta_enviados_e_apaga_so_os_mortos():
    f = FakeFcm({"a": p.OK, "b": p.INVALIDO, "c": p.ERRO})
    d = FakeDispositivos(["a", "b", "c"])
    assert p.empurrar(f, d, "loja") == (1, 1)
    assert d.removidos == ["b"]
    assert [t for t, _ in f.enviados] == ["a", "b", "c"]


def test_conta_nova_vai_so_para_quem_administra():
    d = FakeDispositivos(["a"])
    p.empurrar(FakeFcm({"a": p.OK}), d, "conta_nova")
    assert d.so_admins is True
    p.empurrar(FakeFcm({"a": p.OK}), d, "loja")
    assert d.so_admins is False


def test_empurrar_sem_conseguir_ler_os_tokens_nao_levanta_nem_vaza(caplog):
    with caplog.at_level(logging.WARNING):
        assert p.empurrar(FakeFcm({}), FakeDispositivos([], quebra=True), "loja") == (0, 0)
    assert "segredo-do-banco" not in caplog.text


def test_criar_push_sem_o_arquivo_da_chave_fica_desligado(tmp_path, monkeypatch):
    monkeypatch.delenv("FCM_CREDENCIAIS", raising=False)
    assert p.criar_push(Path(tmp_path), "https://x.supabase.co", "k") is None


import responses  # noqa: E402


@responses.activate
def test_tokens_vem_so_de_contas_ativas():
    responses.add(responses.GET, "https://x.supabase.co/rest/v1/dispositivos", json=[{"token": "a"}, {"token": "b"}])
    repo = p.RepoDispositivos("https://x.supabase.co", "k")
    assert repo.tokens() == ["a", "b"]
    consulta = responses.calls[0].request.url
    assert "contas.ativo=eq.true" in consulta
    assert "contas%21inner" in consulta or "contas!inner" in consulta
    assert "conta_id" not in consulta
    repo.tokens("c1")
    assert "conta_id=eq.c1" in responses.calls[1].request.url and "contas.ativo=eq.true" in responses.calls[1].request.url
    assert "pode_notificar" not in consulta
    repo.tokens(so_admins=True)
    q = responses.calls[2].request.url
    assert "contas.pode_notificar=eq.true" in q and "contas.ativo=eq.true" in q
