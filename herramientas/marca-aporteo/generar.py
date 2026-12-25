"""Genera todos los recursos de la marca Aporteo a partir de los dos maestros de 1080 px.

Maestros (diseño propio del equipo, entregados por el usuario el 2026-12-11; responsable Richard-P):
  maestros/logo-con-titulo-1080.png  isotipo + «APORTEO» + lema, sobre verde #005A39
  maestros/isotipo-1080.png          solo los arcos, sobre verde #005A39

Uso, desde la raíz del repo:
  python3 herramientas/marca-aporteo/generar.py

Idempotente: reescribe los mismos archivos con el mismo contenido. No toca nada fuera de la lista
que imprime.
"""

from __future__ import annotations

import json
from pathlib import Path

import numpy as np
from PIL import Image

RAIZ = Path(__file__).resolve().parents[2]
AQUI = Path(__file__).resolve().parent
FONDO = (0, 90, 57)  # #005A39, el verde exacto de los maestros
FONDO_HEX = "#005A39"

MOVIL = RAIZ / "apps" / "movil"
DISENO = RAIZ / "packages" / "diseno_flutter" / "assets" / "marca"
RES = MOVIL / "android" / "app" / "src" / "main" / "res"
IOS = MOVIL / "ios" / "Runner" / "Assets.xcassets" / "AppIcon.appiconset"
WEB = MOVIL / "web"

escritos: list[Path] = []


def guardar(img: Image.Image, ruta: Path) -> None:
    ruta.parent.mkdir(parents=True, exist_ok=True)
    img.save(ruta, optimize=True)
    escritos.append(ruta)


def sin_fondo(img: Image.Image) -> Image.Image:
    """Color-to-alpha contra el verde de fondo: el verde puro queda transparente y los bordes
    suavizados conservan su mezcla, para que el logo se apoye sobre cualquier verde de la app."""
    a = np.asarray(img.convert("RGB")).astype(np.float64)
    fondo = np.array(FONDO, dtype=np.float64)
    sobre = np.where(a > fondo, (a - fondo) / np.maximum(255 - fondo, 1), 0)
    bajo = np.where(a < fondo, (fondo - a) / np.maximum(fondo, 1), 0)
    alfa = np.clip(np.max(np.maximum(sobre, bajo), axis=2), 0, 1)
    seguro = np.where(alfa > 0, alfa, 1)[..., None]
    color = np.clip((a - fondo) / seguro + fondo, 0, 255)
    rgba = np.dstack([color, alfa * 255]).round().astype(np.uint8)
    return Image.fromarray(rgba, "RGBA")


def recortar(img: Image.Image, margen: int = 8) -> Image.Image:
    caja = img.getchannel("A").point(lambda v: 255 if v > 8 else 0).getbbox()
    assert caja is not None
    x0, y0, x1, y1 = caja
    return img.crop((max(x0 - margen, 0), max(y0 - margen, 0),
                     min(x1 + margen, img.width), min(y1 + margen, img.height)))


def a_ancho(img: Image.Image, ancho: int) -> Image.Image:
    alto = round(img.height * ancho / img.width)
    return img.resize((ancho, alto), Image.LANCZOS)


def cuadrado(img: Image.Image, lado: int, fondo=None) -> Image.Image:
    salida = img.resize((lado, lado), Image.LANCZOS)
    if fondo is None:
        return salida
    base = Image.new("RGB", (lado, lado), fondo)
    base.paste(salida, mask=salida.getchannel("A") if salida.mode == "RGBA" else None)
    return base


def main() -> None:
    logo = Image.open(AQUI / "maestros" / "logo-con-titulo-1080.png").convert("RGBA")
    isotipo = Image.open(AQUI / "maestros" / "isotipo-1080.png").convert("RGBA")

    # 1) Para pintar dentro de la app (paquete aportaya_diseno), sin fondo, 1x/2x/3x.
    logo_sf = recortar(sin_fondo(logo))
    iso_sf = recortar(sin_fondo(isotipo))
    for nombre, img, ancho in (("logo_aporteo.png", logo_sf, 240), ("isotipo_aporteo.png", iso_sf, 96)):
        guardar(a_ancho(img, ancho), DISENO / nombre)
        guardar(a_ancho(img, ancho * 2), DISENO / "2.0x" / nombre)
        guardar(a_ancho(img, ancho * 3), DISENO / "3.0x" / nombre)

    # 2) Android legacy: el maestro tal cual (verde incluido).
    densidades = {"mdpi": 1, "hdpi": 1.5, "xhdpi": 2, "xxhdpi": 3, "xxxhdpi": 4}
    for d, f in densidades.items():
        guardar(cuadrado(isotipo, round(48 * f)), RES / f"mipmap-{d}" / "ic_launcher.png")

    # 3) Android adaptativo (8.0+): fondo verde liso + arcos sin fondo dentro de la zona segura.
    #    Lienzo de 108 dp; el isotipo ocupa 70 dp de ancho, centrado (la zona segura es un círculo de 66 dp).
    for d, f in densidades.items():
        lado = round(108 * f)
        lienzo = Image.new("RGBA", (lado, lado), (0, 0, 0, 0))
        arte = a_ancho(iso_sf, round(70 * f))
        lienzo.paste(arte, ((lado - arte.width) // 2, (lado - arte.height) // 2), arte)
        guardar(lienzo, RES / f"mipmap-{d}" / "ic_launcher_foreground.png")
    xml = RES / "mipmap-anydpi-v26" / "ic_launcher.xml"
    xml.parent.mkdir(parents=True, exist_ok=True)
    xml.write_text(
        '<?xml version="1.0" encoding="utf-8"?>\n'
        "<!-- Generado por herramientas/marca-aporteo/generar.py. No editar a mano. -->\n"
        '<adaptive-icon xmlns:android="http://schemas.android.com/apk/res/android">\n'
        '    <background android:drawable="@color/ic_launcher_background"/>\n'
        '    <foreground android:drawable="@mipmap/ic_launcher_foreground"/>\n'
        "</adaptive-icon>\n",
        encoding="utf-8",
    )
    escritos.append(xml)
    colores = RES / "values" / "ic_launcher_background.xml"
    colores.write_text(
        '<?xml version="1.0" encoding="utf-8"?>\n'
        "<!-- Generado por herramientas/marca-aporteo/generar.py. No editar a mano. -->\n"
        "<resources>\n"
        f'    <color name="ic_launcher_background">{FONDO_HEX}</color>\n'
        "</resources>\n",
        encoding="utf-8",
    )
    escritos.append(colores)

    # 4) iOS: sin canal alfa (App Store lo rechaza), con los tamaños que pide Contents.json.
    contenido = json.loads((IOS / "Contents.json").read_text(encoding="utf-8"))
    for imagen in contenido["images"]:
        if "filename" not in imagen:
            continue
        pt = float(imagen["size"].split("x")[0])
        escala = float(imagen["scale"].rstrip("x"))
        guardar(cuadrado(isotipo, round(pt * escala)).convert("RGB"), IOS / imagen["filename"])

    # 5) Web de Flutter (PWA).
    guardar(cuadrado(isotipo, 64), WEB / "favicon.png")
    for lado in (192, 512):
        guardar(cuadrado(isotipo, lado).convert("RGB"), WEB / "icons" / f"Icon-{lado}.png")
        guardar(cuadrado(isotipo, lado).convert("RGB"), WEB / "icons" / f"Icon-maskable-{lado}.png")

    # 6) Backoffice (Angular): el logo con título sin fondo, para el panel verde del ingreso.
    guardar(a_ancho(logo_sf, 480), RAIZ / "apps" / "backoffice" / "public" / "marca" / "logo-aporteo.png")
    #    y el isotipo con su verde (como el ícono de la app) para la tarjeta, que es clara u oscura.
    guardar(cuadrado(isotipo, 144), RAIZ / "apps" / "backoffice" / "public" / "marca" / "isotipo-aporteo.png")

    for ruta in escritos:
        print(ruta.relative_to(RAIZ))


if __name__ == "__main__":
    main()
