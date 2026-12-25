#!/usr/bin/env bash
# Levanta el stack completo con los limites de TEST reutilizando arranque_completo.sh y lo deja arriba.
#   bash despliegue/ensayos/caos/arriba.sh [etiqueta]
set -uo pipefail
AQUI="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
source "$AQUI/entorno.sh"
D3_ENTORNO_EXTRA="$AQUI/entorno.sh" D3_MANTENER=1 D3_ETIQUETA="${1:-caos}" D3_TOPE_S="${D3_TOPE_S:-900}" \
  bash "$AQUI/../arranque_completo.sh"
