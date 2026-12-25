"""Verifica las 42 variantes del contrato con PIL: lado exacto, <= 60 KB, WebP RGBA, alfa real y esquinas transparentes."""
import sys
from pathlib import Path
from PIL import Image
raiz = Path(sys.argv[1]); base = raiz / "packages/diseno_flutter/assets/categorias"
claves = ["almacen","tecnologia","hogar","salud_farmacia","belleza_cuidado","moda_calzado","educacion_libreria",
          "bebes_ninos","mascotas","deportes","ferreteria_construccion","restaurantes_comida","movilidad_repuestos","servicios"]
ok = fail = 0
for c in claves:
    for d, lado in (("", 96), ("2.0x/", 192), ("3.0x/", 288)):
        f = base / f"{d}{c}.webp"
        im = Image.open(f); peso = f.stat().st_size
        a = im.getchannel("A") if im.mode == "RGBA" else None
        ext = a.getextrema() if a else None
        esq = [a.getpixel(p) for p in ((0,0),(lado-1,0),(0,lado-1),(lado-1,lado-1))] if a else None
        bien = (im.format == "WEBP" and im.mode == "RGBA" and im.size == (lado, lado) and peso <= 61440
                and ext == (0, 255) and esq == [0,0,0,0])
        ok += bien; fail += not bien
        print(f"{'PASS' if bien else 'FAIL'} {d}{c}.webp {im.format} {im.mode} {im.size[0]}x{im.size[1]} {peso} B alpha{list(ext) if ext else None} esquinas{esq}")
extra = sorted(str(p.relative_to(base)) for p in base.rglob("*") if p.is_file()
               and not any(p == base / f"{d}{c}.webp" for c in claves for d in ("", "2.0x/", "3.0x/")))
print(f"PASS: {ok}  FAIL: {fail}  extra: {extra}")
sys.exit(1 if fail or extra else 0)
