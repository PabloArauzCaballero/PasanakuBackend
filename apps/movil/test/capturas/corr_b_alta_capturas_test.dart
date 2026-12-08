@Tags(['capturas'])
library;

import 'package:aportaya_cliente_identidad/aportaya_cliente_identidad.dart';
import 'package:aportaya_movil/pantallas/identidad/dominio/estado_alta.dart';
import 'package:aportaya_movil/pantallas/identidad/pantalla_registro.dart';
import 'package:aportaya_movil/pantallas/identidad/textos_del_alta.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';

import '../comun.dart';
import 'ayudas_de_captura.dart';

/// Evidencia visual (no golden de comparación) de CORR-B (2026-12-04): el alta con
/// la contraseña repetida, tres tamaños × dos temas. Los PNG no se versionan
/// (`evidencia/capturas/.gitignore`, y el CI los rechaza con `sin_capturas.sh`):
/// `flutter test test/capturas/corr_b_alta_capturas_test.dart --update-goldens`.
const _salida =
    '../../../../docs/trabajo/2026-12-04-corr-b-alta/evidencia/capturas';

Finder _campo(String etiqueta) => find.descendant(
  of: find.bySemanticsLabel(RegExp('^$etiqueta')),
  matching: find.byType(TextField),
);

void main() {
  setUpAll(cargarFuentesReales);

  Future<ProviderContainer> montar(
    WidgetTester t,
    Brightness b,
    Size tam,
    bool continuar,
  ) async {
    final (:dio, adaptador: _) = dioSimulado();
    await montarParaCaptura(
      t,
      PantallaDeRegistro(continuar: continuar),
      dio,
      b,
      tam,
    );
    await t.pumpAndSettle();
    return ProviderScope.containerOf(
      t.element(find.byType(PantallaDeRegistro)),
    );
  }

  Future<void> noCoinciden(WidgetTester t) async {
    await t.enterText(_campo(TextosDelAlta.claveNueva), 'Mar-de-nubes-27');
    await t.enterText(_campo(TextosDelAlta.claveRepetida), 'Mar-de-nubes-72');
    final boton = find.text('Continuar');
    await t.ensureVisible(boton);
    await t.tap(boton);
    await t.pumpAndSettle();
    await t.ensureVisible(find.text(TextosDelAlta.claveNoCoincide));
    // Que se vean los dos campos y el error, no solo el error.
    await t.ensureVisible(_campo(TextosDelAlta.claveNueva));
    await t.pumpAndSettle();
  }

  final estados =
      <String, (bool, Future<void> Function(WidgetTester, ProviderContainer))>{
        'paso1': (false, (t, c) async {}),
        'paso1-no-coinciden': (
          false,
          (t, c) async {
            await t.enterText(find.byType(TextField).at(0), '71234567');
            await t.enterText(
              find.byType(TextField).at(1),
              'persona@example.invalid',
            );
            await noCoinciden(t);
          },
        ),
        'clave-al-final': (
          true,
          (t, c) async {
            final alta = c.read(altaProvider.notifier);
            alta.state = alta.state.restaurarDesdeBorrador(
              BorradorOnboarding(
                correo: 'persona@example.invalid',
                telefonoE164: '+59170000001',
                pasoPendiente: BorradorOnboardingPasoPendienteEnum.contrato,
              ),
            );
            await t.pumpAndSettle();
          },
        ),
        'clave-al-final-no-coinciden': (
          true,
          (t, c) async {
            final alta = c.read(altaProvider.notifier);
            alta.state = alta.state.restaurarDesdeBorrador(
              BorradorOnboarding(
                correo: 'persona@example.invalid',
                telefonoE164: '+59170000001',
                pasoPendiente: BorradorOnboardingPasoPendienteEnum.contrato,
              ),
            );
            await t.pumpAndSettle();
            await noCoinciden(t);
          },
        ),
      };

  for (final MapEntry(key: nombre, value: (continuar, preparar))
      in estados.entries) {
    for (final MapEntry(key: tamano, value: tam) in tamanosDeCaptura.entries) {
      for (final (brillo, tema) in [
        (Brightness.light, 'claro'),
        (Brightness.dark, 'oscuro'),
      ]) {
        testWidgets('$nombre · $tamano · $tema', (t) async {
          final c = await montar(t, brillo, tam, continuar);
          await preparar(t, c);
          await t.pumpAndSettle();
          await fotoDeCaptura(t, '$_salida/$nombre-$tamano-$tema.png', nombre);
          await t.pump(const Duration(seconds: 4));
        });
      }
    }
  }
}
