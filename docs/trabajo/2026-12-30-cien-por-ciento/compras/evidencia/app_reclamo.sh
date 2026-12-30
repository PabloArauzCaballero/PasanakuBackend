#!/usr/bin/env bash
# Corre el lado de la app contra la pila local. Uso: app_reclamo.sh <compraId> (con CICLO_SECRETOS y flutter en PATH).
set -euo pipefail
aqui="$(cd "$(dirname "$0")" && pwd)"
cd "$aqui/../../../../../apps/movil"
cp "$aqui/app_reclamo_test.dart.txt" test/zz_reclamo_servidor_real_test.dart
trap 'rm -f test/zz_reclamo_servidor_real_test.dart' EXIT
COMPRA="$1" TOKEN="$CICLO_SECRETOS/token" flutter test test/zz_reclamo_servidor_real_test.dart --dart-define=API=http://127.0.0.1/api/v1
