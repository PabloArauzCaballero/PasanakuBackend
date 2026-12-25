#!/usr/bin/env bash
# Compara la base ACTUALIZADA (esquema viejo + job de esquema nuevo, con datos) contra una base NUEVA (solo el esquema
# actual). Sale 1 si hay alguna diferencia y la muestra. La comparacion la hace el unico comparador del repositorio,
# scripts/ci/esquema_sobre_base_existente.sh --comparar; aca solo se arma la base nueva. Es la verificacion de deriva de
# la regla 97.2 aplicada a la actualizacion. Requiere el contenedor postgres del ensayo arriba y la imagen aportaya/esquema.
set -euo pipefail
source "$(dirname "${BASH_SOURCE[0]}")/lib.sh"
PG="$PROYECTO_INFRA-postgres-1"
PGPW="$(grep ^BD_CLAVE_ADMIN= "$ENVF" | cut -d= -f2)"
# El comparador llama a `psql`: en el ensayo es el del contenedor, asi no hace falta tenerlo instalado.
PUENTE="$(mktemp -d)"
trap 'psql -d postgres -qc "DROP DATABASE IF EXISTS pasanaku_fresco" > /dev/null 2>&1 || true; rm -rf "$PUENTE"' EXIT
cat > "$PUENTE/psql" << 'PSQL'
#!/usr/bin/env bash
exec docker exec -i -e PGPASSWORD -e PGOPTIONS "$PUENTE_PG" psql -U pasanaku "$@"
PSQL
chmod +x "$PUENTE/psql"
export PATH="$PUENTE:$PATH" PUENTE_PG="$PG" PGPASSWORD="$PGPW" PGOPTIONS=""

psql -d postgres -v ON_ERROR_STOP=1 -q -c "DROP DATABASE IF EXISTS pasanaku_fresco" -c "CREATE DATABASE pasanaku_fresco"
docker run --rm --network aportaya-d3-interna -e PGHOST=postgres -e PGUSER=pasanaku -e PGPASSWORD -e PGDATABASE=pasanaku_fresco \
  aportaya/esquema:test 2>&1 | tail -2
bash "$RAIZ/scripts/ci/esquema_sobre_base_existente.sh" --comparar pasanaku pasanaku_fresco
