#!/usr/bin/env bash
# Ensayo de caos completo, de cero: imagenes del codigo de ESTE arbol, stack con los limites de TEST, las ocho caidas,
# 30 minutos de carga y la tabla. Solo Docker local; no toca ningun servidor.
#
#   bash despliegue/ensayos/caos/correr.sh [etiqueta] [minutos-de-carga]
#
# Para comparar otra rama: `git worktree add ../otra <rama>`, copiar despliegue/ensayos/ (y arranque_completo.sh) encima
# y correr ahi con otra etiqueta. Deja el stack arriba: bajar con `bash despliegue/ensayos/bajar_entorno.sh`.
set -uo pipefail
AQUI="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
ETQ="${1:-dev}"; MINUTOS="${2:-30}"
export D3_DIR="${D3_DIR:-${TMPDIR:-/tmp}/aportaya-caos}" CAOS_ETIQUETA="$ETQ"
docker info >/dev/null 2>&1 || { echo "Docker no responde (en la nube: nohup dockerd &)"; exit 3; }
python3 -c 'import cryptography' || exit 3
bash "$AQUI/construir_imagenes_rapido.sh" || exit 4
# argon2 para sembrar credenciales sinteticas (lo usa integracion/lib.py).
[ -d "$D3_DIR/pylib/argon2" ] || python3 -m pip install -q --target "$D3_DIR/pylib" argon2-cffi || exit 3
bash "$AQUI/arriba.sh" "caos-$ETQ" || echo "AVISO: el humo del arranque dejo fallas (ver evidencia)"
bash "$AQUI/reanudar.sh" || exit 5
python3 "$AQUI/caos.py" kafka-5min kafka-ausente postgres pgbouncer redis identidad consumidor todo
python3 "$AQUI/caos.py" carga "$MINUTOS"
python3 "$AQUI/caos.py" tabla
