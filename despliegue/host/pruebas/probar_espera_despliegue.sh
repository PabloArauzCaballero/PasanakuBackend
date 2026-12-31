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
  ps) [ -e "$DOBLE/sin-contenedores" ] || echo c1; exit 0 ;;
  inspect)
    m=$(($(cat "$DOBLE/m" 2>/dev/null || echo 0) + 1))
    echo "$m" >"$DOBLE/m"
    [ -e "$DOBLE/s$m" ] && cp "$DOBLE/s$m" "$DOBLE/salud"
    grep -q colgado "$DOBLE/salud" 2>/dev/null && exec sleep 30
    cat "$DOBLE/salud" 2>/dev/null || echo "/api-1 running healthy 0 unless-stopped"
    exit 0 ;;
esac
n=$(($(cat "$DOBLE/n" 2>/dev/null || echo 0) + 1))
echo "$n" >"$DOBLE/n"
[ -e "$DOBLE/r$n" ] && cp "$DOBLE/r$n" "$DOBLE/ultima"
grep -q colgado "$DOBLE/ultima" 2>/dev/null && exec sleep 30
cat "$DOBLE/ultima" 2>/dev/null
FALSO
chmod +x "$T/bin/docker"
# macOS no trae `timeout`: un doble con la misma salida (124) al vencer.
command -v timeout >/dev/null || cat >"$T/bin/timeout" <<'FALSO'
#!/usr/bin/env bash
exec perl -e '$s=shift; $p=fork; if(!$p){exec @ARGV} $SIG{ALRM}=sub{kill "TERM",$p; waitpid $p,0; exit 124}; alarm $s; waitpid $p,0; exit($?>>8)' "$@"
FALSO
[ ! -e "$T/bin/timeout" ] || chmod +x "$T/bin/timeout"
FALLOS=0
caso() { # descripcion salida_esperada texto respuesta...
  local d=$1 rc=$2 texto=$3 i=0 r salida obtenido
  shift 3
  rm -f "$T"/r* "$T"/s[0-9]* "$T/n" "$T/m" "$T/ultima" "$T/salud" "$T/sin-contenedores"
  [ -z "${SIN_CONTENEDORES:-}" ] || : >"$T/sin-contenedores"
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
caso "todo terminado" 0 "despliegues terminados" 'D 6 13 finished\nD 7 20 finished\nLEIDO\n'
caso "encolado, en curso y despues terminado" 0 "despliegues terminados" \
  'D 6 13 queued\nLEIDO\n' 'D 6 13 in_progress\nLEIDO\n' 'D 6 13 finished\nLEIDO\n'
echo "== limite"
caso "uno termina y el otro sigue: no alcanza" 0 "despliegues terminados" \
  'D 6 13 finished\nD 7 20 in_progress\nLEIDO\n' 'D 6 13 finished\nD 7 20 finished\nLEIDO\n'
caso "una lectura fallida en el medio no corta la espera" 0 "despliegues terminados" \
  'D 6 13 in_progress\nLEIDO\n' 'PHP Fatal error\n' 'D 6 13 finished\nLEIDO\n'
TOPE=1 caso "vencido el tope" 1 "vencio el tope de 1 s (app 13: in_progress)" 'D 6 13 in_progress\nLEIDO\n'
TOPE=1 caso "no se encolo nada" 1 "no encolo ningun despliegue" 'LEIDO\n'
echo "== invalido"
caso "failed" 1 "Coolify termino mal (app 13: failed)" 'D 6 13 failed\nD 7 20 finished\nLEIDO\n'
caso "cancelado" 1 "cancelled-by-user" 'D 6 13 cancelled-by-user\nLEIDO\n'
TOPE=1 caso "la cola no se puede leer" 1 "no se pudo leer la cola de Coolify" 'PHP Fatal error\n'
TOPE=1 caso "respuesta cortada sin el final" 1 "no se pudo leer la cola" 'D 6 13 finished\n'
echo "== salud de los contenedores"
FIN='D 6 13 finished\nLEIDO\n'
SALUD='/api-1_running_starting_0_unless-stopped /api-1_running_healthy_0_unless-stopped' \
  caso "espera a que pase de starting a healthy" 0 "despliegues terminados" "$FIN"
SALUD='/esquema-1_exited_ninguna_0_no' caso "el trabajo de una vez termino en 0" 0 "despliegues terminados" "$FIN"
SALUD='/api-1_running_ninguna_0_unless-stopped' caso "corriendo sin healthcheck" 0 "despliegues terminados" "$FIN"
SALUD='/api-1_running_unhealthy_0_unless-stopped' TOPE=1 \
  caso "unhealthy hasta vencer el tope" 1 "contenedores sin sanar (api-1: running unhealthy 0)" "$FIN"
SALUD='/api-1_exited_ninguna_0_unless-stopped' TOPE=1 caso "un servicio detenido no es sano aunque salga en 0" 1 "api-1: exited" "$FIN"
SIN_CONTENEDORES=1 TOPE=1 caso "finished sin ningun contenedor" 1 "app 13: sin contenedores a la vista" "$FIN"
SALUD='/esquema-1_exited_ninguna_3_no' caso "el esquema salio con 3" 1 "contenedores mal despues del despliegue (esquema-1: exited ninguna 3)" "$FIN"
echo "== docker colgado"
COLGADO=1 caso "la cola no contesta: FALLA sin esperar el tope" 1 "Coolify no contesto en 1 s" 'colgado'
SALUD=colgado COLGADO=1 caso "inspect no contesta" 1 "docker no contesto en 1 s" "$FIN"

salida=$(bash "$GUION" --esperar-despliegues 'x; rm' 2>&1)
if [ $? = 2 ]; then echo "PASS un id que no es numero se rechaza"; else
  echo "FAIL id invalido: $salida"
  FALLOS=$((FALLOS + 1))
fi

echo "fallos: $FALLOS"
[ "$FALLOS" = 0 ]
