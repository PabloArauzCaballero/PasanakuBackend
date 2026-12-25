#!/usr/bin/env bash
# Condicion 57: los once servicios con cuenta propia, sobre el banco ya levantado. Sin cuentas no arranca ninguno y cada uno dice que falta;
# con una sola variable vacia tampoco; con las tres, los once quedan sanos.
#   cuentas-de-servicio.sh <carpeta de todo.sh> <arbol compilado con el cambio>
set -uo pipefail
S=$1; A=$2; AQUI=$(cd "$(dirname "$0")" && pwd); ENVF=$S/d3/entorno.env; export D3_DIR=$S/d3
L="aportes cumplimiento entregas erp garantia grupos inversiones kyc nucleo-financiero publicidad transparencia"; MAL=0
sed "s#^for d in .*#for d in $(for s in $L; do printf '%s ' "\"\$ARBOL\"/servicios/$s/"; done); do una \"\$(basename \"\$d\")\"; done; exit#" "$AQUI/imagenes.sh" > "$S/imagenes-57.sh"
[ -n "${SIN_IMAGENES:-}" ] || bash "$S/imagenes-57.sh" "$A" c57 "$S/ctx-57" | wc -l
for s in $L; do docker tag aportaya/$s:c57 aportaya/$s:test; done
app() { local e=$1; shift; (cd "$A" && docker compose -p aportaya-d3 --env-file "$e" -f docker-compose.coolify.yml -f despliegue/ensayos/arranque/servicios.override.yml "$@"); }
P() { echo "$(echo "$1" | tr 'a-z-' 'A-Z_')_SERVICIO"; }
dice() { # servicio texto: espera a que el registro lo diga
  local c n; for n in $(seq 45); do c=$(docker ps -aqf "name=aportaya-d3-$1-1"); docker logs "$c" 2>&1 | grep -qF "$2" && { echo "BIEN $1 no arranca: $2"; return; }; sleep 1; done; echo "MAL  $1 no dijo: $2"; MAL=$((MAL+1)); }
grep -vE '^[A-Z_]+_SERVICIO_(TELEFONO|CLAVE|TOTP_SEMILLA)=' "$ENVF" > "$S/sin.env"
echo "== sin ninguna cuenta"; # de a uno: juntos, la primera ola no queda sana y las demas ni empiezan
for s in $L; do app "$S/sin.env" up -d --no-deps $s 2>&1 | grep -iE "error" ; done
for s in $L; do p=$(P $s); dice $s "Faltan: ${p}_TELEFONO, ${p}_CLAVE, ${p}_TOTP_SEMILLA."; done
echo "== con las once"; bash -c "source <(sed -n '/^CON_CUENTA_DE_SERVICIO=/,/^}/p' '$A/despliegue/ensayos/arranque/lib.sh'); completar_entorno '$ENVF'"
for s in $L; do p=$(P $s); for v in TELEFONO CLAVE TOTP_SEMILLA; do grep -q "^${p}_$v=." "$ENVF" || { echo "MAL  el banco no tiene ${p}_$v"; MAL=$((MAL+1)); }; done; done
t0=$(date +%s); app "$ENVF" up -d --no-deps $L >/dev/null 2>&1
for n in $(seq 150); do ok=0; for s in $L; do [ "$(docker inspect -f '{{.State.Health.Status}}' aportaya-d3-$s-1 2>/dev/null)" = healthy ] && ok=$((ok+1)); done; [ $ok = 11 ] && break; sleep 2; done
echo "sanos: $ok de 11 en $(( $(date +%s)-t0 ))s"; [ $ok = 11 ] || MAL=$((MAL+1))
echo "== con una sola variable vacia"; grep -v '^KYC_SERVICIO_TOTP_SEMILLA=' "$ENVF" > "$S/medias.env"; app "$S/medias.env" up -d --no-deps kyc >/dev/null 2>&1
dice kyc "a medias. Faltan: KYC_SERVICIO_TOTP_SEMILLA."; app "$ENVF" up -d --no-deps kyc >/dev/null 2>&1
rm -f "$S/sin.env" "$S/medias.env"; echo "fallas: $MAL"; exit $((MAL>0))
