#!/usr/bin/env bash
# Compila los APK de prueba ANTES de arrancar el emulador: Gradle (hasta 8 GB) junto con el emulador y la pila
# tumbó el runner («shutdown signal», corrida 53043277681).
#   compilar.sh <camara|pago|grupo|tienda> <carpeta-de-apk>
set -euo pipefail
modo="${1:?camara|pago|grupo|tienda}"; destino="${2:?carpeta}"
raiz="$(cd "$(dirname "$0")/../.." && pwd)"; mkdir -p "$destino"
cd "$raiz/apps/movil"
flutter pub get
extra=()
case "$modo" in
  camara) pruebas=(emulador/e02_camara_del_alta_test) ;;
  # t10 paga la recarga con la simulación, que solo existe en una compilación de pruebas.
  pago) pruebas=(emulador/e01_pagar_qr_leido_test telefono/t01_arranque_testflight_test telefono/t10_recarga_capturas_test emulador/e06_cobros_por_reclamar_test emulador/e07_recarga_en_revision_test)
    extra=(--dart-define=PAGOS_DE_PRUEBA=true) ;;
  grupo) pruebas=(emulador/e03_grupo_leido_y_lleno_test) ;;
  tienda) pruebas=(emulador/e04_tienda_test emulador/e05_tienda_apagada_test) ;;
esac
for p in "${pruebas[@]}"; do
  flutter build apk --debug --no-pub --target-platform android-x64 -t "integration_test/$p.dart" \
    --dart-define=CAPTURAS_PERMITIDAS=true --dart-define=API=http://10.0.2.2/api/v1 ${extra[@]+"${extra[@]}"}
  cp build/app/outputs/flutter-apk/app-debug.apk "$destino/$(basename "$p").apk"
done
(cd android && ./gradlew --stop)
