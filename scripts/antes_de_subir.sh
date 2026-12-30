#!/usr/bin/env bash
# Lo que hay que correr antes de subir, en un solo comando. No necesita base de datos ni Docker.
#
#   bash scripts/antes_de_subir.sh            todo
#   bash scripts/antes_de_subir.sh --rapido   sin regenerar los clientes ni los ejemplos (si no tocaste un OpenAPI)
#
# Cuatro cosas que CI exige y que cuestan un CI entero cuando fallan alla:
#   1. los archivos generados estan al dia (scripts/regenerar.sh);
#   2. el formato;
#   3. las reglas que recorren TODO el codigo: tamano de archivos, secretos, salidas sensibles, permisos de cada ruta;
#   4. los controles de scripts/ que CI corre sin base.
# Cada falla sale en una linea, con como se arregla. Sale 0 si se puede subir.
# No reemplaza las pruebas del servicio que tocaste.
set -uo pipefail
cd "$(dirname "$0")/.."

fallas=0
falla() {
  fallas=$((fallas + 1))
  echo "✗ $1"
  echo "  → $2"
}

echo "1/4 · generados"
salida=$(bash scripts/regenerar.sh "$@")
case $? in
  0) echo "✓ al dia" ;;
  2) echo "$salida"; exit 2 ;;
  *)
    if grep -q '^FALLO' <<< "$salida"; then
      falla "un generador no termino: $(grep '^FALLO' <<< "$salida")" "mira el motivo: bash scripts/regenerar.sh $*"
    else
      falla "habia generados viejos: $(sed -n 's/^  //p' <<< "$salida" | paste -sd' ' -)" \
        "ya estan regenerados: revisalos y sumalos a tu commit (los de clientes/, con git add -u -- clientes/)"
    fi ;;
esac

# Un ejemplo que ya no encaja con su contrato tumba el frontend entero en CI. Usa los contratos que dejo regenerar.sh.
if [[ " $* " != *" --rapido "* ]]; then
  if salida=$(corepack yarn workspace @aportaya/simulado vitest run pruebas/ejemplos-contra-esquema.spec.ts 2>&1); then
    echo "✓ ejemplos contra su contrato"
  else
    motivo=$(grep -m1 -E '×|FAIL|Error' <<< "$salida" || tail -1 <<< "$salida")
    falla "un ejemplo de packages/simulado no encaja con su contrato: ${motivo:0:300}" \
      "corregi el ejemplo o el contrato y repeti: yarn workspace @aportaya/simulado vitest run pruebas/ejemplos-contra-esquema.spec.ts"
  fi
fi

echo "2/4 · formato"
if ./gradlew -q spotlessCheck > /dev/null 2>&1; then
  echo "✓ formato"
else
  falla "hay codigo sin formato" "./gradlew spotlessApply, y suma lo que cambie a tu commit"
fi

echo "3/4 · reglas sobre todo el codigo"
modulo=plataforma/comun-pruebas
tareas=(test contractTest testBarrido)
for t in "${tareas[@]}"; do rm -rf "$modulo/build/test-results/$t"; done
registro=$(mktemp)
trap 'rm -f "$registro"' EXIT
if ./gradlew --continue "${tareas[@]/#/:plataforma:comun-pruebas:}" > "$registro" 2>&1; then
  echo "✓ reglas"
else
  # El nombre de la prueba dice que regla es, y la primera linea del mensaje, que archivo la rompe.
  lineas=$(python3 -I - "$modulo/build/test-results" "${tareas[@]}" << 'PY'
import pathlib
import sys
import xml.etree.ElementTree as ET

raiz, *tareas = sys.argv[1:]
for tarea in tareas:
    for archivo in sorted(pathlib.Path(raiz, tarea).glob("*.xml")):
        for caso in ET.parse(archivo).getroot().iter("testcase"):
            error = caso.find("failure")
            if error is None:
                error = caso.find("error")
            if error is not None:
                clase = caso.get("classname", "").rsplit(".", 1)[-1]
                motivo = " ".join((error.get("message") or "sin mensaje").removeprefix("java.lang.AssertionError: ").split())
                print(f"{tarea}\t{clase}\t{caso.get('name')}: {motivo[:400]}")
PY
)
  if [ -z "$lineas" ]; then
    falla "Gradle no pudo correrlas: $(grep -m1 -A1 'went wrong' "$registro" | tail -1)" \
      "./gradlew :plataforma:comun-pruebas:testBarrido"
  else
    while IFS=$'\t' read -r tarea clase motivo; do
      falla "$motivo" "corregi el archivo que nombra y repeti: ./gradlew :plataforma:comun-pruebas:$tarea --tests '*$clase'"
    done <<< "$lineas"
  fi
fi

echo "4/4 · controles de CI"
antes=$fallas
while read -r control; do
  if ! salida=$($control 2>&1); then
    # Primero la linea que empieza con FALLA y dice cual; si es solo un encabezado («1 FALLAS:»), la que le sigue.
    motivo=$(awk '
      /^[[:space:]]*(::error|FALLA|FAIL|ERROR|✗)([^A-Za-z]|$)/ && !/FALLAS?:?[[:space:]]*$/ { print; hay = 1; exit }
      /FALLAS?:?[[:space:]]*$/ { while ((getline) > 0) if ($0 ~ /[^[:space:]]/) { print; hay = 1; exit } }
      /[^[:space:]]/ { ultima = $0 }
      END { if (!hay) print ultima }' <<< "$salida")
    falla "${control#python3 }: $(sed 's/^ *//' <<< "${motivo:0:400}")" "el detalle completo: $control"
  fi
done << 'CONTROLES'
python3 scripts/verificar_boveda.py
python3 scripts/verificar_seguridad.py
python3 scripts/verificar_matriz_negativa.py
python3 scripts/verificar_rol_real.py
python3 scripts/verificar_carriles.py
python3 scripts/verificar_maqueta.py
python3 scripts/verificar_criterios.py
python3 scripts/verificar_narrativas.py
python3 scripts/verificar_pruebas_web.py
python3 scripts/verificar_contratos_limites.py
python3 scripts/verificar_rutas_frontend.py
python3 scripts/verificar_rutas_llamadas.py
python3 scripts/validar_flujos.py
python3 scripts/verificar_eventos_sin_oyente.py
python3 scripts/verificar_identidad_local.py
python3 scripts/verificar_porcentajes.py
python3 scripts/verificar_tarifas.py
python3 scripts/auditoria/verificar_limites_compose.py
python3 scripts/inventario_endpoints.py --check
python3 scripts/registrar_esquemas.py extraer --verificar
python3 -I scripts/test_registrar_esquemas.py
python3 scripts/generar_k8s.py
python3 scripts/inventario_endpoints.py --self-test
python3 -I scripts/test_listar_topicos.py
python3 -I scripts/test_generar_compose.py
python3 -I scripts/test_generar_gateway.py
python3 -I scripts/test_verificar_criterios.py
python3 -I scripts/test_verificar_estados_frontend.py
python3 -I scripts/test_catalogo_de_datos.py
python3 -I scripts/test_catalogo_de_servicios.py
bash scripts/ci/sin_capturas.sh
CONTROLES
[ "$fallas" != "$antes" ] || echo "✓ controles"

# Las reglas propias de cada servicio (tamano de archivos, umbrales) corren en su `check`, que si necesita la base.
tocados=$({ git diff --name-only origin/dev... 2> /dev/null; git -c core.quotePath=false status --porcelain | cut -c4-; } \
  | sed -n 's#^\(servicios\|plataforma\)/\([^/]*\)/.*#:\1:\2:check#p' | sort -u | paste -sd' ' -)

echo
if [ -n "$tocados" ]; then
  echo "Aparte, con la base arriba: ./gradlew $tocados"
fi
if [ "$fallas" = 0 ]; then
  echo "Listo para subir, si tambien pasan las pruebas de lo que tocaste."
  exit 0
fi
echo "$fallas cosa(s) por corregir antes de subir."
exit 1
