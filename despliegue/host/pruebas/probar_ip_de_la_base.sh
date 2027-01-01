#!/usr/bin/env bash
# Pruebas de liberar-ip-de-la-base.sh con un Docker SIMULADO (un guion en el PATH): no toca ningun contenedor de verdad.
# shellcheck disable=SC2016,SC2034  # las condiciones van entre comillas simples a proposito: las evalua «es»
#   despliegue/host/pruebas/probar_ip_de_la_base.sh
set -uo pipefail
RAIZ=$(cd "$(dirname "$0")/../../.." && pwd)
GUION=$RAIZ/despliegue/host/liberar-ip-de-la-base.sh
T=$(mktemp -d); trap 'rm -rf "$T"' EXIT
mkdir -p "$T/bin"
# Estado: un archivo por contenedor en $M/c, con «nombre corre ip ip_fija salud».
cat >"$T/bin/docker" <<'D'
#!/usr/bin/env bash
M=$MUNDO; echo "$*" >>"$M/llamadas"
leer() { read -r nombre corre ip fija salud <"$M/c/$1" 2>/dev/null; }
poner() { echo "$nombre $1 $ip $fija $salud" >"$M/c/$2"; }
case $1 in
  info) [ ! -e "$M/sin-docker" ] ;;
  ps) for f in "$M"/c/*; do [ -e "$f" ] || continue; leer "${f##*/}"; [ "$corre" != true ] || echo "${f##*/}"; done ;;
  inspect) leer "$4" || exit 1
    case $3 in
      '{{.State.Running}}') echo "$corre" ;;
      *IPAMConfig*) [ "$fija" = - ] || echo "$fija" ;;
      *IPAddress*) [ "$corre" != true ] || [ "$ip" = - ] || echo "$ip" ;;
      '{{.Name}}') echo "/$nombre" ;;
      *AutoRemove*) [ -e "$M/se-borra-$nombre" ] && echo true || echo false ;;
      *Health*) case $salud in
          tarda) n=$(cat "$M/vueltas" 2>/dev/null || echo 0); echo $((n + 1)) >"$M/vueltas"; [ "$n" -ge 2 ] && echo healthy || echo starting ;;
          *) echo "$salud" ;;
        esac ;;
    esac ;;
  stop) [ ! -e "$M/no-para" ] || exit 1; leer "$2" || exit 1; poner false "$2" ;;
  start) leer "$2" || exit 1
    [ ! -e "$M/no-arranca-$nombre" ] || exit 1
    if [ "$fija" != - ]; then # como Docker: la IP fija no se puede tomar si otro la tiene
      for f in "$M"/c/*; do r=$(awk -v ip="$fija" '$2 == "true" && $3 == ip' "$f"); [ -z "$r" ] || { echo "Address already in use" >&2; exit 1; }; done
      ip=$fija
    fi
    poner true "$2" ;;
  exec) [ ! -e "$M/no-contesta" ] ;;
  *) echo "orden no simulada: $*" >&2; exit 99 ;;
esac
D
chmod +x "$T/bin/docker"

IP=172.28.0.10; MAL=0; N=0
mundo() { M=$T/m$((N += 1)); mkdir -p "$M/c"; : >"$M/llamadas"; export MUNDO=$M; }
cont() { echo "$2 $3 $4 $5 $6" >"$M/c/$1"; } # id nombre corre ip ip_fija salud
correr() { PATH=$T/bin:$PATH APORTAYA_ESPERA_BASE=${ESPERA:-5} APORTAYA_PAUSA_BASE=0 bash "$GUION" >"$M/salida" 2>&1; RC=$?; }
es() { if eval "$2"; then echo "  bien  $1"; else echo "  MAL   $1"; sed 's/^/        /' "$M/salida" "$M/llamadas"; MAL=$((MAL + 1)); fi; }
toco() { grep -E "^(stop|start|rm|kill|restart|volume|network|rename|update) " "$M/llamadas"; }
corre() { awk '{print $2}' "$M/c/$1"; }

echo "CORRECTO: otro contenedor tomo la IP"
mundo; cont aportaya-postgres aportaya-postgres false - $IP healthy; cont x1 constructor true $IP - healthy; cont x2 otro true 172.28.0.11 - healthy
correr
es "termina bien" '[ $RC = 0 ]'
es "detiene al que ocupa, arranca la base y lo devuelve, en ese orden" '[ "$(toco | paste -sd";" -)" = "stop x1;start aportaya-postgres;start x1" ]'
es "los dos quedan corriendo" '[ "$(corre aportaya-postgres) $(corre x1)" = "true true" ]'
: >"$M/llamadas"; correr
es "la segunda corrida no hace nada" '[ $RC = 0 ] && [ -z "$(toco)" ]'

echo "LIMITE"
mundo; cont aportaya-postgres aportaya-postgres true $IP $IP healthy; cont x2 otro true 172.28.0.11 - healthy; correr
es "base corriendo: no toca nada" '[ $RC = 0 ] && [ -z "$(toco)" ]'
mundo; cont aportaya-postgres aportaya-postgres false - $IP healthy; cont x2 otro true 172.28.0.11 - healthy; correr
es "base detenida sin choque: no toca nada" '[ $RC = 0 ] && [ -z "$(toco)" ]'
mundo; cont aportaya-postgres aportaya-postgres false - $IP healthy; cont x3 viejo false $IP - healthy; correr
es "un contenedor DETENIDO con esa IP no cuenta" '[ $RC = 0 ] && [ -z "$(toco)" ]'
mundo; cont aportaya-postgres aportaya-postgres false - $IP healthy; cont x4 casi true 172.28.0.100 - healthy; correr
es "una IP parecida (.100) no es choque" '[ $RC = 0 ] && [ -z "$(toco)" ]'
mundo; cont aportaya-postgres aportaya-postgres false - $IP tarda; cont x1 constructor true $IP - healthy; correr
es "la base que tarda en sanar se espera" '[ $RC = 0 ] && [ "$(cat "$M/vueltas")" -ge 3 ]'
mundo; cont aportaya-postgres aportaya-postgres false - $IP sin-control; cont x1 constructor true $IP - healthy; correr
es "sin control de salud, vale pg_isready" '[ $RC = 0 ] && grep -q "^exec aportaya-postgres pg_isready" "$M/llamadas"'

echo "INVALIDO"
mundo; cont x1 constructor true $IP - healthy; correr
es "sin contenedor de la base: PARAR y no toca nada" '[ $RC != 0 ] && [ -z "$(toco)" ]'
mundo; touch "$M/sin-docker"; correr
es "Docker no contesta: PARAR" '[ $RC != 0 ] && [ -z "$(toco)" ]'
mundo; cont aportaya-postgres aportaya-postgres false - - healthy; cont x1 constructor true $IP - healthy; correr
es "base sin IP fija: PARAR y no toca nada" '[ $RC != 0 ] && [ -z "$(toco)" ]'
mundo; cont aportaya-postgres aportaya-postgres false - $IP healthy; cont x1 a true $IP - healthy; cont x2 b true $IP - healthy; correr
es "dos con la misma IP: PARAR y no toca nada" '[ $RC != 0 ] && [ -z "$(toco)" ]'
mundo; cont aportaya-postgres aportaya-postgres false - $IP healthy; cont x1 constructor true $IP - healthy; touch "$M/se-borra-constructor"; correr
es "uno que se borraria al detenerlo: PARAR y no toca nada" '[ $RC != 0 ] && [ -z "$(toco)" ]'
mundo; cont aportaya-postgres aportaya-postgres false - $IP healthy; cont x1 constructor true $IP - healthy; touch "$M/no-para"; correr
es "no se puede detener: PARAR sin arrancar la base" '[ $RC != 0 ] && ! grep -q "^start aportaya-postgres" "$M/llamadas" && [ "$(corre x1)" = true ]'
mundo; cont aportaya-postgres aportaya-postgres false - $IP healthy; cont x1 constructor true $IP - healthy; touch "$M/no-arranca-aportaya-postgres"; correr
es "la base no arranca: PARAR y el otro vuelve a correr" '[ $RC != 0 ] && [ "$(corre x1)" = true ]'
mundo; cont aportaya-postgres aportaya-postgres false - $IP starting; cont x1 constructor true $IP - healthy; ESPERA=0 correr
es "la base no sana a tiempo: PARAR y el otro vuelve a correr" '[ $RC != 0 ] && [ "$(corre x1)" = true ]'
mundo; cont aportaya-postgres aportaya-postgres false - $IP healthy; cont x1 constructor true $IP - healthy; touch "$M/no-arranca-constructor"; correr
es "el otro no vuelve: PARAR y lo dice" '[ $RC != 0 ] && grep -q "no se pudo volver a arrancar constructor" "$M/salida"'

if cat "$T"/m*/llamadas | grep -qE '^(rm|volume|kill|network|system|compose)( |$)'; then echo "  MAL   se uso una orden que borra o cambia"; MAL=$((MAL + 1)); else echo "  bien  ninguna corrida borra contenedores ni volumenes"; fi
if [ $MAL = 0 ]; then echo "TODO BIEN"; else echo "FALLAS: $MAL"; exit 1; fi
