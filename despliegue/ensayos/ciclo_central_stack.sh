#!/usr/bin/env bash
# Levanta el stack LOCAL REAL para el recorrido del ciclo central (EJEC5 · M-03 S2):
# Postgres + PgBouncer + Redis + Kafka (despliegue/compose/base.yml), los 17 servicios
# (despliegue/compose/servicios.yml, generado), el gateway y NGINX como unica entrada.
#
#   bash despliegue/ensayos/ciclo_central_stack.sh            # todo: genera servicios.yml, jars, imagenes, infra, esquema, semillas, servicios
#   bash despliegue/ensayos/ciclo_central_stack.sh --sin-build # reusa los jars ya construidos
#   bash despliegue/ensayos/ciclo_central_stack.sh --bajar     # baja todo (borra los volumenes: base descartable)
#
# Lo que NO es igual a TEST, y por que (declarado, no escondido):
#   * Imagen de cada servicio: el jar se construye con Gradle en el HOST (`bootJar`, jOOQ introspecciona
#     la base viva en 127.0.0.1:5433) y se empaqueta con un Dockerfile minimo que replica la etapa runtime
#     de despliegue/Dockerfile (capas de Spring Boot, libs nativas de JNA/argon2, usuario sin root). La
#     unica diferencia: sin `apt-get` (la red del contenedor no llega a los mirrors de Ubuntu) y por eso
#     `wget` es un shim de bash /dev/tcp que solo sirve al healthcheck del compose.
#   * Almacen de objetos: quay.io (MinIO) no es alcanzable desde este entorno. Se levanta un DOBLE S3
#     (adobe/s3mock) con alias de red `minio`, que es lo que el compose ya apunta (ARCHIVOS_URL). Las fotos
#     del KYC se guardan en el doble, no en MinIO (regla 65: contra doble, declarado).
#   * Imagenes de Docker Hub con rate-limit: se bajan por mirror.gcr.io y se re-etiquetan con el nombre que
#     usa el compose, sin editar el compose.
# Nada de esto toca servicios/**, sql/** ni los compose: solo los usa.
set -uo pipefail
RAIZ="$(cd "$(dirname "${BASH_SOURCE[0]}")/../.." && pwd)"
cd "$RAIZ" || exit 2
BASE=despliegue/compose/base.yml
SERV=despliegue/compose/servicios.yml
SERVICIOS=(aportes auditoria conversaciones cumplimiento entregas erp garantia grupos identidad inversiones kyc notificaciones nucleo-financiero organizador publicidad tarifas transparencia)
INFRA=(postgres pgbouncer redis kafka)
# Subconjunto para ensayos que no necesitan los diecisiete (p. ej. el emulador Android de CI): SOLO_SERVICIOS="identidad grupos".
[ -n "${SOLO_SERVICIOS:-}" ] && read -r -a SERVICIOS <<<"$SOLO_SERVICIOS"
TMP="${TMPDIR:-/tmp}/ciclo_central"
mkdir -p "$TMP"
log() { echo "[ciclo $(date +%H:%M:%S)] $*"; }
dc() { docker compose -f "$BASE" -f "$SERV" "$@"; }

if [ "${1:-}" = "--bajar" ]; then
  python3 scripts/generar_compose.py >/dev/null || exit 5   # el compose de servicios es derivado: hace falta para bajarlo
  docker rm -f aportaya-s3-doble >/dev/null 2>&1
  dc --profile todo --profile base down -v --remove-orphans 2>&1 | tail -2
  exit 0
fi
SIN_BUILD=0; [ "${1:-}" = "--sin-build" ] && SIN_BUILD=1

# --- 0. Docker -------------------------------------------------------------------------------------
if ! docker info >/dev/null 2>&1; then
  if command -v dockerd >/dev/null && [ "$(id -u)" = 0 ]; then
    log "docker no responde: arranco dockerd"
    (dockerd >"$TMP/dockerd.log" 2>&1 &)
    for _ in $(seq 1 60); do docker info >/dev/null 2>&1 && break; sleep 1; done
  fi
  docker info >/dev/null 2>&1 || { log "ERROR: docker no disponible"; exit 3; }
fi

# --- 1. Imagenes de terceros (mirror + retag) -------------------------------------------------------
traer() { # nombre-del-compose  ruta-en-el-mirror
  docker image inspect "$1" >/dev/null 2>&1 && return 0
  docker pull -q "$1" >/dev/null 2>&1 && return 0
  docker pull -q "mirror.gcr.io/$2" >/dev/null 2>&1 && docker tag "mirror.gcr.io/$2" "$1" && return 0
  log "ERROR: no pude traer $1"; return 1
}
traer postgres:16 library/postgres:16 && traer redis:7.4.2-alpine library/redis:7.4.2-alpine \
  && traer edoburu/pgbouncer:latest edoburu/pgbouncer:latest && traer confluentinc/cp-kafka:8.2.5 confluentinc/cp-kafka:8.2.5 \
  && traer nginx:1.27-alpine library/nginx:1.27-alpine && traer eclipse-temurin:21-jre library/eclipse-temurin:21-jre \
  && traer eclipse-temurin:21-jdk library/eclipse-temurin:21-jdk && traer adobe/s3mock:4.7.0 adobe/s3mock:4.7.0 || exit 4

# --- 2. Infra base ---------------------------------------------------------------------------------
# servicios.yml es DERIVADO y esta en .gitignore: se genera siempre, asi el guion corre desde un clon limpio.
python3 scripts/generar_compose.py || { log "ERROR: no pude generar despliegue/compose/servicios.yml"; exit 5; }
log "infra: ${INFRA[*]}"
dc --profile base up -d --wait "${INFRA[@]}" 2>&1 | tail -4 || exit 5
# Topicos ANTES de los servicios: el broker no los auto-crea, y sin `aportaya.identidad.revocacion` cada servicio rechaza
# TODO token (lector de revocaciones fail-closed: 401 hasta que el tema tenga particiones). Guion existente, idempotente.
faltan=$(comm -23 <(python3 scripts/listar_topicos.py | sort) <(docker exec aportaya-kafka kafka-topics --bootstrap-server kafka:9092 --list 2>/dev/null | sort) | wc -l)
if [ "$faltan" -gt 0 ]; then log "kafka: faltan $faltan topicos"; bash despliegue/host/crear-topicos.sh aportaya-kafka | tail -1; else log "kafka: topicos completos"; fi
docker rm -f aportaya-s3-doble >/dev/null 2>&1
docker run -d --name aportaya-s3-doble --network aportaya-interna --network-alias minio \
  -e COM_ADOBE_TESTING_S3MOCK_STORE_INITIAL_BUCKETS=aportaya-archivos -e COM_ADOBE_TESTING_S3MOCK_HTTPPORT=9000 -e SERVER_PORT=9191 \
  adobe/s3mock:4.7.0 >/dev/null || exit 5
log "doble S3 (adobe/s3mock) arriba como 'minio:9000' con el bucket aportaya-archivos"

# --- 3. Esquema y semillas (dos veces: la segunda prueba la idempotencia, regla 97.4.3) --------------
psql_repo() { docker exec -w "/repo/sql/$(dirname "$1")" aportaya-postgres psql -U pasanaku -d pasanaku -v ON_ERROR_STOP=1 -q -f "/repo/sql/$1"; }
# Idempotencia con dato, no con rc: las filas de TODAS las tablas antes y despues de la vuelta 2 tienen que ser iguales.
filas() { docker exec aportaya-postgres psql -U pasanaku -d pasanaku -tAc "SELECT sum((xpath('/row/c/text()', query_to_xml(format('SELECT count(*) AS c FROM %I.%I', schemaname, tablename), false, true, '')))[1]::text::bigint) FROM pg_tables WHERE schemaname NOT IN ('pg_catalog','information_schema')"; }
for vuelta in 1 2; do
  [ $vuelta = 2 ] && antes=$(filas)
  for f in aplicar.sql 60_semillas/sembrar.sql 61_dev/sembrar_dev.sql; do
    psql_repo "$f" >"$TMP/sql-$vuelta-$(basename "$f").log" 2>&1
    rc=$?; log "sql vuelta $vuelta: $f rc=$rc"
    [ $rc -ne 0 ] && { grep -m3 ERROR "$TMP/sql-$vuelta-$(basename "$f").log"; exit 6; }
  done
done
despues=$(filas)
log "semillas: filas antes de la vuelta 2 = $antes · despues = $despues"
[ "$antes" = "$despues" ] || { log "ERROR: la segunda vuelta de esquema+semillas cambio el numero de filas"; exit 6; }
log "tablas: $(docker exec aportaya-postgres psql -U pasanaku -d pasanaku -tAc "select count(*) from information_schema.tables where table_schema not in ('pg_catalog','information_schema')")"

# --- 4. Jars e imagenes ----------------------------------------------------------------------------
if [ $SIN_BUILD = 0 ]; then
  TAREAS=(); for s in "${SERVICIOS[@]}"; do TAREAS+=(":servicios:$s:bootJar"); done
  log "gradle bootJar (${#SERVICIOS[@]} servicios; el gateway es Kong, ADR-060, sin Gradle)"
  ./gradlew --no-daemon -q "${TAREAS[@]}" >"$TMP/gradle.log" 2>&1 || { tail -30 "$TMP/gradle.log"; exit 7; }
fi
cat >"$TMP/wget" <<'SH'
#!/bin/bash
# shim SOLO para el healthcheck del compose: `wget -q -O /dev/null http://host:puerto/ruta`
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
docker build -q -f despliegue/kong/Dockerfile --build-arg CONFIG=kong.yml -t aportaya/kong:local despliegue/kong >/dev/null 2>"$TMP/img-kong.log" || { log "ERROR imagen kong"; tail -20 "$TMP/img-kong.log"; exit 8; }
for s in "${SERVICIOS[@]}"; do
  jar="servicios/$s/build/libs/$s-1.0.0.jar"
  [ -f "$jar" ] || { log "ERROR: falta $jar"; exit 8; }
  cp "$jar" "$TMP/app.jar"
  docker build -q -t "aportaya/$s:local" "$TMP" >/dev/null 2>"$TMP/img-$s.log" || { log "ERROR imagen $s"; cat "$TMP/img-$s.log"; exit 8; }
done
log "imagenes: $(docker images --format '{{.Repository}}' | grep -c '^aportaya/')"

# --- 5. Servicios + gateway + nginx ----------------------------------------------------------------
# 5a. identidad primero: las cuentas de servicio (grupos, entregas, inversiones, garantia) se aprovisionan
#     contra su base y sus llaves con el guion que ya existe para TEST, con los secretos FUERA del repo.
#     garantia no arranca sin GARANTIA_SERVICIO_CLAVE (application.yml la exige sin valor por defecto).
esperar_sano() { for _ in $(seq 1 60); do [ "$(docker inspect -f '{{.State.Health.Status}}' "aportaya-$1" 2>/dev/null)" = healthy ] && return 0; sleep 5; done; return 1; }
dc --profile todo up -d --no-build --no-deps identidad >"$TMP/up.log" 2>&1 || { tail -20 "$TMP/up.log"; exit 9; }
esperar_sano identidad || { log "ERROR: identidad no quedo sana"; exit 9; }
[ -d "$TMP/pylib/argon2" ] || python3 -m pip install -q --target "$TMP/pylib" argon2-cffi cryptography >/dev/null 2>&1
IDENTIDAD_CONTENEDOR=aportaya-identidad SECRETOS_DIR="$TMP/secretos" CRYPTO_PYLIB="$TMP/pylib" PG_ENV=/nonexistent \
  bash despliegue/ensayos/aprovisionar_cuentas_servicio_test.sh >"$TMP/cuentas.log" 2>&1
rc_cuentas=$?
grep -E 'creadas|ERROR' "$TMP/cuentas.log"
if [ $rc_cuentas -ne 0 ] || grep -q 'ERROR' "$TMP/cuentas.log"; then log "ERROR: el aprovisionamiento de cuentas de servicio fallo (rc=$rc_cuentas)"; exit 9; fi
for s in grupos entregas inversiones garantia kyc organizador nucleo-financiero erp cumplimiento publicidad transparencia; do
  [ -s "$TMP/secretos/$s-cuenta-servicio-test.env" ] || { log "ERROR: falta $TMP/secretos/$s-cuenta-servicio-test.env"; exit 9; }
done
# servicios.yml las declara con valor literal vacio: se inyectan con un override TEMPORAL (fuera del repo, modo 600).
OVR="$TMP/secretos/override.yml"; umask 077; echo "services:" >"$OVR"
for s in grupos entregas inversiones garantia kyc organizador nucleo-financiero erp cumplimiento publicidad transparencia; do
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
# E11: la entrega automatica reintenta cada 30 segundos en el ensayo (5 minutos en el repo).
sed -i '/^  entregas:$/{n;a\      APORTAYA_ENTREGA_AUTOMATICA_ESPERA_ENTRE_INTENTOS: "PT30S"
}' "$OVR"
# E11: el cierre del ciclo (cada hora en el repo) corre cada minuto en el ensayo.
sed -i '/^  grupos:$/{n;a\      APORTAYA_GRUPOS_TRABAJOS_CIERRE_DE_CICLO_CRON: "30 * * * * *"
}' "$OVR"
# E11: el aviso del reparto y el reintento de lo pendiente (cada diez minutos en el repo) corren cada minuto en el ensayo.
sed -i '/^  grupos:$/{n;a\      APORTAYA_GRUPOS_TRABAJOS_REPARTO_DEL_CIERRE_CRON: "15 * * * * *"
}' "$OVR"
# E11: el reparto lee del libro cuanto salio en cada entrega. TEST ya lo tiene encendido (despliegue/coolify); el compose local no.
sed -i '/^  nucleo-financiero:$/{n;a\      CONSUMO_DE_ASIENTOS_HABILITADO: "true"
}' "$OVR"
sed -i '/^  nucleo-financiero:$/{n;a\      APORTAYA_REPARTO_DEL_CIERRE_CRON: "50 * * * * *"
}' "$OVR"
umask 022
# En olas: diecisiete JVM arrancando a la vez saturan la maquina y los healthchecks fallan por lentitud, no por el producto.
# `OLA=17` recupera el arranque de una sola vez.
OLA="${OLA:-4}"
log "arrancando ${#SERVICIOS[@]} servicios en olas de $OLA + gateway (Kong)"
: >"$TMP/up.log"
for (( desde = 0; desde < ${#SERVICIOS[@]}; desde += OLA )); do
  ola=("${SERVICIOS[@]:desde:OLA}")
  docker compose -f "$BASE" -f "$SERV" -f "$OVR" --profile todo --profile base up -d --no-build --no-deps "${ola[@]}" >>"$TMP/up.log" 2>&1 || { tail -20 "$TMP/up.log"; exit 9; }
  for s in "${ola[@]}"; do esperar_sano "$s" || { log "ERROR: $s no quedo sano"; docker logs --tail 40 "aportaya-$s"; exit 10; }; done
  log "ola sana: ${ola[*]}"
done
docker compose -f "$BASE" -f "$SERV" -f "$OVR" --profile todo --profile base up -d --no-build --no-deps gateway >>"$TMP/up.log" 2>&1 || { tail -20 "$TMP/up.log"; exit 9; }
TOTAL=$(( ${#SERVICIOS[@]} + 1 ))   # los servicios + el gateway
for i in $(seq 1 90); do
  sanos=0; malos=""
  for s in "${SERVICIOS[@]}" gateway; do
    st=$(docker inspect -f '{{.State.Health.Status}}' "aportaya-$s" 2>/dev/null || echo ausente)
    [ "$st" = healthy ] && sanos=$((sanos+1)) || malos="$malos $s:$st"
  done
  [ $sanos = $TOTAL ] && break
  sleep 10
done
log "servicios healthy: $sanos/$TOTAL${malos:+ · pendientes:$malos}"
docker ps --format '{{.Names}}\t{{.Status}}' | sort
[ $sanos = $TOTAL ] || exit 10
# El JWKS lo publica identidad; el gateway (Kong, ADR-060) NO lo expone en la entrada publica (cada servicio lo lee de
# identidad por JWKS_URI). Se comprueba en su dueno, con el mismo shim /dev/tcp (la imagen no trae curl).
code=$(docker exec aportaya-identidad bash -c 'exec 3<>/dev/tcp/127.0.0.1/8080; printf "GET /.well-known/jwks.json HTTP/1.0\r\n\r\n" >&3; read -r _ c _ <&3; echo $c' 2>/dev/null)
log "identidad /.well-known/jwks.json -> $code"
[ "$code" = 200 ] || { log "ERROR: identidad no responde 200 al JWKS"; exit 11; }
