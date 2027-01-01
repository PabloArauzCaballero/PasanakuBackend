#!/usr/bin/env bash
# Mata una etapa con kill -9 mientras corre un comando, y la repite. Uso: cortar.sh <etapa> <parte del nombre o numero del comando> <segundos, o «cuando:» y una condicion> [palabra]
. /opt/aportaya/sim/entorno; E=$1 N=$2 S=$3 W=${4:-}; F=respaldos/pase
rm -f "$F/$E"*-"$N".txt
(echo "$W" | setsid bash pase/pase.sh "$E" > sim/corte.log 2>&1 & echo $! > sim/pid; wait)&
for _ in $(seq 900); do ls "$F"/*-"$N".txt > /dev/null 2>&1 && break; /usr/bin/sleep 0.1; done
case $S in cuando:*) for _ in $(seq 900); do eval "${S#cuando:}" > /dev/null 2>&1 && break; /usr/bin/sleep 0.1; done; S="${S#cuando:}" ;; *) /usr/bin/sleep "$S"; S="a los ${S}s" ;; esac; P=$(ps -eo pid,sid,args | awk '/pase\/pase.sh '"$E"'/ && !/awk|setsid/ {print $2; exit}')
[ -n "$P" ] && { pkill -9 -s "$P"; q=cortado; } || q="YA HABIA TERMINADO"
# lo que quedara dentro de la base, tambien se corta: es un reinicio
docker exec aportaya-postgres psql -U pasanaku -d postgres -qtAc "select count(pg_terminate_backend(pid)) from pg_stat_activity where pid<>pg_backend_pid() and datname is not null" > /dev/null 2>&1
wait 2> /dev/null; bien=$(cat pase/estado/"$E" 2> /dev/null | cut -d' ' -f1)
for i in $(seq 24); do R=$(echo "$W" | bash pase/pase.sh "$E" 2>&1); grep -q "por detras" <<< "$R" || break; /usr/bin/sleep 5; done
# bien: repetir la etapa termina en SEGUIR. Un «volver» que ya habia terminado puede contestar que no queda pase en curso.
fin=$(grep -E '^(SEGUIR|PARAR)' <<< "$R" | tail -1); m=MAL; [[ $fin != SEGUIR* ]] || m=bien; [[ "$E $q $fin" != "volver YA HABIA TERMINADO PARAR: no hay un pase en curso"* ]] || m=bien
# despues de un «cerrar» repetido, la base tiene que quedar protegida de verdad: un «no se pudo proteger» no cuenta como bien
if [ "$E" = cerrar ]; then
  [ "$(docker inspect -f '{{.HostConfig.Init}}' aportaya-postgres 2> /dev/null)" = true ] || { m=MAL; fin="$fin · la base quedo sin init"; }
  ! grep -qs 'no se pudo proteger' "$F"/cerrar-[0-9]*.txt || { m=MAL; fin="$fin · AVISAR: no se pudo proteger"; }
fi
[ "$q" != cortado ] || echo "$E $N" >> sim/cortados
echo "$m $E · comando $N ($S): $q · estado al cortar: ${bien:-ninguno} · al repetir: $fin"
grep -E '^PARAR' <<< "$R" | head -2 | cut -c1-200
# con MAL, lo que dijo el ultimo comando y como quedo la base: sin eso no se sabe de quien es la falla
[ $m = bien ] || { grep -hE '^(psql:|ERROR|FATAL|fatal:|Error response|OCI runtime|Traceback)|No such (container|file)|command not found|Permission denied' "$F/$E"-[0-9]*.txt | head -8 | sed 's/^/    ! /' | cut -c1-200
  ls -t "$F/$E"-[0-9]*.txt | head -1 | xargs tail -25 | sed 's/^/    | /' | cut -c1-200; docker ps -a --format '{{.Names}} {{.Status}}' | grep postgres | sed 's/^/    | /'; }
