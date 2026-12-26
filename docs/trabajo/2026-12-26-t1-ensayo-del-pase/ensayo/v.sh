v () 
{ 
    cp $P/version_test.dart $P/$1/apps/movil/test/ensayo_version_test.dart;
    ( cd $P/$1/apps/movil;
    timeout 250 flutter test test/ensayo_version_test.dart --dart-define=API=http://localhost:18080/api/v1 --dart-define=PAGOS_DE_PRUEBA=true 2>&1 | grep -E "APP|Error|failed|passed" | head -6 | cut -c1-220 )
}
