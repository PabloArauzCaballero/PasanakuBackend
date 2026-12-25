import 'package:flutter/services.dart';
import 'package:flutter_test/flutter_test.dart';

import 'package:aportaya_movil/infraestructura/capacidades.dart';
import 'package:aportaya_movil/infraestructura/ios/biometria_ios.dart';
import 'package:aportaya_movil/infraestructura/ios/proteccion_pantalla_ios.dart';

/// H2.S1.M3 (madre H6.S1.M3) -- catorce casos: los SIETE puertos, por las DOS
/// plataformas, con la plataforma FORZADA (`forzarIOSParaPruebas`) en vez de confiar
/// en el sistema operativo real donde corre el test runner (que nunca es iOS).
///
/// También cubre el adaptador de Face ID (2026-12-09), que reemplazó al «no soportado»
/// de H2.S1.M2: habla por `bo.aportaya/biometria` con el contrato de Android, en sus
/// tres niveles (confirmado, cancelado/sin sensor, error del sistema).
void main() {
  TestWidgetsFlutterBinding.ensureInitialized();

  group('capacidadesDeLaPlataforma -- catorce casos (7 puertos x 2 plataformas)', () {
    final android = capacidadesDeLaPlataforma(forzarIOSParaPruebas: false);
    final ios = capacidadesDeLaPlataforma(forzarIOSParaPruebas: true);

    test('Android declara soporte PLENO en los siete puertos', () {
      expect(android.almacenSeguro, GradoDeSoporte.soportado);
      expect(android.conectividad, GradoDeSoporte.soportado);
      expect(android.biometria, GradoDeSoporte.soportado);
      expect(android.avisosPush, GradoDeSoporte.soportado);
      expect(android.camara, GradoDeSoporte.soportado);
      expect(android.proteccionPantalla, GradoDeSoporte.soportado);
      expect(android.haptica, GradoDeSoporte.soportado);
    });

    test(
      'iOS: AlmacenSeguro soportado (Keychain vía flutter_secure_storage)',
      () {
        expect(ios.almacenSeguro, GradoDeSoporte.soportado);
      },
    );

    test(
      'iOS: Conectividad soportada (connectivity_plus es multiplataforma real)',
      () {
        expect(ios.conectividad, GradoDeSoporte.soportado);
      },
    );

    test('iOS: Biometria soportada (Face ID por DesbloqueoLocalIos)', () {
      expect(ios.biometria, GradoDeSoporte.soportado);
    });

    test(
      'iOS: AvisosPush degradado (FCM sobre APNs; falta la clave APNs en Firebase)',
      () {
        expect(ios.avisosPush, GradoDeSoporte.degradado);
      },
    );

    test('iOS: Camara soportada (image_picker es multiplataforma real)', () {
      expect(ios.camara, GradoDeSoporte.soportado);
    });

    test(
      'iOS: ProteccionPantalla degradada (lienzo seguro de UIKit, sin FLAG_SECURE)',
      () {
        expect(ios.proteccionPantalla, GradoDeSoporte.degradado);
      },
    );

    test('iOS: Haptica soportada (HapticFeedback es del SDK de Flutter)', () {
      expect(ios.haptica, GradoDeSoporte.soportado);
    });
  });

  group('seguridadCriticaSoportada', () {
    test('Android: soportada (almacén y protección de pantalla plenos)', () {
      expect(
        capacidadesDeLaPlataforma(
          forzarIOSParaPruebas: false,
        ).seguridadCriticaSoportada,
        isTrue,
      );
    });

    test(
      'iOS: soportada (almacén pleno, protección de pantalla degradada)',
      () {
        expect(
          capacidadesDeLaPlataforma(
            forzarIOSParaPruebas: true,
          ).seguridadCriticaSoportada,
          isTrue,
        );
      },
    );
  });

  group('BiometriaIos habla con el receptor nativo de Face ID', () {
    const canal = MethodChannel('bo.aportaya/biometria');
    final llamadas = <MethodCall>[];

    void responder(Object? Function(MethodCall) r) {
      TestDefaultBinaryMessengerBinding.instance.defaultBinaryMessenger
          .setMockMethodCallHandler(canal, (call) async {
            llamadas.add(call);
            return r(call);
          });
    }

    tearDown(() {
      llamadas.clear();
      TestDefaultBinaryMessengerBinding.instance.defaultBinaryMessenger
          .setMockMethodCallHandler(canal, null);
    });

    test('correcto: disponible y confirmado, con el motivo visible', () async {
      responder((call) => true);
      final biometria = BiometriaIos();
      expect(await biometria.disponible(), isTrue);
      expect(await biometria.confirmar('Desbloqueá AportaYa'), isTrue);
      expect(llamadas.map((c) => c.method), ['disponible', 'confirmar']);
      expect(llamadas.last.arguments, {'motivo': 'Desbloqueá AportaYa'});
      expect(biometria.ultimoFallo, isNull);
    });

    test(
      'límite: sin Face ID ni código, o la persona cancela → false',
      () async {
        responder((call) => false);
        final biometria = BiometriaIos();
        expect(await biometria.disponible(), isFalse);
        expect(await biometria.confirmar('Desbloqueá AportaYa'), isFalse);
        expect(biometria.ultimoFallo, isNull);
      },
    );

    test(
      'inválido: el sistema no abre el diálogo → false y el fallo queda dicho',
      () async {
        responder(
          (call) => throw PlatformException(
            code: 'DESBLOQUEO',
            message: '-8: Biometry is locked out',
          ),
        );
        final biometria = BiometriaIos();
        expect(await biometria.confirmar('Desbloqueá AportaYa'), isFalse);
        expect(biometria.ultimoFallo, '-8: Biometry is locked out');
      },
    );
  });

  group('ProteccionPantallaIos habla con el receptor nativo', () {
    const canal = MethodChannel('bo.aportaya/proteccion_pantalla');

    tearDown(() {
      TestDefaultBinaryMessengerBinding.instance.defaultBinaryMessenger
          .setMockMethodCallHandler(canal, null);
    });

    test('activar() y desactivar() llegan al canal, en orden', () async {
      final llamadas = <String>[];
      TestDefaultBinaryMessengerBinding.instance.defaultBinaryMessenger
          .setMockMethodCallHandler(canal, (call) async {
            llamadas.add(call.method);
            return null;
          });

      final proteccion = ProteccionPantallaIos();
      await proteccion.activar();
      await proteccion.desactivar();

      expect(llamadas, ['activar', 'desactivar']);
    });

    test('sin receptor (prueba de widget) no falla', () async {
      final proteccion = ProteccionPantallaIos();
      await proteccion.activar();
      await proteccion.desactivar();
    });
  });
}
