# Íconos 3D de categorías

Genera los íconos del carrusel de categorías del marketplace (plan
`docs/trabajo/2026-12-05-marketplace-socios`, H1.S1.M4, decisión D6).

```bash
# requiere blender (probado con 4.0.2 de Ubuntu 24.04) y Python 3 con Pillow
herramientas/iconos-3d/generar.sh            # 96 muestras, render 1600 px → master 1080
herramientas/iconos-3d/generar.sh 16 500     # borrador rápido para iterar la forma
```

| Archivo | Qué hace |
|---|---|
| `modelar.py` | Corre dentro de Blender. Una función por categoría modela el ícono con primitivas y contornos extruidos; la escena (cámara 85 mm, luz de estudio de tres puntos, shadow catcher, fondo transparente) es común a todos. |
| `exportar.py` | Recorta la sombra al contacto, encuadra con el mismo margen, guarda el master 1080 PNG y los WebP 120/240/360, y arma las hojas de contacto claro/oscuro. |
| `generar.sh` | Corre los dos para las 14 categorías. |

Salida: `packages/diseno_flutter/assets/categorias/<codigo>/` (`icono.webp` @1x, `2.0x/`, `3.0x/`
y `fuente/icono_1080.png`, que no se empaqueta). Se usan desde Flutter como
`Image.asset('assets/categorias/<codigo>/icono.webp', package: 'aportaya_diseno')`.

Para agregar una categoría: una función nueva en `modelar.py` (sumarla a `ICONOS`), su código en
`ORDEN` de `exportar.py` y en el bucle de `generar.sh`, y su carpeta en el `pubspec.yaml` de
`diseno_flutter`.

Sin denoiser (la build de Ubuntu no trae OpenImageDenoise): el ruido se controla con muestreo
adaptativo y con la reducción 1600 → 1080.
