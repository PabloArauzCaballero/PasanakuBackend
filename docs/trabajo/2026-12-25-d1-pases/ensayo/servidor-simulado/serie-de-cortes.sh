#!/usr/bin/env bash
# Corta y repite cada comando que cambia algo. Tarda unos 8 minutos.
Y=$(cd "$(dirname "$0")" && pwd); . /opt/aportaya/sim/entorno
num() { grep -lE "$1" pase/bloques/[0-9]*.sh | head -1 | xargs basename | cut -d. -f1; }
lista() { echo "SEGUIR $(cat pase/PASE) $(date +%s) x" > pase/estado/preparar; }
estado() { docker exec aportaya-postgres psql -U pasanaku -d pasanaku -tAc 'select (select count(*) from identidad.usuario)||$$ personas, $$||(select count(*) from information_schema.tables where table_type=$$BASE TABLE$$)||$$ tablas$$'; echo "   andando: $(grep -c ' si$' sim/contenedores) de $(wc -l < sim/contenedores) · construido: $(cut -c1-9 ultimo-construido)"; }
c() { bash "$Y/cortar.sh" "$@"  2>&1 | grep -v 'Killed\|Done'; }
GW=$(num '^docker ps -q --filter name=.\^gateway-. \| xargs -r docker stop'); RES=$(num '^D=/opt/aportaya/respaldos/antes'); PRU=$(num 'createdb.*prueba_respaldo'); PG4=$(num '^proteger_pg$'); GUI=$(num '^B=bin-antes'); CAN=$(num '^canales test -crear'); DET=$(num '^detener$'); CON=$(num 'tail -n 40 logs'); VUE=$(num 'pasanaku_vuelta'); REV=$(num 'tail -n 20 logs')
echo "== punto de partida"; estado; lista
c cerrar "$GW" 0 CERRAR; c cerrar "$RES" 0.3 CERRAR; c cerrar "$PRU" 2 CERRAR; c cerrar "$PG4" 0.4 CERRAR
sed -i '/init: true/d' pg/docker-compose.yml; docker compose -p pgserv -f pg/docker-compose.yml up -d > /dev/null 2>&1; /usr/bin/sleep 3; c cerrar "$PG4" 1.2 CERRAR
sed -i '/init: true/d' pg/docker-compose.yml; docker compose -p pgserv -f pg/docker-compose.yml up -d > /dev/null 2>&1; /usr/bin/sleep 3; c cerrar "$PG4" 0.8 CERRAR; estado; echo "   base con init: $(docker inspect -f '{{.HostConfig.Init}}' aportaya-postgres)"
c cerrar "$GUI" 0.1 CERRAR; echo "guiones de antes guardados: $(cat respaldos/bin-antes.txt)"; bash sim/fusionar
echo "== desplegar"; c desplegar "$CAN" 0.3; c desplegar "$DET" 0; c desplegar "$CON" 6; estado
echo "== desplegar otra vez, ya desplegado"; bash pase/pase.sh desplegar | grep -E '^(SEGUIR|PARAR)'; estado
echo "== volver"; (/usr/bin/sleep 20; bash sim/deshacer) & c volver "$VUE" 3 VOLVER; wait; estado
echo "== segundo pase, cortado al reemplazar los servicios"; lista; echo CERRAR | bash pase/pase.sh cerrar | grep -E '^(SEGUIR|PARAR)'; bash sim/fusionar
( rm -f respaldos/pase/desplegar-"$CON".txt; setsid bash pase/pase.sh desplegar < /dev/null > sim/corte.log 2>&1 & ); for _ in $(seq 900); do [ "$(grep -vc abcdefghijklmnop sim/contenedores)" -gt 4 ] && grep -q "$(git -C repo ls-remote origin refs/heads/test | cut -c1-7)" ultimo-fallido 2> /dev/null && [ "$(find sim/contenedores -newer respaldos/pase/desplegar-"$CON".txt 2> /dev/null)" ] && break; /usr/bin/sleep 0.1; done
/usr/bin/sleep 0.8; pkill -9 -s "$(pgrep -f 'pase/pase.sh desplegar' | head -1 | xargs ps -o sid= -p)"; echo cortado; estado; bash pase/pase.sh desplegar < /dev/null | grep -E '^(SEGUIR|PARAR)'; estado
echo "== volver, cortado al volver a desplegar"; bash sim/deshacer; c volver "$REV" 4 VOLVER; estado; ls pase/estado | paste -sd' '
echo FIN
