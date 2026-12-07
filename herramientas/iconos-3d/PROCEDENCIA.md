# Procedencia y licencia de los íconos 3D de categoría

| Campo | Valor |
|---|---|
| Qué | 14 íconos de `categoria_comercial` del marketplace (H1.S1.M4, decisión D6) |
| Autor | Generados por Claude (sesiones L4 del plan `docs/trabajo/2026-12-05-marketplace-socios`) con los scripts propios de esta carpeta |
| Fecha de obtención | 2026-12-05 (render Cycles con Blender 4.0.2 de Ubuntu 24.04, 96 muestras, 1600 → 1080 px) |
| Fuente | Geometría construida por código en `modelar.py` (primitivas de Blender y contornos 2D extruidos). **Ningún modelo, textura, HDRI, fuente ni imagen de terceros.** |
| Paleta | Solo colores de `packages/tokens/tokens.json` (paleta de AportaYa) |
| Licencia | **Propia de AportaYa**, uso interno del producto (app, web, backoffice y materiales propios). La GPL de Blender no se extiende a sus renders. |
| Maestros | `maestros/<icono_clave>.png`, 1080×1080 RGBA, fondo transparente. **No** se declaran como asset de Flutter: no entran al bundle. |
| Derivados | `packages/diseno_flutter/assets/categorias/<icono_clave>.webp` (96), `2.0x/` (192), `3.0x/` (288), cada uno ≤ 60 KB |
| Regenerar | `herramientas/iconos-3d/generar.sh` (Blender) o `generar.sh --desde-maestros` (solo Python + Pillow). No se editan a mano. |
| Estado del catálogo | Las 14 `icono_clave` son la **PROPUESTA** de la semilla `infra/seeders/minimos/27-categorias-comerciales.json` (ambigüedad A1): las confirma Pablo antes del merge. |
