// Los recorridos de integration_test no pueden depender de CUÁNDO el sistema prende la accesibilidad.
import 'dart:io';

import 'package:flutter/widgets.dart';
import 'package:flutter_test/flutter_test.dart';

import '../../integration_test/_semantica.dart';

/// Prende la accesibilidad del sistema en la misma ventana en que lo hace iOS: después de que
/// `flutter_test` contó las manijas abiertas y antes de entrar al cuerpo de la prueba.
class _SistemaPrendeLaAccesibilidad extends TestVariant<bool> {
  const _SistemaPrendeLaAccesibilidad();

  @override
  Iterable<bool> get values => const [true];

  @override
  String describeValue(bool value) =>
      'el sistema la prende con la prueba empezada';

  @override
  Future<void> setUp(bool value) async {
    TestWidgetsFlutterBinding
            .instance
            .platformDispatcher
            .semanticsEnabledTestValue =
        value;
  }

  @override
  Future<void> tearDown(bool value, Object? memento) async {}
}

void main() {
  TestWidgetsFlutterBinding.ensureInitialized();
  ignorarAvisosDeSemanticaDelSistema();

  // El propio cierre de la prueba es la aserción: sin el arreglo falla con «A SemanticsHandle
  // was active at the end of the test», igual que en el simulador.
  testWidgets(
    'la prueba termina sin manijas abiertas',
    (t) async {
      await t.pumpWidget(const SizedBox());
      expect(t.binding.platformDispatcher.semanticsEnabled, isTrue);
    },
    variant: const _SistemaPrendeLaAccesibilidad(),
  );

  testWidgets('una manija que abre la prueba se sigue contando', (t) async {
    final antes = t.binding.debugOutstandingSemanticsHandles;
    final manija = t.ensureSemantics();
    expect(t.binding.debugOutstandingSemanticsHandles, antes + 1);
    manija.dispose();
    expect(t.binding.debugOutstandingSemanticsHandles, antes);
  });

  test('ningún recorrido llama a patrolTest directo: usa recorrido()', () {
    final directos = [
      for (final f in Directory(
        'integration_test',
      ).listSync().whereType<File>())
        if (f.path.endsWith('_test.dart') &&
            f.readAsStringSync().contains('patrolTest('))
          f.path,
    ];
    expect(
      directos,
      isEmpty,
      reason: 'recorrido() está en integration_test/_soporte.dart',
    );
  });
}
