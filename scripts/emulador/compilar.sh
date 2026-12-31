#!/usr/bin/env bash
# Compila los APK de prueba ANTES de arrancar el emulador: Gradle (hasta 8 GB) junto con el emulador y la pila
# tumbó el runner («shutdown signal», corrida 53043277681).
#   compilar.sh <camara|pago|grupo> <carpeta-de-apk>
set -euo pipefail
modo="${1:?camara|pago|grupo}"; destino="${2:?carpeta}"
raiz="$(cd "$(dirname "$0")/../.." && pwd)"; mkdir -p "$destino"
cd "$raiz/apps/movil"
flutter pub get
case "$modo" in
  camara) pruebas=(e02_camara_del_alta_test) ;;
  pago) pruebas=(e01_pagar_qr_leido_test) ;;
  grupo) pruebas=(e03_vista_previa_del_grupo_test) ;;
esac
for p in "${pruebas[@]}"; do
  flutter build apk --debug --no-pub --target-platform android-x64 -t "integration_test/emulador/$p.dart" \
    --dart-define=CAPTURAS_PERMITIDAS=true --dart-define=API=http://10.0.2.2/api/v1
  cp build/app/outputs/flutter-apk/app-debug.apk "$destino/$p.apk"
done
(cd android && ./gradlew --stop)
