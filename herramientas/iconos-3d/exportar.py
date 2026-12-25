"""Recorta y centra los renders de modelar.py, deriva los WebP del contrato y arma las hojas de contacto.

    python3 herramientas/iconos-3d/exportar.py renders <carpeta_renders> [clave...]   # render 1600 → maestro → WebP
                                                       (con claves: solo esas se re-encuadran y se derivan)
    python3 herramientas/iconos-3d/exportar.py maestros                    # maestro versionado → WebP

Salida («Contrato de assets de los íconos 3D», docs/trabajo/2026-12-05-marketplace-socios/LOTES-OLA-1.md),
con <clave> = icono_clave de categoria_comercial:
  herramientas/iconos-3d/maestros/<clave>.png            maestro 1080×1080 con alfa (fuera del bundle)
  packages/diseno_flutter/assets/categorias/<clave>.webp        1x  96×96
  packages/diseno_flutter/assets/categorias/2.0x/<clave>.webp   2x 192×192
  packages/diseno_flutter/assets/categorias/3.0x/<clave>.webp   3x 288×288
Cada WebP ≤ 60 KB. Todos los íconos quedan con el mismo margen alrededor de su contenido (incluida la
sombra), así el carrusel los ve del mismo tamaño aunque uno sea alto y otro ancho.
"""

from __future__ import annotations

import json
import sys
from pathlib import Path

from PIL import Image, ImageChops, ImageDraw, ImageFilter, ImageFont

RAIZ = Path(__file__).resolve().parents[2]
_TOKENS = json.loads((RAIZ / "packages/tokens/tokens.json").read_text(encoding="utf-8"))
PALETA = _TOKENS["primitivas"].get("color", _TOKENS["primitivas"])
ROLES = _TOKENS["roles"]
# Las 14 icono_clave, en el orden de la semilla infra/seeders/minimos/27-categorias-comerciales.json.
ORDEN = ["almacen", "tecnologia", "hogar", "salud_farmacia", "belleza_cuidado", "moda_calzado",
         "educacion_libreria", "bebes_ninos", "mascotas", "deportes", "ferreteria_construccion",
         "restaurantes_comida", "movilidad_repuestos", "servicios"]
MAESTROS = RAIZ / "herramientas/iconos-3d/maestros"
ASSETS = RAIZ / "packages/diseno_flutter/assets/categorias"
EVIDENCIA = RAIZ / "docs/trabajo/2026-12-05-marketplace-socios/L4/evidencia"
MARGEN = 0.07  # por lado, sobre el lado del cuadrado final
DENSIDADES = {"": 96, "2.0x": 192, "3.0x": 288}
TOPE = 60 * 1024  # bytes, por archivo


SOMBRA = 0.55  # intensidad de la sombra de contacto que se conserva
ALCANCE = 0.035  # cuánto se aleja la sombra del objeto, sobre el lado del render


def sombra_de_contacto(img: Image.Image) -> Image.Image:
    """El shadow catcher de Cycles deja un velo en todo el piso; nos quedamos solo con la sombra
    pegada al objeto: el objeto y su borde antialiasado intactos, y la sombra atenuada por la
    distancia al objeto."""
    alfa = img.getchannel("A")
    objeto = alfa.point(lambda a: 255 if a >= 250 else 0)
    borde = objeto.filter(ImageFilter.MaxFilter(5))  # objeto + 2 px de antialias
    radio = max(4, round(img.width * ALCANCE))
    cerca = objeto.filter(ImageFilter.MaxFilter(9)).filter(ImageFilter.GaussianBlur(radio))
    cerca = cerca.point(lambda v: min(255, v * 2))
    sombra = ImageChops.multiply(alfa.point(lambda a: round(a * SOMBRA)), cerca)
    nueva = Image.composite(alfa, sombra, borde)
    salida = img.copy()
    salida.putalpha(nueva)
    return salida


def encuadrar(img: Image.Image, lado: int = 1080) -> Image.Image:
    img = sombra_de_contacto(img)
    alfa = img.getchannel("A").point(lambda a: 255 if a > 10 else 0)
    x0, y0, x1, y1 = alfa.getbbox()
    w, h = x1 - x0, y1 - y0
    m = max(w, h)
    util = lado * (1 - 2 * MARGEN)
    escala = util / m
    recorte = img.crop((x0, y0, x1, y1)).resize((round(w * escala), round(h * escala)),
                                                 Image.LANCZOS)
    lienzo = Image.new("RGBA", (lado, lado), (0, 0, 0, 0))
    lienzo.alpha_composite(recorte, ((lado - recorte.width) // 2, (lado - recorte.height) // 2))
    return lienzo


def webp(img: Image.Image, destino: Path, lado: int) -> int:
    destino.parent.mkdir(parents=True, exist_ok=True)
    chico = img.resize((lado, lado), Image.LANCZOS)
    for calidad in (90, 85, 80, 75, 70):
        chico.save(destino, "WEBP", quality=calidad, method=6, alpha_quality=90)
        if destino.stat().st_size <= TOPE:
            break
    return destino.stat().st_size


def hex_(nombre: str) -> tuple[int, int, int]:
    """Primitiva por nombre (`crema`) o hex de un rol de tokens.json (`#07130D`)."""
    h = (nombre if nombre.startswith("#") else PALETA[nombre]).lstrip("#")
    return tuple(int(h[i:i + 2], 16) for i in (0, 2, 4))


def hoja(masters: dict[str, Image.Image], fondo, tinta, destino: Path) -> None:
    """Fila de arriba: grilla 7×2 a 200 px. Abajo: los 14 a 40 px (tamaño real del carrusel)."""
    celda, chico = 200, 40
    ancho = 7 * celda + 80
    alto = 2 * (celda + 34) + 60 + 2 * (chico + 30) + 60
    lienzo = Image.new("RGBA", (ancho, alto), fondo + (255,))
    d = ImageDraw.Draw(lienzo)
    try:
        fuente = ImageFont.truetype(str(RAIZ / "packages/diseno_flutter/lib/fuentes/Instrument-500.ttf"), 15)
    except OSError:
        fuente = ImageFont.load_default()
    for i, codigo in enumerate(ORDEN):
        f, c = divmod(i, 7)
        x, y = 40 + c * celda, 30 + f * (celda + 34)
        lienzo.alpha_composite(masters[codigo].resize((celda, celda), Image.LANCZOS), (x, y))
        d.text((x + celda / 2, y + celda + 4), codigo, fill=tinta, font=fuente, anchor="ma")
    y0 = 30 + 2 * (celda + 34) + 30
    d.text((40, y0 - 22), "a 40 px (tamaño de carrusel):", fill=tinta, font=fuente)
    paso = (ancho - 80) // 7
    for i, codigo in enumerate(ORDEN):
        f, c = divmod(i, 7)
        x = 40 + c * paso + (paso - chico) // 2
        y = y0 + f * (chico + 30)
        lienzo.alpha_composite(masters[codigo].resize((chico, chico), Image.LANCZOS), (x, y))
    destino.parent.mkdir(parents=True, exist_ok=True)
    lienzo.convert("RGB").save(destino)


def derivar(masters: dict[str, Image.Image], claves: list[str]) -> None:
    for clave in claves:
        for carpeta, lado in DENSIDADES.items():
            destino = ASSETS / carpeta / f"{clave}.webp"
            peso = webp(masters[clave], destino, lado)
            if peso > TOPE:
                raise SystemExit(f"{destino} pesa {peso} B > {TOPE} B")
            print(f"{destino.relative_to(RAIZ)}\t{lado}px\t{peso} B")
    hoja(masters, hex_("crema"), hex_("ink"), EVIDENCIA / "hoja-claro.png")
    oscuro = ROLES["oscuro"]  # mismo fondo y texto que el tema oscuro de la app
    hoja(masters, hex_(oscuro["bg"]), hex_(oscuro["text"]), EVIDENCIA / "hoja-oscuro.png")


def main(modo: str, renders: Path | None, claves: list[str]) -> None:
    desconocidas = sorted(set(claves) - set(ORDEN))
    if desconocidas:
        raise SystemExit(f"claves desconocidas: {desconocidas}")
    claves = claves or ORDEN
    if modo == "renders":
        MAESTROS.mkdir(parents=True, exist_ok=True)
        for clave in claves:
            encuadrar(Image.open(renders / f"{clave}.png").convert("RGBA")).save(
                MAESTROS / f"{clave}.png", optimize=True)
    elif modo != "maestros":
        raise SystemExit(__doc__)
    derivar({clave: Image.open(MAESTROS / f"{clave}.png").convert("RGBA") for clave in ORDEN}, claves)


if __name__ == "__main__":
    if len(sys.argv) < 2:
        raise SystemExit(__doc__)
    main(sys.argv[1], Path(sys.argv[2]) if len(sys.argv) > 2 else None, sys.argv[3:])
