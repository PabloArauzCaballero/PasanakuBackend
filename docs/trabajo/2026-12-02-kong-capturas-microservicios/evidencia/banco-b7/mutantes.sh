#!/usr/bin/env bash
# Mutantes de H3.S2.M6 (ronda 6): los 9 de REV-B5 (4 sobrevivian) + 2 de los arreglos nuevos.
# Corre en un worktree descartable de HEAD; cada mutante se aplica, se corre el test y se revierte.
# Uso: mutantes.sh <dir-worktree>   (el dir no debe existir)
set -uo pipefail
RAIZ="$(git -C "$(dirname "${BASH_SOURCE[0]}")" rev-parse --show-toplevel)"
W="${1:?dir del worktree}"
git -C "$RAIZ" worktree add -q --detach "$W" HEAD
# Lleva los cambios sin commitear (si los hay) para mutar exactamente lo que hay en disco.
(cd "$RAIZ" && git diff HEAD) | (cd "$W" && git apply --allow-empty 2>/dev/null || true)
cd "$W"
correr() { python3 -I scripts/test_generar_gateway.py 2>&1 | grep -E '^(FAIL|ERROR):|^Ran|^OK|^FAILED' | sed 's/ (__main__.*//'; }
volver() { git checkout -q -- . ; git clean -qfd -- despliegue .github; }
m() { echo "### $1"; eval "$2"; correr; volver; }
echo "### 0. sin mutar"; correr
COMPOSE='printf "services:\n  gateway:\n    build:\n      context: ../kong\n      dockerfile: Dockerfile\n      args:\n        CONFIG: kong.test.yml\n    image: aportaya/kong:1.4.0\n" > despliegue/compose/produccion.yml'
m "R1 (REV-B5, vivo): Dockerfile default -> kong.test.yml" "sed -i 's/^ARG CONFIG=kong.desplegado.yml/ARG CONFIG=kong.test.yml/' despliegue/kong/Dockerfile"
m "R2 (REV-B5, vivo): workflow nuevo -t aportaya/kong:\${{ github.sha }} con kong.test.yml" "printf 'on: push\njobs:\n  p:\n    runs-on: ubuntu-latest\n    steps:\n      - run: docker build -f despliegue/kong/Dockerfile --build-arg CONFIG=kong.test.yml -t aportaya/kong:\${{ github.sha }} despliegue/kong\n' > .github/workflows/publicar-kong.yml"
m "R3 (REV-B5, vivo): construir_produccion.sh con kong.yml" "sed -i 's/--build-arg CONFIG=kong.desplegado.yml/--build-arg CONFIG=kong.yml/' despliegue/kong/construir_produccion.sh"
m "R4 (REV-B5, vivo): --build-arg antes de -f" "printf '#!/bin/sh\ndocker build --build-arg CONFIG=kong.yml -f despliegue/kong/Dockerfile -t aportaya/kong:1.4.0 despliegue/kong\n' > despliegue/host/publicar.sh"
m "R5 (REV-B5, vivo): bloqueo sin (?i)" "sed -i 's|return f\"~/(?i){PREFIJO_PUBLICO.lstrip(.\\/.)}(?<camino>{cuerpo}|return f\"~{PREFIJO_PUBLICO}(?<camino>{cuerpo}|' scripts/generar_gateway.py; grep -c 'return f\"~{PREFIJO_PUBLICO}(?<camino>{cuerpo}' scripts/generar_gateway.py"
m "R6 (REV-B5, SOBREVIVIA): compose de produccion :1.4.0 + CONFIG kong.test.yml con dockerfile: entre context y args" "$COMPOSE"
m "R7 (REV-B5, SOBREVIVIA): el mismo con args en lista" "$COMPOSE; sed -i 's/^      args:/      args: [\"CONFIG=kong.test.yml\"]/; /^        CONFIG: kong.test.yml/d' despliegue/compose/produccion.yml; cat despliegue/compose/produccion.yml | grep args"
m "R8 (REV-B5, SOBREVIVIA): docker build --build-arg=CONFIG=kong.test.yml -t aportaya/kong:1.4.0" "printf '#!/bin/sh\ndocker build -f despliegue/kong/Dockerfile --build-arg=CONFIG=kong.test.yml -t aportaya/kong:1.4.0 despliegue/kong\n' > despliegue/host/publicar.sh"
m "R9 (REV-B5, SOBREVIVIA): base.yml con args: vacio" "python3 - <<'PY'
from pathlib import Path
p=Path('despliegue/compose/base.yml'); s=p.read_text(); o='      args:\n        CONFIG: kong.yml\n'; assert o in s; p.write_text(s.replace(o,'      args:\n',1))
PY"
m "N1 (nuevo): la route de bloqueo sin su request-transformer vacio (vuelve el 500)" "python3 - <<'PY'
from pathlib import Path
p=Path('scripts/generar_gateway.py'); s=p.read_text(); o='        {\"name\": \"request-transformer\", \"config\": {}},\n'; assert o in s; p.write_text(s.replace(o,'',1))
PY"
m "N2 (nuevo): sin el corte de separadores codificados" "sed -i 's/else \[_bloqueo_de_separadores(), _bloqueo_del_simulador()\]/else [_bloqueo_del_simulador()]/' scripts/generar_gateway.py; grep -c '_bloqueo_de_separadores()' scripts/generar_gateway.py"
echo "### Z. sin mutar otra vez"; correr
cd "$RAIZ" && git worktree remove --force "$W"
