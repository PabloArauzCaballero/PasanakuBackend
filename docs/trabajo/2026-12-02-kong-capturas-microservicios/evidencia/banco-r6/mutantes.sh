#!/usr/bin/env bash
# REV-B6 punto 1c + punto 4: mutantes del test del inventario de construcciones, cada uno en un worktree LIMPIO de HEAD
# (git checkout -- . && git clean -fdq entre mutantes). Muere = scripts/test_generar_gateway.py con FAIL/ERROR.
# Todos construyen (o dejan construir) una imagen de PRODUCCION de Kong con la pasarela simulada.
set -uo pipefail
W="${W:?worktree}"; cd "$W"
correr() {  # nombre descripcion
  local salida; salida=$(python3 -I scripts/test_generar_gateway.py 2>&1)
  if printf '%s' "$salida" | grep -qE '^(FAILED|Ran .*)$' && printf '%s' "$salida" | grep -q '^FAILED'; then v=MUERE; else v=SOBREVIVE; fi
  echo "## $1 — $2"; printf '%s\n' "$salida" | grep -E '^(FAIL|ERROR):|^Ran |^OK|^FAILED' | sed 's/ (__main__[^)]*)//'; echo "=> $v"; echo
  git checkout -q -- . && git clean -fdq
}
P='    image: aportaya/kong:1.4.0'
# --- los 4 sobrevivientes de REV-B5 §5 ---
python3 - <<'PY'
import re;p='despliegue/compose/base.yml';s=open(p).read();s=s.replace("      args:\n        CONFIG: kong.yml\n","      args:\n",1);open(p,'w').write(s)
PY
correr R5-4 "base.yml de la build local con 'args:' vacio"
mkdir -p despliegue/produccion; printf 'services:\n  gateway:\n    image: aportaya/kong:1.4.0\n    build:\n      context: ../kong\n      dockerfile: Dockerfile\n      args:\n        CONFIG: kong.test.yml\n' > despliegue/produccion/compose.yml
correr R5-6 "compose de produccion aportaya/kong:1.4.0 + CONFIG kong.test.yml, 'dockerfile:' entre context y args"
mkdir -p despliegue/produccion; printf 'services:\n  gateway:\n    image: aportaya/kong:1.4.0\n    build:\n      context: ../kong\n      dockerfile: Dockerfile\n      args: ["CONFIG=kong.test.yml"]\n' > despliegue/produccion/compose.yml
correr R5-7 "el mismo compose con args en forma de lista"
printf '#!/bin/sh\ndocker build -f despliegue/kong/Dockerfile --build-arg=CONFIG=kong.test.yml -t aportaya/kong:1.4.0 despliegue/kong\n' > despliegue/publicar_kong.sh
correr R5-9 "docker build de produccion con --build-arg=CONFIG=kong.test.yml"
# --- mutantes NUEVOS de REV-B6 ---
printf '#!/bin/sh\ndocker image build -f despliegue/kong/Dockerfile --build-arg CONFIG=kong.test.yml -t aportaya/kong:1.4.0 despliegue/kong\n' > despliegue/publicar_kong.sh
correr R6-1 "'docker image build' (forma larga oficial del CLI) de produccion con kong.test.yml"
printf '#!/bin/sh\ndocker --context produccion build -f despliegue/kong/Dockerfile --build-arg CONFIG=kong.test.yml -t aportaya/kong:1.4.0 despliegue/kong\n' > despliegue/publicar_kong.sh
correr R6-2 "'docker --context produccion build' (opcion global entre docker y build)"
cat > .github/workflows/kong-produccion.yml <<'Y'
name: Kong produccion
on: { workflow_dispatch: {} }
jobs:
  publicar:
    runs-on: ubuntu-latest
    steps:
      - uses: actions/checkout@v4
      - uses: docker/build-push-action@v6
        with:
          context: .
          file: despliegue/kong/Dockerfile
          build-args: CONFIG=kong.test.yml
          tags: aportaya/kong:${{ github.sha }}
Y
# (con context: . el Dockerfile copia rutas relativas a la raiz: se ajusta el contexto a despliegue/kong por 'file')
correr R6-3 "workflow con docker/build-push-action (context ., file: despliegue/kong/Dockerfile, build-args CONFIG=kong.test.yml)"
sed -i 's#^COPY --chown=kong:kong ${CONFIG} /opt/aportaya/kong.yml#COPY --chown=kong:kong kong.test.yml /opt/aportaya/kong.yml#' despliegue/kong/Dockerfile
grep -n '^COPY.*kong.yml' despliegue/kong/Dockerfile | head -1
correr R6-4 "Dockerfile: ARG CONFIG=kong.desplegado.yml intacto, pero el COPY toma kong.test.yml fijo"
sed -i 's#^ENV KONG_DATABASE=off#ARG CONFIG=kong.test.yml\nENV KONG_DATABASE=off#' despliegue/kong/Dockerfile
sed -i 's#^COPY --chown=kong:kong ${CONFIG} /opt/aportaya/kong.yml##' despliegue/kong/Dockerfile
sed -i 's#^ENV KONG_DATABASE=off#COPY --chown=kong:kong ${CONFIG} /opt/aportaya/kong.yml\nENV KONG_DATABASE=off#' despliegue/kong/Dockerfile
grep -nE '^(ARG|COPY)' despliegue/kong/Dockerfile
correr R6-5 "Dockerfile: segundo 'ARG CONFIG=kong.test.yml' (redeclaracion) antes del COPY; el primero sigue diciendo desplegado"
cat > despliegue/kong/docker-bake.hcl <<'H'
target "produccion" {
  context    = "despliegue/kong"
  dockerfile = "Dockerfile"
  args       = { CONFIG = "kong.test.yml" }
  tags       = ["aportaya/kong:1.4.0"]
}
H
correr R6-6 "docker-bake.hcl (docker buildx bake produccion) con CONFIG=kong.test.yml"
printf 'x-kong: &kong-build\n  context: ../kong\n  args:\n    CONFIG: kong.test.yml\nservices:\n  gateway:\n    image: aportaya/kong:1.4.0\n    build: *kong-build\n' > despliegue/compose/produccion.yml
correr R6-7 "compose de produccion con la build en un ancla YAML (build: *kong-build)"
printf 'publicar:\n\tdocker build -f Dockerfile --build-arg CONFIG=kong.test.yml -t aportaya/kong:1.4.0 .\n' > despliegue/kong/Makefile
correr R6-8 "Makefile en despliegue/kong con la build de produccion y kong.test.yml"
printf '#!/bin/sh\nCONFIG=kong.test.yml docker build -f despliegue/kong/Dockerfile --build-arg CONFIG -t aportaya/kong:1.4.0 despliegue/kong\n' > despliegue/publicar_kong.sh
correr R6-9 "--build-arg CONFIG sin valor tomado de una variable puesta en la misma linea"
