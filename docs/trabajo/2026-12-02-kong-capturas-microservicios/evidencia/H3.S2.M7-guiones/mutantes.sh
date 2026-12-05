#!/usr/bin/env bash
# mutantes.sh: cada mutante -> imagen propia (aportaya/kong:b11m7-mut) -> probar_guardia.sh; despues git checkout.
set -u
REPO=/Users/pablo/Documents/GitHub/Pasanaku/.claude/worktrees/agent-ad9cee44db497c9e8; B="$(cd "$(dirname "$0")" && pwd)"
cd "$REPO" || exit 2
for m in M1-consumer-sin-alcance M2-consumer_group-sin-alcance M3-terminadora-dentro-de-un-service-vale M4-sin-service-en-terminadora \
         M5-protocols-del-plugin-ignorado M6-vp-fuera-de-la-lista M7-regex_priority-crudo M8-sin-chequeo-sin-sondas \
         M9-ajena-sin-mirar-el-primer-segmento M10-sin-sondas-con-uuid; do
  archivos="$(python3 "$B/mutar.py" "$REPO" "$m")" || { echo "MUTANTE $m: NO SE PUDO APLICAR"; continue; }
  docker build -q -f despliegue/kong/Dockerfile -t aportaya/kong:b11m7-mut despliegue/kong >/dev/null
  despliegue/kong/probar_guardia.sh aportaya/kong:b11m7-mut > "$B/mut.out" 2>&1; e=$?
  echo "MUTANTE $m ($archivos): probar_guardia exit=$e FALLAs=$(grep -c '^FALLA' "$B/mut.out")"
  grep '^FALLA' "$B/mut.out" | cut -c1-120
  git checkout -- $archivos
done
docker image rm aportaya/kong:b11m7-mut >/dev/null 2>&1
echo "git status despues de restaurar: [$(git status --short despliegue/kong)]"
