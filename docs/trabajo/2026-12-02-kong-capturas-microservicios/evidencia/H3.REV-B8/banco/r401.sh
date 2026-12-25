#!/usr/bin/env bash
# REV-B8 §5d: 401/X-Request-Id (copia bash 3.2 de banco-r6/regresion401_rid.sh) + log de Kong de las 2 corridas de failover
source "$(dirname "$0")/env.sh"
B6=$TR/evidencia/banco-r6
sed -e 's/^declare -A T$/:/' -e 's/T\[\([a-z_0-9]*\)\]=/T_\1=/g' -e 's/    if \[ -z "\${T\[\$k\]}" \]/    v=T_$k; if [ -z "${!v}" ]/' \
    -e 's/\${T\[\$k\]}/${!v}/g' -e 's/hdr=(); else/hdr=(-H "X-Nada: 1"); else/' -e "s#AQUI=\"\$(cd \"\$(dirname \"\$0\")\" \&\& pwd)\"#AQUI=$B6#" \
    $B6/regresion401_rid.sh > $SB/regresion401_rid.bash3.sh
{
echo "# REV-B8 §5d — $(date -u +%FT%TZ)"
echo '$ diff banco-r6/regresion401_rid.sh copia-bash3 (solo la forma del arreglo asociativo)'; diff $B6/regresion401_rid.sh $SB/regresion401_rid.bash3.sh | grep -c '^>'
echo '$ bash regresion401_rid.bash3.sh'
bash $SB/regresion401_rid.bash3.sh 2>&1
echo '$ log COMPLETO de r6-kong-local (incluye las 2 corridas de failover): 5xx y binaryheap'
echo "lineas=$(docker logs r6-kong-local 2>&1 | wc -l | tr -d ' ') 5xx=$(docker logs r6-kong-local 2>/dev/null | grep -cE '" 5[0-9]{2} ') binaryheap=$(docker logs r6-kong-local 2>&1 | grep -c binaryheap)"
} 2>&1 | tee "$EV/23-401-rid-y-log-failover.txt"
