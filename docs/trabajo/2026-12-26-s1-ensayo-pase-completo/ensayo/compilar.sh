set -euo pipefail
: "${S:?falta S, la carpeta de trabajo fuera del repo}"; P=$S/pase; A=$S/d1/docs/trabajo/2026-12-25-d1-pases/ensayo; B=d1-build
docker image inspect d1-minio:local >/dev/null 2>&1 || printf 'FROM mirror.gcr.io/bitnamilegacy/minio:latest\nUSER root\n' | docker build -q -t d1-minio:local - >/dev/null
mkdir -p $P/d3; [ -d $P/d3/pylib/argon2 ] || $P/venv/bin/python -m pip -q install --target $P/d3/pylib argon2-cffi cryptography
docker rm -f $B >/dev/null 2>&1 || true
docker run -d --name $B -p 127.0.0.1:5450:5432 -e POSTGRES_USER=pasanaku -e POSTGRES_PASSWORD=ensayo -e POSTGRES_DB=pasanaku -e POSTGRES_INITDB_ARGS='--encoding=UTF8 --locale=C' postgres:16 -c fsync=off -c max_connections=200 >/dev/null
until docker exec $B psql -h 127.0.0.1 -U pasanaku -tAc 'select 1' >/dev/null 2>&1; do sleep 1; done
for v in "$@"; do n=${v%%:*}; c=${v#*:}
  [ -d $P/w-$n ] || git -C $S/d1 worktree add -q --detach $P/w-$n $c
  docker exec $B createdb -U pasanaku -T template0 b_$n; docker cp $P/w-$n/sql $B:/sql-$n >/dev/null
  docker exec -w /sql-$n $B psql -U pasanaku -d b_$n -v ON_ERROR_STOP=1 -q -f aplicar.sql >/dev/null 2>&1
  (cd $P/w-$n && BD_URL_ADMIN=jdbc:postgresql://127.0.0.1:5450/b_$n BD_USUARIO_ADMIN=pasanaku BD_CLAVE_ADMIN=ensayo ./gradlew --no-daemon --console=plain $(ls servicios | sed 's/.*/:servicios:&:bootJar/') -x test > $P/gradle-$n.log 2>&1)
  echo "compilado $n $(git -C $P/w-$n rev-parse --short HEAD) $(date -u +%T)"
  bash $A/imagenes.sh $P/w-$n $n $P/ctx-$n | tail -1; rm -rf $P/w-$n/servicios/*/build $P/w-$n/plataforma/*/build
done
docker rm -f $B >/dev/null; df -h / | tail -1
