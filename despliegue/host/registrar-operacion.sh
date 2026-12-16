#!/usr/bin/env bash
# Registra un despliegue o un respaldo en auditoria (L6, 2026-12-12): firma la carga con HMAC-SHA256 y la envia a
#   POST $APORTAYA_REGISTRO_URL/api/v1/plataforma/<despliegues|respaldos>/registros
#
#   registrar-operacion.sh despliegues '<cargaUtil JSON en una linea>'
#   registrar-operacion.sh respaldos   '<cargaUtil JSON en una linea>'
#
# Por que firma y no un token: Coolify no firma sus webhooks (lo dice su documentacion), asi que el receptor de
# auditoria es generico y lo que lo protege es el HMAC con un secreto compartido. Riesgo residual declarado:
# `openssl dgst -hmac` recibe la clave por argumento, asi que queda visible en `ps` mientras dura ese proceso (milisegundos)
# para quien tenga una consola en el host. El host es de uso exclusivo y este guion corre como root.
#
# Configuracion (en el host: /opt/aportaya/registro.env, 600, o en el entorno):
#   APORTAYA_REGISTRO_URL                     p. ej. http://127.0.0.1:8000 (Kong del host)
#   APORTAYA_OPERACION_SECRETO_DE_REGISTRO    el mismo valor que tiene el servicio auditoria
#   APORTAYA_REGISTRO_PREFIJO                 opcional; "/api/v1" por omision (el de Kong). Vacio para pegarle directo
#                                             al servicio auditoria, sin gateway (prueba local).
#
# Nunca hace fallar a quien lo llama: registrar es evidencia, no un paso del despliegue. Sale 0 siempre y deja en
# stderr que paso. Sin configuracion, avisa y no envia nada.
set -uo pipefail

ENV_HOST=/opt/aportaya/registro.env
# shellcheck disable=SC1090
[ -r "$ENV_HOST" ] && . "$ENV_HOST"

recurso="${1:-}"
carga="${2:-}"
case "$recurso" in
  despliegues|respaldos) ;;
  *) echo "registrar-operacion: recurso '$recurso' desconocido (despliegues|respaldos)" >&2; exit 0 ;;
esac
if [ -z "${APORTAYA_REGISTRO_URL:-}" ] || [ -z "${APORTAYA_OPERACION_SECRETO_DE_REGISTRO:-}" ]; then
  echo "registrar-operacion: sin APORTAYA_REGISTRO_URL o sin secreto; no se registra $recurso" >&2
  exit 0
fi
if [ -z "$carga" ]; then
  echo "registrar-operacion: carga vacia" >&2
  exit 0
fi

# La firma va sobre los bytes EXACTOS de la carga, sin salto de linea final (printf, no echo).
firma=$(printf '%s' "$carga" \
  | openssl dgst -sha256 -hmac "$APORTAYA_OPERACION_SECRETO_DE_REGISTRO" -r 2>/dev/null \
  | cut -d' ' -f1)
if ! [[ "$firma" =~ ^[0-9a-f]{64}$ ]]; then
  echo "registrar-operacion: openssl no produjo una firma" >&2
  exit 0
fi

# cargaUtil viaja como cadena JSON: se escapan la barra invertida y la comilla. La carga la arma quien llama, en una
# linea y sin caracteres de control.
escapada=$(printf '%s' "$carga" | sed -e 's/\\/\\\\/g' -e 's/"/\\"/g')
cuerpo=$(printf '{"cargaUtil":"%s","firma":"%s"}' "$escapada" "$firma")

# Timeout explicito (regla 98.2.1) y reintento: es seguro porque el receptor es idempotente por claveEvento.
codigo=$(curl -sS -o /dev/null -w '%{http_code}' --max-time 10 --retry 3 --retry-delay 2 \
  -H 'Content-Type: application/json' --data-binary @- \
  "${APORTAYA_REGISTRO_URL%/}${APORTAYA_REGISTRO_PREFIJO-/api/v1}/plataforma/${recurso}/registros" <<<"$cuerpo" 2>/dev/null || echo 000)
case "$codigo" in
  200|201) echo "registrar-operacion: $recurso registrado ($codigo)" >&2 ;;
  *) echo "registrar-operacion: $recurso NO registrado (HTTP $codigo)" >&2 ;;
esac
exit 0
