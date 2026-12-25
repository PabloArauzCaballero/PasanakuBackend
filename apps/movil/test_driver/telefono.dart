// Driver de las pruebas «en teléfono» en modo profile o release (`flutter test` solo corre en debug).
// Las líneas FILA|/MANOS|/CAPTURA| las imprime la app; el script las toma del log de `flutter drive`.
import 'package:integration_test/integration_test_driver.dart';

Future<void> main() => integrationDriver();
