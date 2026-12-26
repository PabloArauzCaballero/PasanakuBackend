#!/usr/bin/env bash
# Repite el ensayo entero, ida y vuelta, en una maquina descartable. Unos 35 minutos en 4 nucleos.
#   S=<carpeta vacia fuera del repo> bash repetir.sh <sha-viejo> <sha-nuevo> [VARIABLE=valor ...]
# DEJAR=1 deja todo en marcha al terminar, con la version vieja recien restaurada; la carpeta S guarda las claves de prueba.
# Una version que ya se compilo en esta maquina no se vuelve a compilar: sus imagenes quedan con la etiqueta s1-<commit>.
# Las variables que sobran son las que suma el commit nuevo; se cargan justo antes de la ida.
# Hace falta Docker andando, JDK 21, python3 y unos 40 GB libres. No toca ningun servidor.
set -uo pipefail
: "${S:?falta S}"; export S; [ $# -ge 2 ] || { sed -n 2,8p "$0"; exit 2; }
VIEJO=$1; NUEVO=$2; shift 2; AQUI=$(cd "$(dirname "$0")" && pwd); REPO=$(git -C "$AQUI" rev-parse --show-toplevel); GUIONES_D1=37d1dbec74cce09a1304e13b27404a6639c0031b
docker info >/dev/null 2>&1 || { echo "PARAR: Docker no responde"; exit 3; }
# Condicion 303: con la version vieja, una base sembrada de 20:00 a 24:00 de Bolivia no deja arrancar a cumplimiento.
HB=$(TZ=America/La_Paz date +%H); [ "$HB" -ge 20 ] && { echo "PARAR: son las $HB h de Bolivia; empezar despues de las 00:00"; exit 4; }
mkdir -p "$S/pase"; [ -e "$S/pase/w-nuevo" ] && { echo "PARAR: $S ya se uso; usar una carpeta vacia"; exit 5; }
cp "$AQUI"/*.sh "$AQUI"/*.py "$S/"; cd "$S"; P=$S/pase; PY=$P/venv/bin/python; T0=$(date +%s)
paso() { echo "[$(date -u +%T)] == $1 (min $(( ($(date +%s)-T0)/60 )))"; }
paso "preparar"; for r in claude/d1-pases-20261225 test dev; do git -C "$REPO" fetch -q origin "$r"; done
git -C "$REPO" worktree add -q --detach "$S/d1" $GUIONES_D1 || exit 6
python3 -m venv $P/venv && $PY -m pip -q install --disable-pip-version-check argon2-cffi==25.1.0 cryptography==51.0.1 PyYAML==6.0.5 || exit 6
paso "variables del compose que se agregan"; v() { git -C "$REPO" show "$1:docker-compose.coolify.yml" | grep -oE '\$\{[A-Z_0-9]+' | cut -c3- | sort -u; }; comm -13 <(v "$VIEJO") <(v "$NUEVO") > variables-nuevas.txt; wc -l < variables-nuevas.txt
paso "compilar"; FALTAN=();
for x in "viejo:$VIEJO" "nuevo:$NUEVO"; do n=${x%%:*}; c=$(git -C "$REPO" rev-parse "${x#*:}^{commit}"); e=s1-${c:0:12}; git -C "$S/d1" worktree add -q --detach $P/w-$n "$c" || exit 7; hay=1
  for i in esquema kong $(ls $P/w-$n/servicios); do docker image inspect "aportaya/$i:$e" >/dev/null 2>&1 || hay=0; done
  if [ $hay = 1 ]; then for i in esquema kong $(ls $P/w-$n/servicios); do docker tag "aportaya/$i:$e" "aportaya/$i:$n"; done; echo "$n: imagenes de $e, ya compiladas"; else FALTAN+=("$n:$c"); fi; done
bash compilar.sh "${FALTAN[@]}" > compilar.log 2>&1 || { tail -5 compilar.log; exit 7; }; grep compilado compilar.log
for x in "${FALTAN[@]}"; do n=${x%%:*}; c=${x#*:}; for i in esquema kong $(ls $P/w-$n/servicios); do docker tag "aportaya/$i:$n" "aportaya/$i:s1-${c:0:12}"; done; done
paso "cambio de base dos veces, con datos"; (cd "$S/d1" && D1_CONTENEDOR=s1-datos bash docs/trabajo/2026-12-25-d1-pases/ensayo/datos.sh "$VIEJO" "$NUEVO" "$S/datos") > datos.log 2>&1; grep -E "pierden|segunda:|deriva:|distintas" datos.log
paso "version vieja, con datos"; bash ida.sh > ida.log 2>&1; grep -E "sanos:|operaciones mal|creadas" ida.log
paso "un turno pagado con la vieja"; bash automatica.sh w-viejo true; ARBOL=$P/w-viejo $PY -u entrega.py vieja 1 > entrega-vieja.log 2>&1; tail -1 entrega-vieja.log; bash automatica.sh w-viejo false
paso "frenos y canales"; bash antes.sh > antes.log 2>&1; grep -E "PARAR|SEGUIR|AVISAR" antes.log | paste -sd' '; bash canales.sh > canales.log 2>&1; tail -2 canales.log
paso "variables del pase"; bash variables.sh; ( . $S/funciones.sh; for x in "$@"; do pone "${x%%=*}" "${x#*=}"; echo "  ${x%%=*} cargada"; done )
paso "LA IDA"; bash pasar.sh > pasar.log 2>&1; grep -E "sanos:|operaciones mal|desde el cierre" pasar.log; grep -a "Condicion 304" $P/salida/esquema-pase.log | sed 's/.*NOTICE: *//'
bash despues.sh > despues.log 2>&1; grep -E "SEGUIR|PARAR|contrato|pierden|con token" despues.log
paso "recorridos"; for r in avisos compra transferencia; do $PY -u $r.py > $r.log 2>&1; tail -1 $r.log; done; $PY invitar.py > invitar.log 2>&1; tail -1 invitar.log; $PY pago.py retiro > retiro.log 2>&1; grep "retiro de" retiro.log
bash automatica.sh w-nuevo true; $PY -u entrega.py nueva 2 > entrega-nueva.log 2>&1; tail -1 entrega-nueva.log; bash automatica.sh w-nuevo false
# el aviso del ticket vencido sale con un trabajo que corre cada 5 minutos
for _ in $(seq 40); do $PY -c "import json,os; from comun import lib,S; import sys; d=json.load(open(S+'/pase/ticket.json')); sys.exit(int(lib.uno(\"select count(*) from notificaciones.aviso_interno where rol_destinatario='TICKET_ATENDER'\"))<=d['n0'])" && break; sleep 10; done
for r in avisos2 avisos3; do $PY -u $r.py > $r.log 2>&1; tail -1 $r.log; done
paso "LA VUELTA"; bash volver.sh > volver.log 2>&1; grep -E "sanos:|operaciones mal|CORTE|respaldo contra|pierden" volver.log; ARBOL=$P/w-viejo $PY pago.py pago 1 > pago-vuelta.log 2>&1; tail -1 pago-vuelta.log
paso "resumen"; echo "lineas MAL:"; grep -H "^MAL" *.log || echo "  ninguna"; grep -l Traceback *.log
[ "${DEJAR:-0}" = 1 ] && { paso "fin, todo en marcha"; exit 0; }
paso "bajar"; ( . $S/funciones.sh; app w-nuevo down -v --remove-orphans; docker compose -p aportaya-d3-infra --env-file $ENVF -f $P/w-nuevo/despliegue/ensayos/arranque/infra.yml down -v ) >/dev/null 2>&1
rm -rf $P/secretos $P/coolify*.b64 $P/d3/entorno.env; for w in w-viejo w-nuevo; do git -C "$REPO" worktree remove --force $P/$w; done; git -C "$REPO" worktree remove --force $S/d1; paso "fin"
