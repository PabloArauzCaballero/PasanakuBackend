#!/usr/bin/env bash
# REV-B6 regresion: 401 con 9 tokens invalidos + valido, y X-Request-Id (validos se conservan; invalidos -> UUID nuevo,
# el mismo en respuesta y upstream), en :8000/:8001/:8002. Tokens SINTETICOS, no se imprimen.
set -uo pipefail; R=/tmp/claude-0/r6; AQUI="$(cd "$(dirname "$0")" && pwd)"; C=$R/claves
openssl genrsa -out $R/ajena.pem 2048 2>/dev/null
b64(){ openssl base64 -e -A | tr '+/' '-_' | tr -d '='; }
V=$(bash $AQUI/token.sh $C/clave.pem r6-sintetica 3600)
h=${V%%.*}; resto=${V#*.}; p=${resto%%.*}; s=${resto#*.}
mid=$(( ${#s} / 2 )); c=${s:$mid:1}; [ "$c" = A ] && n=B || n=A
declare -A T
T[sin_token]=""; T[basura]="no.es.un.jwt"
T[vencido]=$(bash $AQUI/token.sh $C/clave.pem r6-sintetica 60 -7200)
T[firma_ajena]=$(bash $AQUI/token.sh $R/ajena.pem r6-sintetica 3600)
T[kid_ajeno]=$(bash $AQUI/token.sh $C/clave.pem otro-kid 3600)
T[alg_none]="$(printf '{"alg":"none","typ":"JWT","kid":"r6-sintetica"}' | b64).$p."
T[firma_alterada_medio]="$h.$p.${s:0:$mid}$n${s:$((mid+1))}"
hs_h=$(printf '{"alg":"HS256","typ":"JWT","kid":"r6-sintetica"}' | b64)
T[hs256_con_jwks]="$hs_h.$p.$(printf '%s.%s' "$hs_h" "$p" | openssl dgst -sha256 -hmac "$(cat $C/jwks.json)" -binary | b64)"
for puerto in 8000 8001 8002; do
  linea=":$puerto"
  for k in sin_token basura vencido firma_ajena kid_ajeno alg_none firma_alterada_medio hs256_con_jwks; do
    if [ -z "${T[$k]}" ]; then e=$(curl -s -o /dev/null -w '%{http_code}' http://127.0.0.1:$puerto/api/v1/qr/ordenes)
    else e=$(curl -s -o /dev/null -w '%{http_code}' -H "Authorization: Bearer ${T[$k]}" http://127.0.0.1:$puerto/api/v1/qr/ordenes); fi
    linea="$linea $k=$e"
  done
  linea="$linea token_en_query=$(curl -s -o /dev/null -w '%{http_code}' "http://127.0.0.1:$puerto/api/v1/qr/ordenes?jwt=$V")"
  linea="$linea valido=$(curl -s -o /dev/null -w '%{http_code}' -H "Authorization: Bearer $V" http://127.0.0.1:$puerto/api/v1/qr/ordenes)"
  echo "$linea"
done
echo "## X-Request-Id (:8002 produccion): valor enviado -> respuesta | upstream"
for rid in "6f1c2d3e-4b5a-4c6d-8e7f-0a1b2c3d4e5f" "6F1C2D3E-4B5A-4C6D-8E7F-0A1B2C3D4E5F" "0123456789abcdef0123456789abcdef" \
           "../../etc/passwd" '${jndi:ldap://x/a}' "6f1c2d3e-4b5a-4c6d-8e7f-0a1b2c3d4e5" "<b>r6</b>" "SIN"; do
  if [ "$rid" = SIN ]; then hdr=(); else hdr=(-H "X-Request-Id: $rid"); fi
  out=$(curl -s -D $R/rh -H "Authorization: Bearer $V" "${hdr[@]}" http://127.0.0.1:8002/api/v1/qr/ordenes)
  resp=$(tr -d '\r' < $R/rh | awk -F': ' 'tolower($1)=="x-request-id"{print $2}')
  up=$(printf '%s' "$out" | python3 -c "import json,sys; print(','.join(json.load(sys.stdin)['rid'] or []))")
  printf '%-40s -> resp=%s | upstream=%s | igual=%s\n' "$rid" "$resp" "$up" "$([ "$resp" = "$up" ] && echo si || echo NO)"
done
