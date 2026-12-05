#!/usr/bin/env bash
# Regenera los 14 íconos de categoría: render (Blender headless) + exportación.
#   herramientas/iconos-3d/generar.sh [muestras] [lado] [carpeta_renders]
set -euo pipefail
AQUI="$(cd "$(dirname "$0")" && pwd)"
RAIZ="$(cd "$AQUI/../.." && pwd)"
MUESTRAS="${1:-96}"; LADO="${2:-1600}"; RENDERS="${3:-$RAIZ/herramientas/iconos-3d/.renders}"
mkdir -p "$RENDERS"
for c in almacen tecnologia hogar salud belleza moda educacion bebes mascotas deportes \
         ferreteria restaurantes movilidad servicios; do
  blender -b --factory-startup -P "$AQUI/modelar.py" -- "$c" "$RENDERS/$c.png" "$MUESTRAS" "$LADO" \
    | grep -E "^(Saved|Error)" || { echo "falló $c" >&2; exit 1; }
done
python3 "$AQUI/exportar.py" "$RENDERS" "$RAIZ/packages/diseno_flutter/assets/categorias" \
  "$RAIZ/docs/trabajo/2026-12-05-marketplace-socios/evidencia"
