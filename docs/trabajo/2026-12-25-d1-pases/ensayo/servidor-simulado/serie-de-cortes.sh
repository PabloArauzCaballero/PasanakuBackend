#!/usr/bin/env bash
# Corta y repite cada comando que cambia algo. Tarda unos 12 minutos. Con «cerrar», «desplegar», «segundo» (hasta el final) o «tercero» hace solo esa parte, desde un servidor recien armado.
Y=$(cd "$(dirname "$0")" && pwd); . /opt/aportaya/sim/entorno
num() { grep -lE "$1" pase/bloques/[0-9]*.sh | head -1 | xargs basename | cut -d. -f1; }
lista() { for e in preparar canales; do echo "SEGUIR $(cat pase/PASE) $(date +%s) x" > pase/estado/$e; done; }
estado() { docker exec aportaya-postgres psql -U pasanaku -d pasanaku -tAc 'select (select count(*) from identidad.usuario)||$$ personas, $$||(select count(*) from information_schema.tables where table_type=$$BASE TABLE$$)||$$ tablas$$'; echo "   andando: $(grep -c ' si$' sim/contenedores) de $(wc -l < sim/contenedores) · construido: $(cut -c1-9 ultimo-construido)"; }
c() { bash "$Y/cortar.sh" "$@"  2>&1 | grep -v 'Killed\|Done'; }
GW=$(num '^docker ps -q --filter name=.\^gateway-. \| xargs -r docker stop'); RES=$(num '^D=/opt/aportaya/respaldos/antes'); PRU=$(num 'createdb.*prueba_respaldo'); PG4=$(num '^proteger_pg$'); GUI=$(num '^B=bin-antes'); CAN=$(grep -lF -- "-crear" pase/bloques/[0-9]*.sh | tail -1 | xargs basename | cut -d. -f1); DET=$(num '^detener$'); CON=$(num 'espera los minutos del reintento'); VUE=$(num '^vuelve$'); REV=$(num '^rm -f ultimo-fallido ultimo-fallido.reintento respaldos/servicios')
# como en el pase de verdad: la orquestadora fusiona en «test» antes de «preparar»
rm -f sim/cortados; bash sim/fusionar
fin() { local n; n=$(cat sim/cortados 2> /dev/null | wc -l); [ "$n" -ge 3 ] && echo "bien se cortaron de verdad $n comandos" || echo "MAL  solo se cortaron $n comandos: la serie no probo los cortes"; echo FIN; }
echo "== punto de partida"; estado
if [ "${1:-}" != segundo ] && [ "${1:-}" != tercero ]; then
[ "${1:-}" != desplegar ] || { lista; echo CERRAR | bash pase/pase.sh cerrar | grep -E "^(SEGUIR|PARAR)"; }
if [ "${1:-}" != desplegar ]; then
[ -s respaldos/funciones-incompatibles.txt ] || bash pase/pase.sh preparar < /dev/null | tail -8; lista
c cerrar "$GW" 0 CERRAR; c cerrar "$RES" 0.3 CERRAR; c cerrar "$PRU" 2 CERRAR; c cerrar "$PG4" 0.4 CERRAR
sed -i '/init: true/d' pg/docker-compose.yml; docker compose -p pgserv -f pg/docker-compose.yml up -d > /dev/null 2>&1; /usr/bin/sleep 3; c cerrar "$PG4" 1.2 CERRAR
sed -i '/init: true/d' pg/docker-compose.yml; docker compose -p pgserv -f pg/docker-compose.yml up -d > /dev/null 2>&1; /usr/bin/sleep 3; c cerrar "$PG4" 0.8 CERRAR; estado; echo "   base con init: $(docker inspect -f '{{.HostConfig.Init}}' aportaya-postgres)"
c cerrar "$GUI" 0.1 CERRAR; echo "guiones de antes guardados: $(cat respaldos/bin-antes.txt)"
fi
[ "${1:-}" != cerrar ] || { fin; exit; }
bash sim/fusionar
echo "== desplegar"; c desplegar "$CAN" 0.1; c desplegar "$DET" 0; c desplegar "$CON" 6; estado
echo "== desplegar otra vez, ya desplegado"; bash pase/pase.sh desplegar | grep -E '^(SEGUIR|PARAR)'; estado
# la fusion se deshace antes: deshacerla «a los 20 s» era una carrera, porque sin espera entre intentos «volver2» puede agotarlos antes
echo "== volver"; bash sim/deshacer; c volver "$VUE" 3 "BORRAR LO NUEVO"; estado
[ "${1:-}" != desplegar ] || { fin; exit; }
fi
segundo() { bash sim/fusionar; rm -f pase/estado/*; lista; echo CERRAR | bash pase/pase.sh cerrar | grep -E '^(SEGUIR|PARAR)'; }
if [ "${1:-}" != tercero ]; then
echo "== segundo pase, cortado con el cambio de base a medio aplicar"; segundo
c desplegar "$CON" 'cuando:[ "$(docker exec aportaya-postgres psql -U pasanaku -d pasanaku -tAc "select count(*) from information_schema.tables where table_type=\$\$BASE TABLE\$\$")" -gt 610 ]'; estado
echo "== volver"; bash sim/deshacer; echo "BORRAR LO NUEVO" | bash pase/pase.sh volver | grep -E '^(SEGUIR|PARAR)'; estado
fi
echo "== tercer pase, cortado con los servicios a medio reemplazar"; segundo
c desplegar "$CON" 'cuando:[ "$(grep -c " si$" sim/contenedores)" -ge 6 ]'; estado
echo "== volver, cortado al volver a desplegar"; bash sim/deshacer; c volver "$REV" 4 "BORRAR LO NUEVO"; estado; ls pase/estado | paste -sd' '
fin
