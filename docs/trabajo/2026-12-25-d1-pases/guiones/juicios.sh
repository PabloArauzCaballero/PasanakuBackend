# shellcheck shell=bash
# Un juicio por cada comando de la guia cuyo resultado no alcanza con buscar SEGUIR. Reciben el archivo con la salida.
# Contestan SEGUIR, «AVISAR: que» (se sigue y se cuenta) o «PARAR: que». Si no se puede leer, PARAR.
valor_hoy() { sed -n "s/^$1=//p" respaldos/valores-de-test.txt 2>/dev/null; }                 # lo cargado en Coolify, paso 1-D
filas_de() { grep -oE '^\(([0-9]+) (rows?|filas?)\)' "$1" | grep -oE '[0-9]+'; }                # las cantidades de «(N rows)»
columna() { awk -F'|' -v h="$2" '{x=$0; gsub(/ /, "", x)} pide==2 {gsub(/ /, "", $c); print $c; exit} pide==1 {pide=2; next} {for (i=1; i<=NF; i++) {y=$i; gsub(/ /, "", y); if (y==h) {c=i; pide=1}}}' "$1"; }
despacho_ahora() { local c; c=$(docker ps --format '{{.Names}}' 2>/dev/null | grep '^notificaciones-' | head -1); [ -z "$c" ] || docker exec "$c" printenv NOTIFICACIONES_DESPACHO_HABILITADO 2>/dev/null; }

j_version() {
  local v; v=$(sed -n 1p "$1")
  grep -q 'base con #1001: true, base con el tramo 1: true, base con este pase: false' "$1" || { echo "PARAR: la base no es la que se espera; ver la tabla de la guia"; return; }
  [ "$v" = a2d579fdc ] || git -C repo diff --quiet a2d579fdc6 "$v" -- . ':!docs' 2> /dev/null || { echo "PARAR: lo desplegado es $v, y la guia espera a2d579fdc"; return; }
  [ ! -s ultimo-fallido ] && echo SEGUIR || echo "AVISAR: el ultimo despliegue tuvo un fallo anotado"
}
j_frenado() {
  local libres; libres=$(awk '/^\/|^overlay/ {gsub(/G/, "", $4); print $4+0; exit}' "$1")
  [ "$(grep -cxE 'inactive' "$1")" = 2 ] || { echo "PARAR: el despliegue automatico no quedo detenido"; return; }
  grep -qE 'GradleDaemon|gradlew' "$1" && { echo "PARAR: hay una construccion en marcha; esperar a que termine y repetir"; return; }
  [ "${libres:-0}" -ge 40 ] && echo SEGUIR || echo "PARAR: hay ${libres:-0} GB libres y hacen falta 40"
}
j_datos() {
  local mal="" avisa="" l que n asientos socios
  while IFS= read -r l; do
    que=$(sed 's/ *|.*//; s/^ *//' <<< "$l"); n=$(sed 's/.*| *//' <<< "$l")
    [[ $n =~ ^[0-9]+$ ]] || continue
    LEIDAS=$((${LEIDAS:-0} + 1)); [ "$n" = 0 ] && continue
    case $que in
      'mensajes en cola'*) # con el despacho ya encendido, la fila es trabajo normal: apagarlo dejaria TEST sin avisos
        if [ "$(despacho_ahora)" = true ]; then avisa="$avisa · $que: $n (el despacho ya esta encendido)"
          [ "$(valor_hoy NOTIFICACIONES_DESPACHO_HABILITADO)" != false ] || avisa="$avisa · pero en Coolify esta cargado en false: borrarlo antes de desplegar, o TEST queda sin avisos"
        elif [ "$(valor_hoy NOTIFICACIONES_DESPACHO_HABILITADO)" = false ]; then avisa="$avisa · $que: $n"
        else mal="$mal · $que: $n"; fi ;;
      'cuentas de desarrollo'* | 'cuotas acreditadas'* | 'representantes'*) avisa="$avisa · $que: $n" ;;
      *) mal="$mal · $que: $n" ;;
    esac
  done < <(grep -E '^[^|]+\| *[0-9]+$' "$1")
  [ "${LEIDAS:-0}" -ge 10 ] || { echo "PARAR: no se leyeron todas las cantidades"; return; }
  asientos=$(grep -o 'asientos=[a-z]*' "$1"); socios=$(grep -o 'socios=[a-z]*' "$1"); n=$(sed -n 's/^entregas sin asiento: //p' "$1")
  if [ "$asientos" != asientos=true ]; then
    [ "$n" = 0 ] || mal="$mal · asientos apagados y $n entregas sin asiento"
    [ "$(valor_hoy CONSUMO_DE_ASIENTOS_HABILITADO)" = true ] || mal="$mal · cargar CONSUMO_DE_ASIENTOS_HABILITADO=true en Coolify"
  fi
  [ "$socios" = socios=true ] || [ "$(valor_hoy CONSUMO_DE_SOCIOS_HABILITADO)" = true ] || mal="$mal · cargar CONSUMO_DE_SOCIOS_HABILITADO=true en Coolify"
  [ "${n:-x}" = 0 ] || avisa="$avisa · entregas sin asiento: ${n:-sin leer}"
  n=$(sed -n 's/^personas con rol CONTABILIDAD: //p' "$1"); [ "${n:-0}" -ge 2 ] || avisa="$avisa · personas de Contabilidad: ${n:-sin leer}"
  [ -z "$mal" ] || { echo "PARAR${mal/ ·/:}"; return; }
  [ -z "$avisa" ] && echo SEGUIR || echo "AVISAR${avisa/ ·/:}"
}
j_admins() { # suma de personas con los dos cargos de administrador
  local n; n=$(awk -F'|' '{gsub(/ /, "", $1)} $1=="SUPER_ADMIN" || $1=="ADMIN_PLATAFORMA" {n+=$2} END {print n+0}' "$1")
  [ "$n" -ge 2 ] && echo "AVISAR: que Sistemas revise esta lista de cargos" || echo "PARAR: hay $n administradores activos y hacen falta 2"
}
j_uno() { # se espera 0, o 1 con la persona de prueba
  local n; n=$(grep -xE '[0-9]+' "$1" | head -1); [ -n "$n" ] || { echo "PARAR: no se pudo leer"; return; }
  [ "$n" -le 1 ] && echo SEGUIR || echo "AVISAR: son $n"
}
j_filas() { # listas donde sin filas es lo normal, y con filas se avisa
  local n; n=$(filas_de "$1" | awk '{s+=$1; v=1} END {print v ? s+0 : "x"}'); [ "$n" != x ] || { echo "PARAR: no se pudo leer"; return; }
  grep -q ERROR "$1" && { echo "PARAR: la consulta dio error"; return; }
  [ "$n" = 0 ] && echo SEGUIR || echo "AVISAR: $n filas"
}
j_entregas304() {
  grep -qE 'ERROR|PARAR' "$1" && { echo PARAR; return; }; [ -n "$(filas_de "$1")" ] || { echo "PARAR: no se pudo leer"; return; }
  grep -q avisar "$1" && echo "AVISAR: hay entregas pagadas que el pase no completa" || echo SEGUIR
}
j_devoluciones() {
  local r; r=$(awk -F'|' '$1+0>=3 && $4 ~ /^ *[0-9]+ *$/ {n++; if ($1+0==3) e=$4+0; else if ($4+0!=0) m++} END {print n+0, m+0, e+0}' "$1")
  case $r in "4 0 0") echo SEGUIR ;; "4 0 "*) [ "$(docker exec "$(docker ps --format '{{.Names}}' | grep ^nucleo-financiero- | head -1)" printenv CONSUMO_DE_ASIENTOS_HABILITADO)" = true ] \
      && echo "AVISAR: esperan ${r##* } devoluciones" || echo "PARAR: esperan ${r##* } devoluciones y los asientos estan apagados; mira Tesoreria" ;;
    4\ *) echo "PARAR: hay devoluciones que no cuadran" ;; *) echo "PARAR: no se pudo leer" ;; esac
}
j_libro() {
  local r demo; r=$(awk -F'|' '{gsub(/ /, "", $1); gsub(/ /, "", $2)} $1 ~ /^(por_agregar|inversiones_y_rescates|compras_a_negocios|los_demas)$/ {a[$1]=$2; n++} END {print n+0, a["compras_a_negocios"]+0, a["los_demas"]+0, a["inversiones_y_rescates"]+0}' "$1")
  demo=$(sql -tAc "SELECT count(*) FROM nucleo_financiero.transaccion_billetera WHERE clave_idempotencia LIKE 'demo-%' AND asiento_contable_id IS NULL AND estado IN ('APLICADA', 'REVERSADA') AND tipo IN ('APORTE_A_GRUPO', 'COBERTURA_GARANTIA', 'ENTREGA_DE_FONDO')" < /dev/null)
  case $r in "4 0 0 0") echo SEGUIR ;; "4 0 0 "* | "4 0 13 "*) { [ "$(cut -d' ' -f3 <<< "$r")" = 0 ] || [ "$demo" = 13 ]; } && { [ "${r##* }" = 0 ] && echo SEGUIR || echo "AVISAR: inversiones y rescates sin asiento: ${r##* }"; } || echo "PARAR: hay movimientos sin asiento que no son de la demostracion" ;;
    "4 0 1 0") [ "$(sql -tAc "SELECT count(*) || '|' || count(*) FILTER (WHERE tipo = 'RECARGA' AND estado = 'APLICADA' AND (ocurrida_en AT TIME ZONE 'America/La_Paz')::date = DATE '2026-12-08') FROM nucleo_financiero.transaccion_billetera WHERE asiento_contable_id IS NULL AND estado IN ('APLICADA', 'REVERSADA')" < /dev/null)" = '1|1' ] \
      && echo "AVISAR: una recarga de prueba del 8/12 sin asiento, aceptada por el dueno el 30/12. No cerrar ningun dia contable hasta regularizarla" || echo "PARAR: hay movimientos sin asiento" ;;
    4\ *) echo "PARAR: hay movimientos sin asiento" ;; *) echo "PARAR: no se pudo leer" ;; esac
}
j_retiros() {
  local n; [ -n "$(filas_de "$1")" ] || { echo "PARAR: no se pudo leer"; return; }
  n=$(awk -F'|' '$1 ~ /AUTORIZADA|EN_PROCESO/ {s+=$6} END {print s+0}' "$1"); [ "$n" = 0 ] || { echo "PARAR: $n retiros sin el saldo apartado"; return; }
  [ "$(filas_de "$1")" = 0 ] && echo SEGUIR || echo "AVISAR: hay retiros sin terminar"
}
j_sin_aporte() {
  local n; n=$(columna "$1" reembolsos_sin_aporte); [ -n "$n" ] || { echo "PARAR: no se pudo leer"; return; }
  [ "$n" = 0 ] && echo SEGUIR || echo "PARAR: $n reembolsos sin su aporte; avisar a E11"
}
j_colas() {
  local r c; r=$(tail -n 2 "$1" | head -1); c=$(tail -n 1 "$1"); [[ $r$c =~ ^[0-9]+$ ]] || { echo "PARAR: no se pudieron leer las colas"; return; }
  [ "$r$c" = 00 ] && echo SEGUIR || echo "AVISAR: apartados sin reprocesar: $r reembolsos y $c comisiones"
}
j_incompatibles() {
  local s1 s2 n; read -r s1 s2 _ <<< "$(filas_de "$1" | paste -sd' ')"; n=$(columna "$1" administradores_de_accesos)
  [ -n "$s2" ] && [ -n "$n" ] || { echo "PARAR: no se pudo leer"; return; }
  [ "$s2" = 0 ] || { echo "PARAR: S2 no esta vacia"; return; }
  [ "$n" -ge 2 ] || { echo "PARAR: hay $n personas que administran accesos y hacen falta 2"; return; }
  [ "$(columna "$1" ve_todas_las_filas)" = t ] || { echo "PARAR: S4 no dice t"; return; }
  mv respaldos/funciones-incompatibles.nueva respaldos/funciones-incompatibles.txt || { echo "PARAR: no se pudo guardar la lista"; return; } # con PARAR queda la anterior
  [ "$s1" = 0 ] && echo SEGUIR || echo "AVISAR: $s1 filas en S1; se corrige desde el backoffice"
}
j_modelo() { { grep -q 'modelo A: true' "$1" || [ "$(valor_hoy MODELO_A_HABILITADO)" = true ]; } && echo "PARAR: borrar MODELO_A_HABILITADO en Coolify" || echo SEGUIR; }
j_memoria_kafka() { [ "$(tail -n 1 "$1")" -ge 1610612736 ] 2>/dev/null && echo SEGUIR || echo "PARAR: Kafka tiene menos memoria de la necesaria"; }
j_respaldo() {
  local a b; a=$(sed -n 's/^pasanaku|//p' "$1"); b=$(sed -n 's/^prueba_respaldo|//p' "$1")
  grep -qx 'RESTAURA BIEN' "$1" && [ -n "$a" ] && [ "$a" = "$b" ] && echo SEGUIR || echo "PARAR: el respaldo no sirve. No seguir"
}
j_guiones() { grep -qx inactive "$1" && [ "$(grep -c '^igual ' "$1")" = 6 ] && grep -qx 1 "$1" && grep -qx SEGUIR "$1" && echo SEGUIR || echo "PARAR: los guiones no quedaron como los del pase"; }
j_seis() { [ "$(grep -c '^igual ' "$1")" = 6 ] && echo SEGUIR || echo "PARAR: no son los guiones de test"; }
j_desplegado() { # detras de «listo en» el guion escribe una linea por servicio: vale el ultimo RESULTADO, no la ultima linea
  local s fin; fin=$(tail -n 400 logs/autodespliegue.log | grep -E '^\[[^]]*\] (listo en|SIN DESPLEGAR|FALLA|ALERTA) ' | tail -1)
  s=$(git -C repo ls-remote origin refs/heads/test 2>/dev/null | cut -c1-7); [ -n "$s" ] || s=$(cut -c1-7 ultimo-construido)
  [ "$(cut -c1-7 ultimo-construido)" = "$s" ] && [[ $fin == *"] listo en $s"* ]] && echo SEGUIR || echo "PARAR: no termino en «listo en $s», sino en «${fin:-sin resultado}». No abrir la entrada"
}
j_grupos() {
  local a b; a=$(filas_de respaldos/grupos-antes-del-pase.txt | awk '{s+=$1} END {print s+0}'); b=$(filas_de respaldos/grupos-despues-del-pase.txt | awk '{s+=$1; v=1} END {print v ? s : "x"}')
  [ "$b" != x ] || { echo "PARAR: no se pudo leer"; return; }; [ "$b" -le "$a" ] && echo SEGUIR || echo "AVISAR: antes $a filas y ahora $b; avisar a E15"
}
j_paginas() {
  grep -E 'unhealthy|starting|Restarting' "$1" | grep -qv '^alarmas-' && { echo "PARAR: hay servicios que todavia no estan sanos"; return; }
  [ "$(grep -c '^200 http' "$1")" = 4 ] && grep -q '^401 sin sesion' "$1" && echo SEGUIR || echo "PARAR: alguna pagina no contesta bien"
}
j_dos_ceros() { [ "$(paste -sd' ' "$1")" = "0 0" ] && echo SEGUIR || echo "PARAR: hay canales sin su cola de error"; }
j_descargos() { grep -q '^ROLLBACK' respaldos/descargos-despues-del-pase.txt || { echo "PARAR: no se pudo leer"; return; }; grep -q SE_ANULA respaldos/descargos-despues-del-pase.txt && echo "PARAR: quedan recargos por anular; esperar 15 minutos y repetir" || echo SEGUIR; }
j_alarma() {
  grep -qx healthy "$1" || { echo "PARAR: el servicio de alarmas no esta sano"; return; }
  grep -qE '\| *t *$' "$1" && echo SEGUIR || echo "PARAR: falta que alguien de Sistemas vea la alarma en su campana y la marque como leida; despues, repetir"
}
j_interruptores() {
  local n; n=$(grep -cE 'segundo-factor|consumo-de-' "$1"); [ "$n" -ge 4 ] || { echo "PARAR: no se leyeron los interruptores"; return; }
  grep -E 'segundo-factor|consumo-de-' "$1" | grep -v '=true$' > /dev/null && { echo "PARAR: hay uno apagado que tiene que estar encendido"; return; }
  grep -E 'modelo-a|dinero-real|retiros\.habilitados|doble-local|entrega-reenvio' "$1" | grep -v '=false$' > /dev/null && { echo "PARAR: hay uno encendido que tiene que estar apagado"; return; }; echo SEGUIR
}
j_topes() {
  local bajo vistos
  [ "$(wc -l < "$1")" = 1 ] && grep -qE '^/identidad-.* cpu=2000000000 memoria=1073741824 reinicios=[0-9]+$' "$1" || { echo "PARAR: identidad no tiene sus topes"; return; }
  sin_marca() { sed -nE 's#^/?([a-z-]+[a-z])(-[a-z0-9]{20,}(-[0-9]+)?)? cpu=([0-9]+) memoria=([0-9]+).*#\1 \4 \5#p' "$1"; }
  bajo=$(awk 'NR==FNR {C[$1]=$2; M[$1]=$3; next} $1 in C {n++; if (($2>0 && $2<C[$1]) || ($3>0 && $3<M[$1])) print $1} END {if (n<17) print "se compararon solo " n+0}' <(sin_marca respaldos/topes-antes.txt) <(sin_marca respaldos/topes-despues.txt) | paste -sd' ')
  [ -z "$bajo" ] || { echo "PARAR: tienen menos que antes, o no se pudo comparar: $bajo"; return; }
  [ -s respaldos/reinicios-ahora.txt ] || { echo "PARAR: no se pudo leer cuantas veces se reinicio cada contenedor"; return; }
  bajo=$(reinicios_nuevos respaldos/reinicios-base.txt respaldos/reinicios-ahora.txt)
  cp respaldos/reinicios-ahora.txt respaldos/reinicios-base.txt # ya se conto: al repetir, frena solo si vuelve a pasar
  # quedan anotados desde «desplegar», por servicio: el nombre del contenedor cambia al redesplegar
  sed -nE 's/^PARAR: (.*) se reinicio ([0-9]+) veces$/\1|\2/p' <<< "$bajo" | sed -E 's/-[a-z0-9]+-[0-9]+\|/|/' >> respaldos/reinicios-vistos.txt
  vistos=$(awk -F'|' '{n[$1]+=$2} END {for (s in n) print n[s] " " s}' respaldos/reinicios-vistos.txt | sort -rn | paste -sd';' | sed 's/;/; /g')
  if grep -qE '(^|; )([2-9]|[0-9]{2,}) ' <<< "$vistos"; then echo "PARAR: un servicio se reinicio dos veces o mas desde «desplegar»: $vistos. No se borra repitiendo: avisar a la orquestadora"
  elif grep -q '^PARAR' <<< "$bajo"; then echo "PARAR: $(sed -n 's/^PARAR: //p' <<< "$bajo" | paste -sd';'). Avisar; repetir «confirmar» en 15 minutos"
  elif [ -n "$bajo$vistos" ]; then echo "AVISAR: ${vistos:+reinicios desde «desplegar»: $vistos. }$(sed 's/^AVISAR: //' <<< "$bajo" | paste -sd';')"; else echo SEGUIR; fi
}
reinicios_nuevos() { # antes · ahora: cada contenedor contra su cuenta anterior, por su identificador; uno recreado empieza de cero
  awk -F'|' -v p="^/(aportaya|gateway|alarmas|prometheus|otel-collector|grafana|backoffice|web|movil|portal-socios|$(ls repo/servicios | paste -sd'|'))-" \
    -v viejos="$(awk -F'|' '$4 ~ /^(exited|dead|created)$/ {printf " %s ", $1}' respaldos/reinicios-antes.txt 2> /dev/null)" ' # los que ya estaban detenidos antes del pase no cuentan
    FILENAME==ARGV[1] {b[$1]=$3; next} {mio=($2 ~ p); n=$3-b[$1]; c=substr($2, 2)}
    n>0 {print (mio ? "PARAR" : "AVISAR") ": " c " se reinicio " n " veces"}
    {s=c; sub(/-[a-z0-9]+-[0-9]+$/, "", s)} $4 ~ /^(exited|dead|created)$/ {if (mio && !index(viejos, " " $1 " ")) {q[s]=c " (" $4 ", salida " $5 ")"; if ($5!="0" || (s !~ /^aportaya-/ && !(s=="grafana-archivos" && $4=="exited"))) m[s]=1}; next} {anda[s]=1}
    mio && $4!="healthy" && $4!="running" {print "PARAR: " c " no esta sano (" $4 ")"}
    END {for (s in m) if (!(s in anda)) print "PARAR: esta detenido " q[s]}' "$([ -s "$1" ] && echo "$1" || echo /dev/null)" "$2"
}
dinero_leido() { [ "$(tail -n 1 "$1" 2> /dev/null)" = 'leido|entero' ]; }
dinero_que() { awk -F'|' '$1!="leido" {n[$2]++} END {for (q in n) print n[q] " " q}' "$@" | sort | paste -sd';' | sed 's/;/; /g'; } # cantidades, sin identificadores
dinero_nuevo() { awk -F'|' 'FILENAME==ARGV[1] {v[$1]=1; next} $1!="leido" && !($1 in v)' "$1" "$2"; } # por clave, no por cantidad
j_dinero_antes() {
  dinero_leido "$1" || { echo "PARAR: no se pudieron leer las filas de dinero"; return; }
  [ "$(wc -l < "$1")" = 1 ] && echo SEGUIR || echo "AVISAR: ya estan asi hoy, antes del pase, y no lo frenan: $(dinero_que "$1"). Avisar a Contabilidad y a E11"
}
j_dinero_al_cerrar() {
  local n; dinero_leido "$1" && dinero_leido respaldos/dinero-antes.txt || { echo "PARAR: no se pudieron leer las filas de dinero"; return; }
  n=$(dinero_nuevo respaldos/dinero-antes.txt "$1"); [ -z "$n" ] && echo SEGUIR || echo "AVISAR: aparecieron entre preparar y cerrar, con la version de antes: $(dinero_que <<< "$n")"
}
j_dinero() {
  local n; dinero_leido "$1" && dinero_leido respaldos/dinero-al-cerrar.txt || { echo "PARAR: no se pudieron leer las filas de dinero, o no estan las de antes de cerrar"; return; }
  ( umask 077; dinero_nuevo respaldos/dinero-al-cerrar.txt "$1" > respaldos/dinero-nuevo.txt; dinero_nuevo respaldos/dinero-nuevo.txt "$1" > respaldos/dinero-viejo.txt )
  [ ! -s respaldos/dinero-nuevo.txt ] || { echo "PARAR: dinero que no cuadra y es NUEVO desde el cierre: $(dinero_que respaldos/dinero-nuevo.txt). Avisar a la orquestadora"; return; }
  [ ! -s respaldos/dinero-viejo.txt ] && echo SEGUIR || echo "AVISAR: ya estaba asi antes de cerrar, sigue sin explicar: $(dinero_que respaldos/dinero-viejo.txt)"
}
j_correos() {
  local n; n=$(columna "$1" superusuarios_sin_correo_confirmado); [[ $n =~ ^[0-9]+$ ]] || { echo "PARAR: no se pudo leer"; return; }
  [ "$n" = 0 ] && echo SEGUIR || echo "AVISAR: $n superusuarios sin correo confirmado. Tienen que confirmarlo antes de «confirmar», que con eso da PARAR"
}
j_cargos() {
  grep -qx IGUAL "$1" && { echo SEGUIR; return; }
  tocada && echo "PARAR: cambio un cargo y el pase ya cambio la base. No repetir «preparar»: avisar a la orquestadora" \
    || echo "PARAR: cambio un cargo despues de «preparar». Avisar, repetir «bash pase/pase.sh preparar» y, con SEGUIR, «bash pase/pase.sh desplegar»"
}
j_ultimo_cero() { grep -qx 'salida 0' "$1" && [ "$(tail -n 1 "$1")" = 0 ] && echo SEGUIR || echo "PARAR: quedaron mensajes apartados"; }
j_llaves() {
  local h; h=$(grep -xE '[0-9a-f]{12}' "$1"); [ "$(wc -l <<< "$h")" = 2 ] && [ "$(sort -u <<< "$h" | wc -l)" = 1 ] || { echo "PARAR: falta la llave de contacto, o no es la misma en los dos servicios"; return; }
  [ "$(columna "$1" superusuarios_sin_correo_confirmado)" = 0 ] && echo SEGUIR || echo "PARAR: hay superusuarios que no recibirian los avisos"
}
j_vuelta() { grep -m1 '^PARAR: ' "$1" && return; grep -qx 'RESTAURA BIEN' "$1" && [ "$(grep -cx 'ALTER DATABASE' "$1")" = 2 ] && echo SEGUIR || echo "PARAR: la base no volvio. No abrir nada y avisar"; }
j_cuentas() { grep -qE 'ERROR|SIN ARCHIVO' "$1" && { echo "PARAR: falta alguna cuenta de servicio"; return; }; grep -qE '^\[cuentas\] creadas: [0-9]+' "$1" && echo SEGUIR || echo "PARAR: el guion de cuentas no llego al final"; }
j_cuentas_nuevas() { grep -q ERROR "$1" && { echo "PARAR: el guion de cuentas dio error"; return; }; [ "$(grep -c '^archivo ' "$1")" = 2 ] && echo SEGUIR || echo "PARAR: falta la cuenta de notificaciones o la de alarmas"; }
j_dos() { local n; n=$(grep -xE '[0-9]+' "$1" | tail -1); [ "${n:-0}" -ge 2 ] && echo SEGUIR || echo "AVISAR: hay ${n:-0} personas y hacen falta 2 distintas"; }
j_precalentamiento() { grep -q 'listo en el intento' "$1" && echo SEGUIR || echo "AVISAR: no quedo listo; mirar el freno 2"; }
j_vacias() { # todas las consultas tienen que volver sin filas
  local n; n=$(filas_de "$1" | awk '{s+=$1; v=1} END {print v ? s+0 : "x"}'); [ "$n" != x ] || { echo "PARAR: no se pudo leer"; return; }
  [ "$n" = 0 ] && echo SEGUIR || echo "PARAR: $n filas; se miran en el servidor y se avisa"
}
# La ultima fila del diagnostico del tarifario: resultado | tarifarios_que_rigen | faltan | cobran | para_confirmar
tarifario() { # archivo · antes|despues
  local r rigen faltan cobran codigo otras
  r=$(grep -E '^ *(SEGUIR|PARAR) *\|' "$1" | tail -1 | tr -d ' '); [ -n "$r" ] || { echo "PARAR: no se pudo leer"; return; }
  IFS='|' read -r _ rigen faltan cobran codigo <<< "$r"
  [ "$rigen" = 1 ] || { echo "PARAR: tiene que haber un tarifario general vigente y hay ${rigen:-ninguno}"; return; }
  otras=$(awk -F'|' '{gsub(/ /, "")} $1=="FRENA" && !($2=="1" && $4=="COMPRA_A_ALIADO") {n++} END {print n+0}' "$1")
  if [ "$faltan" != 0 ]; then
    { [ "$2" = antes ] && [ "$otras" = 0 ] && grep -qE '^ *FRENA' "$1"; } || { echo "PARAR: hay operaciones sin tarifa; se publica una version nueva del tarifario antes de seguir"; return; }
  fi
  if [ "$cobran" != 0 ] && [ "$codigo" != "${TARIFA_CONFIRMADA:-}" ]; then
    [ "$2" = antes ] && { echo "PARAR: hay $cobran tarifas que cobran; una persona las mira y repite con TARIFA_CONFIRMADA=$codigo"; return; }
    echo "AVISAR: hay $cobran tarifas que cobran, sin confirmar; codigo $codigo"; return
  fi
  [ "$faltan" = 0 ] && echo SEGUIR || echo "AVISAR: falta la tarifa de COMPRA_A_ALIADO; la cargan los datos iniciales y se mira al desplegar"
}
j_tarifario_antes() { tarifario "$1" antes; }
j_tarifario_despues() { tarifario "$1" despues; }
