"""Monta uma imagem unica (grade 2x2) com as skins da loja."""
import io
import logging
from dataclasses import dataclass

import requests
from PIL import Image, ImageDraw, ImageFont

log = logging.getLogger(__name__)

TIMEOUT_DOWNLOAD = 15

LARGURA = 1200
ALTURA_TITULO = 110
TILE_W = 600
TILE_H = 420
MARGEM = 16
COLUNAS = 2

FUNDO = (15, 25, 35)
TILE = (31, 39, 49)
VERMELHO = (255, 70, 85)
BRANCO = (236, 232, 225)

FONTES = [
    "/usr/share/fonts/truetype/dejavu/DejaVuSans-Bold.ttf",
    "C:/Windows/Fonts/arialbd.ttf",
]


@dataclass
class ItemGrade:
    nome: str
    preco: str
    imagem: str | None


def _fonte(tamanho: int) -> ImageFont.ImageFont:
    for caminho in FONTES:
        try:
            return ImageFont.truetype(caminho, tamanho)
        except OSError:
            continue
    return ImageFont.load_default(size=tamanho)


def _baixar(url: str | None) -> Image.Image | None:
    if not url:
        return None
    try:
        r = requests.get(url, timeout=TIMEOUT_DOWNLOAD)
        r.raise_for_status()
        return Image.open(io.BytesIO(r.content)).convert("RGBA")
    except Exception as e:  # foto ruim nao pode derrubar a grade
        log.warning("Falha ao baixar foto da skin: %s", type(e).__name__)
        return None


def _ajustar_texto(draw: ImageDraw.ImageDraw, texto: str, fonte, largura_max: int) -> str:
    if draw.textlength(texto, font=fonte) <= largura_max:
        return texto
    while texto and draw.textlength(texto + "…", font=fonte) > largura_max:
        texto = texto[:-1]
    return texto.rstrip() + "…"


def _centralizar(draw, cx: int, y: int, texto: str, fonte, cor) -> None:
    w = draw.textlength(texto, font=fonte)
    draw.text((cx - w / 2, y), texto, font=fonte, fill=cor)


def montar_grade(titulo: str, itens: list[ItemGrade]) -> bytes:
    """Devolve um JPEG com o titulo no topo e os itens em grade de 2 colunas."""
    linhas = max(1, (len(itens) + COLUNAS - 1) // COLUNAS)
    altura = ALTURA_TITULO + linhas * TILE_H
    img = Image.new("RGB", (LARGURA, altura), FUNDO)
    draw = ImageDraw.Draw(img)

    f_titulo = _fonte(48)
    f_nome = _fonte(32)
    f_preco = _fonte(38)

    titulo = _ajustar_texto(draw, titulo.upper(), f_titulo, LARGURA - 2 * MARGEM)
    _centralizar(draw, LARGURA // 2, 30, titulo, f_titulo, VERMELHO)

    for i, item in enumerate(itens):
        x0 = (i % COLUNAS) * TILE_W + MARGEM
        y0 = ALTURA_TITULO + (i // COLUNAS) * TILE_H + MARGEM
        x1 = x0 + TILE_W - 2 * MARGEM
        y1 = y0 + TILE_H - 2 * MARGEM
        draw.rounded_rectangle((x0, y0, x1, y1), radius=18, fill=TILE)
        cx = (x0 + x1) // 2

        foto = _baixar(item.imagem)
        if foto is not None:
            foto.thumbnail((x1 - x0 - 60, 220))
            px = cx - foto.width // 2
            py = y0 + 30 + (220 - foto.height) // 2
            img.paste(foto, (px, py), foto)

        nome = _ajustar_texto(draw, item.nome, f_nome, x1 - x0 - 40)
        _centralizar(draw, cx, y0 + 275, nome, f_nome, BRANCO)
        _centralizar(draw, cx, y0 + 320, item.preco, f_preco, VERMELHO)

    saida = io.BytesIO()
    img.save(saida, format="JPEG", quality=90)
    return saida.getvalue()
