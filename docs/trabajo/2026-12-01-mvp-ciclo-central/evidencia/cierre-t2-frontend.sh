#!/usr/bin/env bash
set -u
export PATH=/opt/flutter-sdk/flutter/bin:$PATH
export COREPACK_NPM_REGISTRY=https://registry.npmjs.org  # repo.yarnpkg.com no resuelve en este contenedor; mismo yarn 4.18.0 desde npm
cd /home/user/PasanakuBackend
echo "CIERRE-T2 @ $(git rev-parse --short=9 HEAD) · front como ci.yml ($(flutter --version 2>/dev/null | grep -m1 ^Flutter | cut -c1-14), yarn $(corepack yarn --version) vía corepack)"
p() { echo "=== \$ $1"; local t0=$(date +%s); bash -c "$1" > /tmp/front.log 2>&1; local rc=$?
  grep -vE 'Woah|superuser|^\s*$|^\s*/|📎|^\s*│|^\s*\\' /tmp/front.log | tail -n "${COLA:-6}"; echo "exit=$rc ($(( $(date +%s)-t0 ))s)"; echo
  [ $rc -eq 0 ] || { F="${F:-} [$1]"; cp /tmp/front.log /tmp/claude-0/front-fallo-$(date +%s).log; }; }
p "corepack yarn install --immutable"
p "./gradlew --no-daemon generateOpenApiClients --no-parallel --no-build-cache --console=plain"
p "corepack yarn workspace @aportaya/tokens build"
p "corepack yarn workspace @aportaya/simulado build"
p "corepack yarn workspace @aportaya/diseno-flutter build"
p "corepack yarn workspace @aportaya/movil build"
p "corepack yarn lint"
p "corepack yarn typecheck"
COLA=12 p "corepack yarn test:front --concurrency=1"
p "cd apps/movil && flutter test"
echo "FALLOS:${F:- ninguno}"
