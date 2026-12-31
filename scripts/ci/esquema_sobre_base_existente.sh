#!/usr/bin/env bash
# El esquema de este cambio se aplica sobre una base que YA existe, con datos: es lo que pasa en TEST y en produccion.
#
#   PGHOST=... PGUSER=... PGPASSWORD=... bash scripts/ci/esquema_sobre_base_existente.sh <commit>
#   PGHOST=... PGUSER=... PGPASSWORD=... bash scripts/ci/esquema_sobre_base_existente.sh --comparar <base> <otra base>
#
# Es el UNICO comparador de esquemas del repositorio: no hagas una copia. Con --comparar no escribe nada; muestra lo que
# difiere entre dos bases que ya existen y sale 1 si hay algo. Lo que ve, con un caso de cada cosa: test_esquema_comparar.sh.
# No mira datos, comentarios, parametros de la base (ALTER DATABASE ... SET), la version de las extensiones ni los roles.
#
# El resto de CI arma siempre una base nueva, y ahi un CREATE TABLE IF NOT EXISTS nunca tropieza con la tabla vieja.
#   1. arma una base con el SQL de <commit>, sus semillas y sus datos de desarrollo;
#   2. le aplica el de este cambio DOS veces por dos caminos: el guion del despliegue (despliegue/aplicar-esquema.sh) y
#      sql/aplicar.sql directo, que ademas detecta una columna sin declarar en COLUMNAS_AGREGADAS;
#   3. exige que no se pierda ninguna fila, que la segunda vez no cambie la estructura y que quede igual que una base
#      nueva, tambien en la definicion de cada pieza y en sus permisos. Una columna, un
#      indice comun o una tabla de mas no son falla; una restriccion, un disparador, un permiso o una politica, si.
# Usa bases propias (ci_vieja, ci_directa y ci_nueva) y las borra al salir. Pide un usuario que pueda crear bases.
set -euo pipefail
cd "$(dirname "$0")/../.."

base=${1:?falta el commit con el que se arma la base vieja, o --comparar y dos bases}
export PGDATABASE=postgres PGOPTIONS="-c client_min_messages=warning"
tmp=$(mktemp -d)
limpiar() {
  rm -rf "$tmp"
  [ "$base" != --comparar ] || return 0
  for b in ci_vieja ci_vieja_ref ci_nueva ci_directa; do
    psql -d postgres -qc "DROP DATABASE IF EXISTS $b WITH (FORCE)" > /dev/null 2>&1 || true
  done
}
trap limpiar EXIT
fallo() { echo "::error title=Esquema sobre una base existente::$1"; exit 1; }

# El guion del despliegue lee /sql, que es donde la imagen lo copia: se corre tal cual, con esa ruta cambiada por la de aca.
sed "s#/sql/#$PWD/sql/#g" despliegue/aplicar-esquema.sh > "$tmp/aplicar-esquema.sh"

armar() { # base, carpeta sql
  psql -d postgres -v ON_ERROR_STOP=1 -qc "DROP DATABASE IF EXISTS $1 WITH (FORCE)" -c "CREATE DATABASE $1" \
    -c "ALTER DATABASE $1 SET app.entorno = 'dev'"
  psql -d "$1" -v ON_ERROR_STOP=1 -q -f "$2/aplicar.sql" > /dev/null
  psql -d "$1" -v ON_ERROR_STOP=1 -q -f "$2/60_semillas/sembrar.sql" > /dev/null
}

# Cuantas filas hay en cada tabla (las particiones cuentan en su madre).
filas() {
  psql -d "$1" -v ON_ERROR_STOP=1 -qtA -F ' ' << 'SQL' | sort
SELECT format('SELECT %L, count(*) FROM %I.%I;', n.nspname || '.' || c.relname, n.nspname, c.relname)
  FROM pg_class c JOIN pg_namespace n ON n.oid = c.relnamespace
 WHERE c.relkind IN ('r', 'p') AND NOT c.relispartition AND n.nspname !~ '^pg_' AND n.nspname <> 'information_schema'
\gexec
SQL
}

# Cada pieza con su definicion: esquemas, tipos, tablas y su dueño, particiones, columnas, restricciones, indices,
# disparadores, politicas, vistas, secuencias, funciones y permisos (tambien los de PUBLIC y los de por omision). Un
# CREATE TABLE IF NOT EXISTS no refresca un CHECK que crecio: el nombre esta y la lista de valores es la vieja.
# PostgreSQL escribe la lista de un IN con casts y parentesis distintos segun como se creo. Se sacan SOLO esos: el cast a
# texto y el parentesis que envuelve un nombre o la lista. Los demas agrupan condiciones, y moverlos cambia lo que permiten.
piezas() {
  psql -d "$1" -v ON_ERROR_STOP=1 -qtA << 'SQL' | sort -u
SET search_path TO '';
WITH t AS (
  SELECT c.oid, c.relrowsecurity, c.relforcerowsecurity, c.relacl, c.relowner, n.nspname || '.' || c.relname AS tabla
    FROM pg_class c JOIN pg_namespace n ON n.oid = c.relnamespace
   WHERE c.relkind IN ('r', 'p') AND NOT c.relispartition
     AND n.nspname !~ '^pg_' AND n.nspname <> 'information_schema'),
piezas(pieza, definicion) AS (
  SELECT 'columna ' || tabla || '.' || attname,
         format_type(atttypid, atttypmod) || CASE WHEN attnotnull THEN ' NOT NULL' ELSE '' END
         || coalesce(' DEFAULT ' || pg_get_expr(adbin, adrelid), '')
    FROM t JOIN pg_attribute a ON attrelid = t.oid LEFT JOIN pg_attrdef d ON adrelid = t.oid AND adnum = attnum
   WHERE attnum > 0 AND NOT attisdropped
  UNION ALL SELECT 'restriccion ' || tabla || '.' || conname, pg_get_constraintdef(k.oid)
    FROM t JOIN pg_constraint k ON conrelid = t.oid
  UNION ALL SELECT 'indice ' || tabla || '.' || i.relname, pg_get_indexdef(i.oid)
    FROM t JOIN pg_index x ON indrelid = t.oid JOIN pg_class i ON i.oid = indexrelid
  UNION ALL SELECT 'disparador ' || tabla || '.' || tgname, pg_get_triggerdef(g.oid) || ' ' || tgenabled::text
    FROM t JOIN pg_trigger g ON tgrelid = t.oid AND NOT tgisinternal
  UNION ALL SELECT 'politica ' || tabla || '.' || polname, concat_ws(' | ', polcmd::text, polpermissive,
         (SELECT string_agg(r::regrole::text, ',' ORDER BY r::regrole::text) FROM unnest(polroles) r WHERE r <> 0),
         pg_get_expr(polqual, polrelid), pg_get_expr(polwithcheck, polrelid))
    FROM t JOIN pg_policy ON polrelid = t.oid
  UNION ALL SELECT 'seguridad por fila ' || tabla, relrowsecurity || ' ' || relforcerowsecurity FROM t
  UNION ALL SELECT 'dueno ' || tabla, relowner::regrole::text FROM t
  UNION ALL SELECT 'identidad de replica ' || c.oid::regclass, c.relreplident::text || ' '
         || coalesce((SELECT string_agg(x.indexrelid::regclass::text, ',') FROM pg_index x WHERE x.indrelid = c.oid AND x.indisreplident), '')
    FROM pg_class c JOIN pg_namespace n ON n.oid = c.relnamespace
   WHERE c.relkind IN ('r', 'p') AND n.nspname !~ '^pg_' AND n.nspname <> 'information_schema'
  UNION ALL SELECT 'extension ' || extname, extnamespace::regnamespace::text FROM pg_extension
  UNION ALL SELECT 'particion ' || h.oid::regclass, 'de ' || i.inhparent::regclass || ' ' || pg_get_expr(h.relpartbound, h.oid)
         || ' ' || h.relrowsecurity || ' ' || h.relforcerowsecurity || ' ' || coalesce(h.relacl::text, 'sin permisos propios')
    FROM pg_class h JOIN pg_namespace n ON n.oid = h.relnamespace JOIN pg_inherits i ON i.inhrelid = h.oid
   WHERE h.relispartition AND h.relkind IN ('r', 'p') AND n.nspname !~ '^pg_'
  UNION ALL SELECT 'esquema ' || nspname, nspowner::regrole::text
    FROM pg_namespace WHERE nspname !~ '^pg_' AND nspname <> 'information_schema'
  UNION ALL SELECT 'tipo ' || y.oid::regtype, CASE y.typtype
         WHEN 'e' THEN (SELECT string_agg(enumlabel, ',' ORDER BY enumsortorder) FROM pg_enum WHERE enumtypid = y.oid)
         ELSE format_type(y.typbasetype, y.typtypmod) || ' ' || y.typnotnull
              || coalesce((SELECT string_agg(pg_get_constraintdef(k.oid), ' ' ORDER BY conname) FROM pg_constraint k WHERE contypid = y.oid), '') END
    FROM pg_type y JOIN pg_namespace n ON n.oid = y.typnamespace
   WHERE y.typtype IN ('e', 'd') AND n.nspname !~ '^pg_' AND n.nspname <> 'information_schema'
     AND NOT EXISTS (SELECT 1 FROM pg_depend d WHERE d.objid = y.oid AND d.deptype = 'e')
  UNION ALL SELECT 'omision ' || coalesce(n.nspname, 'todos') || ' ' || a.defaclobjtype::text || ' de ' || a.defaclrole::regrole, a.defaclacl::text
    FROM pg_default_acl a LEFT JOIN pg_namespace n ON n.oid = a.defaclnamespace
  UNION ALL SELECT 'permiso ' || tabla || ' de ' || CASE x.grantee WHEN 0 THEN 'PUBLIC' ELSE x.grantee::regrole::text END,
         string_agg(x.privilege_type || CASE WHEN x.is_grantable THEN ' y puede darlo' ELSE '' END, ',' ORDER BY x.privilege_type)
    FROM t, aclexplode(t.relacl) x WHERE x.grantee <> t.relowner GROUP BY tabla, x.grantee
  UNION ALL SELECT 'permiso ' || tabla || '.' || attname || ' de ' || CASE x.grantee WHEN 0 THEN 'PUBLIC' ELSE x.grantee::regrole::text END,
         string_agg(x.privilege_type || CASE WHEN x.is_grantable THEN ' y puede darlo' ELSE '' END, ',' ORDER BY x.privilege_type)
    FROM t JOIN pg_attribute ON attrelid = t.oid, aclexplode(attacl) x GROUP BY tabla, attname, x.grantee
  UNION ALL SELECT 'permiso esquema ' || nspname || ' de ' || CASE x.grantee WHEN 0 THEN 'PUBLIC' ELSE x.grantee::regrole::text END,
         string_agg(x.privilege_type || CASE WHEN x.is_grantable THEN ' y puede darlo' ELSE '' END, ',' ORDER BY x.privilege_type)
    FROM pg_namespace, aclexplode(nspacl) x WHERE nspname !~ '^pg_' AND nspname <> 'information_schema' GROUP BY nspname, x.grantee
  UNION ALL SELECT 'vista ' || c.oid::regclass, pg_get_viewdef(c.oid) || ' ' || coalesce(c.reloptions::text, '') || ' ' || coalesce(c.relacl::text, '')
    FROM pg_class c JOIN pg_namespace n ON n.oid = c.relnamespace
   WHERE c.relkind IN ('v', 'm') AND n.nspname !~ '^pg_' AND n.nspname <> 'information_schema'
  UNION ALL SELECT 'secuencia ' || c.oid::regclass, coalesce((SELECT string_agg(x.grantee::regrole || ':' || x.privilege_type,
         ',' ORDER BY x.grantee::regrole::text, x.privilege_type) FROM aclexplode(c.relacl) x), 'sin permisos')
    FROM pg_class c JOIN pg_namespace n ON n.oid = c.relnamespace
   WHERE c.relkind = 'S' AND n.nspname !~ '^pg_' AND n.nspname <> 'information_schema'
  UNION ALL SELECT 'funcion ' || p.oid::regprocedure, md5(pg_get_functiondef(p.oid)) || ' '
         || (SELECT string_agg(x.grantee::regrole::text, ',' ORDER BY x.grantee::regrole::text)
               FROM aclexplode(coalesce(p.proacl, acldefault('f', p.proowner))) x)
    FROM pg_proc p JOIN pg_namespace n ON n.oid = p.pronamespace
   WHERE n.nspname !~ '^pg_' AND n.nspname <> 'information_schema' AND p.prokind IN ('f', 'p')
     AND NOT EXISTS (SELECT 1 FROM pg_depend d WHERE d.objid = p.oid AND d.deptype = 'e'))
SELECT pieza || ' => ' || regexp_replace(regexp_replace(regexp_replace(regexp_replace(definicion,
         '::(character varying|text)(\[\])?', '', 'g'),
         '(^|[^\w"])\((\w+)\)', '\1\2', 'g'),
         '\(\((ARRAY\[[^]]*\])\)\)', '(\1)', 'g'),
         '\s+', ' ', 'g')
  FROM piezas;
SQL
}

if [ "$base" = --comparar ]; then
  una=${2:?falta la primera base} otra=${3:?falta la segunda base}
  piezas "$una" > "$tmp/una"
  piezas "$otra" > "$tmp/otra"
  [ -s "$tmp/una" ] && [ -s "$tmp/otra" ] || fallo "una de las dos bases no tiene ninguna pieza: no hay que comparar."
  comm -23 "$tmp/una" "$tmp/otra" > "$tmp/solo-una"
  comm -13 "$tmp/una" "$tmp/otra" > "$tmp/solo-otra"
  sed "s/^/  solo en $una: /" "$tmp/solo-una" | cut -c1-300
  sed "s/^/  solo en $otra: /" "$tmp/solo-otra" | cut -c1-300
  echo "$una: $(wc -l < "$tmp/una") piezas, $(wc -l < "$tmp/solo-una") que no estan igual en $otra · $otra: $(wc -l < "$tmp/otra") piezas, $(wc -l < "$tmp/solo-otra") que no estan igual en $una"
  if [ -s "$tmp/solo-una" ] || [ -s "$tmp/solo-otra" ]; then fallo "$una y $otra son distintas."; fi
  echo "OK · $una y $otra son iguales."
  exit 0
fi

echo "· base vieja: el esquema de ${base:0:9} con sus datos de desarrollo"
git archive "$base" sql | tar -x -C "$tmp"
armar ci_vieja "$tmp/sql"
psql -d ci_vieja -v ON_ERROR_STOP=1 -q -f "$tmp/sql/61_dev/sembrar_dev.sql" > /dev/null
# En TEST hay cargos sembrados antes de que existiera `rol.departamento`: quedaron sin el, y sin el la sesion de un operador
# entra sin acceso a los datos de su area (la campana le sale vacia). Aca se arma ese caso y `probar` exige que se complete.
psql -d ci_vieja -v ON_ERROR_STOP=1 -qc "UPDATE identidad.rol SET departamento = NULL WHERE es_sistema"
filas ci_vieja > "$tmp/antes"
echo "  $(awk '{s += $2} END {print s}' "$tmp/antes") filas en $(wc -l < "$tmp/antes") tablas"
psql -d postgres -v ON_ERROR_STOP=1 -qc "DROP DATABASE IF EXISTS ci_directa WITH (FORCE)" -c "CREATE DATABASE ci_directa TEMPLATE ci_vieja"
armar ci_nueva sql
piezas ci_nueva > "$tmp/nueva"

despliegue() { PGDATABASE=ci_vieja PGOPTIONS='' bash "$tmp/aplicar-esquema.sh"; }
# Sin la expansion de columnas del despliegue, una columna nueva tiene que estar declarada en COLUMNAS_AGREGADAS.
directo() { psql -d ci_directa -v ON_ERROR_STOP=1 -q -f sql/aplicar.sql && psql -d ci_directa -v ON_ERROR_STOP=1 -q -f sql/60_semillas/sembrar.sql; }

# Lo que una base nueva ya no tiene y la actualizada si. Una columna, un indice comun o una tabla retirados pueden quedar
# (se contrae despues, regla 97.3); una restriccion, un disparador, un indice unico, un permiso o una politica, no.
sobrantes() {
  awk -F ' => ' '
    NR == FNR { nueva[$1] = 1; if ($1 ~ /^seguridad por fila /) { sub(/^seguridad por fila /, "", $1); tabla[$1] = 1 }; next }
    $1 in nueva || $1 ~ /^(columna|particion) / || ($1 ~ /^indice / && $2 !~ /^CREATE UNIQUE/) { next }
    $1 ~ /^(restriccion|indice|disparador|politica|permiso|seguridad|dueno)/ && $1 !~ /^permiso esquema/ {
      n = split($1, palabra, " "); objeto = palabra[1] == "seguridad" ? palabra[4] : palabra[2]
      split(objeto, parte, "."); if (!((parte[1] "." parte[2]) in tabla)) next
    }
    { print }' "$tmp/nueva" "$1"
}

# Cada cargo del catalogo con lo que decide su acceso: tiene que quedar igual que en una base nueva.
cargos() {
  psql -d "$1" -v ON_ERROR_STOP=1 -qtA -F ' ' -c "SELECT codigo, ambito, coalesce(departamento, 'SIN_DEPARTAMENTO'),
    coalesce(clase_catalogo, '-') FROM identidad.rol WHERE es_sistema ORDER BY codigo COLLATE \"C\""
}

probar() { # nombre del camino, base
  local camino=$1 bd=$2 vez perdidas faltan sobran
  for vez in 1 2; do
    echo "· este cambio encima, con $camino, vez $vez"
    if ! "$camino" > "$tmp/salida" 2>&1; then
      grep -E "ERROR|DETAIL|esquema: la expansion" "$tmp/salida" | head -8 || tail -8 "$tmp/salida"
      fallo "no se puede actualizar una base de ${base:0:9} ($camino, vez $vez). El motivo esta arriba: tiene que servir tambien para una base con la tabla vieja y con filas (regla 97.3)."
    fi
    if grep "AVISO" "$tmp/salida"; then fallo "el guion del despliegue siguio sin expandir las columnas."; fi
    grep -E "columnas expandidas|CHECK actualizadas" "$tmp/salida" | sed 's/^/  /' || true
    piezas "$bd" > "$tmp/piezas$vez"
  done
  filas "$bd" > "$tmp/despues"
  perdidas=$(awk 'NR == FNR {d[$1] = $2; next} d[$1] + 0 < $2 {print "  " $1 ": habia " $2 ", quedan " d[$1] + 0}' \
    "$tmp/despues" "$tmp/antes")
  [ -z "$perdidas" ] || { echo "$perdidas"; fallo "actualizar la base perdio filas ($camino)."; }
  if ! diff "$tmp/piezas1" "$tmp/piezas2" > "$tmp/dif"; then
    head -10 "$tmp/dif" | cut -c1-300
    fallo "la segunda aplicacion cambio la estructura: no es repetible ($camino)."
  fi
  faltan=$(comm -23 "$tmp/nueva" "$tmp/piezas2")
  if [ -n "$faltan" ]; then
    while IFS= read -r linea; do
      echo "  base nueva:       ${linea:0:300}"
      quedo=$(grep -F -m1 -- "${linea%% => *} => " "$tmp/piezas2" || echo "(no esta)")
      echo "  base actualizada: ${quedo:0:300}"
    done < <(head -15 <<< "$faltan")
    fallo "una base actualizada queda distinta de una nueva en $(wc -l <<< "$faltan") pieza(s) ($camino)."
  fi
  cargos ci_nueva > "$tmp/cargos-nueva"
  cargos "$bd" > "$tmp/cargos"
  if ! diff "$tmp/cargos-nueva" "$tmp/cargos" > "$tmp/dif"; then
    head -10 "$tmp/dif"
    fallo "hay cargos que en una base actualizada quedan distintos de una nueva, y con otro acceso ($camino)."
  fi
  sobran=$(sobrantes "$tmp/piezas2")
  if [ -n "$sobran" ]; then
    head -15 <<< "$sobran" | cut -c1-300 | sed 's/^/  sobra: /'
    fallo "una base actualizada conserva $(wc -l <<< "$sobran") pieza(s) que una nueva no tiene, y las dos se comportarian distinto. Hay que retirarlas tambien de la base vieja (DROP ... IF EXISTS) ($camino)."
  fi
}
probar despliegue ci_vieja
probar directo ci_directa
echo "OK · una base de ${base:0:9} se actualiza dos veces por los dos caminos, sin perder filas, y queda igual que una nueva."
