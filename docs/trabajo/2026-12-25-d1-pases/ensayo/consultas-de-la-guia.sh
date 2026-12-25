#!/usr/bin/env bash
# consultas-de-la-guia.sh <guia.md> <imagen de esquema>...: corre las consultas PREVIAS de la guia en cada version de la base
set -eu; G=$1; shift; N=d1cons-$$; docker network create $N >/dev/null
docker run -d --name $N --network $N -e POSTGRES_USER=pasanaku -e POSTGRES_PASSWORD=sintetica -e POSTGRES_DB=postgres postgres:16 >/dev/null; trap 'docker stop -t 1 $N >/dev/null' EXIT
until docker exec $N psql -h 127.0.0.1 -U pasanaku -d postgres -tAc 'select 1' >/dev/null 2>&1; do sleep 1; done
T=$(mktemp -d); python3 - "$G" "$T" <<'P'
import re,sys
g=open(sys.argv[1]).read(); g=g[:g.index('## Paso 4 ·')]
b=re.findall(r"<<'(Q)'[^\n]*\n(.*?)\n\s*Q\n",g,re.S)
b=[x[1] for x in b]+re.findall(r'sql (?:-tAc|-c) "([^"]*)"',g)
for i,x in enumerate(b): open(f'{sys.argv[2]}/{i:02}.sql','w').write(x.rstrip().rstrip(';')+';\n')
P
i=0; for im in "$@"; do i=$((i+1)); docker exec $N createdb -U pasanaku v$i; docker run --network $N -e PGHOST=$N -e PGUSER=pasanaku -e PGPASSWORD=sintetica -e PGDATABASE=v$i -e ROLES_CLAVE=sintetica "$im" >/tmp/$N.log 2>&1 || { tail -3 /tmp/$N.log; exit 1; }
  for f in "$T"/*.sql; do if o=$(docker exec -i $N psql -U pasanaku -d v$i -X -v ON_ERROR_STOP=1 < "$f" 2>&1); then echo "$im $(basename $f) bien: $(tail -2 <<<"$o" | tr '\n' ' ' | cut -c1-90)"; else echo "$im $(basename $f) MAL: $(grep ERROR <<<"$o" | head -1) [$(head -c 80 $f | tr '\n' ' ')]"; fi; done; done
