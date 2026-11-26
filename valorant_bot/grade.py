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
GAP_CARD = 16
COLUNAS = 2

FUNDO = (15, 25, 35)
TILE = (31, 39, 49)
VERMELHO = (255, 70, 85)
BRANCO = (236, 232, 225)
CINZA = (140, 150, 160)

FONTES = [
    "/usr/share/fonts/truetype/dejavu/DejaVuSans-Bold.ttf",
    "C:/Windows/Fonts/arialbd.ttf",
]


@dataclass
class ItemGrade:
    nome: str
    preco: str
    imagem: str | None
    preco_antigo: str | None = None
    selo: str | None = None
    imagem_vertical: str | None = None  # card: arte em pe ao lado do banner deitado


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


def _preco_com_desconto(draw, cx, y0, item, f_preco, f_antigo) -> None:
    """Preco antigo cinza riscado a esquerda e o novo em vermelho a direita, lado a lado."""
    folga = 16
    w_ant = draw.textlength(item.preco_antigo, font=f_antigo)
    w_novo = draw.textlength(item.preco, font=f_preco)
    x = cx - (w_ant + folga + w_novo) / 2
    y_ant = y0 + 6
    draw.text((x, y_ant), item.preco_antigo, font=f_antigo, fill=CINZA)
    meio = y_ant + f_antigo.size * 0.6
    draw.line((x - 2, meio, x + w_ant + 2, meio), fill=CINZA, width=3)
    draw.text((x + w_ant + folga, y0), item.preco, font=f_preco, fill=VERMELHO)


def _selo(draw, x1: int, y0: int, texto: str, fonte) -> None:
    w = draw.textlength(texto, font=fonte)
    sx1, sy0 = x1 - 12, y0 + 12
    sx0, sy1 = sx1 - w - 24, sy0 + fonte.size + 14
    draw.rounded_rectangle((sx0, sy0, sx1, sy1), radius=12, fill=VERMELHO)
    draw.text((sx0 + 12, sy0 + 6), texto, font=fonte, fill=(255, 255, 255))


@dataclass
class Secao:
    titulo: str
    itens: list[ItemGrade]
    colunas: int = COLUNAS


def _linhas(secao: Secao) -> int:
    return max(1, (len(secao.itens) + secao.colunas - 1) // secao.colunas)


def _desenhar_secao(img: Image.Image, draw, x: int, y: int, largura: int, secao: Secao, extra: int = 0) -> None:
    """Desenha titulo e tiles de uma secao no retangulo que comeca em (x, y) com `largura`.

    `extra` aumenta as fontes de nome/preco (versao larga do painel)."""
    colunas = secao.colunas
    tile_w = largura // colunas
    compacto = colunas > 2

    f_titulo = _fonte(48)
    f_nome = _fonte((26 if compacto else 32) + extra)
    f_preco = _fonte((32 if compacto else 38) + extra)
    f_antigo = _fonte(24)
    f_selo = _fonte(24)

    titulo = _ajustar_texto(draw, secao.titulo.upper(), f_titulo, largura - 2 * MARGEM)
    _centralizar(draw, x + largura // 2, y + 30, titulo, f_titulo, VERMELHO)

    for i, item in enumerate(secao.itens):
        x0 = x + (i % colunas) * tile_w + MARGEM
        y0 = y + ALTURA_TITULO + (i // colunas) * TILE_H + MARGEM
        x1 = x0 + tile_w - 2 * MARGEM
        y1 = y0 + TILE_H - 2 * MARGEM
        draw.rounded_rectangle((x0, y0, x1, y1), radius=18, fill=TILE)
        cx = (x0 + x1) // 2

        caixa_w = x1 - x0 - (40 if compacto else 60)
        foto = _baixar(item.imagem)
        vertical = _baixar(item.imagem_vertical) if item.imagem_vertical else None
        if vertical is not None:
            # Card: arte em pe a esquerda, banner deitado a direita, centralizados juntos.
            vertical.thumbnail((caixa_w // 3, 220))
            fotos = [vertical]
            if foto is not None:
                foto.thumbnail((caixa_w - vertical.width - GAP_CARD, 220))
                fotos.append(foto)
            total = sum(f.width for f in fotos) + GAP_CARD * (len(fotos) - 1)
            px = cx - total // 2
            for f in fotos:
                img.paste(f, (px, y0 + 30 + (220 - f.height) // 2), f)
                px += f.width + GAP_CARD
        elif foto is not None:
            foto.thumbnail((caixa_w, 220))
            px = cx - foto.width // 2
            py = y0 + 30 + (220 - foto.height) // 2
            img.paste(foto, (px, py), foto)

        nome = _ajustar_texto(draw, item.nome, f_nome, x1 - x0 - 40)
        _centralizar(draw, cx, y0 + 275, nome, f_nome, BRANCO)
        if item.preco_antigo:
            _preco_com_desconto(draw, cx, y0 + 318, item, f_preco, f_antigo)
        else:
            _centralizar(draw, cx, y0 + 320, item.preco, f_preco, VERMELHO)
        if item.selo:
            _selo(draw, x1, y0, item.selo, f_selo)


def _jpeg(img: Image.Image) -> bytes:
    saida = io.BytesIO()
    img.save(saida, format="JPEG", quality=90)
    return saida.getvalue()


def montar_grade(titulo: str, itens: list[ItemGrade], colunas: int = COLUNAS) -> bytes:
    """Devolve um JPEG com o titulo no topo e os itens em grade de `colunas` colunas."""
    return montar_painel([Secao(titulo, itens, colunas)], None)


def montar_painel(cima: list[Secao], baixo: Secao | None = None) -> bytes:
    """Um JPEG com 1 ou 2 secoes lado a lado (cada uma numa coluna de LARGURA) e,
    opcionalmente, uma secao embaixo ocupando a largura toda."""
    if not 1 <= len(cima) <= 2:
        raise ValueError("o painel aceita 1 ou 2 secoes em cima")
    largura = LARGURA * len(cima)
    extra = 4 if len(cima) == 2 else 0
    altura_cima = ALTURA_TITULO + max(_linhas(s) for s in cima) * TILE_H
    altura = altura_cima + (ALTURA_TITULO + _linhas(baixo) * TILE_H if baixo else 0)
    img = Image.new("RGB", (largura, altura), FUNDO)
    draw = ImageDraw.Draw(img)
    for i, secao in enumerate(cima):
        _desenhar_secao(img, draw, i * LARGURA, 0, LARGURA, secao, extra)
    if baixo is not None:
        _desenhar_secao(img, draw, 0, altura_cima, largura, baixo, extra)
    return _jpeg(img)
