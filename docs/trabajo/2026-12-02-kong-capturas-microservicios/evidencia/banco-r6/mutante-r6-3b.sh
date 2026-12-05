#!/usr/bin/env bash
# REV-B6: R6-3 tal como estaba en mutantes.sh (context: .) NO construye (COPY ${CONFIG} relativo a la raiz): se descarta
# como mutante invalido. R6-3b es la forma que SI construye: build-push-action con el contexto en la carpeta de Kong
# escrito con la expresion de Actions (lleva espacios dentro de ${{ }}).
set -uo pipefail; cd "${W:?}"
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
          context: ${{ github.workspace }}/despliegue/kong
          build-args: CONFIG=kong.test.yml
          tags: aportaya/kong:${{ github.sha }}
Y
salida=$(python3 -I scripts/test_generar_gateway.py 2>&1)
echo "## R6-3b — workflow docker/build-push-action, context: \${{ github.workspace }}/despliegue/kong, CONFIG=kong.test.yml"
printf '%s\n' "$salida" | grep -E '^(FAIL|ERROR):|^Ran |^OK|^FAILED' | sed 's/ (__main__[^)]*)//'
printf '%s' "$salida" | grep -q '^FAILED' && echo "=> MUERE" || echo "=> SOBREVIVE"
git checkout -q -- . && git clean -fdq
