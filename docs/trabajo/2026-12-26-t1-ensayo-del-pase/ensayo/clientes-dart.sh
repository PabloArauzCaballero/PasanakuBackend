: "${S:?falta S, la carpeta de trabajo fuera del repo}"; export PATH=$S/sdk/flutter/bin:$PATH; cd $S/pase/w-viejo/clientes/dart
for c in */; do (cd $c; dart pub get >/dev/null 2>&1; dart run build_runner build --delete-conflicting-outputs >/tmp/brv.log 2>&1 || { echo "FALLA $c"; tail -3 /tmp/brv.log; }); done; echo generados
cd $S/pase/w-viejo/apps/movil; flutter pub get 2>&1 | tail -3
