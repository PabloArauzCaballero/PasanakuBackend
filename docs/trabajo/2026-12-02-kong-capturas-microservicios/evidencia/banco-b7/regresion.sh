#!/usr/bin/env bash
# Regresion minima de la ronda 5 (decision 4 del orquestador) contra el banco B7.
#   401: tokens invalidos en los 3 artefactos (Kong rechaza antes del upstream).
#   failover (H3.S3.M3): kong.yml (:8000, aportes + aportes-2, round-robin), carga continua, `docker stop` REAL de
#   aportes-2 a t+3 s, `docker start` y espera POR CONDICION a que Kong la vea HEALTHY. N corridas, se cuentan los 5xx.
set -uo pipefail
AQUI="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
CLAVE="${CLAVE:?clave sintetica}"
CORRIDAS="${CORRIDAS:-3}"
b64url() { openssl base64 -e -A | tr '+/' '-_' | tr -d '='; }
firmar() { printf '%s' "$1" | openssl dgst -sha256 -sign "$2" | b64url; }
U=00000000-0000-4000-8000-000000000000
URL=/api/v1/qr/ordenes

echo "## 401 con token invalido (y el valido como control)"
valido=$(bash "$AQUI/token.sh" "$CLAVE" b7-sintetica 600)
h=$(printf '{"alg":"RS256","typ":"JWT","kid":"b7-sintetica"}' | b64url)
hajeno=$(printf '{"alg":"RS256","typ":"JWT","kid":"kid-ajeno"}' | b64url)
hnone=$(printf '{"alg":"none","typ":"JWT","kid":"b7-sintetica"}' | b64url)
p=$(printf '{"sub":"%s","kid":"b7-sintetica","rol":"PARTICIPANTE","exp":%d}' "$U" "$(( $(date +%s) + 600 ))" | b64url)
pvencido=$(printf '{"sub":"%s","kid":"b7-sintetica","rol":"PARTICIPANTE","exp":%d}' "$U" "$(( $(date +%s) - 60 ))" | b64url)
pkajeno=$(printf '{"sub":"%s","kid":"kid-ajeno","rol":"PARTICIPANTE","exp":%d}' "$U" "$(( $(date +%s) + 600 ))" | b64url)
otra=$(mktemp); openssl genrsa -out "$otra" 2048 2>/dev/null
palterado=$(printf '{"sub":"%s","kid":"b7-sintetica","rol":"ADMIN","exp":%d}' "$U" "$(( $(date +%s) + 600 ))" | b64url)
declare -A casos=(
  [1-sin-token]=""
  [2-basura]="Bearer esto.no.es-un-jwt"
  [3-vencido]="Bearer $h.$pvencido.$(firmar "$h.$pvencido" "$CLAVE")"
  [4-firma-de-otra-clave]="Bearer $h.$p.$(firmar "$h.$p" "$otra")"
  [5-kid-ajeno]="Bearer $hajeno.$pkajeno.$(firmar "$hajeno.$pkajeno" "$CLAVE")"
  [6-payload-alterado]="Bearer $h.$palterado.$(firmar "$h.$p" "$CLAVE")"
  [7-alg-none]="Bearer $hnone.$p."
  [8-valido]="Bearer $valido"
)
rm -f "$otra"
for puerto in 8000 8001 8002; do
  linea=":$puerto"
  for c in $(printf '%s\n' "${!casos[@]}" | sort); do
    if [ -z "${casos[$c]}" ]; then cod=$(curl -s -o /dev/null -w '%{http_code}' "http://127.0.0.1:$puerto$URL")
    else cod=$(curl -s -o /dev/null -w '%{http_code}' -H "Authorization: ${casos[$c]}" "http://127.0.0.1:$puerto$URL"); fi
    linea+=" $c=$cod"
  done
  cod=$(curl -s -o /dev/null -w '%{http_code}' "http://127.0.0.1:$puerto$URL?jwt=$valido"); linea+=" 9-token-en-query=$cod"
  echo "$linea"
done

salud() {  # estado de aportes-2 en el upstream, visto por el admin de Kong (no publicado: desde la red del banco)
  docker run --rm --network b7 mirror.gcr.io/library/python:3.12-alpine python3 -c "
import json,urllib.request
d=json.load(urllib.request.urlopen('http://b7-kong-local:8001/upstreams/aportes.upstream/health'))['data']
print(' '.join(t['target']+'='+t['health'] for t in d))"
}
echo; echo "## failover (:8000 kong.yml, $CORRIDAS corridas): 4 clientes, 1 peticion cada 80 ms, 20 s; docker stop b7-aportes-2 a t+3 s"
echo "algoritmo: $(docker run --rm --network b7 mirror.gcr.io/library/python:3.12-alpine python3 -c "import json,urllib.request;print(json.load(urllib.request.urlopen('http://b7-kong-local:8001/upstreams/aportes.upstream'))['algorithm'])")"
total5xx=0
for corrida in $(seq 1 "$CORRIDAS"); do
  echo "### corrida $corrida — antes: $(salud)"
  tmp=$(mktemp -d)
  for cli in 1 2 3 4; do
    ( fin=$(( $(date +%s) + 20 ))
      while [ "$(date +%s)" -lt "$fin" ]; do
        curl -s -o /dev/null -w '%{http_code} %{time_total}\n' -m 10 -H "Authorization: Bearer $valido" "http://127.0.0.1:8000$URL" >> "$tmp/c$cli"
        sleep 0.08
      done ) &
  done
  sleep 3; docker stop b7-aportes-2 >/dev/null; echo "t+3s docker stop b7-aportes-2 -> $(docker inspect -f '{{.State.Status}}' b7-aportes-2)"
  wait
  cat "$tmp"/c* > "$tmp/todo"
  echo "durante: $(awk '{print $1}' "$tmp/todo" | sort | uniq -c | awk '{printf "%s x %s  ", $1, $2}') · latencia max $(sort -k2 -n "$tmp/todo" | tail -1 | awk '{print $2}') s"
  n5=$(awk '$1>=500' "$tmp/todo" | wc -l); total5xx=$((total5xx + n5))
  despues=$(for i in $(seq 1 50); do curl -s -o /dev/null -w '%{http_code}\n' -H "Authorization: Bearer $valido" "http://127.0.0.1:8000$URL"; done | sort | uniq -c | awk '{printf "%s x %s ", $1, $2}')
  echo "50 GET con aportes-2 caida: $despues · salud: $(salud)"
  docker start b7-aportes-2 >/dev/null; t0=$(date +%s)
  for _ in $(seq 1 90); do salud | grep -q 'aportes-2:8080=HEALTHY' && break; sleep 1; done
  echo "docker start b7-aportes-2 -> $(salud) en $(( $(date +%s) - t0 )) s"
  rm -rf "$tmp"
done
echo; echo "TOTAL 5xx en $CORRIDAS corridas: $total5xx"
