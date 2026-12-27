#!/usr/bin/env bash
# Las fallas que pidio la revision independiente, puestas de a una. Usa el servidor simulado, recien armado o despues de «volver».
Y=$(cd "$(dirname "$0")" && pwd); . /opt/aportaya/sim/entorno; P=$(cat pase/PASE)
huella() { (cd pase && cut -c67- huella | xargs sha256sum > .h && mv .h huella); }
solo() { cp pase/bloques/indice.tsv sim/indice; grep -P "$1" sim/indice > pase/bloques/indice.tsv; huella; } # deja solo esos comandos
todos() { cp sim/indice pase/bloques/indice.tsv; huella; }
puesto() { rm -f pase/estado/*; for e in "$@"; do echo "SEGUIR $P $(/usr/bin/date +%s) x" > pase/estado/$e; done; }
et() { echo "${3:-}" | bash pase/pase.sh "$2" > sim/f.log 2>&1; local e m=MAL r; case $1 in "Gmail contesta bien" | sano | "canales, con eso" | cerrar | reabrir | abandonar | *"palabra completa") e=SEGUIR ;; *"escribe VOLVER") e="No se" ;; *) e=PARAR ;; esac
  r=$(grep -E '^(PARAR|SEGUIR|No se)' sim/f.log | head -1 | cut -c1-170); [[ $r != "$e"* ]] || m=bien; printf '%-4s %-46s %s\n' "$m" "$1" "$r"; }
datos() { docker exec aportaya-postgres psql -U pasanaku -d pasanaku -tAc 'select (select count(*) from identidad.usuario)||$$ personas y $$||(select count(*) from nucleo_financiero.transaccion_billetera)||$$ movimientos$$'; }
if [ "${1:-}" != volver ]; then # con «volver» empieza desde ahi
echo "== correo"; cat > sim/gmail.py <<'G'
import http.server, sys
class H(http.server.BaseHTTPRequestHandler):
    def do_POST(s):
        s.rfile.read(int(s.headers['Content-Length'])); s.send_response(int(sys.argv[2])); s.end_headers(); s.wfile.write(b'{"access_token":"x"}')
    def log_message(*a): pass
http.server.HTTPServer(('127.0.0.1', int(sys.argv[1])), H).serve_forever()
G
python3 sim/gmail.py 8931 200 & a=$!; python3 sim/gmail.py 8932 400 & b=$!; /usr/bin/sleep 1
puesto; export SOLO_PARA_ENSAYO_URL=http://127.0.0.1:8931 no_proxy=127.0.0.1; et "Gmail contesta bien" correo prueba@example.com
SOLO_PARA_ENSAYO_URL=http://127.0.0.1:8932 et "Gmail rechaza la credencial" correo prueba@example.com; et "sin destino" correo ""
touch sim/coolify-caido; et "Coolify caido" correo prueba@example.com; rm sim/coolify-caido; kill $a $b; unset SOLO_PARA_ENSAYO_URL
cp sim/coolify.env sim/c; for v in NOTIFICATION_EMAIL_PROVIDER GMAIL_REFRESH_TOKEN; do sed -i /^$v=/d sim/coolify.env; solo 'Anotar con qué valores|Que esté cargado'; et "falta $v en Coolify" preparar; todos; cp sim/c sim/coolify.env; done
echo "== cuentas"; solo '\tcuentas\t'; cp pase/cuentas.sh sim/cu; sed -i 's/^  echo "\[cuentas\] creadas:.*/  exit 0/' pase/cuentas.sh; huella; et "el guion de cuentas no llega al final" cuentas; cp sim/cu pase/cuentas.sh; huella; et "sano" cuentas; todos
echo "== lecturas que fallan"; solo 'Tamaño|tamaños|Tipo de cambio|Control de listas|Transferencias viejas'; cut -f4 pase/bloques/indice.tsv | sed 's/^/   /' | cut -c1-90; et "sano" preparar
docker exec aportaya-postgres psql -U pasanaku -d postgres -qc "alter role pasanaku set statement_timeout='1ms'"; et "la base corta las consultas" preparar; grep -c '^PARAR' respaldos/pase/resumen-preparar.txt; docker exec aportaya-postgres psql -U pasanaku -d postgres -qc "set statement_timeout=0" -c "alter role pasanaku reset statement_timeout"
docker exec aportaya-postgres psql -U pasanaku -d pasanaku -qc 'alter table nucleo_financiero.transferencia_p2p rename to escondida'; et "falta una tabla" preparar; docker exec aportaya-postgres psql -U pasanaku -d pasanaku -qc 'alter table nucleo_financiero.escondida rename to transferencia_p2p'; todos
solo 'Anotar con qué valores|Que esté cargado|Probar la lectura|Interruptores bien'; touch sim/coolify-caido; et "Coolify caido al preparar" preparar; grep -c '^PARAR' respaldos/pase/resumen-preparar.txt; rm sim/coolify-caido; todos
mv pase/textos/guia/consultas/impuestos-vigentes.sql sim/; et "falta un archivo instalado" preparar; mv sim/impuestos-vigentes.sql pase/textos/guia/consultas/
echo "== canales"; n() { echo "   canales en Kafka: $(sort -u sim/topicos | wc -l)"; }; n
puesto; echo "PARAR $P 1 x" > pase/estado/preparar; et "preparar dijo PARAR" canales; n; echo 1073741824 > sim/kafka-memoria; puesto preparar; et "Kafka con poca memoria" canales; n; rm sim/kafka-memoria
solo 'Corrida completa|Kafka|kafka'; puesto; et "a preparar solo le falta el CI" preparar; todos; cat pase/estado/preparar | cut -d' ' -f1; et "canales, con eso" canales; n; et "cerrar, con eso" cerrar CERRAR; puesto preparar; et "cerrar sin canales" cerrar CERRAR
fi
echo "== volver"; puesto preparar canales; et "cerrar" cerrar CERRAR; D=$(cut -d' ' -f1 respaldos/pase-en-curso.txt); cp "$D" sim/bueno; datos; et "volver, sin haber cambiado la base" volver VOLVER; bash sim/fusionar; bash pase/pase.sh desplegar < /dev/null | grep -E "^(SEGUIR|PARAR)"; datos
docker exec aportaya-postgres psql -U pasanaku -d pasanaku -qc "insert into identidad.usuario select (jsonb_populate_record(u, jsonb_build_object('id', gen_random_uuid(), 'codigo_publico','SIMU'||(random()*1e6)::int,'telefono_e164','+5917'||(1000000+random()*8e6)::int,'correo',null))).* from identidad.usuario u limit 1" 2>&1 | head -2; echo "con una persona mas, cargada despues del respaldo: $(datos)"
truncate -s $(($(stat -c %s "$D") * 6 / 10)) "$D"; et "respaldo cortado" volver "BORRAR LO NUEVO"; datos; cp sim/bueno "$D"; truncate -s -2000 "$D"; et "respaldo cortado casi al final" volver "BORRAR LO NUEVO"; datos; rm "$D"; et "respaldo ausente" volver "BORRAR LO NUEVO"; datos; cp sim/bueno "$D"
printf '#!/bin/bash\ncase "$*" in *"df -Pk"*) echo x; echo "/dev/x 100 90 1000 90%% /"; exit;; esac\nexec "%s/fake/docker" "$@"\n' "$PWD" > sim/docker; mkdir -p sim/poco; mv sim/docker sim/poco/docker; chmod +x sim/poco/docker; PATH=$PWD/sim/poco:$PATH et "sin lugar en el disco" volver "BORRAR LO NUEVO"; datos; ls vigia
echo "SEGUIR $P 1 x" > pase/estado/desplegar; et "ya se abrio, y escribe VOLVER" volver VOLVER; sed 's/Escribir.*//' sim/f.log | head -6; datos
docker exec -d -e PGAPPNAME=alarmas aportaya-postgres psql -U pasanaku -d pasanaku -c 'select pg_sleep(3600)' # alarmas entra directo a la base: sin detenerla no se puede cambiar el nombre
echo "   conexiones de alarmas: $(docker exec aportaya-postgres psql -U pasanaku -d postgres -tAc "select count(*) from pg_stat_activity where application_name='alarmas'")"
(/usr/bin/sleep 15; bash sim/deshacer) & et "ya se abrio, con la palabra completa" volver "BORRAR LO NUEVO"; wait; datos; echo "   andando: $(grep -c " si$" sim/contenedores)"; et "volver otra vez" volver VOLVER
bash sim/fusionar; echo "== reabrir"; puesto preparar canales; et "cerrar" cerrar CERRAR; et "abandonar con TEST cerrado" abandonar; et "reabrir" reabrir; et "volver despues de reabrir" volver VOLVER
bash sim/fusionar; et "abandonar con la fusion sin deshacer" abandonar; bash sim/deshacer; et "abandonar" abandonar; ls pase/estado | wc -l
