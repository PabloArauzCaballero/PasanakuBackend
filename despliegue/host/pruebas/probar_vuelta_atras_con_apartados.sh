#!/usr/bin/env bash
# Ensaya volver al codigo ANTERIOR a «apartar un aviso» cuando hay avisos apartados, y despues volver a avanzar.
#
#   ./gradlew :servicios:grupos:bootJar
#   JAR=servicios/grupos/build/libs/<el jar> despliegue/host/pruebas/probar_vuelta_atras_con_apartados.sh [commit anterior]
#
# PostgreSQL real, el aplicar-esquema.sh de cada version tal como corre en el servidor, y las acciones PROPONER, CONFIRMAR y VOLVER
# con el servicio de verdad, como dice ALR-54. Levanta un contenedor propio (prueba-vuelta-<pid>) y lo borra al terminar.
set -euo pipefail
cd "$(dirname "$0")/../../.."
ANTERIOR=${1:-59570f1f7}
JAR=${JAR:?falta JAR: el jar de grupos de este codigo}
CT=prueba-vuelta-$$ T=$(mktemp -d) CLAVE=clave-de-ensayo
trap 'docker rm -f -v "$CT" >/dev/null 2>&1 || true; rm -rf "$T"' EXIT
FALLAS=0 HECHAS=0
exigir() { # nombre · orden...
  local nombre=$1; shift; HECHAS=$((HECHAS + 1))
  if "$@" >"$T/salida" 2>&1; then echo "  ok     $nombre"; else echo "  FALLA  $nombre"; tail -5 "$T/salida"; FALLAS=$((FALLAS + 1)); fi
}
igual() { [ "$1" = "$2" ] || { echo "esperaba «$2» y hay «$1»"; return 1; }; }
sale() { local codigo=$1 rc=0; shift; "$@" || rc=$?; [ "$rc" = "$codigo" ] || { echo "salio $rc y esperaba $codigo"; return 1; }; }
sql() { docker exec -i "$CT" psql -v ON_ERROR_STOP=1 -qtA -U pasanaku -d pasanaku "$@"; }

mkdir "$T/antes"; git archive "$ANTERIOR" sql despliegue/aplicar-esquema.sh | tar -x -C "$T/antes"
docker run -d --name "$CT" -e POSTGRES_DB=pasanaku -e POSTGRES_USER=pasanaku -e POSTGRES_PASSWORD="$CLAVE" -p 127.0.0.1::5432 \
  -e POSTGRES_INITDB_ARGS="--encoding=UTF8 --locale=C" -v "$PWD/despliegue/compose/init:/docker-entrypoint-initdb.d:ro" postgres:16 >/dev/null
for _ in $(seq 60); do docker logs "$CT" 2>&1 | grep -q 'init process complete' && sql -c 'select 1' >/dev/null 2>&1 && break; sleep 1; done
PUERTO=$(docker port "$CT" 5432 | head -n1 | sed 's/.*://')
esquema() { # raiz del codigo: su propio sql y su propio aplicar-esquema.sh
  docker run --rm --network "container:$CT" -e PGHOST=127.0.0.1 -e PGUSER=pasanaku -e PGPASSWORD="$CLAVE" -e PGDATABASE=pasanaku \
    -v "$1/sql:/sql:ro" -v "$1/despliegue/aplicar-esquema.sh:/aplicar-esquema.sh:ro" \
    --user postgres --entrypoint bash postgres:16 /aplicar-esquema.sh >"$T/esquema" 2>&1
}
apartar() { # accion · persona: el proceso de una vez de ALR-54, con el rol del servicio
  BD_URL="jdbc:postgresql://127.0.0.1:$PUERTO/pasanaku" BD_CLAVE="$CLAVE" KAFKA_URL=127.0.0.1:9 \
  JWKS_URI=http://127.0.0.1:9/jwks SEGURIDAD_PIMIENTA=pimienta-de-ensayo SERVER_PORT=0 SPRING_PROFILES_ACTIVE=test \
  SPRING_KAFKA_LISTENER_AUTO_STARTUP=false APORTAYA_OUTBOX_HABILITADO=false \
  APORTAYA_OUTBOX_APARTADO_ACCION=$1 APORTAYA_OUTBOX_APARTADO_EVENTO=$TRABADO APORTAYA_OUTBOX_APARTADO_PERSONA=$2 \
  APORTAYA_OUTBOX_APARTADO_MOTIVO="ensayo de la vuelta atras" java -jar "$JAR" >"$T/apartar" 2>&1 || { local rc=$?; grep -E "Caused by|apartado" "$T/apartar" | sort -u | tail -5; return $rc; }
}
estado() { sql -c "SELECT string_agg(estado, ' ' ORDER BY ocurrido_en, id) FROM grupos.evento_dominio"; }
admite() { sql -c "SELECT pg_get_constraintdef(oid) LIKE '%APARTADO%' FROM pg_constraint WHERE conname = 'ck_grupos_evtdom_estado'"; }
foto() { sql -c "SELECT md5(string_agg(e::text, '|' ORDER BY id)) FROM grupos.evento_dominio e"; }

por_devolver() { # la consulta de despliegue/TEST.md, tal cual esta escrita ahi
  sed -n '/<!-- avisos-apartados -->/,/^```$/p' despliegue/TEST.md | sed '/^<!--/d; /^```/d' | sql
}

echo "== el codigo nuevo, con un aviso trabado y otro del mismo caso que espera"
exigir "el esquema nuevo entra" esquema "$PWD"
sql -c "ALTER ROLE svc_grupos LOGIN PASSWORD '$CLAVE'"
TRABADO=$(sql -c "SELECT gen_random_uuid()") CASO=$(sql -c "SELECT gen_random_uuid()")
sql -c "INSERT INTO grupos.evento_dominio (id, tipo, agregado, agregado_id, payload, correlation_id, ocurrido_en, estado, intentos, ultimo_error)
  VALUES ('$TRABADO', 'ensayo', 'grupo', '$CASO', '{\"n\":1}', gen_random_uuid(), now() - interval '2 hours', 'FALLIDO', 10, 'no se pudo'),
         (gen_random_uuid(), 'ensayo', 'grupo', '$CASO', '{\"n\":2}', gen_random_uuid(), now() - interval '1 hour', 'PENDIENTE', 0, NULL)"
exigir "una persona lo propone" apartar PROPONER ana
exigir "la misma no puede confirmarlo" sale 3 apartar CONFIRMAR ana
exigir "otra lo confirma" apartar CONFIRMAR beto
exigir "queda apartado" igual "$(estado)" "APARTADO PENDIENTE"
exigir "la consulta de la guia lo lista" igual "$(por_devolver)" "grupos|$TRABADO"

echo "== volver al codigo anterior SIN devolverlo antes"
ANTES=$(foto)
exigir "el esquema anterior frena" sale 3 esquema "$T/antes"
exigir "dice que no cambio nada" grep -q "FRENADO" "$T/esquema"
exigir "y nombra la cola que lo frena" grep -q "NO ENTRA: .*grupos.evento_dominio.ck_grupos_evtdom_estado" "$T/esquema"
exigir "los avisos quedan como estaban" igual "$(foto)" "$ANTES"
exigir "y la base sigue admitiendo apartados" igual "$(admite)" t

echo "== devolverlo y volver"
exigir "VOLVER" apartar VOLVER ana
exigir "la consulta de la guia ya no lista ninguno" igual "$(por_devolver)" ""
exigir "esta otra vez en la espera" igual "$(estado)" "PENDIENTE PENDIENTE"
exigir "con su fecha: sale primero" igual "$(sql -c "SELECT id FROM grupos.evento_dominio ORDER BY ocurrido_en, id LIMIT 1")" "$TRABADO"
ANTES=$(foto)
exigir "el esquema anterior entra" esquema "$T/antes"
exigir "ya no admite apartados, como antes" igual "$(admite)" f
exigir "no se perdio ni cambio ningun aviso" igual "$(foto)" "$ANTES"
exigir "queda escrito quien lo aparto y quien lo devolvio" igual \
  "$(sql -c "SELECT propuesto_por, confirmado_por, vuelto_por FROM grupos.evento_apartado")" "ana|beto|ana"

echo "== y volver a avanzar"
exigir "el esquema nuevo entra de nuevo" esquema "$PWD"
exigir "vuelve a admitir apartados" igual "$(admite)" t
exigir "los avisos siguen iguales" igual "$(foto)" "$ANTES"
echo "pruebas: $HECHAS, fallas: $FALLAS"
[ "$FALLAS" = 0 ]
