#!/bin/bash
# uso: bucle.sh <n> <salida> [carga]   — CU10+CU11ServidorRealTest n veces; con "carga", nproc*2 procesos ocupando CPU
. /tmp/claude-0/-home-user-PasanakuBackend/9694e2cd-53b9-581f-b60a-d02ab725f1da/scratchpad/env.sh
cd /home/user/PasanakuBackend; OUT=$2; : > $OUT
CARGA=()
if [ "$3" = carga ]; then for i in $(seq $(( $(nproc) * 2 ))); do (while :; do :; done) & CARGA+=($!); done; echo "carga: ${#CARGA[@]} procesos ocupados, nproc=$(nproc)" >> $OUT; fi
R=servicios/nucleo-financiero/build/test-results/integrationTest
for i in $(seq $1); do
  psql -q -h 127.0.0.1 -U pasanaku -d postgres -c 'DROP DATABASE IF EXISTS corrida_cu10' -c 'CREATE DATABASE corrida_cu10 TEMPLATE plantilla_cu10' || exit 9
  ./gradlew :servicios:nucleo-financiero:integrationTest --tests '*CU10ServidorRealTest' --tests '*CU11ServidorRealTest' --rerun -q > /tmp/claude-0/-home-user-PasanakuBackend/9694e2cd-53b9-581f-b60a-d02ab725f1da/scratchpad/ult.log 2>&1; ex=$?
  l="corrida $i exit=$ex"; for t in CU10 CU11; do l="$l $t $(grep -o 'tests="[0-9]*" skipped="[0-9]*" failures="[0-9]*" errors="[0-9]*"' $R/TEST-*${t}ServidorRealTest.xml | head -1)"; done
  grep -q "header parser" $R/*.xml && l="$l HEADER_PARSER"
  echo "$l" >> $OUT; [ $ex = 0 ] || cp $R/*.xml /tmp/claude-0/-home-user-PasanakuBackend/9694e2cd-53b9-581f-b60a-d02ab725f1da/scratchpad/fallo-$i-$(basename $OUT)/ 2>/dev/null
done
for p in "${CARGA[@]}"; do kill $p; done
echo "fin" >> $OUT
