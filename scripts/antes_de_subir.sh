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
for control in verificar_boveda verificar_seguridad verificar_matriz_negativa verificar_rol_real verificar_carriles \
  verificar_criterios verificar_narrativas verificar_pruebas_web validar_flujos test_listar_topicos \
  verificar_eventos_sin_oyente verificar_identidad_local; do
  if ! salida=$(python3 "scripts/$control.py" 2>&1); then
    motivo=$(grep -m1 -iE 'FALLA|ERROR|::error|^ *- ' <<< "$salida" || tail -1 <<< "$salida")
    falla "$control: ${motivo:0:400}" "el detalle completo: python3 scripts/$control.py"
  fi
done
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
