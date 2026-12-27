#!/usr/bin/env bash
# TEST caido y los tres caminos del paso 0. Sobre un servidor recien armado, con «cuentas» corrido y sus variables cargadas.
. /opt/aportaya/sim/entorno; P=$(cat pase/PASE)
ver() { local m=MAL; echo "${4:-}" | bash pase/pase.sh "$3" > sim/c.log 2>&1; grep -qE -- "$2" sim/c.log && m=bien
  printf '%-4s %-52s %s\n' "$m" "$1" "$(grep -E '^(PARAR|SEGUIR|No se|CAMINO|TEST esta)' sim/c.log | tail -3 | paste -sd' ' | cut -c1-200)"; }
q() { docker exec aportaya-postgres psql -U pasanaku -d pasanaku -tAc "$1"; }
filas() { q 'select (select count(*) from identidad.usuario)||$$ personas, $$||(select count(*) from nucleo_financiero.movimiento_contable)||$$ movimientos$$'; }
apagar() { sed -i 's/ si$/ no/' sim/contenedores; }
echo "== el bloque suelto de MIRAR.md, como se pega"
git -C gh.git show guia:docs/trabajo/2026-12-25-d1-pases/MIRAR.md | sed -n '/^```bash$/,/^```$/p' | sed '1d;$d' > sim/mirar-pegado.sh; ls pase/estado | sort > sim/e1; bash sim/mirar-pegado.sh > sim/pegado.log 2>&1
grep -q '^CAMINO 1' sim/pegado.log && ls pase/estado | sort | cmp -s - sim/e1 && echo "bien dice camino 1 y no anota nada" || { echo "MAL  el bloque suelto"; tail -15 sim/pegado.log; }
echo "== camino 1"; ver "con TEST andando: camino 1" '^CAMINO 1' mirar; [ ! -e pase/estado/caido ] && echo "bien no se anota caido" || echo "MAL  anoto caido con TEST andando"
apagar; ver "con TEST caido: camino 1 y lo anota" '^TEST esta caido' mirar
git -C gh.git update-ref refs/heads/test 507606e4ac2a066f67bc5c350eb34acde8a1a951
ver "respaldar con TEST caido" '^SEGUIR' respaldar; [ ! -e respaldos/pase-en-curso.txt ] && echo "bien no toca el respaldo del pase" || echo "MAL  escribio pase-en-curso"
echo "   antes: $(filas)"
bash pase/pase.sh preparar < /dev/null > "${1:-sim}/preparar-caido.txt" 2>&1; echo "   preparar, lo que para:"; grep -E '^PARAR' respaldos/pase/resumen-preparar.txt | sed 's/ · guia.*//' | sed 's/^/     /'
listo() { for e in "$@"; do echo "SEGUIR $P $(/usr/bin/date +%s) x" > pase/estado/$e; done; }
listo preparar canales; echo 15 > sim/hora; ver "cerrar a las 15, TEST caido y test ya movido" '^SEGUIR' cerrar CERRAR; rm sim/hora
ls -l respaldos/antes-del-pase-*.dump | awk '{print "   respaldo:", $5, "bytes"}'
bash sim/fusionar; listo preparar cerrar; ver "desplegar con TEST caido" '^SEGUIR' desplegar; echo "   despues: $(filas); andando: $(grep -c ' si$' sim/contenedores)"
listo desplegar; ver "comprobar repite el ingreso (el doble no da tokens: para)" '^PARAR.*Un token' comprobar
echo "== cuentas con TEST caido"; ver "cuentas con identidad detenida" '^SEGUIR' cuentas; [ "$(grep -c ' si$' sim/contenedores)" != 0 ] || echo "bien identidad queda detenida"
echo "== camino 2"; rm -f pase/estado/* respaldos/pase-en-curso.txt
ver "esquema nuevo ya aplicado: camino 2" '^CAMINO 2' mirar
echo "SEGUIR $P 1 x" > pase/estado/desplegar; cp respaldos/antes-del-pase-*.dump sim/b.dump; echo "/opt/aportaya/sim/b.dump x" > respaldos/pase-en-curso.txt; ver "volver se niega con el esquema ya nuevo" '^PARAR: antes del pase la base ya tenia' volver VOLVER; rm -f respaldos/pase-en-curso.txt pase/estado/*
echo "== camino 3"; rm -f respaldos/levantar-la-base.txt; docker stop aportaya-postgres > /dev/null; ver "base caida: camino 3" '^CAMINO 3' mirar; ver "base caida: preparar no sigue" '^PARAR: no se puede leer la base' preparar; docker start aportaya-postgres > /dev/null
echo FIN
