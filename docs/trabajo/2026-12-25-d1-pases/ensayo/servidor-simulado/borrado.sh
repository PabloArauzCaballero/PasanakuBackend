#!/usr/bin/env bash
# Los contenedores de los servicios BORRADOS (no solo detenidos), de punta a punta; y «restaurar» en el camino 2.
# identidad entrega tokens por un doble en 127.0.0.1:8080: prueba el recorrido, no el ingreso de verdad.
. /opt/aportaya/sim/entorno; P=$(cat pase/PASE)
ver() { local m=MAL; echo "${4:-}" | bash pase/pase.sh $3 > sim/c.log 2>&1; grep -qE -- "$2" sim/c.log && m=bien
  printf '%-4s %-52s %s\n' "$m" "$1" "$(grep -E '^(PARAR|SEGUIR|AVISAR|No se|CAMINO|TEST esta|identidad)' sim/c.log | tail -3 | paste -sd' ' | cut -c1-220)"; [ $m = bien ] || tail -15 sim/c.log | sed 's/^/       /'; }
q() { docker exec aportaya-postgres psql -U pasanaku -d "${2:-pasanaku}" -tAc "$1"; }
filas() { q 'select (select count(*) from identidad.usuario)||$$ personas, $$||(select count(*) from nucleo_financiero.movimiento_contable)||$$ movimientos$$'; }
listo() { for e in "$@"; do echo "SEGUIR $P $(/usr/bin/date +%s) x" > pase/estado/$e; done; }
sed -i -E "s/^(MFA_LLAVES)=.*/\1=1:$(printf 'k%.0s' $(seq 40))/; s/^MFA_LLAVE_VIGENTE=.*/MFA_LLAVE_VIGENTE=1/; s/^SEGURIDAD_PIMIENTA=.*/SEGURIDAD_PIMIENTA=$(printf 'p%.0s' $(seq 40))/" sim/coolify.env
for x in GRUPOS ENTREGAS INVERSIONES GARANTIA KYC NUCLEO_FINANCIERO ERP CUMPLIMIENTO PUBLICIDAD TRANSPARENCIA APORTES NOTIFICACIONES ALARMAS; do sed -i "s/^${x}_SERVICIO_\(.*\)=(cargada)/${x}_SERVICIO_\1=x/" sim/coolify.env; done
sed -i "s/_SERVICIO_TOTP_SEMILLA=x$/_SERVICIO_TOTP_SEMILLA=JBSWY3DPEHPK3PXP/" sim/coolify.env
cat > sim/identidad.py <<'P'
import http.server, json
class H(http.server.BaseHTTPRequestHandler):
    def do_POST(s):
        s.rfile.read(int(s.headers.get('Content-Length', 0)))
        ok = any(l.startswith('identidad-') and l.split()[1] == 'si' for l in open('/opt/aportaya/sim/contenedores'))
        s.send_response(200 if ok else 503); s.end_headers(); s.wfile.write(json.dumps({'tokenAcceso': 't'} if ok else {}).encode())
    def log_message(*a): pass
http.server.HTTPServer(('127.0.0.1', 8080), H).serve_forever()
P
python3 sim/identidad.py & SRV=$!; trap 'kill $SRV' EXIT
# borrados: ni servicios ni entrada
: > sim/contenedores; rm -f pase/estado/*; docker rm -f prestada-identidad > /dev/null 2>&1
ver "mirar: camino 1 y caido" '^TEST esta caido' mirar
echo "   antes: $(filas)"
ver "respaldar" '^SEGUIR' respaldar
for sig in INT TERM; do
  cp pase/cuentas.sh sim/cu; { echo '#!/usr/bin/env bash'; echo 'echo "a medias"; /usr/bin/sleep 30'; } > pase/cuentas.sh; cp pase/huella sim/hu; (cd pase && cut -c67- huella | xargs sha256sum > .h && mv .h huella)
  python3 -c 'import os,signal; signal.signal(signal.SIGINT, signal.SIG_DFL); os.setsid(); os.execvp("bash", ["bash","pase/pase.sh","cuentas"])' > sim/corte.log 2>&1 < /dev/null & p=$!
  for _ in $(seq 120); do [ -n "$(command docker ps -q --filter name=prestada)" ] && break; sleep 0.5; done; n=$(command docker ps -q --filter name=prestada | wc -l); sleep 2
  kill -$sig -- -$p; wait $p; sleep 2
  [ $n = 1 ] && [ -z "$(command docker ps -aq --filter name=prestada)" ] && ! ls /dev/shm/identidad.* > /dev/null 2>&1 && echo "bien cortado con $sig: no queda el prestado ni el archivo" || { echo "MAL  cortado con $sig (habia $n)"; command docker ps -a --filter name=prestada; ls /dev/shm; tail -5 sim/corte.log; }
  cp sim/cu pase/cuentas.sh; cp sim/hu pase/huella
done
ver "cuentas sin contenedor de identidad" '^SEGUIR' cuentas; grep -q 'se presta uno' respaldos/pase/cuentas-*.txt && echo "bien uso el prestado" || echo "MAL  no uso el prestado"
[ -z "$(command docker ps -aq --filter name=prestada)" ] && echo "bien el prestado no queda" || echo "MAL  quedo el prestado"
bash pase/pase.sh preparar < /dev/null > "${1:-sim}/preparar-borrado.txt" 2>&1; echo "   preparar, lo que para:"; grep -E '^PARAR' respaldos/pase/resumen-preparar.txt | sed 's/ · guia.*//' | sed 's/^/     /'
listo preparar canales; ver "cerrar sin contenedores" '^SEGUIR' cerrar CERRAR
listo preparar cerrar; ver "desplegar sin contenedores" '^SEGUIR' desplegar; echo "   despues: $(filas); andando: $(grep -c ' si$' sim/contenedores)"
ver "comprobar: el ingreso de las cuentas de servicio" 'SEGUIR: [0-9]+ cuentas con token|^SEGUIR' comprobar; grep -h 'cuentas con token\|sin token\|\[token\]' respaldos/pase/comprobar-*.txt | tail -3
echo "== restaurar (camino 2)"
B=$(ls respaldos/previo-*.dump | tail -1); A=$(ls respaldos/antes-del-pase-*.dump | tail -1)
q "insert into public.marca_de_ensayo values (1)" 2> /dev/null || q "create table public.marca_de_ensayo as select 1 n" > /dev/null
perm() { q "select a from pg_database, unnest(datacl::text[]) a where datname='pasanaku' order by 1" postgres; q "select rolname||':'||has_database_privilege(rolname,'pasanaku','CONNECT') from pg_roles where rolname like 'svc%' order by 1" postgres | md5sum; q "select coalesce(string_agg(array_to_string(setconfig,','),';'),'-') from pg_db_role_setting s join pg_database d on d.oid=s.setdatabase where datname='pasanaku'" postgres; }
antes=$(perm)
ver "respaldo de esquema viejo con codigo nuevo: se niega" '^PARAR: lo desplegado es el codigo nuevo' "restaurar $B" RESTAURAR
ver "sin archivo: los lista" '^PARAR: decir que respaldo' restaurar
( umask 077; docker exec aportaya-postgres pg_dump -U pasanaku -Fc pasanaku > respaldos/previo-nuevo.dump ); q "create table public.cargado_despues as select 1 n" > /dev/null
ver "sin la palabra no cambia nada" '^No se hizo nada' "restaurar respaldos/previo-nuevo.dump" no
ver "restaurar un respaldo del esquema nuevo" '^SEGUIR' "restaurar respaldos/previo-nuevo.dump" RESTAURAR
[ "$(q "select to_regclass('public.cargado_despues') is null")" = t ] && echo "bien lo cargado despues ya no esta en la base" || echo "MAL  sigue lo posterior"
v=$(q "select datname from pg_database where datname like 'pasanaku_reemplazada_%'" postgres | head -1); [ "$(q "select to_regclass('public.cargado_despues') is not null" "$v")" = t ] && echo "bien y queda guardado en la base apartada" || echo "MAL  no quedo guardado"
[ "$(perm)" = "$antes" ] && echo "bien permisos y ajustes de la base iguales" || { echo "MAL  cambiaron los permisos"; echo "$antes"; perm; }
ver "despues de restaurar, mirar" '^CAMINO 2' mirar
ver "y se puede seguir: preparar no frena por restaurar" '^SEGUIR' respaldar
echo "== reabrir en camino 2 no dice que abrio"; echo x > pase/estado/esquema-ya-nuevo; ver "reabrir camino 2" '^AVISAR: se arranco' reabrir
echo FIN
