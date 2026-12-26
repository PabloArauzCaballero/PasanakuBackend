. $S/funciones.sh; export PATH=$S/sdk/flutter/bin:$PATH; cd $P/w-viejo/apps/movil; cp $P/app_vieja_test.dart test/ensayo_app_test.dart
$P/venv/bin/python $P/app.py $P/app.json; chmod 600 $P/app.json
timeout 400 flutter test test/ensayo_app_test.dart --timeout 180s --dart-define=API=http://localhost:18080/api/v1 --dart-define=DATOS=$P/app.json --dart-define=TOTP=$P/totp.py --dart-define=PAGOS_DE_PRUEBA=true 2>&1 | grep -E "APP|Error|error|passed|failed|lib/|Exception|test/" | cut -c1-420 | head -40
