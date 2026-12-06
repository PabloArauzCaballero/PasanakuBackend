# Plan del lote L4 — H1.S1.M4 · Íconos 3D de categorías

- Fecha: 2026-12-05 · Repo: PasanakuBackend · Rama: `claude/mkt-iconos-3d` (desde `origin/dev`)
- Plan padre: `docs/trabajo/2026-12-05-marketplace-socios/PLAN.md` (rama `claude/marketplace-ola1-plan`), fila H1.S1.M4. Decisión D6 (los genera Claude por script Blender) y ambigüedad A1 (la lista de categorías la confirma Pablo antes del merge).
- Resultado observable: el carrusel de la tienda puede mostrar un ícono 3D propio por cada una de las 14 categorías propuestas, en tres densidades, empaquetado en `aportaya_diseno`.
- Kill-test: abrir la hoja de contacto a 40 px y no reconocer la categoría de algún ícono.

> Este plan vive en `evidencia/l4-*` porque la orden del lote solo autoriza tocar esas rutas;
> el `PLAN.md` padre no se edita desde este lote.

## Alcance
- IN: `herramientas/iconos-3d/` (scripts), `packages/diseno_flutter/assets/categorias/<codigo>/`, `packages/diseno_flutter/pubspec.yaml` (declaración de assets), `docs/trabajo/2026-12-05-marketplace-socios/evidencia/l4-*`.
- OUT: componente `CarruselDeCategorias` (H1.S5.M1), semilla de categorías (H1.S1.M3), tokens (no se agrega ninguno: se usan los colores de `packages/tokens/tokens.json` tal cual).
- Ambigüedades registradas:
  - A1: lista de categorías — se usan los 14 códigos de la orden; confirma Pablo.
  - Nombre de archivo y estructura de densidades: se sigue la convención de Flutter (`icono.webp`, `2.0x/`, `3.0x/`); el master 1080 va en `fuente/`, que no se declara, para no inflar el bundle. Confirmar con quien haga H1.S5.M1.

## H1 — Íconos 3D de categorías
**CA:** Dado el carrusel de categorías, cuando se pinta cualquiera de las 14, entonces hay un ícono 3D propio, coherente con el resto y reconocible a 40 px, en claro y en oscuro.
**DoD:** script versionado reproduce los 14 · `identify` de cada archivo · WebP @3x ≤ 60 KB · hojas de contacto miradas y descritas · PR a `dev` sin merge.
**Estado:** EN CURSO — ver l4-REPORTE.md

### H1.S1 — Generación por script
**CA:** Dado Blender headless, cuando se corre el script, entonces salen 14 PNG 1080×1080 con alfa y sus WebP 120/240/360.
**DoD:** salida de la corrida + `identify`.
**Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| L4.M1 | Script Blender que modela y renderiza un ícono por código | `blender -b -P modelar.py -- almacen` produce PNG 1080 RGBA | `identify` → `1080x1080` `srgba` | HECHO |
| L4.M2 | Los 14 masters renderizados | 14 PNG 1080 con alfa | `identify fuente/icono_1080.png` ×14 | HECHO |
| L4.M3 | Export WebP @1x/@2x/@3x | 42 WebP con tamaños 120/240/360, @3x ≤ 60 KB | `identify` + `stat -c %s` ×42 | HECHO |
| L4.M4 | Hojas de contacto claro/oscuro (1080 y 40 px) | dos PNG en evidencia | `identify` + inspección escrita | HECHO |
| L4.M5 | Declaración en pubspec + LICENCIA.md | 14 entradas en `flutter: assets:` | `grep -c categorias pubspec.yaml` = 14; `flutter pub get` si hay Flutter | A MEDIAS — declaración escrita y contada (14); `flutter pub get` no corrido: no hay Flutter en el contenedor |
| L4.M6 | Commit, push y PR a `dev` con comentario de evidencia | PR abierto, no mergeado | `gh api` del PR | HECHO — PR #614, comentario de evidencia publicado (`l4-pr.txt`) |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| Blender no instalable | sin renders | apt (4.0.2) o binario oficial |
| Ícono ilegible a 40 px | categoría no se entiende | se rehace con silueta más simple y se re-mira |
| Sin Flutter en el contenedor | no se puede correr `pub get` | se declara `No cubierto` |
