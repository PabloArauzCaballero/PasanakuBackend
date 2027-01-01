#!/usr/bin/env python3
"""Cartel SINTÉTICO para la escena de la cámara: un rectángulo que no representa ningún documento real.

    imagenes.py <destino.png>
"""
import sys

from PIL import Image, ImageDraw

lienzo = Image.new("RGB", (1024, 1024), (235, 235, 235))
d = ImageDraw.Draw(lienzo)
d.rectangle((82, 230, 942, 794), fill=(31, 78, 121), outline=(10, 10, 10), width=12)
d.rectangle((140, 330, 400, 660), fill=(200, 200, 200))
for i, ancho in enumerate((420, 360, 460, 300)):
    d.rectangle((450, 340 + i * 85, 450 + ancho, 380 + i * 85), fill=(250, 250, 250))
d.text((140, 270), "DOCUMENTO DE PRUEBA - SINTETICO", fill=(255, 255, 255))
lienzo.save(sys.argv[1])
