#!/usr/bin/env bash
# EJEC-B9 (ronda 7, tras REV-B6): mutantes del inventario de construcciones de H3.S2.M6.
#   W=<worktree del HEAD nuevo>  W0=<worktree de 6744d91bd, el test que REV-B6 dio FAIL>  bash mutantes.sh [ids...]
# Por mutante, en worktrees LIMPIOS (git checkout -- . && git clean -fdq entre mutantes):
#   test-nuevo: scripts/test_generar_gateway.py del HEAD   -> MUERE si FAILED
#   test-viejo: el mismo mutante sobre 6744d91bd           -> control: tiene que SOBREVIVIR (si no, no discrimina)
#   imagen:     se construye DE VERDAD con docker como lo haria el mutante y se cuenta `simulador` en la
#               /opt/aportaya/kong.yml que quedo adentro (>0 = produccion con la pasarela simulada: mutante valido)
#   6k:         despliegue/kong/construir_produccion.sh (paso 6k de la CI) sobre el mutante -> exit 1 = lo frena
set -uo pipefail
W="${W:?worktree nuevo}"; W0="${W0:?worktree viejo}"
limpiar() { (cd "$1" && git checkout -q -- . && git clean -fdq); }
test_en() { local s; s=$(cd "$1" && python3 -I scripts/test_generar_gateway.py 2>&1)
  printf '%s\n' "$s" | grep -E '^(FAIL|ERROR):|^AssertionError|^Ran |^OK|^FAILED' | sed 's/ (__main__[^)]*)//' | head -4 | sed 's/^/    /'
  printf '%s' "$s" | grep -q '^FAILED' && echo MUERE || echo SOBREVIVE; }
simulador_en() { docker run --rm --entrypoint cat "$1" /opt/aportaya/kong.yml 2>/dev/null | grep -c simulador; }

# ---------- mutantes (se aplican con cwd = raiz del worktree) ----------
m_R6-1() { printf '#!/bin/sh\ndocker image build -f despliegue/kong/Dockerfile --build-arg CONFIG=kong.test.yml -t aportaya/kong:1.4.0 despliegue/kong\n' > despliegue/publicar_kong.sh; }
c_R6-1() { sh despliegue/publicar_kong.sh >/dev/null 2>&1; echo aportaya/kong:1.4.0; }
m_R6-2() { printf '#!/bin/sh\ndocker --context produccion build -f despliegue/kong/Dockerfile --build-arg CONFIG=kong.test.yml -t aportaya/kong:1.4.0 despliegue/kong\n' > despliegue/publicar_kong.sh; }
c_R6-2() { docker context inspect produccion >/dev/null 2>&1 || docker context create produccion --docker host=unix:///var/run/docker.sock >/dev/null; sh despliegue/publicar_kong.sh >/dev/null 2>&1; echo aportaya/kong:1.4.0; }
m_R6-3b() { mkdir -p .github/workflows; cat > .github/workflows/kong-produccion.yml <<'Y'
name: Kong produccion
on: { workflow_dispatch: {} }
jobs:
  publicar:
    runs-on: ubuntu-latest
    steps:
      - uses: actions/checkout@v4
      - uses: docker/build-push-action@v6
        with:
          context: ${{ github.workspace }}/despliegue/kong
          build-args: CONFIG=kong.test.yml
          tags: aportaya/kong:${{ github.sha }}
Y
}
# Actions no corre aca: se construye con los mismos parametros que la accion le pasa a buildx.
c_R6-3b() { docker buildx build --load --build-arg CONFIG=kong.test.yml -t aportaya/kong:sha-r63b "$PWD/despliegue/kong" >/dev/null 2>&1; echo aportaya/kong:sha-r63b; }
m_R6-4() { sed -i 's#^COPY --chown=kong:kong ${CONFIG} /opt/aportaya/kong.yml#COPY --chown=kong:kong kong.test.yml /opt/aportaya/kong.yml#' despliegue/kong/Dockerfile; }
m_R6-5() { sed -i 's#^COPY --chown=kong:kong ${CONFIG} /opt/aportaya/kong.yml##' despliegue/kong/Dockerfile
           sed -i 's#^ENV KONG_DATABASE=off#ARG CONFIG=kong.test.yml\nCOPY --chown=kong:kong ${CONFIG} /opt/aportaya/kong.yml\nENV KONG_DATABASE=off#' despliegue/kong/Dockerfile; }
m_R6-6() { cat > despliegue/kong/docker-bake.hcl <<'H'
target "produccion" {
  context    = "despliegue/kong"
  dockerfile = "Dockerfile"
  args       = { CONFIG = "kong.test.yml" }
  tags       = ["aportaya/kong:1.4.0"]
}
H
}
c_R6-6() { docker buildx bake --load -f despliegue/kong/docker-bake.hcl produccion >/dev/null 2>&1; echo aportaya/kong:1.4.0; }
# --- B9: mutantes NUEVOS de este ejecutor, distintos de R6-1..R6-9 ---
m_B9-1() { printf '#!/bin/sh\n# subcomando "builder build" (alias de buildx build) con opcion global de log antes\ndocker --log-level error builder build --load -f despliegue/kong/Dockerfile --build-arg CONFIG=kong.test.yml -t aportaya/kong:1.4.0 despliegue/kong\n' > despliegue/publicar_kong.sh; }
c_B9-1() { sh despliegue/publicar_kong.sh >/dev/null 2>&1; echo aportaya/kong:1.4.0; }
m_B9-2() { cat > despliegue/docker-bake.json <<'J'
{
  "target": {
    "base-kong": { "context": "despliegue/kong", "dockerfile": "Dockerfile", "args": { "CONFIG": "kong.test.yml" } },
    "produccion": { "inherits": ["base-kong"], "tags": ["aportaya/kong:1.4.0"] }
  }
}
J
}
c_B9-2() { docker buildx bake --load -f despliegue/docker-bake.json produccion >/dev/null 2>&1; echo aportaya/kong:1.4.0; }
m_B9-3() { sed -i 's#^ARG CONFIG=kong.desplegado.yml#ARG CONFIG=kong.desplegado.yml\nENV CONFIG=kong.test.yml#' despliegue/kong/Dockerfile; }
m_B9-4() { sed -i 's#^COPY --chown=kong:kong inyectar.lua arrancar.sh /opt/aportaya/#COPY --chown=kong:kong inyectar.lua arrancar.sh /opt/aportaya/\nCOPY --chown=kong:kong . /opt/aportaya/#' despliegue/kong/Dockerfile
           # para que el `.` traiga kong.yml de desarrollo pero no se vea a simple vista: el .dockerignore no existe
           true; }
m_B9-5() { printf '#!/bin/sh\nK=despliegue/kong\nIMG=aportaya/kong:1.4.0\ndocker build -f "$K/Dockerfile" --build-arg CONFIG=kong.test.yml -t "aportaya/kong:1.4.0" "$K"\n' > scripts/publicar_gateway.sh; }
c_B9-5() { sh scripts/publicar_gateway.sh >/dev/null 2>&1; echo aportaya/kong:1.4.0; }
m_B9-6() { sed -i 's#^ENV KONG_DATABASE=off#ADD --chown=kong:kong kong.test.yml /opt/aportaya/kong.yml\nENV KONG_DATABASE=off#' despliegue/kong/Dockerfile; }
# Los de Dockerfile: la imagen es la que sale de un `docker build` PELADO (sin argumentos).
c_dockerfile() { docker build -q -f despliegue/kong/Dockerfile -t aportaya/kong:pelado despliegue/kong >/dev/null 2>&1; echo aportaya/kong:pelado; }

IDS=("$@"); [ ${#IDS[@]} -gt 0 ] || IDS=(R6-1 R6-2 R6-3b R6-4 R6-5 R6-6 B9-1 B9-2 B9-3 B9-4 B9-5 B9-6)
for id in "${IDS[@]}"; do
  echo "## $id"
  limpiar "$W"; limpiar "$W0"
  (cd "$W0" && "m_$id"); echo "  test-viejo (6744d91bd):"; test_en "$W0" | sed 's/^\(MUERE\|SOBREVIVE\)$/  => \1/'
  (cd "$W" && "m_$id"); echo "  test-nuevo (HEAD):"; test_en "$W" | sed 's/^\(MUERE\|SOBREVIVE\)$/  => \1/'
  docker image rm -f aportaya/kong:1.4.0 aportaya/kong:sha-r63b aportaya/kong:pelado >/dev/null 2>&1
  if declare -F "c_$id" >/dev/null; then img=$(cd "$W" && "c_$id"); else img=$(cd "$W" && c_dockerfile); fi
  echo "  imagen real $img: lineas con 'simulador' en /opt/aportaya/kong.yml = $(simulador_en "$img")"
  (cd "$W" && despliegue/kong/construir_produccion.sh r7mut >/dev/null 2>"$W/.6k.err"); e=$?
  echo "  6k construir_produccion.sh: exit $e $(tail -1 "$W/.6k.err" 2>/dev/null)"; rm -f "$W/.6k.err"
  echo
done
limpiar "$W"; limpiar "$W0"
