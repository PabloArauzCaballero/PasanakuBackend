#!/usr/bin/env bash
# REV-B8 §4: el test de la guardia (probar_guardia.sh) muerde: 4 mutantes de inyectar.lua en una COPIA, imagen real, rojo;
# restaurado (imagen del repo) -> verde. El repo no se toca.
source "$(dirname "$0")/env.sh"
K=$SB/kmut
M=aportaya/kong:revb8-gmut
{
echo "# REV-B8 §4 mutantes de la guardia contra probar_guardia.sh — $(date -u +%FT%TZ)"
for id in G1 G2 G3 G4; do
  rm -rf "$K"; cp -R "$R/despliegue/kong" "$K"
  case $id in
    G1) desc='sin variable = local (no produccion)'; sed -i '' 's/then entorno = "produccion" end/then entorno = "local" end/' "$K/inyectar.lua" ;;
    G2) desc='produccion admitida en ENTORNOS_CON_SIMULADOR'; sed -i '' 's/{ \["local"\] = true, test = true }/{ ["local"] = true, test = true, produccion = true }/' "$K/inyectar.lua" ;;
    G3) desc='guardia desactivada (os.exit(4) -> nada)'; sed -i '' 's/    os.exit(4)/    -- os.exit(4)/' "$K/inyectar.lua" ;;
    G4) desc='entorno comparado sin distinguir mayusculas (lower)'; sed -i '' 's/if entorno == nil or entorno == "" then entorno = "produccion" end/if entorno == nil or entorno == "" then entorno = "produccion" end; entorno = entorno:lower()/' "$K/inyectar.lua" ;;
  esac
  echo "## $id: $desc — diff contra el repo:"; diff "$R/despliegue/kong/inyectar.lua" "$K/inyectar.lua" | sed 's/^/   /'
  docker build -q -f "$K/Dockerfile" -t $M "$K" >/dev/null
  out=$(bash "$R/despliegue/kong/probar_guardia.sh" $M 2>&1); rc=$?
  echo "$out" | grep -E '^FALLA' | head -4 | cut -c1-200 | sed 's/^/   /'
  echo "   probar_guardia.sh exit=$rc fallas=$(echo "$out" | grep -c '^FALLA') => $([ $rc -ne 0 ] && echo ROJO-MUERE || echo VERDE-SOBREVIVE)"
done
docker image rm -f $M >/dev/null 2>&1
echo "## restaurado: imagen del repo (aportaya/kong:revb8, construida sin args en §2)"
out=$(bash "$R/despliegue/kong/probar_guardia.sh" aportaya/kong:revb8 2>&1); rc=$?
echo "$out" | tail -1; echo "   probar_guardia.sh exit=$rc PASS=$(echo "$out" | grep -c '^PASS')"
} 2>&1 | tee "$EV/12-test-guardia-mutantes.txt"
