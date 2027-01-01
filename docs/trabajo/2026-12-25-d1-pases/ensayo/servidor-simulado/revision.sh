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
echo 12 > sim/hora; listo preparar canales; ver "cerrar a las 12" 'PARAR: son las' cerrar CERRAR; entrada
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
ver "desplegar no sigue: esa ultima preparar no dio SEGUIR" 'PARAR: antes hay que terminar bien «preparar»' desplegar; listo preparar
echo 14 > sim/hora; ver "desplegar a las 14, despues de repetir preparar" '^SEGUIR' desplegar; grep -q 'AVISAR: son las' sim/v.log && echo "bien y avisa por la hora" || echo "MAL  no avisa por la hora"; rm sim/hora

Q=pase/textos/pase/despliegue/diagnosticos/personas_con_permisos_incompatibles.sql; cp $Q sim/pq; echo "select 'sin nada'" > $Q; B=$(basename "$(grep -l 'tee respaldos/funciones-incompatibles' pase/bloques/[0-9]*.sh)" .sh); solo "^$B\t"; rm -f pase/estado/base-tocada
ver "preparar con la lista de cargos mal" '^PARAR' preparar; cmp -s sim/fi respaldos/funciones-incompatibles.txt && echo "bien y queda la lista anterior" || echo "MAL  piso la lista anterior"; cp sim/pq $Q; cp sim/fi respaldos/funciones-incompatibles.txt; todos; listo preparar

echo "== 1 · Reinicios"
c() { grep -o "^$1-[^ ]*" sim/contenedores; }
T() { listo comprobar; ver "$1" "$2" confirmar; }
cp sim/contenedores sim/co; echo 'otroproyecto-web-abc si' >> sim/contenedores
printf 'aportaya-kafka 3\notroproyecto 5\n' > sim/reinicios
A=$(basename "$(grep -l 'respaldos/topes-antes' pase/bloques/[0-9]*.sh | head -1)" .sh); D=$(basename "$(grep -l 'respaldos/reinicios-base' pase/bloques/[0-9]*.sh | head -1)" .sh)
solo "^$A\t"; rm -f pase/estado/base-tocada; ver "preparar avisa los reinicios viejos" 'AVISAR: ya tenia 3 reinicios.*aportaya-kafka' preparar; todos
if [ -n "$D" ]; then solo "^$D\t"; listo cerrar; ver "desplegar toma la cuenta" '^SEGUIR' desplegar; todos; fi
solo '\tjuez=topes'
T "reinicios viejos, todo sano" '^SEGUIR$'
V=respaldos/reinicios-vistos.txt
echo "$(c grupos) 1" >> sim/reinicios; T "grupos se reinicia ahora" 'PARAR: grupos-.* se reinicio 1 veces'; T "repetir, sin reinicios nuevos" '^SEGUIR$'
grep -q 'AVISAR: reinicios desde «desplegar»: 1 grupos' sim/v.log && echo "bien y queda como AVISAR" || echo "MAL  el reinicio se perdio"
cp $V sim/vi; cp respaldos/reinicios-base.txt sim/ba; cp sim/contenedores sim/c1
sed -i "s/^grupos-.*/$(c grupos) 2/" sim/reinicios; T "grupos se reinicia otra vez" 'PARAR: un servicio se reinicio dos veces.*2 grupos'; T "repetir: no se borra solo" 'PARAR: un servicio se reinicio dos veces.*2 grupos'
cp sim/vi $V; cp sim/ba respaldos/reinicios-base.txt; sed -i -E 's/^([a-z-]+-[a-z]{24})-[0-9]+ si/\1-777777777777 si/' sim/contenedores; sed -i /^grupos/d sim/reinicios; echo "$(c grupos) 1" >> sim/reinicios
T "una vez antes del Redeploy y otra despues" 'PARAR: un servicio se reinicio dos veces.*2 grupos'; cp sim/c1 sim/contenedores; sed -i /^grupos/d sim/reinicios; rm -f $V; cp sim/ba respaldos/reinicios-base.txt
sed -i 's/kafka 3/kafka 4/' sim/reinicios; T "Kafka se reinicia ahora" 'PARAR: aportaya-kafka se reinicio 1 veces'; rm -f $V
echo grupos > sim/sin-salud; T "grupos sin salud" 'PARAR: grupos-.* no esta sano'; T "repetir, sigue sin salud" 'PARAR: grupos-.* no esta sano'; rm sim/sin-salud
echo "grafana-abcdefghijklmnopqrstuvwx-111111111111 no" >> sim/contenedores; T "un servicio detenido" 'PARAR: esta detenido grafana-'; T "repetir, sigue detenido" 'PARAR: esta detenido grafana-'
cp respaldos/reinicios-antes.txt sim/an; echo "id-grafana-abcdefghijklmnopqrstuvwx-111111111111|/grafana-abcdefghijklmnopqrstuvwx-111111111111|0|exited|137" >> respaldos/reinicios-antes.txt; T "ya estaba detenido antes del pase" '^SEGUIR$'; cp sim/an respaldos/reinicios-antes.txt
echo "grafana-abcdefghijklmnopqrstuvwx-222222222222 si" >> sim/contenedores; T "detenido, con otro igual andando" '^SEGUIR$'; sed -i /^grafana/d sim/contenedores
# el que copia los archivos de Grafana termina solo: con salida 0 no frena, con otra salida si
R() { . pase/juicios.sh; printf 'id-x|/%s-abcdefghijklmnopqrstuvwx-111111111111|0|%s|%s\n' "$1" "${3:-exited}" "$2" > sim/rn; reinicios_nuevos /dev/null sim/rn; }
[ -z "$(R grafana-archivos 0)" ] && echo "bien grafana-archivos termino con salida 0" || echo "MAL  grafana-archivos con salida 0 frena"
for x in "grafana-archivos 1" "grafana-archivos 0 created" "grafana 0"; do R $x | grep -q '^PARAR: esta detenido grafana' && echo "bien frena: $x" || echo "MAL  no frena: $x"; done
sed -i 's/otroproyecto 5/otroproyecto 6/' sim/reinicios; T "se reinicia otro proyecto de la maquina: avisa y sigue" 'AVISAR.*otroproyecto'; grep -q '^SEGUIR$' sim/v.log || echo "MAL  no siguio"
sed -i -E 's/^([a-z-]+-[a-z]{24})-[0-9]+ si/\1-999999999999 si/' sim/contenedores; T "despues del Redeploy, contenedores nuevos" '^SEGUIR$'
sed -i -E 's/^([a-z-]+-[a-z]{24})-[0-9]+ si/\1-888888888888 si/' sim/contenedores; echo "$(c identidad) 1" >> sim/reinicios; T "despues del Redeploy, identidad se reinicio" 'PARAR: identidad-.* se reinicio 1 veces'
todos; rm sim/reinicios; cp sim/co sim/contenedores

echo "== 3 · Cerrar la entrada por un PARAR y volver"
listo desplegar; cp fake/curl sim/u; sed -i 's/echo "200/echo "503/' fake/curl; ver "comprobar con una pagina caida" '^PARAR.*' comprobar; cp sim/u fake/curl
docker stop $(docker ps -q --filter name='^gateway-') > /dev/null; entrada
touch pase/estado/volviendo; ver "comprobar no abre si se esta volviendo atras" '^PARAR.*volviendo' comprobar; entrada; rm pase/estado/volviendo
ver "repetir comprobar abre la entrada" '^SEGUIR' comprobar; entrada
echo "== 4 · Kafka caido en confirmar"
B=$(basename "$(grep -l 'colas-antes.txt.*diff\|diff respaldos/colas-antes' pase/bloques/[0-9]*.sh)" .sh); solo "^$B\t"; listo comprobar; touch sim/kafka-caido; ver "confirmar con Kafka caido" '^PARAR' confirmar; rm sim/kafka-caido; T "confirmar con Kafka andando" '^SEGUIR'; todos

echo "== 5 · Listas simuladas"
rm -f pase/estado/base-tocada; N=$(basename "$(grep -l '^cargadas' pase/bloques/[0-9]*.sh | head -1)" .sh); V=$(basename "$(grep -lF '$ver=explode' pase/bloques/[0-9]*.sh | head -1)" .sh); solo "^($N|$V)\t"; cp sim/coolify.env sim/c
L='^PARAR'
ver "las dos en true" '^SEGUIR' preparar
for x in CRIBADO_LISTAS_SIMULADAS CRIBADO_DOBLE_DISPONIBLE; do
  sed -i "/^$x=/d" sim/coolify.env; ver "$x sin cargar" "$L" preparar; grep -o "cargar $x.*" sim/v.log | head -1
  echo "$x=false" >> sim/coolify.env; ver "$x en false" "$L" preparar; cp sim/c sim/coolify.env
done
sed -i /^CRIBADO_LISTAS/d sim/coolify.env
cp "pase/bloques/$N.sh" sim/b; cp pase/bloques/funciones.sh sim/fu; sed -i '/CRIBADO_LISTAS_SIMULADAS=true/d' "pase/bloques/$N.sh" pase/bloques/funciones.sh; huella
ver "sin el freno, no cargada: la prueba lo nota (SEGUIR)" '^SEGUIR' preparar; cp sim/b "pase/bloques/$N.sh"; cp sim/fu pase/bloques/funciones.sh; cp sim/c sim/coolify.env; todos
echo "== 6 · Dinero que no cuadra: lo viejo avisa, lo nuevo frena"
rm -f pase/estado/base-tocada
bloques() { local f; for f in $(grep -lE "$1" pase/bloques/[0-9]*.sh); do basename "$f" .sh; done | paste -sd'|'; }
Q=$(bloques 'cuotas-sin-cobro-despues|entregas-sin-asiento.txt|dinero[ -]') # en los guiones de antes, los dos que frenaban por cantidad
dinero_en() { solo "^($Q)\t"; if [ "$1" = confirmar ]; then listo comprobar; else listo preparar canales; rm -f pase/estado/base-tocada; fi; ver "$2" "$3" "$1" CERRAR; todos; }
clon="select (jsonb_populate_record(p, jsonb_build_object('id', gen_random_uuid(), 'clave_idempotencia', gen_random_uuid(), 'referencia_proveedor', gen_random_uuid()))).* from aportes.pago p where estado = 'ACREDITADO' and canal = 'BILLETERA_MOVIL' order by id limit 1"
R="set session_replication_role = replica;"; pagos() { sql "select count(*) || ' pagos, ' || (select count(*) from entregas.entrega_fondo) || ' entregas' from aportes.pago"; }
sql "create table public.pago_de_antes as select * from aportes.pago" 
dinero_en preparar "preparar avisa lo que ya estaba" 'AVISAR: ya estan asi hoy.*entrega.*cuota'
grep -hE '[0-9a-f]{8}-[0-9a-f]{4}' respaldos/pase/resumen-preparar.txt > /dev/null && echo "MAL  el resumen lleva identificadores" || echo "bien el resumen no lleva identificadores"
dinero_en cerrar "cerrar anota lo viejo y sigue" '^SEGUIR$'; echo "     anotadas al cerrar: $(($(wc -l < respaldos/dinero-al-cerrar.txt) - 1))"
sin_apagados() { for f in $(grep -l '^apagados$' pase/bloques/[0-9]*.sh); do sed -i 's/^apagados$/echo SEGUIR/' "$f"; done; huella; } # los interruptores se prueban en frenos.sh
sin_apagados
dinero_en confirmar "filas viejas: avisa y sigue" '^SEGUIR$'; grep -q 'AVISAR: ya estaba asi antes de cerrar' sim/v.log && echo "bien y las muestra como AVISAR" || echo "MAL  no las muestra"
sql "$R insert into aportes.pago $clon"; echo "     $(pagos)"; dinero_en confirmar "un cobro nuevo sin libro" 'PARAR: dinero que no cuadra y es NUEVO.*1 cuota'
N0=$(cut -d'|' -f1 respaldos/dinero-nuevo.txt | cut -d: -f2)
sql "$R update aportes.pago set canal = 'EFECTIVO_AL_ORGANIZADOR' where id = (select min(id::text)::uuid from public.pago_de_antes where canal = 'BILLETERA_MOVIL' and estado = 'ACREDITADO')"
echo "     filas ahora: $(($(sql "$(cat pase/textos/guia/consultas/dinero-que-no-cuadra.sql)" | wc -l) - 1))"
dinero_en confirmar "una vieja reemplazada por otra nueva, misma cantidad" 'PARAR: dinero que no cuadra y es NUEVO.*1 cuota'
cp pase/juicios.sh sim/ju; sed -i -E "s/^dinero_nuevo\(\).*/dinero_nuevo() { [ \"\$(wc -l < \"\$2\")\" -le \"\$(wc -l < \"\$1\")\" ] || cat \"\$2\"; }/" pase/juicios.sh; huella
dinero_en confirmar "sin el arreglo, comparando cantidades: la prueba lo nota" '^SEGUIR$'; cp sim/ju pase/juicios.sh; huella
sql "$R delete from aportes.pago where id = '$N0'"; dinero_en confirmar "sin la nueva, y una vieja resuelta" '^SEGUIR$'
sql "$R insert into entregas.entrega_fondo select (jsonb_populate_record(e, jsonb_build_object('id', gen_random_uuid(), 'turno_id', gen_random_uuid(), 'periodo_id', gen_random_uuid(), 'cupo_id', gen_random_uuid()))).* from entregas.entrega_fondo e limit 1"
dinero_en confirmar "una entrega nueva sin asiento" 'PARAR: dinero que no cuadra y es NUEVO.*1 entrega'
rm -f respaldos/dinero-al-cerrar.txt; dinero_en confirmar "sin lo anotado al cerrar" 'PARAR: no se pudieron leer las filas de dinero'
[ ! -e sim/llamo-a-test ] && echo "bien ninguna llamada a la direccion publica" || echo "MAL  se llamo a TEST"
echo FIN
