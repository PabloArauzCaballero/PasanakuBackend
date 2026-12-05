# Íconos 3D de categorías

Genera los íconos del carrusel de categorías del marketplace (plan
`docs/trabajo/2026-12-05-marketplace-socios`, H1.S1.M4, decisión D6).

```bash
# requiere blender (probado con 4.0.2 de Ubuntu 24.04) y Python 3 con Pillow
herramientas/iconos-3d/generar.sh                   # 96 muestras, render 1600 px → maestro 1080 → WebP
herramientas/iconos-3d/generar.sh 16 500            # borrador rápido para iterar la forma
herramientas/iconos-3d/generar.sh --desde-maestros  # sin Blender: rederiva los WebP desde maestros/
```

| Archivo | Qué hace |
|---|---|
| `modelar.py` | Corre dentro de Blender. Una función por categoría modela el ícono con primitivas y contornos extruidos; la escena (cámara 85 mm, luz de estudio de tres puntos, shadow catcher, fondo transparente) es común a todos. |
| `exportar.py` | Recorta la sombra al contacto, encuadra con el mismo margen, guarda el maestro 1080 PNG en `maestros/`, deriva los WebP 96/192/288 y arma las hojas de contacto claro/oscuro en `docs/trabajo/2026-12-05-marketplace-socios/L4/evidencia/` (ignoradas por git). |
| `generar.sh` | Corre los dos para las 14 categorías. |

Salida («Contrato de assets de los íconos 3D», `docs/trabajo/2026-12-05-marketplace-socios/LOTES-OLA-1.md`),
con `<icono_clave>` = columna de `categoria_comercial`:

- `packages/diseno_flutter/assets/categorias/<icono_clave>.webp` (96×96), `2.0x/<icono_clave>.webp` (192×192),
  `3.0x/<icono_clave>.webp` (288×288), cada uno ≤ 60 KB. El `pubspec.yaml` declara `- assets/categorias/`.
- `herramientas/iconos-3d/maestros/<icono_clave>.png` (1080×1080 RGBA), fuera del bundle.
- Procedencia y licencia: [PROCEDENCIA.md](./PROCEDENCIA.md).

Desde Flutter: `AssetImage('assets/categorias/<icono_clave>.webp', package: 'aportaya_diseno')`.

Para agregar una categoría: una función nueva en `modelar.py` con el nombre de su `icono_clave` (sumarla a
`ICONOS`), la clave en `ORDEN` de `exportar.py` y en el bucle de `generar.sh`. El pubspec no cambia.

Sin denoiser (la build de Ubuntu no trae OpenImageDenoise): el ruido se controla con muestreo
adaptativo y con la reducción 1600 → 1080.
