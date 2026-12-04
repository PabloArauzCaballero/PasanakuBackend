#!/usr/bin/env bash
# REV-B8 §5c: regresion de B con Kong real (bancos versionados de REV-B6/B7, sin cambios) + grupos REAL
source "$(dirname "$0")/env.sh"
B6=$TR/evidencia/banco-r6; B7=$TR/evidencia/banco-b7; R7=$TR/evidencia/banco-r7
bash $B6/token.sh /tmp/claude-0/r6/claves/clave.pem r6-sintetica 10800 > /tmp/claude-0/r6/token
T=$(cat /tmp/claude-0/r6/token)
# regresion401_rid.sh usa `declare -A` (bash 4) y la Mac trae bash 3.2: copia en el scratchpad con la misma logica
sed -e 's/^declare -A T$/:/' -e 's/T\[\([a-z_0-9]*\)\]=/T_\1=/g' -e 's/    if \[ -z "\${T\[\$k\]}" \]/    v=T_$k; if [ -z "${!v}" ]/' \
    -e 's/\${T\[\$k\]}/${!v}/g' -e 's/hdr=(); else/hdr=(-H "X-Nada: 1"); else/' -e 's#AQUI="$(cd "$(dirname "$0")" \&\& pwd)"#AQUI='"$B6"'#' \
    $B6/regresion401_rid.sh > $SB/regresion401_rid.bash3.sh
{
echo "# REV-B8 §5c regresion con Kong 3.9.1 real — $(date -u +%FT%TZ) — HEAD $(git rev-parse --short HEAD)"
echo "# :8000 kong.yml local · :8001 kong.test.yml test · :8002 produccion SIN args · :8003 produccion de 137e34591 (control)"
echo "# REALES: Kong x4, Redis 7, Postgres 16 (466 tablas), Kafka 3.8.1, grupos (bootJar de esta rama, readiness UP). DOBLES: identidad (JWKS sintetico), aportes x2 y resto (eco.py)"
echo "## 1. Ataque: 113 variantes por socket crudo, sin y con token"
for f in $R7/casos-r5.tsv $B6/casos-punto1.tsv $B6/casos-punto2.tsv; do
  for p in 8002 8003; do echo "### $(basename $f) :$p -> $(python3 -I $B6/ataque.py $f "$T" $p 2>&1 | grep -E '^resumen' | tail -1)"; done
done
echo "## 2. Bajas contra grupos REAL x3 artefactos"
TOKEN="$T" bash $B6/bajas_grupos.sh > $SB/bajas.txt 2>&1; echo "bajas_grupos.sh exit=$?"
echo "con=404 AP-VAL-05: $(grep -c 'con=404.*AP-VAL-05' $SB/bajas.txt)/36 · sin=401: $(grep -c 'sin=401' $SB/bajas.txt)/39 · 'no Route matched': $(grep -c 'no Route matched' $SB/bajas.txt) · control /detalle con=422: $(grep -c 'detalle .*con=422' $SB/bajas.txt)/3"
echo "## 3. Altas: altas_bajas.py (3 artefactos) + legitimas/compara :8002 vs :8003"
python3 -I $B7/altas_bajas.py "$R" 2>&1 | tail -2
python3 -I $B6/legitimas.py "$R" 1392747851 > $SB/legitimas.txt 2>&1
python3 -I $B6/compara.py $SB/legitimas.txt "$T" > $SB/compara.txt 2>&1
grep -E '^ALTA' $SB/compara.txt | head -8 | cut -c1-200
tail -3 $SB/compara.txt | cut -c1-200
echo "## 4. 401 y X-Request-Id (regresion401_rid.sh, copia bash 3.2)"
bash $SB/regresion401_rid.bash3.sh 2>&1 | grep -v '^$'
echo "## 5. Failover: docker stop REAL de r6-aportes-2, 2 corridas (failover.sh)"
bash $B6/failover.sh 2>&1 | grep -vE '^\s*$' | tail -20
echo "## 6. Paso 6k literal (banco-r7/paso6k.sh)"
bash $R7/paso6k.sh 2>&1 | tail -6; echo "6k exit=${PIPESTATUS[0]}"
} 2>&1 | tee "$EV/22-regresion.txt"
cp $SB/bajas.txt "$EV/22b-bajas-grupos.txt"
