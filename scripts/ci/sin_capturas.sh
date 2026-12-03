#!/usr/bin/env bash
# GUARD: el repo no versiona capturas ni videos de evidencia (trabajo 2026-12-02-kong-capturas-microservicios, H1.S1.M4).
#
#   bash scripts/ci/sin_capturas.sh [<base>] [<head>]
#
# Falla si el cambio AGREGA (respecto de <base>) una imagen o un video fuera de la allowlist. Las capturas
# preexistentes no lo hacen fallar (acuerdo con la sesión del MVP): solo cuenta `git diff --diff-filter=A`.
# Las capturas van como artifact de CI o adjunto del PR, y el REPORTE.md las enlaza (regla 40).
#
# <base>: argumento, o $BASE_SHA, o origin/dev. <head>: argumento, o $HEAD_SHA, o HEAD.
# Se compara contra el merge-base (<base>...<head>). En un pull_request, CI hace checkout del merge
# commit con la punta ACTUAL de la base, y pull_request.base.sha puede ser más viejo: comparar contra ese
# HEAD le atribuiría al PR las capturas que la base sumó después. Por eso CI pasa la punta del PR como <head>.
# --no-renames: un archivo movido cuenta como agregado (determinista con miles de borrados).
# Allowlist POR PATRÓN, no por archivo: goldens de test, íconos y assets de las apps.
# Salida: 0 = sin capturas nuevas · 1 = hay capturas nuevas (las lista) · 2 = no se pudo resolver la base.
set -euo pipefail

EXTENSIONES='\.(png|jpe?g|webp|gif|webm|mp4)$'
ALLOWLIST='(^|/)goldens/|AppIcon[^/]*\.appiconset/|(^|/)mipmap-[^/]+/|LaunchImage[^/]*\.imageset/|(^|/)web/icons/|(^|/)web/favicon[^/]*$|^landing/assets/'

BASE="${1:-${BASE_SHA:-}}"
CABEZA="${2:-${HEAD_SHA:-HEAD}}"
if [ -z "$BASE" ] || [ -z "${BASE//0/}" ]; then
  BASE="origin/dev"
fi
for REF in "$BASE" "$CABEZA"; do
  if ! git rev-parse --verify --quiet "${REF}^{commit}" >/dev/null; then
    echo "sin_capturas: no existe '${REF}' en este clon (¿checkout con fetch-depth: 0?)." >&2
    exit 2
  fi
done

NUEVAS="$(git diff --no-renames --name-only --diff-filter=A -z "${BASE}...${CABEZA}" \
  | tr '\0' '\n' \
  | grep -iE "$EXTENSIONES" \
  | grep -vE "$ALLOWLIST" || true)"

if [ -n "$NUEVAS" ]; then
  CANTIDAD="$(printf '%s\n' "$NUEVAS" | wc -l | tr -d ' ')"
  echo "sin_capturas: el cambio agrega ${CANTIDAD} captura(s) o video(s) respecto de ${BASE}:" >&2
  printf '%s\n' "$NUEVAS" | sed 's/^/  /' >&2
  echo "Las capturas no se versionan: subilas como artifact de CI (actions/upload-artifact) o adjuntalas al PR," >&2
  echo "y enlazalas desde el REPORTE.md (regla 40). Si es una golden de test, va bajo */goldens/." >&2
  exit 1
fi

echo "sin_capturas: OK — ninguna captura nueva respecto de ${BASE}."
