import 'package:aportaya_diseno/atomos/campo_o_t_p.dart';
import 'package:aportaya_movil/dominio/cu11_cuenta_de_retiro.dart';
import 'package:aportaya_movil/pantallas/billetera/pantalla_retirar.dart';
import 'package:aportaya_movil/proveedores/sesion.dart';
import 'package:flutter/material.dart';
import 'package:flutter/rendering.dart';
import 'package:flutter_test/flutter_test.dart';

import '../comun.dart';
import 'cargar_fuentes_de_aplicacion.dart';

const _cuenta = '11111111-1111-4111-8111-111111111111';
const _destino = '22222222-2222-4222-8222-222222222222';
final _ahora = DateTime.utc(2026, 12, 10, 12);
const _evidencia =
    '../../../../docs/trabajo/2026-12-10-dec11-lote8/evidencia/visual/';

class _Puerto implements PuertoCuentaDeRetiro {
  @override
  Future<CuentaDeRetiro?> actual() async => const CuentaDeRetiro(
    instrumentoId: _destino,
    entidadFinanciera: 'Banco de prueba',
    enmascarado: '•••• 4321',
    estado: EstadoDeInstrumento.verificado,
  );
}

enum _Estado { formulario, codigo, codigoIncorrecto, sinFactor }

/// dec11 lote8 · el retiro con segundo factor, en los tres anchos, los dos temas y con texto al 130 %. Datos SINTÉTICOS:
/// el doble del transporte responde lo que el contrato dice; la cuenta es la de un puerto declarado (regla 65).
void main() {
  setUpAll(cargarFuentesDeAplicacion);

  for (final ancho in [360, 412, 600]) {
    for (final brillo in [Brightness.light, Brightness.dark]) {
      final tema = brillo == Brightness.light ? 'claro' : 'oscuro';
      for (final estado in _Estado.values) {
        testWidgets(
          'retiro · ${estado.name} · $tema · $ancho dp · texto 130 %',
          (tester) async {
            final alto = switch (ancho) {
              360 => 800,
              412 => 900,
              _ => 1000,
            };
            tester.view.physicalSize = Size(ancho.toDouble(), alto.toDouble());
            tester.view.devicePixelRatio = 1;
            tester.platformDispatcher.textScaleFactorTestValue = 1.3;
            tester.platformDispatcher.accessibilityFeaturesTestValue =
                const FakeAccessibilityFeatures(disableAnimations: true);
            addTearDown(tester.view.reset);
            addTearDown(tester.platformDispatcher.clearAllTestValues);
            addTearDown(
              tester.platformDispatcher.clearAccessibilityFeaturesTestValue,
            );

            final (:dio, :adaptador) = dioSimulado();
            adaptador
              ..onPost('/sesiones/desafios', (s) {
                if (estado == _Estado.sinFactor) {
                  return s.reply(422, {
                    'codigo': 'AP-CU04-06',
                    'mensaje': 'sin factor',
                    'trazaId': 'traza-g',
                  });
                }
                return s.reply(201, {
                  'desafioId': '33333333-3333-4333-8333-333333333333',
                  'expiraEn': _ahora
                      .add(const Duration(minutes: 5))
                      .toIso8601String(),
                  'tipoDeFactor': 'TOTP',
                });
              })
              ..onPost(
                RegExp(r'/sesiones/desafios/[^/]+/verificacion'),
                (s) => s.reply(422, {
                  'codigo': 'AP-CU04-04',
                  'mensaje': 'codigo',
                  'trazaId': 'traza-g',
                }),
              );
            await tester.pumpWidget(
              conApp(
                const PantallaRetirar(cuentaId: _cuenta),
                dio: dio,
                brillo: brillo,
                movimientoReducido: true,
                extra: [
                  puertoCuentaDeRetiroProvider.overrideWithValue(_Puerto()),
                  relojDeSesionProvider.overrideWithValue(() => _ahora),
                ],
              ),
            );
            await tester.pump();
            await tester.pump();
            if (estado != _Estado.formulario) {
              await teclearMonto(tester, '250');
              await tester.pump();
              await tester.tap(
                find.widgetWithText(
                  FilledButton,
                  'Confirmar con tu segundo factor',
                ),
              );
              await asentar(tester);
            }
            if (estado == _Estado.codigoIncorrecto) {
              await tester.enterText(
                find
                    .descendant(
                      of: find.byType(CampoOTP),
                      matching: find.byType(TextField),
                    )
                    .first,
                '000000',
              );
              await asentar(tester);
            }

            final pantalla = find.byType(PantallaRetirar);
            expect(Theme.of(tester.element(pantalla)).brightness, brillo);
            switch (estado) {
              case _Estado.formulario:
                expect(
                  find.text('Banco de prueba · •••• 4321'),
                  findsOneWidget,
                );
                expect(find.byType(CampoOTP), findsNothing);
              case _Estado.codigo:
                expect(find.byType(CampoOTP), findsOneWidget);
                expect(find.text('El código vence en 5:00'), findsOneWidget);
              case _Estado.codigoIncorrecto:
                expect(
                  find.text('Ese código no es el correcto'),
                  findsOneWidget,
                );
                expect(
                  find.widgetWithText(FilledButton, 'Pedir otro código'),
                  findsOneWidget,
                );
              case _Estado.sinFactor:
                expect(
                  find.text('Todavía no activaste tu segundo factor'),
                  findsOneWidget,
                );
                expect(find.text('Activar mi segundo factor'), findsOneWidget);
            }
            // Ningún texto se corta ni desborda con la letra al 130 %.
            expect(tester.takeException(), isNull);
            for (final p in tester.widgetList<RichText>(
              find.byType(RichText),
            )) {
              final r = tester.renderObject<RenderParagraph>(
                find.byWidget(p).first,
              );
              expect(r.didExceedMaxLines, isFalse);
            }

            await expectLater(
              pantalla,
              matchesGoldenFile(
                '${_evidencia}retiro-${estado.name}-$tema-$ancho-130.png',
              ),
            );
          },
        );
      }
    }
  }
}
