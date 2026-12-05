#!/usr/bin/env bash
# H4.S3.M6 / M7 · el stack REAL minimo del alta CU-01 con identidad + kyc detras de Kong (EJEC-F6).
#
#   bash docs/trabajo/2026-12-02-kong-capturas-microservicios/evidencia/H4.S3.M6-stack.sh            # arma y levanta
#   bash docs/trabajo/2026-12-02-kong-capturas-microservicios/evidencia/H4.S3.M6-stack.sh --bajar    # baja y borra volumenes
#
# Que es real: PostgreSQL 16 con sql/aplicar.sql + semillas minimas y de dev (dos vueltas, idempotentes), PgBouncer,
# Kafka (los topicos de scripts/listar_topicos.py), Kong 3.9.1 DB-less con la config de scripts/generar_gateway.py
# (despliegue/kong/kong.yml) y las imagenes de identidad y kyc construidas desde ESTA rama (bootJar + runtime JRE 21).
# Las llamadas entre servicios van directas por la red interna (AMB-F12), no por Kong.
#
# Que es DOBLE (regla 65, declarado): el almacen S3. Si quay.io/minio/minio no se puede traer (la nube de EJEC-F6 lo
# bloquea: «Forbidden (agent proxy)»), se usa adobe/s3mock con el alias de red `minio` y el bucket aportaya-archivos.
# En la Mac de Pablo, con APORTAYA_S3=minio, se usa el MinIO del compose (servicio minio + minio_bucket).
#
# Requisitos: docker con compose v2, python3, JDK 21 y una base con el esquema para generar jOOQ en el host
# (BD_URL_ADMIN, por omision jdbc:postgresql://127.0.0.1:5433/pasanaku: el `docker compose --profile base` del README
# la deja ahi). Este guion publica la base del stack en APORTAYA_PG_PORT (por omision 5434) para no pisarla.
set -uo pipefail
RAIZ="$(cd "$(dirname "${BASH_SOURCE[0]}")/../../../.." && pwd)"
cd "$RAIZ" || exit 2
BASE=despliegue/compose/base.yml
SERV=despliegue/compose/servicios.yml
TMP="${TMPDIR:-/tmp}/kyc_m6"
mkdir -p "$TMP"
export APORTAYA_PG_PORT="${APORTAYA_PG_PORT:-5434}"
S3="${APORTAYA_S3:-doble}"
log() { echo "[m6 $(date +%H:%M:%S)] $*"; }
dc() { docker compose -f "$BASE" -f "$SERV" "$@"; }

if [ "${1:-}" = "--bajar" ]; then
  python3 scripts/generar_compose.py >/dev/null || exit 5
  docker rm -f aportaya-s3-doble >/dev/null 2>&1
  dc --profile todo --profile base down -v --remove-orphans 2>&1 | tail -2
  exit 0
fi

docker info >/dev/null 2>&1 || { log "ERROR: docker no responde"; exit 3; }
python3 scripts/generar_compose.py >/dev/null || { log "ERROR: generar_compose.py"; exit 5; }
python3 scripts/generar_gateway.py --verificar >"$TMP/gateway-verificar.log" 2>&1
log "generar_gateway.py --verificar rc=$? (kong.yml al dia con PREFIJOS)"

# 1 · infraestructura real
log "infra: postgres pgbouncer redis kafka"
dc --profile base up -d --wait postgres pgbouncer redis kafka 2>&1 | tail -3 || exit 5
bash despliegue/host/crear-topicos.sh aportaya-kafka | tail -2

# 2 · almacen S3
if [ "$S3" = minio ]; then
  dc --profile base up -d --wait minio minio_bucket 2>&1 | tail -2 || exit 5
  log "S3: MinIO real del compose"
else
  docker rm -f aportaya-s3-doble >/dev/null 2>&1
  docker run -d --name aportaya-s3-doble --network aportaya-interna --network-alias minio \
    -e COM_ADOBE_TESTING_S3MOCK_STORE_INITIAL_BUCKETS=aportaya-archivos -e COM_ADOBE_TESTING_S3MOCK_HTTPPORT=9000 \
    -e SERVER_PORT=9191 adobe/s3mock:4.7.0 >/dev/null || exit 5
  log "S3: DOBLE adobe/s3mock como 'minio:9000' (bucket aportaya-archivos)"
fi

# 3 · esquema + semillas, dos vueltas (la segunda no cambia el numero de filas)
psql_repo() { docker exec -w "/repo/sql/$(dirname "$1")" aportaya-postgres psql -U pasanaku -d pasanaku -v ON_ERROR_STOP=1 -q -f "/repo/sql/$1"; }
filas() { docker exec aportaya-postgres psql -U pasanaku -d pasanaku -tAc "SELECT sum((xpath('/row/c/text()', query_to_xml(format('SELECT count(*) AS c FROM %I.%I', schemaname, tablename), false, true, '')))[1]::text::bigint) FROM pg_tables WHERE schemaname NOT IN ('pg_catalog','information_schema')"; }
antes=""
for vuelta in 1 2; do
  [ $vuelta = 2 ] && antes=$(filas)
  for f in aplicar.sql 60_semillas/sembrar.sql 61_dev/sembrar_dev.sql; do
    psql_repo "$f" >"$TMP/sql-$vuelta-$(basename "$f").log" 2>&1
    rc=$?; log "sql vuelta $vuelta: $f rc=$rc"
    [ $rc -ne 0 ] && { grep -m3 ERROR "$TMP/sql-$vuelta-$(basename "$f").log"; exit 6; }
  done
done
log "semillas: filas antes de la vuelta 2 = $antes · despues = $(filas)"

# 4 · imagenes de identidad y kyc desde esta rama
./gradlew --no-daemon -q :servicios:identidad:bootJar :servicios:kyc:bootJar :servicios:entregas:bootJar >"$TMP/gradle.log" 2>&1 \
  || { tail -30 "$TMP/gradle.log"; exit 7; }
cat >"$TMP/wget" <<'SH'
#!/bin/bash
url="${*: -1}"; resto="${url#http://}"; hp="${resto%%/*}"; ruta="/${resto#*/}"
host="${hp%%:*}"; puerto="${hp##*:}"; [ "$puerto" = "$hp" ] && puerto=80
exec 3<>"/dev/tcp/$host/$puerto" || exit 1
printf 'GET %s HTTP/1.0\r\nHost: %s\r\n\r\n' "$ruta" "$host" >&3
read -r _ codigo _ <&3; [ "$codigo" = 200 ]
SH
cat >"$TMP/Dockerfile" <<'DF'
FROM eclipse-temurin:21-jdk AS capas
COPY app.jar /app.jar
RUN mkdir -p /capas /nativo /tmp/n && cd /capas && java -Djarmode=tools -jar /app.jar extract --layers --launcher --destination /capas \
 && cd /tmp/n && for j in /capas/dependencies/BOOT-INF/lib/jna-[0-9]*.jar; do [ -f "$j" ] && jar xf "$j" com/sun/jna/linux-x86-64/libjnidispatch.so && cp com/sun/jna/linux-x86-64/libjnidispatch.so /nativo/; done \
 ; for j in /capas/dependencies/BOOT-INF/lib/argon2-jvm-[0-9]*.jar; do [ -f "$j" ] && jar xf "$j" linux-x86-64/libargon2.so && cp linux-x86-64/libargon2.so /nativo/; done; true
FROM eclipse-temurin:21-jre
RUN groupadd --system app && useradd --system --gid app app
COPY --chmod=755 wget /usr/local/bin/wget
WORKDIR /app
COPY --from=capas --chown=app:app /capas/dependencies/ ./
COPY --from=capas --chown=app:app /capas/spring-boot-loader/ ./
COPY --from=capas --chown=app:app /capas/snapshot-dependencies/ ./
COPY --from=capas --chown=app:app /capas/application/ ./
COPY --from=capas /nativo/ /app/nativo/
USER app
EXPOSE 8080
ENV JAVA_TOOL_OPTIONS="-Xmx300m -Xss512k -XX:MaxMetaspaceSize=200m -XX:+UseSerialGC -XX:TieredStopAtLevel=1 -XX:+ExitOnOutOfMemoryError"
ENTRYPOINT ["java","-Djava.security.egd=file:/dev/urandom","-Djna.boot.library.path=/app/nativo","-Djna.library.path=/app/nativo","-Djna.nounpack=true","org.springframework.boot.loader.launch.JarLauncher"]
DF
for s in identidad kyc entregas; do
  cp "servicios/$s/build/libs/$s-1.0.0.jar" "$TMP/app.jar" || { log "ERROR: falta el jar de $s"; exit 8; }
  docker build -q -t "aportaya/$s:local" "$TMP" >/dev/null 2>"$TMP/img-$s.log" || { cat "$TMP/img-$s.log"; exit 8; }
done
log "imagenes: aportaya/identidad:local aportaya/kyc:local aportaya/entregas:local"

esperar_sano() { for _ in $(seq 1 60); do [ "$(docker inspect -f '{{.State.Health.Status}}' "aportaya-$1" 2>/dev/null)" = healthy ] && return 0; sleep 5; done; return 1; }

# 5 · identidad, y con ella las cuentas de servicio de kyc (y de entregas, para el cotejo de titularidad)
# Rodeo DECLARADO (pedido en sesiones/pedidos/F-m5m7.md): generar_compose.py escribe IDENTIDAD_STEP_UP_V1_HASTA sin
# comillas, el YAML de compose lo lee como timestamp y le llega a identidad «2026-12-15 00:00:00 +0000 UTC»: no arranca.
# Este override lo vuelve a poner como texto, con el mismo valor.
OVR_ID="$TMP/override-identidad.yml"
printf 'services:\n  identidad:\n    environment:\n      IDENTIDAD_STEP_UP_V1_HASTA: "2026-12-15T00:00:00Z"\n  entregas:\n    environment:\n      ENTREGAS_STEP_UP_EXIGIDO_DESDE: "2026-12-15T00:00:00Z"\n' >"$OVR_ID"
docker compose -f "$BASE" -f "$SERV" -f "$OVR_ID" --profile todo up -d --no-build --no-deps identidad >"$TMP/up.log" 2>&1 \
  || { tail -20 "$TMP/up.log"; exit 9; }
esperar_sano identidad || { log "ERROR: identidad no quedo sana"; docker logs --tail 40 aportaya-identidad; exit 9; }
[ -d "$TMP/pylib/argon2" ] || python3 -m pip install -q --target "$TMP/pylib" argon2-cffi cryptography >/dev/null 2>&1
IDENTIDAD_CONTENEDOR=aportaya-identidad SECRETOS_DIR="$TMP/secretos" CRYPTO_PYLIB="$TMP/pylib" PG_ENV=/nonexistent \
  bash despliegue/ensayos/aprovisionar_cuentas_servicio_test.sh kyc entregas >"$TMP/cuentas.log" 2>&1
rc=$?; grep -E 'creadas|ERROR' "$TMP/cuentas.log"
[ $rc -eq 0 ] && [ -s "$TMP/secretos/kyc-cuenta-servicio-test.env" ] || { log "ERROR: cuentas de servicio rc=$rc"; tail -20 "$TMP/cuentas.log"; exit 9; }
OVR="$TMP/secretos/override.yml"; umask 077
{ echo "services:"; echo "  kyc:"; echo "    environment:"
  sed -E 's/^([A-Z_]+)=(.*)$/      \1: "\2"/' "$TMP/secretos/kyc-cuenta-servicio-test.env" | grep -E '^      [A-Z_]+:'
  # EJEC-F8: entregas con su credencial de servicio, para el cotejo de titularidad de la cuenta de cobro (CU-18 -> kyc).
  echo "  entregas:"; echo "    environment:"
  sed -E 's/^([A-Z_]+)=(.*)$/      \1: "\2"/' "$TMP/secretos/entregas-cuenta-servicio-test.env" | grep -E '^      [A-Z_]+:'; } >"$OVR"
umask 022

# 6 · kyc y Kong (la imagen de Kong se construye del compose: despliegue/kong, FROM kong:3.9.1, CONFIG=kong.yml)
dc --profile base build gateway >"$TMP/kong-build.log" 2>&1 || { tail -20 "$TMP/kong-build.log"; exit 9; }
docker compose -f "$BASE" -f "$SERV" -f "$OVR_ID" -f "$OVR" --profile todo --profile base up -d --no-build --no-deps kyc entregas gateway >"$TMP/up.log" 2>&1 \
  || { tail -20 "$TMP/up.log"; exit 9; }
esperar_sano kyc || { log "ERROR: kyc no quedo sano"; docker logs --tail 60 aportaya-kyc; exit 10; }
esperar_sano entregas || { log "ERROR: entregas no quedo sano"; docker logs --tail 60 aportaya-entregas; exit 10; }
esperar_sano gateway || { log "ERROR: Kong no quedo sano"; docker logs --tail 40 aportaya-gateway; exit 10; }
docker ps --format '{{.Names}}\t{{.Image}}\t{{.Status}}' | sort
log "listo: Kong en http://127.0.0.1/api/v1"
