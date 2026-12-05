# Licencia de los íconos de categoría

Los 14 íconos de esta carpeta (`<codigo>/icono.webp`, `2.0x/`, `3.0x/` y el master
`fuente/icono_1080.png`) son **obra propia de AportaYa**, generados el 2026-12-05 por los
scripts versionados en `herramientas/iconos-3d/` (Blender en modo headless, render Cycles).

- **Procedencia:** toda la geometría se construye por código con primitivas de Blender
  (cubos, cilindros, esferas, toros, conos) y contornos 2D extruidos definidos en
  `herramientas/iconos-3d/modelar.py`. **No se usó ningún modelo, textura, HDRI, fuente ni
  imagen de terceros.** Los colores salen de `packages/tokens/tokens.json`.
- **Herramienta:** Blender (GPL). La licencia GPL de Blender no se extiende a lo que produce:
  los renders son del autor del archivo de escena, en este caso los scripts de este repo.
- **Condición de uso:** uso interno del producto AportaYa (app, web, backoffice, materiales
  propios). Se regeneran con `herramientas/iconos-3d/generar.sh`; no se editan a mano.
- **Estado del catálogo:** los códigos de categoría son la **propuesta** del plan del
  marketplace (ambigüedad A1): los confirma Pablo antes del primer merge. Si cambia la lista,
  se agrega o quita la función en `modelar.py` y se regenera.
