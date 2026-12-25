#!/usr/bin/env bash
# Compara la infraestructura que corre en el host con la versionada, SIN mostrar secretos. Solo lee.
#
#   comparar-infra.sh <compose-del-host> <compose-del-repo> [--env-file <.env>]
#
# Imprime un diff de la configuracion normalizada por `docker compose config`, con los valores de
# claves, usuarios y contrasenas reemplazados por `***`. Sale 0 si son iguales, 1 si difieren.
set -euo pipefail
host=${1:?falta el compose del host}
repo=${2:?falta el compose del repo}
shift 2

normalizar() { # archivo [args de compose]
  local archivo=$1
  shift
  docker compose -f "$archivo" "$@" config |
    sed -E 's/^([[:space:]]*[A-Z0-9_]*(PASSWORD|PASS|CLAVE|SECRET|TOKEN|KEY|USER|USUARIO)[A-Z0-9_]*:).*/\1 "***"/'
}

a=$(normalizar "$host" "$@")
b=$(normalizar "$repo" "$@")
if diff -u <(printf '%s\n' "$a") <(printf '%s\n' "$b"); then
  echo "iguales"
else
  exit 1
fi
