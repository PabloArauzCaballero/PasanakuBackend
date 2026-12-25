import 'dart:convert';
import 'dart:io';

/// El doble declarado del REST (regla 65): los ejemplos del simulado, generados desde
/// `conversaciones.yaml` 0.1.0 con `yarn workspace @aportaya/simulado ejemplos`.
/// `flutter test` corre con el directorio del paquete como actual (`apps/movil`).
Map<String, Object?> ejemplo(String operacion, String escenario) {
  final archivo = File(
    '../../packages/simulado/ejemplos/conversaciones/$operacion.json',
  );
  final todo = jsonDecode(archivo.readAsStringSync()) as Map<String, Object?>;
  final escenarios = todo['escenarios']! as Map<String, Object?>;
  final elegido = escenarios[escenario]! as Map<String, Object?>;
  return elegido;
}

Map<String, Object?> cuerpo(String operacion, [String escenario = 'ok']) =>
    ejemplo(operacion, escenario)['cuerpo']! as Map<String, Object?>;
