#!/bin/bash
# compila.sh COMMIT... : une origin/dev + commits y compila TODO (testClasses) en local. Usar ANTES de cada union o fusion.
S=${F1:?carpeta de trabajo}; cd $REPO; git fetch -q origin dev:refs/remotes/origin/dev; c=$(git rev-parse origin/dev)
for x in "$@"; do git cat-file -e $x 2>/dev/null || git fetch -q origin $x; T=$(git merge-tree --write-tree $c $x) || { echo "CHOCA $x"; exit 1; }; c=$(git -c user.name=x -c user.email=x@x commit-tree $(echo "$T"|head -1) -p $c -p $x -m x); done
W=$S/comp_$$; mkdir $W; trap "rm -rf $W" EXIT; git archive $c | tar x -C $W; cd $W; export PGHOST=/var/tmp/f1pg PGPORT=55432 PGUSER=postgres; b=comp_$$
psql -q -d postgres -c "CREATE DATABASE $b"; (cd sql && psql -q -v ON_ERROR_STOP=1 -d $b -f aplicar.sql >/dev/null 2>&1) || echo SQL MAL
BD_URL_ADMIN=jdbc:postgresql://127.0.0.1:55432/$b BD_USUARIO_ADMIN=postgres BD_CLAVE_ADMIN=efimera ./gradlew --no-daemon --continue testClasses :plataforma:comun-pruebas:contractTest > $S/comp.log 2>&1; echo "salida=$? arbol $(git -C $REPO rev-parse $c^{tree})"
grep -aE "error:|FAILED|BUILD" $S/comp.log | sort -u | head -20; psql -q -d postgres -c "DROP DATABASE $b"
