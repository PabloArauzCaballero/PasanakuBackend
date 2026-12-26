#!/usr/bin/env bash
# GUARD: el repo no versiona capturas ni videos de evidencia (trabajo 2026-12-02-kong-capturas-microservicios, H1.S1.M4).
#
#   bash scripts/ci/sin_capturas.sh [<ref-base>]
#
# Falla si el cambio AGREGA una imagen o un video fuera de la allowlist. Las capturas preexistentes no lo
# hacen fallar (acuerdo con la sesión del MVP): solo cuenta `git diff --diff-filter=A`.
# Las capturas van como artifact de CI o adjunto del PR, y el REPORTE.md las enlaza (regla 40).
#
# BASE = git merge-base HEAD <ref-base>, calculado EN LA CORRIDA (decisión del orquestador tras REV-A2).
#   <ref-base>: argumento; si no, origin/$BASE_REF (pull_request: github.base_ref); si no, $BEFORE_SHA
#   (push: la última corrida verde, ver base_del_ci.py, o github.event.before; salvo ceros); si no, origin/dev.
# No se usa pull_request.base.sha: queda congelado al abrir/actualizar el PR, mientras actions/checkout evalúa el
# merge commit contra la punta ACTUAL de la base; comparar contra ese sha le atribuía al PR las capturas que la base
# sumó después (run 47023527011: 252 de dev). El merge-base de HEAD con la base del momento no tiene ese desfase.
# --no-renames: un archivo movido cuenta como agregado (salida determinista; no depende de diff.renameLimit).
# Allowlist POR PATRÓN, no por archivo: goldens de test, íconos y assets de las apps.
# Salida: 0 = sin capturas nuevas · 1 = hay capturas nuevas (las lista) · 2 = no se pudo resolver la base.
set -euo pipefail

EXTENSIONES='\.(png|jpe?g|webp|gif|webm|mp4)$'
ALLOWLIST='(^|/)goldens/|AppIcon[^/]*\.appiconset/|(^|/)mipmap-[^/]+/|LaunchImage[^/]*\.imageset/|(^|/)web/icons/|(^|/)web/favicon[^/]*$|^landing/assets/'
# EXCEPCIÓN ACOTADA (decisión de Pablo, 2026-12-06 ~03:00 UTC, PR #614, hallazgo R0.M1): solo los WebP de los íconos 3D
# de categorías del marketplace (1x, 2x/ y 3x/ de packages/diseno_flutter/assets/categorias/). Una sola extensión
# (.webp, minúscula), sin subcarpetas más allá de 2.0x/ y 3.0x/; un PNG en esa carpeta o un WebP en cualquier otra
# parte sigue fallando. El guard no tiene tamaño máximo; el tope de 60 KB por ícono lo verifica el bucle `identify` de L4.
EXCEPCION_ICONOS='^packages/diseno_flutter/assets/categorias/(2\.0x/|3\.0x/)?[^/]+\.webp$'
# EXCEPCIÓN ACOTADA 2 (decisión explícita de Pablo, 2026-12-06 ~03:25 UTC, PR #614, «Permitir esa carpeta»): solo los PNG
# maestros de los íconos 3D, directamente en herramientas/iconos-3d/maestros/ (sin subcarpetas). Solo .png minúscula; un WebP
# ahí, un PNG en herramientas/iconos-3d/ fuera de maestros/ o un PNG en cualquier otra carpeta sigue fallando.
EXCEPCION_MAESTROS='^herramientas/iconos-3d/maestros/[^/]+\.png$'
# EXCEPCIÓN ACOTADA 3 (decisión explícita de Richard-P, responsable del PR #938, 2026-12-12; Pablo no la ratificó todavía):
# solo los PNG de la marca Aporteo: el logo y el isotipo de packages/diseno_flutter/assets/marca/ (1x, 2.0x/ y 3.0x/),
# los de apps/backoffice/public/marca/ y los maestros de herramientas/marca-aporteo/maestros/ (sin subcarpetas).
# Solo .png minúscula; cualquier otra imagen en esas carpetas, o un PNG en otra parte, sigue fallando.
EXCEPCION_MARCA='^(packages/diseno_flutter/assets/marca/(2\.0x/|3\.0x/)?|apps/backoffice/public/marca/|herramientas/marca-aporteo/maestros/)[^/]+\.png$'

REF="${1:-}"
if [ -z "$REF" ] && [ -n "${BASE_REF:-}" ]; then
  REF="origin/${BASE_REF}"
fi
if [ -z "$REF" ] && [ -n "${BEFORE_SHA:-}" ] && [ -n "${BEFORE_SHA//0/}" ]; then
  REF="$BEFORE_SHA"
fi
REF="${REF:-origin/dev}"

if ! git rev-parse --verify --quiet "${REF}^{commit}" >/dev/null; then
  echo "sin_capturas: no existe '${REF}' en este clon (¿checkout con fetch-depth: 0?)." >&2
  exit 2
fi
if ! BASE="$(git merge-base HEAD "$REF")"; then
  echo "sin_capturas: HEAD y '${REF}' no tienen ancestro común." >&2
  exit 2
fi

# grep sale con 1 si nada coincide (normal) y con 2 si no pudo buscar: un patron roto no puede leerse como «no hay».
buscar() { grep "$@" || [ $? = 1 ]; }
NUEVAS="$(git diff --no-renames --name-only --diff-filter=A -z "$BASE" HEAD \
  | tr '\0' '\n' \
  | buscar -iE "$EXTENSIONES" \
  | buscar -vE "$ALLOWLIST" \
  | buscar -vE "$EXCEPCION_ICONOS" \
  | buscar -vE "$EXCEPCION_MAESTROS" \
  | buscar -vE "$EXCEPCION_MARCA")"

# PROMOCIÓN (trabajo 2026-12-25-promocion-dev-a-main, H1.S1.M5): en un PR a `test` o a `main`, la base es la rama
# destino y todo lo que dev ya tiene aparece como "agregado" (PR #972: 328 capturas versionadas en dev entre
# 2026-10-10 y 2026-12-03, antes del guard). Una captura que YA está en la punta de origin/dev no es nueva: entró a
# dev por este mismo guard o es preexistente. Solo se descuentan rutas presentes en origin/dev; una captura que dev
# no tiene sigue fallando. En un PR a dev el filtro no cambia nada (lo que está en dev no figura como agregado).
# Al revisar dev mismo (push a dev) no se descuenta nada: todo lo que trae ya está en dev, y el guard no podía fallar.
REF_DEV="origin/dev"
if [ -n "$NUEVAS" ] && [ "$REF" != "$REF_DEV" ] && ! git merge-base --is-ancestor HEAD "$REF_DEV" && git rev-parse --verify --quiet "${REF_DEV}^{commit}" >/dev/null; then
  EN_DEV="$(git ls-tree -r --name-only -z "$REF_DEV" | tr '\0' '\n')"
  NUEVAS="$(printf '%s\n' "$NUEVAS" | buscar -vxF -f <(printf '%s\n' "$EN_DEV"))"
fi

if [ -n "$NUEVAS" ]; then
  CANTIDAD="$(printf '%s\n' "$NUEVAS" | wc -l | tr -d ' ')"
  echo "sin_capturas: el cambio agrega ${CANTIDAD} captura(s) o video(s) respecto de merge-base(HEAD, ${REF}) = ${BASE}:" >&2
  printf '%s\n' "$NUEVAS" | sed 's/^/  /' >&2
  echo "Las capturas no se versionan: subilas como artifact de CI (actions/upload-artifact) o adjuntalas al PR," >&2
  echo "y enlazalas desde el REPORTE.md (regla 40). Si es una golden de test, va bajo */goldens/." >&2
  exit 1
fi

echo "sin_capturas: OK — ninguna captura nueva respecto de merge-base(HEAD, ${REF}) = ${BASE}."
