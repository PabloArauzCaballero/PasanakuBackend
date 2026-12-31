#!/usr/bin/env bash
# La espera del despliegue del guion REAL, con un `docker` falso en el PATH que contesta como la cola de Coolify (doble
# declarado). No toca Docker ni la red: corre en cualquier maquina.
#
#   despliegue/host/pruebas/probar_espera_despliegue.sh
set -uo pipefail
GUION=$(cd "$(dirname "$0")/.." && pwd)/reconstruir-si-cambio.sh
T=$(mktemp -d)
trap 'rm -rf "$T"' EXIT
mkdir "$T/bin"
# Cada consulta a la cola lee la respuesta siguiente ($T/r1, r2...) y cada `inspect` la suya ($T/s1, s2...); la ultima
# se repite. `colgado` hace que no conteste nunca.
cat >"$T/bin/docker" <<'FALSO'
#!/usr/bin/env bash
case $1 in
  ps) # solo devuelve el contenedor si alguna de sus etiquetas es la que se filtra
    for a in "$@"; do
      case $a in label=*) grep -qxF -- "${a#label=}" "$DOBLE/etiquetas" && echo c1 ;; esac
    done
    exit 0 ;;
  inspect)
    m=$(($(cat "$DOBLE/m" 2>/dev/null || echo 0) + 1))
    echo "$m" >"$DOBLE/m"
    [ -e "$DOBLE/s$m" ] && cp "$DOBLE/s$m" "$DOBLE/salud"
    grep -q sordo "$DOBLE/salud" 2>/dev/null && { trap '' TERM; exec sleep 30; }
    grep -q colgado "$DOBLE/salud" 2>/dev/null && exec sleep 30
    cat "$DOBLE/salud" 2>/dev/null || echo "/api-1 running healthy 0 unless-stopped"
    exit 0 ;;
esac
n=$(($(cat "$DOBLE/n" 2>/dev/null || echo 0) + 1))
echo "$n" >"$DOBLE/n"
[ -e "$DOBLE/r$n" ] && cp "$DOBLE/r$n" "$DOBLE/ultima"
grep -q sordo "$DOBLE/ultima" 2>/dev/null && { trap '' TERM; exec sleep 30; }
grep -q colgado "$DOBLE/ultima" 2>/dev/null && exec sleep 30
cat "$DOBLE/ultima" 2>/dev/null
FALSO
chmod +x "$T/bin/docker"
# macOS no trae `timeout`: un doble con la misma salida (124) al vencer.
command -v timeout >/dev/null || cat >"$T/bin/timeout" <<'FALSO'
#!/usr/bin/env bash
exec perl -e '$k=0; if($ARGV[0] eq "-k"){shift; $k=shift} $s=shift; $p=fork; if(!$p){exec @ARGV}
$SIG{ALRM}=sub{die "t\n"}; eval{alarm $s; waitpid $p,0; $rc=$?>>8; alarm 0}; exit $rc unless $@;
kill "TERM",$p; eval{alarm $k; waitpid $p,0; alarm 0}; exit 124 unless $@; kill "KILL",$p; waitpid $p,0; exit 137' -- "$@"
FALSO
[ ! -e "$T/bin/timeout" ] || chmod +x "$T/bin/timeout"
FALLOS=0
caso() { # descripcion salida_esperada texto respuesta...
  local d=$1 rc=$2 texto=$3 i=0 r salida obtenido
  shift 3
  rm -f "$T"/r* "$T"/s[0-9]* "$T/n" "$T/m" "$T/ultima" "$T/salud" "$T/etiquetas"
  # Las etiquetas que Coolify 4.7.13 pone en el servidor (no lleva coolify.applicationId).
  printf '%s\n' coolify.managed=true coolify.type=application coolify.name=api-1 coolify.version=4.7.13 >"$T/etiquetas"
  for r in ${UUIDS-uuidapi uuidweb}; do echo "coolify.applicationUuid=$r" >>"$T/etiquetas"; done
  i=0; for r in ${SALUD:-}; do i=$((i + 1)); tr '_' ' ' <<<"$r" >"$T/s$i"; done; i=0
  for r in "$@"; do i=$((i + 1)); printf '%b' "$r" >"$T/r$i"; done
  salida=$(PATH="$T/bin:$PATH" DOBLE=$T APORTAYA_TOPE_DESPLIEGUE=${TOPE:-20} APORTAYA_SONDEO_DESPLIEGUE=0 APORTAYA_TOPE_DOCKER=${COLGADO:-60} \
    bash "$GUION" --esperar-despliegues 5 2>&1)
  obtenido=$?
  if [ "$obtenido" = "$rc" ] && grep -qF -- "$texto" <<<"$salida"; then
    echo "PASS $d"
  else
    echo "FAIL $d (salida $obtenido: $salida)"
    FALLOS=$((FALLOS + 1))
  fi
}

echo "== correcto"
caso "todo terminado" 0 "despliegues terminados" 'D 6 13 finished uuidapi\nD 7 20 finished uuidweb\nLEIDO\n'
caso "encolado, en curso y despues terminado" 0 "despliegues terminados" \
  'D 6 13 queued uuidapi\nLEIDO\n' 'D 6 13 in_progress uuidapi\nLEIDO\n' 'D 6 13 finished uuidapi\nLEIDO\n'
echo "== limite"
caso "uno termina y el otro sigue: no alcanza" 0 "despliegues terminados" \
  'D 6 13 finished uuidapi\nD 7 20 in_progress uuidweb\nLEIDO\n' 'D 6 13 finished uuidapi\nD 7 20 finished uuidweb\nLEIDO\n'
caso "una lectura fallida en el medio no corta la espera" 0 "despliegues terminados" \
  'D 6 13 in_progress uuidapi\nLEIDO\n' 'PHP Fatal error\n' 'D 6 13 finished uuidapi\nLEIDO\n'
TOPE=1 caso "vencido el tope" 1 "vencio el tope de 1 s (app 13: in_progress)" 'D 6 13 in_progress uuidapi\nLEIDO\n'
TOPE=1 caso "no se encolo nada" 1 "no encolo ningun despliegue" 'LEIDO\n'
echo "== invalido"
caso "failed" 1 "Coolify termino mal (app 13: failed)" 'D 6 13 failed uuidapi\nD 7 20 finished uuidweb\nLEIDO\n'
caso "cancelado" 1 "cancelled-by-user" 'D 6 13 cancelled-by-user uuidapi\nLEIDO\n'
TOPE=1 caso "la cola no se puede leer" 1 "no se pudo leer la cola de Coolify" 'PHP Fatal error\n'
TOPE=1 caso "respuesta cortada sin el final" 1 "no se pudo leer la cola" 'D 6 13 finished uuidapi\n'
echo "== salud de los contenedores"
FIN='D 6 13 finished uuidapi\nLEIDO\n'
SALUD='/api-1_running_starting_0_unless-stopped /api-1_running_healthy_0_unless-stopped' \
  caso "espera a que pase de starting a healthy" 0 "despliegues terminados" "$FIN"
SALUD='/esquema-1_exited_ninguna_0_no' caso "el trabajo de una vez termino en 0" 0 "despliegues terminados" "$FIN"
SALUD='/api-1_running_ninguna_0_unless-stopped' caso "corriendo sin healthcheck" 0 "despliegues terminados" "$FIN"
SALUD='/api-1_running_unhealthy_0_unless-stopped' TOPE=1 \
  caso "unhealthy hasta vencer el tope" 1 "contenedores sin sanar (api-1: running unhealthy 0)" "$FIN"
SALUD='/api-1_exited_ninguna_0_unless-stopped' TOPE=1 caso "un servicio detenido no es sano aunque salga en 0" 1 "api-1: exited" "$FIN"
UUIDS='' TOPE=1 caso "etiqueta ausente: solo las demas etiquetas de Coolify" 1 "app uuidapi: sin contenedores con su etiqueta" "$FIN"
UUIDS=otra TOPE=1 caso "contenedores de otra aplicacion no cuentan" 1 "app uuidapi: sin contenedores" "$FIN"
UUIDS=uuidapi TOPE=1 caso "de dos aplicaciones, una sin la etiqueta" 1 "app uuidweb: sin contenedores" \
  'D 6 13 finished uuidapi\nD 7 20 finished uuidweb\nLEIDO\n'
TOPE=1 caso "aplicacion sin uuid" 1 "app -: sin contenedores" 'D 6 13 finished -\nLEIDO\n'
SALUD='/esquema-1_exited_ninguna_3_no' caso "el esquema salio con 3" 1 "contenedores mal despues del despliegue (esquema-1: exited ninguna 3)" "$FIN"
echo "== docker colgado"
COLGADO=1 caso "la cola no contesta: FALLA sin esperar el tope" 1 "Coolify no contesto en 1 s" 'colgado'
SALUD=colgado COLGADO=1 caso "inspect no contesta" 1 "docker no contesto en 1 s" "$FIN"
COLGADO=1 caso "ignora el TERM: se mata y cuenta igual (137)" 1 "Coolify no contesto en 1 s" 'sordo'
SALUD=sordo COLGADO=1 caso "inspect ignora el TERM" 1 "docker no contesto en 1 s" "$FIN"
# La lectura del CORS corre antes que nada y con el candado tomado: se ejercita la funcion real del guion.
cors() { # respuesta esperado_rc esperado_texto descripcion
  rm -f "$T"/r* "$T/n" "$T/ultima"
  printf '%b' "$1" >"$T/r1"
  local salida rc
  salida=$(PATH="$T/bin:$PATH" DOBLE=$T bash -c "TOPE_DOCKER=1; $(sed -n '/^con_tope() {/,/^}/p;/^leer_cors_de_coolify() {/,/^}/p' "$GUION"); leer_cors_de_coolify")
  rc=$?
  if [ "$rc" = "$2" ] && [ "$salida" = "$3" ]; then echo "PASS $4"; else
    echo "FAIL $4 (salida $rc: $salida)"
    FALLOS=$((FALLOS + 1))
  fi
}
cors 'VALOR=https://sitio.invalid\n' 0 "VALOR=https://sitio.invalid" "CORS: se lee el valor"
cors 'colgado' 124 "" "CORS colgado: sin valor"
cors 'sordo' 124 "" "CORS que ignora el TERM: sin valor"

salida=$(bash "$GUION" --esperar-despliegues 'x; rm' 2>&1)
if [ $? = 2 ]; then echo "PASS un id que no es numero se rechaza"; else
  echo "FAIL id invalido: $salida"
  FALLOS=$((FALLOS + 1))
fi

echo "fallos: $FALLOS"
[ "$FALLOS" = 0 ]
