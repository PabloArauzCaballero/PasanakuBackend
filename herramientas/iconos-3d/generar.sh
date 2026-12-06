#!/usr/bin/env bash
# Regenera los 14 íconos de categoría según el «Contrato de assets de los íconos 3D»
# (docs/trabajo/2026-12-05-marketplace-socios/LOTES-OLA-1.md).
#   herramientas/iconos-3d/generar.sh [muestras] [lado] [carpeta_renders] [clave...]   # Blender → maestros → WebP
#     (sin claves: las 14; con claves: solo esas, el resto de maestros y WebP no se toca)
#   herramientas/iconos-3d/generar.sh --desde-maestros                       # maestros versionados → WebP
set -euo pipefail
AQUI="$(cd "$(dirname "$0")" && pwd)"
RAIZ="$(cd "$AQUI/../.." && pwd)"
if [ "${1:-}" = "--desde-maestros" ]; then
  exec python3 "$AQUI/exportar.py" maestros
fi
MUESTRAS="${1:-96}"; LADO="${2:-1600}"; RENDERS="${3:-$RAIZ/herramientas/iconos-3d/.renders}"
shift $(( $# < 3 ? $# : 3 ))
CLAVES=("$@")
if [ ${#CLAVES[@]} -eq 0 ]; then
  CLAVES=(almacen tecnologia hogar salud_farmacia belleza_cuidado moda_calzado educacion_libreria \
          bebes_ninos mascotas deportes ferreteria_construccion restaurantes_comida movilidad_repuestos servicios)
fi
mkdir -p "$RENDERS"
for c in "${CLAVES[@]}"; do
  blender -b --factory-startup -P "$AQUI/modelar.py" -- "$c" "$RENDERS/$c.png" "$MUESTRAS" "$LADO" \
    | grep -E "^(Saved|Error)" || { echo "falló $c" >&2; exit 1; }
done
python3 "$AQUI/exportar.py" renders "$RENDERS" "${CLAVES[@]}"
