#!/usr/bin/env bash
# Reproduce, en el orden de .github/workflows/ci.yml, los pasos de los jobs `boveda` y `contratos`
# (los que tocan contratos, catalogos, criterios y esquema). Cada paso imprime su comando, la cola de su
# salida y su exit. Correr desde la raiz con el arbol COMMITEADO: los `git diff --exit-code` comparan contra HEAD.
set -u
paso() { # $1 nombre, $2 comando
  echo "=== $1"
  echo "\$ $2"
  bash -c "$2" > ${TMPDIR:-/tmp}/ci_paso.log 2>&1
  local rc=$?
  tail -n "${COLA:-4}" ${TMPDIR:-/tmp}/ci_paso.log
  echo "exit=$rc"
  echo
  [ $rc -eq 0 ] || FALLOS="${FALLOS:-} [$1]"
}
paso "5 · generar_ddl.py deja diff vacio" "python3 scripts/generar_ddl.py && git diff --exit-code -- sql/"
paso "6 · verificar_boveda.py" "python3 scripts/verificar_boveda.py"
paso "6b · verificar_seguridad.py" "python3 scripts/verificar_seguridad.py"
paso "6c · verificar_carriles.py" "python3 scripts/verificar_carriles.py"
paso "6g · verificar_maqueta.py" "python3 scripts/verificar_maqueta.py"
paso "6d · verificar_criterios.py" "python3 scripts/verificar_criterios.py"
paso "6i · verificar_narrativas + catalogo de datos al dia" "python3 -I scripts/verificar_narrativas.py && python3 -I scripts/test_catalogo_de_datos.py && python3 -I scripts/catalogo_de_datos.py --escribir && git diff --exit-code -- docs/catalogo-de-datos.md servicios/auditoria/src/main/resources/catalogo/catalogo-datos.json"
paso "6f · verificar_pruebas_web.py" "python3 scripts/verificar_pruebas_web.py"
paso "6j · validar_flujos.py" "python3 scripts/validar_flujos.py"
paso "6e · generar_k8s.py" "python3 scripts/generar_k8s.py"
paso "6h · limites Compose" "python3 scripts/generar_compose.py --coolify && python3 scripts/auditoria/verificar_limites_compose.py && git diff --exit-code -- docker-compose.coolify.yml despliegue/coolify/"
paso "contratos · Postman sin divergencia" "python3 scripts/generar_postman.py && git diff --exit-code -- postman/"
paso "contratos · Catalogo de operaciones sin divergencia" "python3 scripts/generar_catalogo_operaciones.py > /dev/null && git diff --exit-code --stat -- servicios/auditoria/src/main/resources/catalogo/catalogo-operaciones.json apps/backoffice/src/app/rutas/sistemas/operaciones/dominio/operaciones.json apps/backoffice/src/app/rutas/sistemas/flujos/dominio/flujos.json"
paso "workflow boveda-y-esquema · inventario_endpoints --check" "python3 scripts/inventario_endpoints.py --check"
paso "workflow boveda-y-esquema · verificar_contratos_limites" "python3 scripts/verificar_contratos_limites.py"
echo "FALLOS:${FALLOS:- ninguno}"
