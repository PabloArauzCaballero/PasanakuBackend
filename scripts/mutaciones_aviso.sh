#!/usr/bin/env bash
# Temporal: cada prueba pasa con el cambio y falla sin el.
set -u
ap=servicios/grupos/src/main/java/bo/aportaya/grupos
mal=0
corre() { # nombre esperado(pasa|falla) proyecto patron
  local tarea=integrationTest; [ "$4" = "$M" ] && tarea=test
  ./gradlew ":servicios:$3:$tarea" --tests "$4" --rerun >salida.log 2>&1; rc=$?
  real=pasa; [ $rc -ne 0 ] && real=falla
  echo "== $1: esperaba $2, $real" >>mutaciones.txt
  grep -E "FAILED|Tests? completed|error: |AssertionError" salida.log | head -8 | cut -c1-220 >>mutaciones.txt
  [ "$real" = "$2" ] || { mal=1; tail -60 salida.log
    grep -h -A8 "<failure" servicios/$3/build/test-results/$tarea/*.xml | head -60; }
}
N='*CU68AvisoDeAdmisionTest'; E='*CU68EventoDeResultadoTest'; M='*MapeoDePostulacionTest'; S='*CU68MotivosSinMedirTest'
corre "con el cambio, aviso" pasa notificaciones "$N"
corre "con el cambio, evento" pasa grupos "$E"
corre "con el cambio, ruta" pasa grupos "$M"
corre "con el cambio, motor" pasa grupos "$S"
git show origin/dev:sql/60_semillas/15-eventos-y-plantillas.sql > sql/60_semillas/15-eventos-y-plantillas.sql
corre "sin las plantillas" falla notificaciones "$N"; git checkout -q sql
git show origin/dev:$ap/aplicacion/CU68AceptarIngreso.java > $ap/aplicacion/CU68AceptarIngreso.java
git show origin/dev:$ap/aplicacion/OrganizadorDecideIngreso.java > $ap/aplicacion/OrganizadorDecideIngreso.java
corre "el evento sin usuarioId" falla grupos "$E"; git checkout -q $ap
sed -i 's/                true);/                false);/' $ap/web/MapeoDePostulacion.java
corre "la ruta no marca las afinidades" falla grupos "$M"; git checkout -q $ap
sed -i 's/if (!entrada.afinidadesSinMedir()) {/if (true) {/' $ap/aplicacion/MotorDeRecomendacion.java
corre "el motor ignora la marca" falla grupos "$S"; git checkout -q $ap
cat mutaciones.txt
exit $mal
