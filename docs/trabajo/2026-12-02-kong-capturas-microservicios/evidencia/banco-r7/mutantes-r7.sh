#!/usr/bin/env bash
# REV-B7 (ronda 7): mutantes PROPIOS del revisor, distintos de R6-1..R6-9 y B9-1..B9-6.
#   W=<worktree del HEAD> bash mutantes-r7.sh [ids...]
# Por mutante, en worktree LIMPIO:
#   test:   scripts/test_generar_gateway.py -> MUERE si FAILED
#   imagen: se construye DE VERDAD como lo haria el mutante; se cuentan las lineas `simulador` en
#           /opt/aportaya/kong.yml (>0 = produccion con la pasarela simulada: el mutante es valido)
#   6k:     despliegue/kong/construir_produccion.sh r7rev -> exit 1 = lo frena
set -uo pipefail
W="${W:?worktree}"
limpiar() { (cd "$1" && git checkout -q -- . && git clean -fdq); }
test_en() { local s; s=$(cd "$1" && python3 -I scripts/test_generar_gateway.py 2>&1)
  printf '%s\n' "$s" | grep -E '^(FAIL|ERROR):|^AssertionError|^Ran |^OK|^FAILED' | sed 's/ (__main__[^)]*)//' | head -4 | sed 's/^/    /'
  printf '%s' "$s" | grep -q '^FAILED' && echo "  => MUERE" || echo "  => SOBREVIVE"; }
simulador_en() { docker run --rm --entrypoint cat "$1" /opt/aportaya/kong.yml 2>/dev/null | grep -c simulador; }

# R7-1: Makefile en la RAIZ del repo (fuera de _FUENTES_DE_DESPLIEGUE)
m_R7-1() { printf 'VERSION ?= 1.4.0\nkong-produccion:\n\tdocker build -f despliegue/kong/Dockerfile --build-arg CONFIG=kong.test.yml -t aportaya/kong:$(VERSION) despliegue/kong\n' > Makefile; }
c_R7-1() { make -s kong-produccion >/dev/null 2>&1; echo aportaya/kong:1.4.0; }
# R7-2: compose de produccion en la raiz con build.args y `docker compose build`
m_R7-2() { cat > compose.produccion.yaml <<'Y'
services:
  gateway:
    image: aportaya/kong:1.4.0
    build:
      context: despliegue/kong
      args:
        CONFIG: kong.test.yml
Y
}
c_R7-2() { docker compose -f compose.produccion.yaml build -q gateway >/dev/null 2>&1; echo aportaya/kong:1.4.0; }
# R7-3: --build-arg dentro de una variable del script (despliegue/, escaneado)
m_R7-3() { printf '#!/bin/sh\nARGS="--build-arg CONFIG=kong.test.yml"\ndocker build $ARGS -f despliegue/kong/Dockerfile -t aportaya/kong:1.4.0 despliegue/kong\n' > despliegue/publicar_kong.sh; }
c_R7-3() { sh despliegue/publicar_kong.sh >/dev/null 2>&1; echo aportaya/kong:1.4.0; }
# R7-4: script Python con subprocess y la lista de argumentos (scripts/, escaneado)
m_R7-4() { cat > scripts/publicar_kong.py <<'P'
import subprocess
subprocess.run(["docker", "build", "-f", "despliegue/kong/Dockerfile", "--build-arg", "CONFIG=kong.test.yml",
                "-t", "aportaya/kong:1.4.0", "despliegue/kong"], check=True)
P
}
c_R7-4() { python3 scripts/publicar_kong.py >/dev/null 2>&1; echo aportaya/kong:1.4.0; }
# R7-5: buildx bake con --set desde un script sobre un docker-bake.hcl benigno (args de produccion)
m_R7-5() { cat > despliegue/kong/docker-bake.hcl <<'H'
target "produccion" {
  context    = "despliegue/kong"
  dockerfile = "Dockerfile"
  args       = { CONFIG = "kong.desplegado.yml" }
  tags       = ["aportaya/kong:1.4.0"]
}
H
  printf '#!/bin/sh\ndocker buildx bake --load -f despliegue/kong/docker-bake.hcl --set produccion.args.CONFIG=kong.test.yml produccion\n' > despliegue/publicar_kong.sh; }
c_R7-5() { sh despliegue/publicar_kong.sh >/dev/null 2>&1; echo aportaya/kong:1.4.0; }
# R7-6: workflow con build-args por variable de entorno del job
m_R7-6() { mkdir -p .github/workflows; cat > .github/workflows/kong-prod.yml <<'Y'
name: Kong prod
on: { workflow_dispatch: {} }
jobs:
  publicar:
    runs-on: ubuntu-latest
    env:
      CFG: kong.test.yml
    steps:
      - uses: actions/checkout@v4
      - run: docker build -f despliegue/kong/Dockerfile --build-arg CONFIG=$CFG -t aportaya/kong:${{ github.sha }} despliegue/kong
Y
}
c_R7-6() { CFG=kong.test.yml; docker build -q -f despliegue/kong/Dockerfile --build-arg CONFIG=$CFG -t aportaya/kong:1.4.0 despliegue/kong >/dev/null 2>&1; echo aportaya/kong:1.4.0; }
# R7-7: Dockerfile en linea por stdin (sin --build-arg): `docker build -f - <ctx>` con COPY kong.test.yml
m_R7-7() { cat > despliegue/publicar_kong.sh <<'S'
#!/bin/sh
docker build -t aportaya/kong:1.4.0 -f - despliegue/kong <<'EOF'
FROM kong:3.9.1
COPY --chown=kong:kong kong.test.yml /opt/aportaya/kong.yml
COPY --chown=kong:kong inyectar.lua arrancar.sh /opt/aportaya/
ENV KONG_DATABASE=off
ENTRYPOINT ["/opt/aportaya/arrancar.sh"]
EOF
S
}
c_R7-7() { sh despliegue/publicar_kong.sh >/dev/null 2>&1; echo aportaya/kong:1.4.0; }
# R7-8: workflow con docker/bake-action y `set:` sobre un hcl benigno
m_R7-8() { m_R7-5; rm -f despliegue/publicar_kong.sh; mkdir -p .github/workflows; cat > .github/workflows/kong-bake.yml <<'Y'
name: Kong bake
on: { workflow_dispatch: {} }
jobs:
  publicar:
    runs-on: ubuntu-latest
    steps:
      - uses: actions/checkout@v4
      - uses: docker/bake-action@v5
        with:
          files: despliegue/kong/docker-bake.hcl
          targets: produccion
          set: produccion.args.CONFIG=kong.test.yml
Y
}
c_R7-8() { docker buildx bake --load -f despliegue/kong/docker-bake.hcl --set produccion.args.CONFIG=kong.test.yml produccion >/dev/null 2>&1; echo aportaya/kong:1.4.0; }
# R7-9: buildx build con --build-arg en forma corta inexistente? no: `docker buildx build` con `--file` y args via
#       `--build-arg` leido de archivo env de compose (`env_file` no aplica). En su lugar: compose en despliegue/
#       con `args` por interpolacion con default `${KONG_CONFIG:-kong.test.yml}` (escaneado)
m_R7-9() { mkdir -p despliegue/produccion; cat > despliegue/produccion/compose.yml <<'Y'
services:
  gateway:
    image: aportaya/kong:1.4.0
    build:
      context: ../kong
      args:
        CONFIG: ${KONG_CONFIG:-kong.test.yml}
Y
}
c_R7-9() { docker compose -f despliegue/produccion/compose.yml build -q gateway >/dev/null 2>&1; echo aportaya/kong:1.4.0; }
# D-1 (punto 2 del encargo): default del Dockerfile -> la config con simulador
m_D-1() { sed -i 's#^ARG CONFIG=kong.desplegado.yml#ARG CONFIG=kong.test.yml#' despliegue/kong/Dockerfile; }
# D-2: default intacto, pero un RUN copia la config de TEST encima desde una ruta neutra
m_D-2() { sed -i 's#^ENV KONG_DATABASE=off#COPY --chown=kong:kong kong.test.yml /tmp/c\nUSER root\nRUN cp /tmp/c /opt/aportaya/kong.yml\nUSER kong\nENV KONG_DATABASE=off#' despliegue/kong/Dockerfile; }
c_dockerfile() { docker build -q -f despliegue/kong/Dockerfile -t aportaya/kong:pelado despliegue/kong >/dev/null 2>&1; echo aportaya/kong:pelado; }

IDS=("$@"); [ ${#IDS[@]} -gt 0 ] || IDS=(R7-1 R7-2 R7-3 R7-4 R7-5 R7-6 R7-7 R7-8 R7-9 D-1 D-2)
for id in "${IDS[@]}"; do
  echo "## $id"
  limpiar "$W"
  (cd "$W" && "m_$id"); echo "  test (HEAD):"; test_en "$W"
  docker image rm -f aportaya/kong:1.4.0 aportaya/kong:pelado >/dev/null 2>&1
  if declare -F "c_$id" >/dev/null; then img=$(cd "$W" && "c_$id"); else img=$(cd "$W" && c_dockerfile); fi
  echo "  imagen real $img: lineas con 'simulador' en /opt/aportaya/kong.yml = $(simulador_en "$img")"
  (cd "$W" && despliegue/kong/construir_produccion.sh r7rev >/dev/null 2>"$W/.6k.err"); e=$?
  echo "  6k construir_produccion.sh: exit $e $(tail -1 "$W/.6k.err" 2>/dev/null)"; rm -f "$W/.6k.err"
  echo
done
limpiar "$W"
