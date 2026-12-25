#!/usr/bin/env bash
# T2 · levanta los 17 servicios REALES detras de Kong, desde una base vacia. Solo para una maquina de desarrollo descartable:
# BORRA los contenedores aportaya-* y el volumen aportaya-datos-pg. Las claves se inventan aca y quedan en <TMP>, modo 600.
#   uso: levantar.sh <TMP> [jars] [imagenes] [stack] [webs]      (sin pasos: los cuatro). Con todo construido, `stack` tarda ~2 min.
#   SIN_COMISION=1 no carga el 2 % inventado (la pasada final va asi)
#   despues: recorridos_t2.py <TMP> d e        alta del negocio (2 sucursales, cajero limitado a una), publicacion y compra
#            dinero_p1.py <TMP> personas ...   escenarios de dinero
#            webs.cjs                           backoffice en :4300, portal en :4301 (Kong en :8000)
# Dobles: S3 en memoria, aliado de inversiones simulado, correo y mensajeria apagados. Todo lo demas es real.
set -euo pipefail
TMP=$(mkdir -p "${1:?falta la carpeta temporal}" && cd "$1" && pwd); shift; AQUI=$(cd "$(dirname "$0")" && pwd); cd "$(git -C "$AQUI" rev-parse --show-toplevel)"
[ -s despliegue/compose/servicios.yml ] || python3 scripts/generar_compose.py >/dev/null   # en un arbol limpio no esta (E8)
PASOS=${*:-jars imagenes stack webs}; pide() { [[ " $PASOS " == *" $1 "* ]]; }; log() { echo "$@"; }; mkdir -p "$TMP/secretos" "$TMP/topicos"; chmod 700 "$TMP/secretos"
dc() { docker compose -f despliegue/compose/base.yml -f despliegue/compose/servicios.yml $([ -f "$TMP/secretos/override.yml" ] && echo -f "$TMP/secretos/override.yml") -f "$AQUI/override.yml" -f "$TMP/secretos/aliado.yml" --profile todo "$@"; }
sql() { docker exec -i aportaya-postgres psql -v ON_ERROR_STOP=1 -U pasanaku -d pasanaku -q "$@"; }
umask 077; if [ ! -s "$TMP/secretos/aliado.env" ]; then a=$(openssl rand -hex 24) f=$(openssl rand -hex 24); printf 'PASANAKU_AMBIENTE=desarrollo\nALIADO_API_KEY=%s\nALIADO_CONTROL_KEY=%s\nALIADO_FIRMA_SECRETO=%s\n' "$a" "$(openssl rand -hex 24)" "$f" >"$TMP/secretos/aliado.env"
 printf 'services:\n  inversiones:\n    environment:\n      INVERSIONES_ALIADO_API_KEY: "%s"\n      INVERSIONES_ALIADO_FIRMA_SECRETO: "%s"\n' "$a" "$f" >"$TMP/secretos/aliado.yml"; fi; umask 022
vacia() { docker ps -aq --filter name=aportaya- --filter name=t2- | xargs -r docker rm -fv >/dev/null; docker volume rm aportaya-datos-pg >/dev/null 2>&1 || true; dc up -d --no-build "$@" >/dev/null 2>&1
 for _ in $(seq 60); do sql -c 'select 1' >/dev/null 2>&1 && break; sleep 1; done; sleep 2; for f in aplicar.sql 60_semillas/sembrar.sql 61_dev/sembrar_dev.sql; do sql -f /repo/sql/$f >"$TMP/sql.log" 2>&1 || { grep -i error "$TMP/sql.log" | head -5; exit 1; }; done; log "base desde cero: OK"; }
if pide jars; then vacia postgres; ./gradlew bootJar -q >"$TMP/jars.log" 2>&1 || { grep -E "error:|went wrong" -A3 "$TMP/jars.log" | head -20; exit 1; }; fi   # jOOQ lee la base viva
if pide imagenes; then for s in $(ls servicios); do d="$TMP/img/$s"; mkdir -p "$d"; cp "servicios/$s/build/libs/$s-1.0.0.jar" "$d/app.jar"; cp "$AQUI/Dockerfile.servicio" "$d/Dockerfile"; cp "$AQUI/wget" "$d/wget"; docker build -q -t "aportaya/$s:local" "$d" >/dev/null; done
 docker build -q -f despliegue/kong/Dockerfile --build-arg CONFIG=kong.yml -t aportaya/kong:local despliegue/kong >/dev/null; fi
if pide stack; then rm -f "$TMP/t2-estado.json"; vacia postgres kafka redis pgbouncer
docker run -d --name aportaya-s3-doble --network aportaya-interna --network-alias minio -e COM_ADOBE_TESTING_S3MOCK_STORE_INITIAL_BUCKETS=aportaya-archivos -e COM_ADOBE_TESTING_S3MOCK_HTTPPORT=9000 -e SERVER_PORT=9191 adobe/s3mock:4.7.0 >/dev/null
for _ in $(seq 60); do timeout 10 docker exec aportaya-kafka kafka-topics --bootstrap-server kafka:9092 --list >/dev/null 2>&1 && break; sleep 1; done
(python3 scripts/listar_topicos.py; echo aportaya.identidad.revocacion) >"$TMP/topicos/lista"; cp "$AQUI/Topicos.java" "$TMP/topicos/"
docker cp -q aportaya-kafka:/usr/share/java/kafka/kafka-clients-7.7.1-ccs.jar "$TMP/topicos/kc.jar"; docker cp -q aportaya-kafka:/usr/share/java/kafka/slf4j-api-1.7.36.jar "$TMP/topicos/slf4j.jar"; chmod 644 "$TMP"/topicos/*.jar
docker run --rm --network aportaya-interna -v "$TMP/topicos:/t" eclipse-temurin:21-jdk java -cp /t/kc.jar:/t/slf4j.jar /t/Topicos.java 2>&1 | grep creados
esperar_sano() { for _ in $(seq 1 60); do [ "$(docker inspect -f '{{.State.Health.Status}}' "aportaya-$1" 2>/dev/null)" = healthy ] && return 0; sleep 5; done; return 1; }
dc up -d --no-build --no-deps identidad >"$TMP/up.log" 2>&1 || { tail -20 "$TMP/up.log"; exit 9; }
esperar_sano identidad || { log "ERROR: identidad no quedo sana"; exit 9; }
[ -d "$TMP/pylib/argon2" ] || python3 -m pip install -q --target "$TMP/pylib" argon2-cffi cryptography >/dev/null 2>&1
IDENTIDAD_CONTENEDOR=aportaya-identidad SECRETOS_DIR="$TMP/secretos" CRYPTO_PYLIB="$TMP/pylib" PG_ENV=/nonexistent \
  bash despliegue/ensayos/aprovisionar_cuentas_servicio_test.sh >"$TMP/cuentas.log" 2>&1
rc_cuentas=$?
grep -E 'creadas|ERROR' "$TMP/cuentas.log"
if [ $rc_cuentas -ne 0 ] || grep -q 'ERROR' "$TMP/cuentas.log"; then log "ERROR: el aprovisionamiento de cuentas de servicio fallo (rc=$rc_cuentas)"; exit 9; fi
for s in grupos entregas inversiones garantia kyc organizador nucleo-financiero erp cumplimiento publicidad transparencia aportes; do
  [ -s "$TMP/secretos/$s-cuenta-servicio-test.env" ] || { log "ERROR: falta $TMP/secretos/$s-cuenta-servicio-test.env"; exit 9; }
done
# servicios.yml las declara con valor literal vacio: se inyectan con un override TEMPORAL (fuera del repo, modo 600).
OVR="$TMP/secretos/override.yml"; umask 077; echo "services:" >"$OVR"
for s in grupos entregas inversiones garantia kyc organizador nucleo-financiero erp cumplimiento publicidad transparencia aportes; do
  echo "  $s:" >>"$OVR"; echo "    environment:" >>"$OVR"
  sed -E 's/^([A-Z_]+)=(.*)$/      \1: "\2"/' "$TMP/secretos/$s-cuenta-servicio-test.env" | grep -E '^      [A-Z_]+:' >>"$OVR"
done
# EJEC8 (B-15): el ensayo necesita ver correr el trabajo real que abre los periodos (AperturaDePeriodosDiaria, diario a las
# 00:05 de La Paz). Solo en este override temporal se lo pone cada minuto; el compose del repo no cambia.
sed -i '/^  grupos:$/{n;a\      APORTAYA_GRUPOS_TRABAJOS_APERTURA_PERIODOS_CRON: "0 * * * * *"
}' "$OVR"
# EJEC8 (R8-18): idem para la reconciliacion de cuotas de grupos (cada hora en el repo; cada minuto en el ensayo, con un
# margen de 1 minuto en vez de 15 para no esperar en el ensayo).
sed -i '/^  grupos:$/{n;a\      APORTAYA_GRUPOS_TRABAJOS_RECONCILIACION_CUOTAS_CRON: "45 * * * * *"\n      APORTAYA_GRUPOS_TRABAJOS_RECONCILIACION_CUOTAS_MARGEN: "PT1M"
}' "$OVR"
umask 022

dc up -d --no-build --no-deps $(ls servicios) gateway >"$TMP/up.log" 2>&1
for _ in $(seq 120); do n=$(docker ps -a --format '{{.Names}} {{.Status}}' | grep '^aportaya-' | grep -vcE 's3-doble|\(healthy' || true); [ "$n" = 0 ] && break; sleep 1; done; log "servicios sin sanar: $n"
docker run -d --name t2-aliado --network container:aportaya-inversiones --env-file "$TMP/secretos/aliado.env" -v "$PWD/herramientas:/h:ro" -w /h mirror.gcr.io/library/python:3.12-alpine python -B -m aliado_simulado.servidor --database /tmp/aliado.db >/dev/null
if [ -n "${SIN_COMISION:-}" ]; then log "sin comision sintetica: comprar y retirar son gratis, como en la semilla"; else sql <"$AQUI/comision-sintetica.sql"; log "comision sintetica del 2 % cargada"; fi
python3 -B "$AQUI/../control.py" cuadre; python3 -B "$AQUI/../control.py" variables | tail -1; fi   # falla si el consumo de asientos no corre como en TEST
if pide webs; then for w in backoffice:4300 portal-socios:4301; do a=${w%:*}; (cd "apps/$a" && npx ng build >"$TMP/ng-$a.log" 2>&1) || { tail -5 "$TMP/ng-$a.log"; exit 1; }; docker rm -f "t2-$a" >/dev/null 2>&1 || true
 docker run -d --name "t2-$a" --network aportaya-interna -p "${w#*:}:8080" -v "$PWD/apps/$a/dist/$a/browser:/usr/share/nginx/html:ro" -v "$PWD/apps/$a/docker/nginx.desplegado.conf:/etc/nginx/conf.d/default.conf:ro" mirror.gcr.io/library/nginx:1.27-alpine >/dev/null; done; fi
