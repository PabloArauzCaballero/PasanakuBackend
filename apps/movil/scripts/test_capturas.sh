#!/usr/bin/env bash
# Corre los GENERADORES de capturas (test/capturas, etiqueta `capturas`) con --update-goldens.
# dart_test.yaml los excluye de `flutter test` sin filtro; el exclude_tags de la config se UNE con cualquier -t de la
# línea de comandos (no se puede anular), así que acá se aparta la config durante la corrida y se restaura siempre.
# Escriben PNG a docs/**/evidencia/ (gitignored; el repo no versiona capturas, scripts/ci/sin_capturas.sh).
# Solo en Linux con Flutter 3.44.8 (los goldens se generan en esa combinación).
set -euo pipefail
cd "$(dirname "$0")/.."
mv dart_test.yaml dart_test.yaml.apartado
trap 'mv dart_test.yaml.apartado dart_test.yaml' EXIT
flutter test test/capturas --update-goldens --timeout 60s --dart-define=PAGOS_DE_PRUEBA=true "$@"
