#!/usr/bin/env bash
# El ensayo entero con un comando. Uso y requisitos: LEER.md, en esta carpeta.
#   todo.sh <carpeta-fuera-del-repo> [commit-viejo] [commit-nuevo]
#   todo.sh <carpeta> --solo <paso...>          pasos de stack.sh sobre lo ya compilado
set -euo pipefail
S=$(mkdir -p "${1:?falta la carpeta de trabajo}" && cd "$1" && pwd); shift
AQUI=$(cd "$(dirname "$0")" && pwd); RAIZ=$(git -C "$AQUI" rev-parse --show-toplevel)
case "$S/" in "$RAIZ"/*) echo "la carpeta tiene que estar fuera del repositorio"; exit 2 ;; esac
export D3_DIR=$S/d3 D1_PYTHON=$S/venv/bin/python
if [ "${1:-}" = --solo ]; then shift; exec bash "$AQUI/stack.sh" "$S/w-viejo" "$S/w-nuevo" "$S/salida" "$@"; fi
VIEJO=${1:-origin/test}; NUEVO=${2:-origin/dev}
docker image inspect d1-minio:local >/dev/null 2>&1 || printf 'FROM mirror.gcr.io/bitnamilegacy/minio:latest\nUSER root\n' | docker build -q -t d1-minio:local - >/dev/null
[ -x "$D1_PYTHON" ] || { python3 -m venv "$S/venv"; "$D1_PYTHON" -m pip -q install argon2-cffi cryptography; }
[ -d "$D3_DIR/pylib/argon2" ] || "$D1_PYTHON" -m pip -q install --target "$D3_DIR/pylib" argon2-cffi cryptography
BASE=d1-build
docker rm -f $BASE >/dev/null 2>&1 || true
docker run -d --name $BASE -p 127.0.0.1:5450:5432 -e POSTGRES_USER=pasanaku -e POSTGRES_PASSWORD=ensayo -e POSTGRES_DB=pasanaku \
  -e POSTGRES_INITDB_ARGS='--encoding=UTF8 --locale=C' postgres:16 -c fsync=off -c max_connections=200 >/dev/null
until docker exec $BASE psql -h 127.0.0.1 -U pasanaku -tAc 'select 1' >/dev/null 2>&1; do sleep 1; done
for v in "nuevo $NUEVO" "viejo $VIEJO"; do   # una compilacion a la vez
  read -r n c <<< "$v"
  [ -d "$S/w-$n" ] || git -C "$RAIZ" worktree add -q --detach "$S/w-$n" "$c"
  docker exec $BASE createdb -U pasanaku -T template0 "b_$n"; docker cp "$S/w-$n/sql" "$BASE:/sql-$n" >/dev/null
  docker exec -w "/sql-$n" $BASE psql -U pasanaku -d "b_$n" -v ON_ERROR_STOP=1 -q -f aplicar.sql >/dev/null 2>&1
  echo "compilando $n ($(git -C "$S/w-$n" rev-parse --short HEAD))"
  (cd "$S/w-$n" && BD_URL_ADMIN="jdbc:postgresql://127.0.0.1:5450/b_$n" BD_USUARIO_ADMIN=pasanaku BD_CLAVE_ADMIN=ensayo \
    ./gradlew --no-daemon --console=plain $(ls servicios | sed 's/.*/:servicios:&:bootJar/') -x test > "$S/gradle-$n.log" 2>&1) \
    || { echo "FALLA la compilacion: $S/gradle-$n.log"; exit 1; }
  bash "$AQUI/imagenes.sh" "$S/w-$n" "$n" "$S/ctx-$n" | tail -1
done
docker rm -f $BASE >/dev/null
exec bash "$AQUI/stack.sh" "$S/w-viejo" "$S/w-nuevo" "$S/salida" infra viejo pase
