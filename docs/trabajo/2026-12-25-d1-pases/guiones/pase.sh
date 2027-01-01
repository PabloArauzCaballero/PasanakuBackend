#!/usr/bin/env bash
# Corre, en orden, los comandos de la guia del pase. Uso: bash pase/pase.sh <etapa>
#   mirar · respaldar · cuentas · correo · preparar · canales · cerrar · desplegar · comprobar · confirmar · abrir   (y reabrir · volver · abandonar · ver · restaurar ARCHIVO)
# Las que cambian TEST paran en el primer PARAR. Las que solo miran siguen, y al final dicen todo lo que hay que resolver.
# Los nombres de aca llevan «_» para no chocar con los de los comandos de la guia, que corren en esta misma terminal.
_RAIZ=${APORTAYA_RAIZ:-/opt/aportaya}
cd "$_RAIZ" || exit 1
_P=$_RAIZ/pase; _ETAPA=${1:-}; _SALIDAS=$_RAIZ/respaldos/pase; mkdir -p "$_SALIDAS" "$_P/estado"; chmod 700 "$_RAIZ/respaldos" "$_SALIDAS"; [ ! -d secretos ] || chmod 700 secretos
if [ "$_ETAPA" = ver ]; then grep -H . "$_P"/estado/* 2> /dev/null | sed 's|.*/||'; tail -n 5 logs/autodespliegue.log; exit 0; fi
case $_ETAPA in mirar | respaldar | cuentas | correo | preparar | canales | cerrar | desplegar | comprobar | confirmar | abrir | reabrir | volver | abandonar | restaurar) ;; *) sed -n '2,3p' "$0"; exit 2 ;; esac
# La direccion publica no esta escrita en ningun guion: la da quien corre el comando. Asi un ensayo nunca llama a TEST.
if [ "$_ETAPA" = comprobar ] && ! [[ ${DOMINIO_DE_TEST:-} =~ ^[a-z0-9-]+(\.[a-z0-9-]+)+$ ]]; then
  echo "PARAR: falta la direccion de TEST. Copiar entero el comando de la hoja corta, desde DOMINIO_DE_TEST="; exit 1; fi
trap '' HUP # si se corta la conexion, sigue; con «ver» se mira por donde va
exec 8> "$_P/.corriendo"; flock -n 8 || { echo "PARAR: ya hay una etapa corriendo. Mirar con: bash pase/pase.sh ver"; exit 1; }
( cd "$_P" && [ -s huella ] && sha256sum --quiet -c huella ) > /dev/null 2>&1 || { echo "PARAR: los guiones estan incompletos o alguien los cambio. Repetir el paso 1 de la hoja corta"; exit 1; }
export PASE GUIA; GUIA=$(cat "$_P/version-de-la-guia"); PASE=$(tr -d '[:space:]' < "$_P/PASE")
# solo lee, y tiene que andar tambien con la base caida: por eso va antes de todo lo que la necesita
if [ "$_ETAPA" = mirar ]; then . "$_P/mirar.sh" 2>&1 | tee "$_SALIDAS/resumen-mirar.txt"; exit "${PIPESTATUS[0]}"; fi
if [ "$_ETAPA" = restaurar ]; then . "$_P/restaurar.sh" "${2:-}"; exit; fi
PG=aportaya-postgres
# Si el paso 4-B se corto, la base puede quedar detenida, o con el nombre provisorio que le pone Docker al recrearla
# («<codigo>_aportaya-postgres»). Se termina ese cambio de nombre: es el mismo contenedor, con el mismo volumen.
if [ "$(docker inspect -f '{{.State.Running}}' $PG 2> /dev/null)" != true ] && [ -s respaldos/levantar-la-base.txt ]; then
  _C=$(docker ps -a --format '{{.Names}}' | grep -E "^[0-9a-f]+_$PG$")
  docker inspect $PG > /dev/null 2>&1 || { [ "$(grep -c . <<< "$_C")" = 1 ] && docker rename "$_C" $PG; }
  docker start $PG > /dev/null 2>&1 && echo "La base habia quedado detenida por un corte: se levanto."
  for _ in $(seq 60); do docker exec $PG pg_isready -q 2> /dev/null && break; sleep 1; done; sleep 2
fi
ADMIN=$(docker exec $PG printenv POSTGRES_USER)
GUIONES="reconstruir-si-cambio.sh imagenes.sh volver-a.sh vigia.sh kafka_estado.py registrar-operacion.sh"
. "$_P/bloques/funciones.sh"; . "$_P/juicios.sh"
# Un fallo a la izquierda de un «|» no se ve en el codigo de salida. No se usa «pipefail»: con «| grep -q» o «| head» el que
# escribe se corta con 141 y daria fallos falsos. En su lugar, cada consulta y cada texto que falla queda anotado, y eso es PARAR.
_FALLOS=$_P/estado/.fallos
sql() { docker exec -i $PG psql -U "$ADMIN" -d pasanaku -v ON_ERROR_STOP=1 "$@"; local r=$?; case $r in 0 | 141) ;; *) echo "una consulta fallo ($r)" >> "$_FALLOS" ;; esac; return $r; }
texto() { if [ -s "$_P/textos/$1/$2" ]; then cat "$_P/textos/$1/$2"; else echo "falta $1/$2" | tee -a "$_FALLOS" >&2; return 1; fi; }
[ "$(sql -tAc 'select 1' 2> /dev/null < /dev/null)" = 1 ] || { echo "PARAR: no se puede leer la base. Avisar a la orquestadora"; exit 1; }

anotar() { echo "$1 $PASE $(date +%s) $(TZ=America/La_Paz date '+%d/%m %H:%M')" > "$_P/estado/$_ETAPA"; }
bien() { [ "$(cut -d' ' -f1,2 "$_P/estado/$1" 2> /dev/null)" = "SEGUIR $PASE" ]; }
fresca() { bien "$1" && [ $(($(date +%s) - $(cut -d' ' -f3 "$_P/estado/$1"))) -lt $(($2 * 3600)) ]; }
exige() { "$@" || { echo "PARAR: antes hay que terminar bien «$2»${3:+, hace menos de $3 horas}, con este mismo codigo (${PASE:0:9})"; exit 1; }; }
palabra() { local r; read -rp "Escribir $1 para seguir: " r; [ "$r" = "$1" ] || { echo "No se hizo nada."; exit 1; }; }
# Con la etapa cortada, el despliegue puede seguir solo por detras: no se le cruza nada. «alarmas» usa la misma imagen y esta siempre arriba.
if [ -e reconstruir.lock ] && ! flock -n reconstruir.lock true || docker ps --filter ancestor=aportaya/esquema:test --format '{{.Names}}' | grep -qv '^alarmas-'; then
  echo "PARAR: todavia hay un despliegue corriendo por detras. Mirar con «bash pase/pase.sh ver» y repetir cuando termine"; exit 1; fi
tocada() { [ -e "$_P/estado/base-tocada" ]; } # la base ya puede tener el cambio: el codigo viejo no sirve con ella

# juzgar <archivo> <codigo de salida> <criterio>...: el primero que no se cumple manda
juzgar() {
  local f=$1 rc=$2 c n; shift 2
  [ ! -s "$_FALLOS" ] || { echo "PARAR: $(head -1 "$_FALLOS")"; return; }
  # el registro del despliegue trae avisos de construcciones, tambien viejas: ahi decide solo su juez
  [[ " $* " != *" juez=desplegado "* ]] && grep -qE '^(psql:|ERROR|FATAL|fatal:|Error response from daemon|OCI runtime)|No such (container|file)|command not found|Permission denied' "$f" && { grep -m1 '^PARAR: ' "$f" || echo "PARAR: un comando dio error"; return; }
  for c in "$@"; do
    case $c in
      info) [ "$rc" = 0 ] || { echo "PARAR: el comando fallo"; return; }; grep -q '[^[:space:]]' "$f" || { echo "PARAR: no contesto nada"; return; }; grep -qE 'AVISAR|SIN DATO' "$f" && echo AVISAR || echo ANOTADO; return ;;
      seguir) grep -qw PARAR "$f" && { echo PARAR; return; }; grep -qw SEGUIR "$f" || { echo "PARAR: no dijo SEGUIR"; return; } ;;
      seguir=*) n=$(grep -cw SEGUIR "$f"); { [ "$n" = "${c#*=}" ] && ! grep -qw PARAR "$f"; } || { echo PARAR; return; } ;;
      dice=*) grep -qE -- "${c#*=}" "$f" || { echo "PARAR: no salio lo esperado"; return; } ;;
      sin=*) grep -qE -- "${c#*=}" "$f" && { echo PARAR; return; }; [ "$rc" = 0 ] || { echo "PARAR: el comando fallo"; return; } ;;
      juez=*) n=$("j_${c#*=}" "$f" "$rc"); case $n in SEGUIR*) ;; AVISAR*) echo "$n"; return ;; *) echo "${n:-PARAR: no se pudo juzgar}"; return ;; esac ;;
      reservado | pantalla | toca-la-base | esperar=*) ;;
      *) echo "PARAR: criterio desconocido $c"; return ;;
    esac
  done
  grep -qE 'AVISAR|MIRAR:' "$f" && echo AVISAR || echo SEGUIR
}

correr() { # etapa · «para»: se detiene en el primer PARAR
  local _id _etapas _reglas _que _linea _f _rc _v _total _i=0 _vueltas _r _mostrar _seg; _FALTAN=0
  _total=$(awk -F'\t' -v e="$1" 'index("," $2 ",", "," e ",")' "$_P/bloques/indice.tsv" | wc -l)
  [ "$_total" -gt 0 ] || { echo "PARAR: no hay comandos para «$1»"; exit 1; }
  rm -f "$_P/estado/$_ETAPA" # si se corta, no queda como bien por la vez anterior
  _RESUMEN=$_SALIDAS/resumen-$1.txt; echo "$1 · codigo ${PASE:0:9} · $(TZ=America/La_Paz date '+%d/%m %H:%M')" > "$_RESUMEN"
  while IFS=$'\t' read -r _id _etapas _reglas _que _linea <&7; do
    case ",$_etapas," in *",$1,"*) ;; *) continue ;; esac
    _i=$((_i + 1)); _f=$_SALIDAS/$1-$_id.txt; IFS='~' read -ra _r <<< "${_reglas// | /\~}"
    _vueltas=$(printf '%s\n' "${_r[@]}" | sed -n 's/^esperar=//p'); _vueltas=${_vueltas:-0}
    case " ${_r[*]} " in *" toca-la-base "*) date > "$_P/estado/base-tocada" ;; esac
    _seg=$(grep -oE '\bsleep [0-9]{3,}' "$_P/bloques/$_id.sh" | grep -oE '[0-9]+' | sort -n | tail -1)
    printf '[%s/%s] %s%s ... ' "$_i" "$_total" "$_que" "${_seg:+ (espera $((_seg / 60)) minutos)}"
    case " $_reglas " in *toca-la-base*) printf '\n    tarda cerca de dos horas; se mira desde otra terminal con: bash pase/pase.sh ver\n    ' ;; esac
    while :; do
      cd "$_RAIZ" || exit 1
      (umask 077; : > "$_f"); : > "$_FALLOS"
      case " ${_r[*]} " in
        *" pantalla "*) echo; . "$_P/bloques/$_id.sh" 7<&- 8>&-; _rc=$?; _v=SEGUIR; [ $_rc = 0 ] || _v=PARAR ;;
        *) . "$_P/bloques/$_id.sh" > "$_f" 2>&1 < /dev/null 7<&- 8>&-; _rc=$?; cd "$_RAIZ" || exit 1; _v=$(juzgar "$_f" "$_rc" "${_r[@]}") ;;
      esac
      case $_v in PARAR*) [ "$_vueltas" -gt 0 ] || break; _vueltas=$((_vueltas - 1)); sleep "${PASE_ESPERA:-60}" ;; *) break ;; esac
    done
    echo "$_v"; echo "$_v · $_que · guia, linea $_linea" >> "$_RESUMEN"
    case " ${_r[*]} " in
      *" reservado "*) _mostrar="    tiene importes o identificadores: se mira solo en el servidor, en $_f" ;;
      *) _mostrar=$(grep -v '^ *$' "$_f" | tail -n 12 | cut -c1-220 | sed 's/^/    /') ;;
    esac
    case $_v in PARAR* | AVISAR*) echo "$_mostrar" | tee -a "$_RESUMEN" ;; ANOTADO) echo "$_mostrar" >> "$_RESUMEN" ;; esac
    case $_v in PARAR*) _FALTAN=$((_FALTAN + 1)); [ "$2" = para ] && break ;; esac
  done 7< "$_P/bloques/indice.tsv"
}
solo_ci() { [ "$_ETAPA" = preparar ] && [ "$_FALTAN" = 1 ] && grep '^PARAR' "$_RESUMEN" | grep -q 'Corrida completa del CI'; }
terminar() {
  echo; echo "Resumen, para mandar a la orquestadora: $_RESUMEN"
  if [ "$_FALTAN" = 0 ]; then anotar SEGUIR; echo SEGUIR
  elif solo_ci; then anotar SOLO-CI; echo "PARAR SOLO POR EL CI: falta la corrida completa del codigo final; avisar a la orquestadora. Se puede seguir con «canales»; para «cerrar» hay que repetir «preparar» y que diga SEGUIR"
  else anotar PARAR; grep '^PARAR' "$_RESUMEN"; echo "PARAR: $_FALTAN sin resolver"; exit 1; fi
}

case $_ETAPA in
  respaldar | cuentas | correo) correr "$_ETAPA" para; terminar ;;
  preparar) tocada && { echo "PARAR: el pase ya empezo a cambiar la base"; exit 1; }
    correr preparar todo; terminar ;;
  canales) [ "$(cut -d' ' -f1,2 "$_P/estado/preparar" 2> /dev/null)" = "SOLO-CI $PASE" ] || exige bien preparar
    correr canales para; terminar ;;
  cerrar)
    tocada && { echo "PARAR: el pase ya empezo a cambiar la base. Cerrar otra vez pisaria el respaldo"; exit 1; }
    exige fresca preparar 12; exige bien canales
    echo "Esto CIERRA TEST hasta que termine el pase."; palabra CERRAR
    correr cerrar para; [ "$_FALTAN" = 0 ] || echo "Si se decide no seguir: bash pase/pase.sh reabrir"
    terminar; echo "La fusion en test ya esta hecha desde antes de preparar: no hay que pedir otra. Ya se puede correr: bash pase/pase.sh desplegar" ;;
  desplegar) exige bien cerrar; exige bien preparar # si se repitio despues de cerrar, vale esa ultima
    correr desplegar para; terminar; echo "TEST esta abierto, pero falta comprobar: no avisar todavia." ;;
  comprobar) exige bien desplegar
    [ ! -e "$_P/estado/volviendo" ] || { echo "PARAR: se esta volviendo a la version de antes. Terminar con «volver»"; exit 1; }
    if [ -z "$(docker ps -q --filter name='^gateway-')" ]; then # se cerro a mano por un PARAR: sin entrada no hay que comprobar
      docker ps -aq --filter name='^gateway-' | head -1 | xargs -r docker start > /dev/null
      [ -n "$(docker ps -q --filter name='^gateway-')" ] || { echo "PARAR: la entrada no abrio. Avisar a la orquestadora"; exit 1; }
      echo "La entrada estaba cerrada: se abrio para comprobar."
    fi
    correr comprobar todo
    [ "$_FALTAN" = 0 ] || echo "Con un PARAR en los frenos, cerrar la entrada: docker stop \$(docker ps -q --filter name='^gateway-'). Cuando este resuelto, repetir «comprobar»: la abre solo"
    terminar; echo "Ahora, en Coolify, la lista «Entre comprobar y confirmar» de la guia (paso 7)." ;;
  confirmar) exige bien comprobar; correr confirmar todo; terminar ;;
  abrir) exige bien confirmar; correr abrir para; terminar ;;
  reabrir)
    tocada && { echo "PARAR: la base ya pudo cambiar, y el codigo de antes no sirve con ella. Usar «volver»"; exit 1; }
    [ -s respaldos/servicios-detenidos.txt ] && xargs docker start < respaldos/servicios-detenidos.txt > /dev/null
    [ -s respaldos/bin-antes.txt ] && cp -a "$(cat respaldos/bin-antes.txt)"/. bin/ && rm -f respaldos/bin-antes.txt
    docker ps -aq --filter name='^gateway-' | head -1 | xargs -r docker start > /dev/null
    rm -f vigia/mantenimiento respaldos/servicios-detenidos.txt "$_P/estado/cerrar"
    [ ! -e respaldos/pase-en-curso.txt ] || mv respaldos/pase-en-curso.txt respaldos/pase-no-hecho.txt # desde aca se cargan datos nuevos: ese respaldo ya no sirve para «volver»
    prender vigia
    if [ -e "$_P/estado/esquema-ya-nuevo" ]; then
      echo "AVISAR: se arranco lo que andaba al cerrar, pero la base tiene el esquema nuevo: TEST NO esta como la version de antes y no se avisa que abrio. Mandar esto a la orquestadora"
    elif [ -e "$_P/estado/caido" ]; then
      echo "AVISAR: TEST estaba caido antes de cerrar. Se arranco solo lo que andaba entonces: NO esta abierto. La base no se cambio"
    else
    [ -n "$(docker ps -q --filter name='^gateway-')" ] && echo "SEGUIR: TEST esta abierto con la version de antes. El despliegue automatico sigue en pausa: si la orquestadora ya fusiono, tiene que deshacerlo. Si el pase no se hace: bash pase/pase.sh abandonar" || { echo "PARAR: la entrada no abrio"; exit 1; }
    fi ;;
  volver)
    [ -s respaldos/pase-en-curso.txt ] || { echo "PARAR: no hay un pase en curso. Si ya se corrio «abrir» o «reabrir», volver atras borraria lo cargado despues: lo decide la orquestadora"; exit 1; }
    if [ ! -e "$_P/estado/base-devuelta" ]; then
      [ ! -e "$_P/estado/esquema-ya-nuevo" ] || { echo "PARAR: antes del pase la base ya tenia el esquema nuevo: este respaldo no sirve para volver a la version de antes. No hay vuelta a la version de antes; para recuperar DATOS de un respaldo, ver «Si algo sale mal» de la hoja corta (restaurar)"; exit 1; }
      tocada || { echo "PARAR: la base no se cambio, no hay nada que volver atras. Para abrir TEST como estaba: bash pase/pase.sh reabrir"; exit 1; }
echo "Esto VUELVE A LA VERSION DE ANTES. Se pierde lo cargado en TEST desde este respaldo:"; _D=$(cut -d' ' -f1 respaldos/pase-en-curso.txt)
      echo "  respaldo de las $(TZ=America/La_Paz date -r "$_D" '+%H:%M del %d/%m' 2> /dev/null || echo '(no esta el archivo)'), hora de Bolivia"
      contar > "$_P/estado/.ahora" < /dev/null; awk -F'|' 'NR==FNR {a[$1 FS $2]=$3; next} {printf "  se pierden: %s %s %s\n", $3-a[$1 FS $2], $1, $2}' respaldos/conteo-del-respaldo.txt "$_P/estado/.ahora"
      if [ -e "$_P/estado/desplegar" ] || [ -n "$(docker ps -q --filter name='^gateway-')" ]; then echo "  TEST YA SE ABRIO con la version nueva: hay personas que pudieron cargar datos."; palabra "BORRAR LO NUEVO"; else palabra VOLVER; fi
      correr volver para; [ "$_FALTAN" = 0 ] || terminar; date > "$_P/estado/base-devuelta"
    fi
    echo "Avisar a la orquestadora: tiene que deshacer la fusion en test. Se espera hasta 60 minutos."
    correr volver2 para; [ "$_FALTAN" = 0 ] || terminar
    rm -f "$_P"/estado/* vigia/mantenimiento; mv respaldos/pase-en-curso.txt respaldos/pase-vuelto.txt; prender vigia
    anotar SEGUIR; echo "SEGUIR: TEST volvio a la version de antes. El despliegue automatico sigue en pausa; si no se reintenta hoy: bash pase/pase.sh abandonar" ;;
  abandonar)
    tocada && { echo "PARAR: la base ya cambio. Usar «volver»"; exit 1; }
    [ ! -e respaldos/pase-en-curso.txt ] || { echo "PARAR: TEST esta cerrado. Antes, «reabrir»"; exit 1; }
    git -C repo fetch -q origin test && git -C repo diff --quiet "$(cat ultimo-construido)" FETCH_HEAD -- . ':!docs' ':!sql/10_tablas/03_aportes_pagos_qr/webhook_pasarela.sql' ':!sql/10_tablas/09_auditoria_reportes/bitacora_evento.sql' ':!sql/10_tablas/09_auditoria_reportes/registro_acceso_datos.sql' && git -C repo diff --quiet "$PASE" FETCH_HEAD -- sql/10_tablas/03_aportes_pagos_qr/webhook_pasarela.sql sql/10_tablas/09_auditoria_reportes/bitacora_evento.sql sql/10_tablas/09_auditoria_reportes/registro_acceso_datos.sql || { echo "PARAR: test no es lo desplegado con las particiones arregladas. La orquestadora tiene que deshacer la fusion, conservando los tres archivos (ver «volver» en la guia), antes de prender lo automatico"; exit 1; }
    prender autodespliegue && rm -f "$_P"/estado/* && echo "SEGUIR: el despliegue automatico quedo prendido, y el pase abandonado" ;;
esac
