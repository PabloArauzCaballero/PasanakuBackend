#!/usr/bin/env bash
# Las pruebas de comportamiento de la app que corre el CI (`test:front`).
# Cada carpeta de test/ tiene que estar en una de las dos listas: si aparece una nueva, esto falla hasta que alguien
# decida donde corre. Sin este control, las 275 pruebas del chat quedaron fuera del CI sin que nadie lo notara.
set -euo pipefail
cd "$(dirname "$0")/.."

CORREN=(alianzas anuncios billetera contrato conversaciones cuenta_suspendida despliegue dominio enlaces identidad navegacion notificaciones pasanaku unidad widget)
APARTE=(
  a11y        # test:a11y
  goldens     # test:goldens
  capturas    # test:capturas: escribe imagenes, no compara
  web         # solo en navegador: flutter test --platform chrome test/web
  rendimiento # mide tiempos: depende de la maquina
  e2e_local   # necesita servicios reales
)

error=0
for ruta in test/*/; do
  carpeta="$(basename "$ruta")"
  if [[ " ${CORREN[*]} ${APARTE[*]} " != *" $carpeta "* ]]; then
    echo "test:front: test/$carpeta no esta en ninguna lista de scripts/test_front.sh. Sumala a CORREN o, si corre en otro lado, a APARTE con el motivo." >&2
    error=1
  fi
done
for carpeta in "${CORREN[@]}" "${APARTE[@]}"; do
  if [ ! -d "test/$carpeta" ]; then
    echo "test:front: test/$carpeta ya no existe; sacala de scripts/test_front.sh." >&2
    error=1
  fi
done
[ "$error" -eq 0 ] || exit 1

exec flutter test "${CORREN[@]/#/test/}" --timeout 60s --dart-define=PAGOS_DE_PRUEBA=true "$@"
