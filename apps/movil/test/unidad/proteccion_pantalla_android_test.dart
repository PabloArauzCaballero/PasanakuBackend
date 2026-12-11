import 'package:aportaya_movil/infraestructura/android/proteccion_pantalla_android.dart';
import 'package:flutter/services.dart';
import 'package:flutter_test/flutter_test.dart';

/// dec11 lote21 · H1.S2.M2: el define CAPTURAS_PERMITIDAS apaga FLAG_SECURE solo en builds de prueba.
void main() {
  TestWidgetsFlutterBinding.ensureInitialized();
  const canal = MethodChannel('bo.aportaya/proteccion_pantalla');
  late List<String> llamadas;

  setUp(() {
    llamadas = [];
    TestDefaultBinaryMessengerBinding.instance.defaultBinaryMessenger
        .setMockMethodCallHandler(canal, (c) async {
          llamadas.add(c.method);
          return null;
        });
  });

  test('release: el define se ignora, FLAG_SECURE sigue activa (regla 90)', () {
    expect(capturasPermitidasEnBuild(define: true, release: true), isFalse);
    expect(capturasPermitidasEnBuild(define: false, release: true), isFalse);
  });

  test('build de prueba con el define: se permiten capturas', () {
    expect(capturasPermitidasEnBuild(define: true, release: false), isTrue);
    expect(capturasPermitidasEnBuild(define: false, release: false), isFalse);
  });

  test('con capturas permitidas, activar no llama al canal', () async {
    await ProteccionPantallaAndroid(canal, true).activar();
    expect(llamadas, isEmpty);
  });

  test('sin el define (por omisión), activar llama al canal', () async {
    await ProteccionPantallaAndroid(canal, false).activar();
    expect(llamadas, ['activar']);
  });
}
