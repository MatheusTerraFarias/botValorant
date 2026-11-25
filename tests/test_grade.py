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
