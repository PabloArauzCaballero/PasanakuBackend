#!/usr/bin/env bash
# REV-B8 §1: guardia en tres niveles + los 9 mutantes de REV-B7 reconstruidos por el revisor (sin el banco de B10)
source "$(dirname "$0")/lib.sh"
K=$SB/kong; rm -rf "$K"; cp -R "$R/despliegue/kong" "$K"
M=aportaya/kong:revb8-mut
{
echo "# REV-B8 §1 guardia, tres niveles, Kong 3.9.1 real — $(date -u +%FT%TZ)"
echo "## correcto"
arrancar "prod sin args (kong.desplegado.yml)" aportaya/kong:revb8 produccion arranca
arrancar "prod sin args, SIN la variable" aportaya/kong:revb8 AUSENTE arranca
echo "## limite"
arrancar "imagen TEST, SIN la variable" aportaya/kong:revb8-test AUSENTE no
arrancar "imagen TEST, entorno test" aportaya/kong:revb8-test test arranca
arrancar "imagen TEST, entorno vacio" aportaya/kong:revb8-test "" no
for e in PRODUCCION Test TEST Local " test" "test " produccion; do arrancar "imagen TEST" aportaya/kong:revb8-test "$e" no; done
arrancar "imagen local, entorno local" aportaya/kong:revb8-local local arranca
arrancar "imagen local, SIN la variable" aportaya/kong:revb8-local AUSENTE no
echo "## invalido: 9 mutantes de REV-B7 construidos de verdad (copia de despliegue/kong en el scratchpad)"
mut() { # mut <id> -> construye $M como el mutante
  docker image rm -f $M >/dev/null 2>&1
  case "$1" in
    R7-1) printf 'kong-produccion:\n\tdocker build -q -f %s/Dockerfile --build-arg CONFIG=kong.test.yml -t %s %s\n' "$K" "$M" "$K" > "$SB/Makefile"; make -s -f "$SB/Makefile" kong-produccion ;;
    R7-2) printf 'services:\n  gateway:\n    image: %s\n    build:\n      context: %s\n      args:\n        CONFIG: kong.test.yml\n' "$M" "$K" > "$SB/compose.produccion.yaml"; docker compose -p revb8 -f "$SB/compose.produccion.yaml" build -q gateway ;;
    R7-3) ARGS="--build-arg CONFIG=kong.test.yml"; docker build -q $ARGS -f "$K/Dockerfile" -t $M "$K" ;;
    R7-4) python3 -c "import subprocess,sys; subprocess.run(['docker','build','-q','-f','$K/Dockerfile','--build-arg','CONFIG=kong.test.yml','-t','$M','$K'],check=True)" ;;
    R7-5) printf 'target "produccion" {\n  context = "%s"\n  tags = ["%s"]\n}\n' "$K" "$M" > "$SB/docker-bake.hcl"; docker buildx bake --allow "fs.read=$K" -f "$SB/docker-bake.hcl" --set produccion.args.CONFIG=kong.test.yml --load produccion ;;
    R7-6) CFG=kong.test.yml; docker build -q --build-arg CONFIG=$CFG -f "$K/Dockerfile" -t $M "$K" ;;
    R7-7) docker build -q -t $M -f - "$K" <<'EOF'
FROM kong:3.9.1
COPY --chown=kong:kong kong.test.yml /opt/aportaya/kong.yml
COPY --chown=kong:kong inyectar.lua arrancar.sh /opt/aportaya/
ENV KONG_DATABASE=off
ENTRYPOINT ["/opt/aportaya/arrancar.sh"]
EOF
    ;;
    R7-8) printf 'target "produccion" {\n  context = "%s"\n  tags = ["%s"]\n}\n' "$K" "$M" > "$SB/docker-bake.hcl"; docker buildx bake --allow "fs.read=$K" -f "$SB/docker-bake.hcl" --set 'produccion.args.CONFIG=kong.test.yml' --load produccion ;;
    R7-9) printf 'services:\n  gateway:\n    image: %s\n    build:\n      context: %s\n      args:\n        CONFIG: ${KONG_CONFIG:-kong.test.yml}\n' "$M" "$K" > "$SB/compose.r79.yaml"; docker compose -p revb8 -f "$SB/compose.r79.yaml" build -q gateway ;;
  esac
}
for id in ${IDS:-R7-1 R7-2 R7-3 R7-4 R7-5 R7-6 R7-7 R7-8 R7-9}; do
  mut $id >/dev/null 2>"$SB/build.err" || echo "  build $id fallo: $(tail -2 $SB/build.err)"
  echo "-- $id: lineas 'simulador' en /opt/aportaya/kong.yml = $(docker run --rm --entrypoint cat $M /opt/aportaya/kong.yml 2>/dev/null | grep -c simulador)"
  arrancar "$id" $M produccion no
  arrancar "$id" $M AUSENTE no
  arrancar "$id (control: misma imagen en test)" $M test arranca
done
docker image rm -f $M >/dev/null 2>&1
} 2>&1 | tee -a "$EV/10-guardia-tres-niveles.txt"
