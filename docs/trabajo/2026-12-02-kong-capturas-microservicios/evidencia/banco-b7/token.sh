#!/usr/bin/env bash
# Firma un JWT RS256 SINTETICO con la clave de la sesion (banco B7). Uso: token.sh <clave.pem> <kid> <ttl_s>
# Con `rol` (grupos lo exige para armar el contexto) y SIN `sesion_id`: con sesion_id, grupos consulta la lista de
# sesiones cerradas de identidad, que con el doble no existe, y falla cerrado (401 invalid_token, observado).
set -euo pipefail
b64url() { openssl base64 -e -A | tr '+/' '-_' | tr -d '='; }
ahora=$(date +%s)
h=$(printf '{"alg":"RS256","typ":"JWT","kid":"%s"}' "$2" | b64url)
p=$(printf '{"sub":"00000000-0000-4000-8000-0000000000b7","kid":"%s","iss":"aportaya-identidad","rol":"PARTICIPANTE","iat":%d,"exp":%d}' "$2" "$ahora" "$((ahora + $3))" | b64url)
s=$(printf '%s.%s' "$h" "$p" | openssl dgst -sha256 -sign "$1" | b64url)
printf '%s.%s.%s' "$h" "$p" "$s"
