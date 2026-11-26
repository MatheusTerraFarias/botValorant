import io

import responses
from PIL import Image

from valorant_bot import grade


def _png(w, h):
    buf = io.BytesIO()
    Image.new("RGBA", (w, h), (255, 0, 0, 255)).save(buf, format="PNG")
    return buf.getvalue()


@responses.activate
def test_montar_grade_gera_jpeg_2x2():
    responses.get("http://img/1.png", body=_png(512, 128), content_type="image/png")
    itens = [grade.ItemGrade(f"Skin {i}", "1.775 VP", "http://img/1.png") for i in range(4)]
    dados = grade.montar_grade("Loja do Matheus · 25/11", itens)
    img = Image.open(io.BytesIO(dados))
    assert img.format == "JPEG"
    assert img.size == (grade.LARGURA, grade.ALTURA_TITULO + 2 * grade.TILE_H)
    # a foto (vermelha) foi colada no primeiro quadrado
    r, g, b = img.getpixel((grade.TILE_W // 2, grade.ALTURA_TITULO + 140))
    assert r > 200 and g < 80


@responses.activate
def test_foto_que_falha_nao_quebra_a_grade():
    responses.get("http://img/x.png", status=404)
    itens = [
        grade.ItemGrade("Com erro", "875 VP", "http://img/x.png"),
        grade.ItemGrade("Sem foto", "875 VP", None),
        grade.ItemGrade("Nome muito muito muito muito muito comprido de skin", "875 VP", None),
    ]
    img = Image.open(io.BytesIO(grade.montar_grade("Loja do A · 01/01", itens)))
    assert img.size == (grade.LARGURA, grade.ALTURA_TITULO + 2 * grade.TILE_H)


@responses.activate
def test_grade_tres_colunas_tamanho():
    responses.get("http://img/1.png", body=_png(512, 128), content_type="image/png")
    itens = [
        grade.ItemGrade(f"Skin {i}", "1.154 VP", "http://img/1.png", "1.775 VP", "-35%")
        for i in range(6)
    ]
    dados = grade.montar_grade("Mercado noturno · A · até 27/11", itens, colunas=3)
    img = Image.open(io.BytesIO(dados))
    assert img.size == (grade.LARGURA, grade.ALTURA_TITULO + 2 * grade.TILE_H)


def test_item_com_preco_antigo_e_desconto_sem_foto_nao_quebra():
    itens = [grade.ItemGrade("Skin nova", "1.154 VP", None, "1.775 VP", "-35%")]
    img = Image.open(io.BytesIO(grade.montar_grade("T", itens, colunas=3)))
    assert img.size == (grade.LARGURA, grade.ALTURA_TITULO + grade.TILE_H)


def test_item_com_selo_sem_preco_antigo_renderiza():
    itens = [grade.ItemGrade("Spray", "1.000 KC", None, selo="Spray")]
    img = Image.open(io.BytesIO(grade.montar_grade("T", itens)))
    assert img.size == (grade.LARGURA, grade.ALTURA_TITULO + grade.TILE_H)


def _secao(titulo, n, colunas=2):
    itens = [grade.ItemGrade(f"Skin {i}", "875 VP", None) for i in range(n)]
    return grade.Secao(titulo, itens, colunas)


def _tamanho(dados):
    return Image.open(io.BytesIO(dados)).size


def test_painel_so_loja_igual_a_montar_grade():
    itens = [grade.ItemGrade(f"Skin {i}", "875 VP", None) for i in range(4)]
    painel = grade.montar_painel([grade.Secao("Loja", itens)], None)
    assert painel == grade.montar_grade("Loja", itens)
    assert _tamanho(painel) == (grade.LARGURA, grade.ALTURA_TITULO + 2 * grade.TILE_H)


def test_painel_loja_e_acessorios_lado_a_lado():
    dados = grade.montar_painel([_secao("Loja", 4), _secao("Acessorios", 4)], None)
    assert _tamanho(dados) == (2 * grade.LARGURA, grade.ALTURA_TITULO + 2 * grade.TILE_H)


def test_painel_loja_e_mercado_3x2_embaixo():
    dados = grade.montar_painel([_secao("Loja", 4)], _secao("Mercado", 6, 3))
    assert _tamanho(dados) == (
        grade.LARGURA,
        2 * (grade.ALTURA_TITULO + 2 * grade.TILE_H),
    )


def test_painel_completo_mercado_6x1_embaixo():
    dados = grade.montar_painel([_secao("Loja", 4), _secao("Acessorios", 4)], _secao("Mercado", 6, 6))
    assert _tamanho(dados) == (
        2 * grade.LARGURA,
        grade.ALTURA_TITULO + 2 * grade.TILE_H + grade.ALTURA_TITULO + grade.TILE_H,
    )


def test_painel_secao_curta_em_cima_nao_quebra():
    dados = grade.montar_painel([_secao("Loja", 4), _secao("Acessorios", 1)], None)
    assert _tamanho(dados) == (2 * grade.LARGURA, grade.ALTURA_TITULO + 2 * grade.TILE_H)


def _png_cor(w, h, cor):
    buf = io.BytesIO()
    Image.new("RGBA", (w, h), cor).save(buf, format="PNG")
    return buf.getvalue()


@responses.activate
def test_card_mostra_arte_em_pe_e_deitada_lado_a_lado():
    responses.get("http://img/deitado.png", body=_png_cor(452, 128, (0, 0, 255, 255)), content_type="image/png")
    responses.get("http://img/empe.png", body=_png_cor(268, 640, (0, 255, 0, 255)), content_type="image/png")
    item = grade.ItemGrade("Card X", "4.500 CR", "http://img/deitado.png", selo="Card",
                           imagem_vertical="http://img/empe.png")
    img = Image.open(io.BytesIO(grade.montar_grade("Acessórios", [item])))
    meio_y = grade.ALTURA_TITULO + grade.MARGEM + 30 + 110
    linha = [img.getpixel((x, meio_y)) for x in range(grade.MARGEM, grade.TILE_W - grade.MARGEM)]
    xs_verde = [i for i, (r, g, b) in enumerate(linha) if g > 200 and r < 80 and b < 80]
    xs_azul = [i for i, (r, g, b) in enumerate(linha) if b > 200 and r < 80 and g < 80]
    assert xs_verde and xs_azul
    assert max(xs_verde) < min(xs_azul)  # em pe a esquerda, deitado a direita


@responses.activate
def test_card_sem_banner_deitado_mostra_so_em_pe():
    responses.get("http://img/empe.png", body=_png_cor(268, 640, (0, 255, 0, 255)), content_type="image/png")
    item = grade.ItemGrade("Card Y", "4.500 CR", None, imagem_vertical="http://img/empe.png")
    img = Image.open(io.BytesIO(grade.montar_grade("Acessórios", [item])))
    meio_y = grade.ALTURA_TITULO + grade.MARGEM + 30 + 110
    r, g, b = img.getpixel((grade.TILE_W // 2, meio_y))
    assert g > 200 and r < 80
