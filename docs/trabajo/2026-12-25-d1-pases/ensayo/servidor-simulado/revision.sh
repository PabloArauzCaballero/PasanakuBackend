#!/usr/bin/env bash
# Lo que encontro la revision independiente del 27/12. Sobre un servidor recien armado, con «cuentas» y «preparar» corridos.
. /opt/aportaya/sim/entorno; P=$(cat pase/PASE)
listo() { for e in "$@"; do echo "SEGUIR $P $(/usr/bin/date +%s) x" > pase/estado/$e; done; }
huella() { (cd pase && cut -c67- huella | xargs sha256sum > .h && mv .h huella); }
solo() { cp pase/bloques/indice.tsv sim/indice; grep -P "$1" sim/indice > pase/bloques/indice.tsv; huella; }
todos() { cp sim/indice pase/bloques/indice.tsv; huella; }
ver() { # nombre · lo que tiene que aparecer · etapa · palabra
  local m=MAL; echo "${4:-}" | bash pase/pase.sh "$3" > sim/v.log 2>&1; grep -qE -- "$2" sim/v.log && m=bien
  printf '%-4s %-58s %s\n' "$m" "$1" "$(grep -E '^(PARAR|SEGUIR|No se)|AVISAR: ' sim/v.log | grep -v 'sin resolver' | sort -r | head -1 | cut -c1-250)"; }
sql() { docker exec aportaya-postgres psql -U pasanaku -d pasanaku -v ON_ERROR_STOP=1 -qtAc "$1"; }
paran() { grep '^PARAR' respaldos/pase/resumen-preparar.txt | sed 's/ · guia.*//' | sort; }
entrada() { echo "     entradas abiertas: $(grep -c '^gateway-.* si$' sim/contenedores)"; }
paran > sim/paran-antes

echo "== La hora"
echo 12 > sim/hora; listo preparar canales; ver "cerrar a las 12" '^PARAR: son las' cerrar CERRAR; entrada
echo 11 > sim/hora; listo preparar canales; ver "cerrar a las 11" '^SEGUIR' cerrar CERRAR; entrada
echo 13 > sim/hora; listo preparar canales; ver "repetir cerrar a las 13, con TEST ya cerrado" '^SEGUIR' cerrar CERRAR; rm sim/hora
echo "== 4 · Kafka caido"
listo preparar canales; touch sim/kafka-caido; ver "cerrar con Kafka caido" '^PARAR.*' cerrar CERRAR; rm sim/kafka-caido
grep -hE '^PARAR' respaldos/pase/resumen-cerrar.txt | cut -c1-200
B=$(grep -l '^colas > respaldos/colas-antes' pase/bloques/[0-9]*.sh); B=$(basename "$B" .sh); solo "^$B\t"; listo preparar canales; touch sim/kafka-caido
ver "el comando que cuenta los apartados, solo, con Kafka caido" '^PARAR' cerrar CERRAR; rm sim/kafka-caido; todos
listo preparar canales; ver "cerrar con Kafka andando" '^SEGUIR' cerrar CERRAR
echo "== 2 · Un cargo cambia entre preparar y desplegar"
bash sim/fusionar; cp respaldos/funciones-incompatibles.txt sim/fi; echo "S9 | cargo inventado" >> respaldos/funciones-incompatibles.txt
ver "desplegar dice la salida" 'PARAR.*cargo.*repetir.*preparar.*desplegar' desplegar
bash pase/pase.sh preparar < /dev/null > sim/preparar2.log 2>&1; paran > sim/paran-despues
cmp -s sim/paran-antes sim/paran-despues && echo "bien preparar corre con TEST cerrado y fusionado, y para solo en lo mismo que antes ($(grep -c . sim/paran-despues))" || { echo "MAL  preparar para en algo mas, o no corrio:"; diff sim/paran-antes sim/paran-despues; tail -2 sim/preparar2.log; }
cmp -s sim/fi respaldos/funciones-incompatibles.txt && echo "bien preparar volvio a tomar la lista de cargos" || echo "MAL  la lista de cargos no se volvio a tomar"
echo 14 > sim/hora; ver "desplegar a las 14, despues de repetir preparar" '^SEGUIR' desplegar; grep -q 'AVISAR: son las' sim/v.log && echo "bien y avisa por la hora" || echo "MAL  no avisa por la hora"; rm sim/hora

echo "== 1 · Reinicios"
c() { grep -o "^$1-[^ ]*" sim/contenedores; }
T() { listo comprobar; ver "$1" "$2" confirmar; }
cp sim/contenedores sim/co; printf 'otroproyecto-web-abc si\naportaya-kafka si\n' >> sim/contenedores
printf 'aportaya-kafka 3\notroproyecto 5\n' > sim/reinicios
A=$(basename "$(grep -l 'respaldos/topes-antes' pase/bloques/[0-9]*.sh | head -1)" .sh); D=$(basename "$(grep -l 'respaldos/reinicios-base' pase/bloques/[0-9]*.sh | head -1)" .sh)
solo "^$A\t"; rm -f pase/estado/base-tocada; ver "preparar avisa los reinicios viejos" 'AVISAR: ya tenia 3 reinicios.*aportaya-kafka' preparar; todos
if [ -n "$D" ]; then solo "^$D\t"; listo cerrar; ver "desplegar toma la cuenta" '^SEGUIR' desplegar; todos; fi
solo '\tjuez=topes'
T "reinicios viejos, todo sano" '^SEGUIR$'
echo "$(c grupos) 1" >> sim/reinicios; T "grupos se reinicia ahora" 'PARAR: grupos-.* se reinicio 1 veces'; T "repetir, sin reinicios nuevos" '^SEGUIR$'
sed -i "s/^grupos-.*/$(c grupos) 2/" sim/reinicios; T "grupos se reinicia otra vez" 'PARAR: grupos-.* se reinicio 1 veces'
sed -i 's/kafka 3/kafka 4/' sim/reinicios; T "Kafka se reinicia ahora" 'PARAR: aportaya-kafka se reinicio 1 veces'
echo grupos > sim/sin-salud; T "grupos sin salud" 'PARAR: grupos-.* no esta sano'; T "repetir, sigue sin salud" 'PARAR: grupos-.* no esta sano'; rm sim/sin-salud
sed -i 's/otroproyecto 5/otroproyecto 6/' sim/reinicios; T "se reinicia otro proyecto de la maquina: avisa y sigue" 'AVISAR.*otroproyecto'; grep -q '^SEGUIR$' sim/v.log || echo "MAL  no siguio"
sed -i -E 's/^([a-z-]+-[a-z]{24})-[0-9]+ si/\1-999999999999 si/' sim/contenedores; sed -i /^grupos/d sim/reinicios; T "despues del Redeploy, contenedores nuevos" '^SEGUIR$'
sed -i -E 's/^([a-z-]+-[a-z]{24})-[0-9]+ si/\1-888888888888 si/' sim/contenedores; echo "$(c identidad) 2" >> sim/reinicios; T "despues del Redeploy, identidad se reinicio" 'PARAR: identidad-.* se reinicio 2 veces'
todos; rm sim/reinicios; cp sim/co sim/contenedores

echo "== 3 · Cerrar la entrada por un PARAR y volver"
listo desplegar; cp fake/curl sim/u; sed -i 's/echo "200/echo "503/' fake/curl; ver "comprobar con una pagina caida" '^PARAR.*' comprobar; cp sim/u fake/curl
docker stop $(docker ps -q --filter name='^gateway-') > /dev/null; entrada
touch pase/estado/volviendo; ver "comprobar no abre si se esta volviendo atras" '^PARAR.*volviendo' comprobar; entrada; rm pase/estado/volviendo
ver "repetir comprobar abre la entrada" '^SEGUIR' comprobar; entrada
echo "== 4 · Kafka caido en confirmar"
B=$(basename "$(grep -l 'colas-antes.txt.*diff\|diff respaldos/colas-antes' pase/bloques/[0-9]*.sh)" .sh); solo "^$B\t"; listo comprobar; touch sim/kafka-caido; ver "confirmar con Kafka caido" '^PARAR' confirmar; rm sim/kafka-caido; T "confirmar con Kafka andando" '^SEGUIR'; todos

echo "== 5 · Listas simuladas"
rm -f pase/estado/base-tocada; N=$(basename "$(grep -l '^cargadas' pase/bloques/[0-9]*.sh | head -1)" .sh); V=$(basename "$(grep -l 'php artisan tinker' pase/bloques/[0-9]*.sh | head -1)" .sh); solo "^($N|$V)\t"; cp sim/coolify.env sim/c
L='^PARAR'
ver "el codigo no la trae" '^SEGUIR' preparar
echo '      CRIBADO_LISTAS_SIMULADAS: "${CRIBADO_LISTAS_SIMULADAS:-false}"' >> pase/textos/pase/docker-compose.coolify.yml; huella
ver "el codigo la trae y no esta cargada" "$L" preparar; grep -o 'cargar CRIBADO.*' sim/v.log | head -1
echo CRIBADO_LISTAS_SIMULADAS=false >> sim/coolify.env; ver "cargada en false" "$L" preparar
cp sim/c sim/coolify.env; echo CRIBADO_LISTAS_SIMULADAS=true >> sim/coolify.env; ver "cargada en true" '^SEGUIR' preparar; cp sim/c sim/coolify.env
cp "pase/bloques/$N.sh" sim/b; cp pase/bloques/funciones.sh sim/fu; sed -i '/CRIBADO_LISTAS_SIMULADAS=true/d' "pase/bloques/$N.sh" pase/bloques/funciones.sh; huella
ver "sin el freno, no cargada: la prueba lo nota (SEGUIR)" '^SEGUIR' preparar; cp sim/b "pase/bloques/$N.sh"; cp sim/fu pase/bloques/funciones.sh; todos
[ ! -e sim/llamo-a-test ] && echo "bien ninguna llamada a la direccion publica" || echo "MAL  se llamo a TEST"
echo FIN
