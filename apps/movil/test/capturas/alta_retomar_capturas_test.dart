@Tags(['capturas'])
library;

import 'package:aportaya_cliente_identidad/aportaya_cliente_identidad.dart';
import 'package:aportaya_movil/pantallas/identidad/continuar_alta.dart';
import 'package:aportaya_movil/pantallas/identidad/dominio/estado_alta.dart';
import 'package:aportaya_movil/pantallas/identidad/pantalla_registro.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:aportaya_movil/pantallas/identidad/textos.dart';
import 'package:http_mock_adapter/http_mock_adapter.dart';

import '../comun.dart';
import 'ayudas_de_captura.dart';

/// Evidencia visual (no golden de comparación) de «continuar con solo el correo»
/// (trabajo 2026-12-03-alta-retomar): tres tamaños × dos temas × los estados del
/// paso. Los PNG no se versionan (`evidencia/capturas/.gitignore`):
/// `flutter test test/capturas/alta_retomar_capturas_test.dart --update-goldens`.
const _salida =
    '../../../../docs/trabajo/2026-12-03-alta-retomar/evidencia/capturas';

void main() {
  setUpAll(cargarFuentesReales);

  Future<ProviderContainer> montar(
    WidgetTester t,
    Brightness b,
    Size tam,
  ) async {
    final (:dio, :adaptador) = dioSimulado();
    adaptador.onPost(
      '/usuarios/verificaciones/correo',
      // F1.L4.M13: un correo con cuenta recibe la misma respuesta que uno libre.
      (s) => s.reply(202, {
        'verificacionId': 'dddddddd-0000-4000-8000-0000000000a1',
        'destinoEnmascarado': 'pe***@example.invalid',
        'expiraEn': '2099-01-01T00:00:00Z',
      }),
      data: Matchers.any,
    );
    await montarParaCaptura(
      t,
      const PantallaDeRegistro(continuar: true),
      dio,
      b,
      tam,
    );
    return ProviderScope.containerOf(
      t.element(find.byType(PantallaDeRegistro)),
    );
  }

  final estados =
      <String, Future<void> Function(WidgetTester, ProviderContainer)>{
        'retomar': (t, c) async {},
        'retomar-codigo-ya-tengo-cuenta': (t, c) async {
          await t.enterText(
            find.byType(TextField).first,
            'persona@example.invalid',
          );
          final boton = find.text(TextosContinuarAlta.enviarCodigo);
          await t.ensureVisible(boton);
          await t.tap(boton);
          await t.pumpAndSettle();
          await t.ensureVisible(find.text(TextosIdentidad.yaTengoCuenta));
        },
        'clave-al-final': (t, c) async {
          final alta = c.read(altaProvider.notifier);
          alta.state = alta.state.restaurarDesdeBorrador(
            BorradorOnboarding(
              correo: 'persona@example.invalid',
              telefonoE164: '+59170000001',
              pasoPendiente: BorradorOnboardingPasoPendienteEnum.contrato,
            ),
          );
        },
        'sin-borrador-paso1': (t, c) async {
          final alta = c.read(altaProvider.notifier);
          alta.state = alta.state.copiarCon(
            datos: alta.state.datos.copiarCon(
              correo: 'persona@example.invalid',
            ),
            codigoConfirmado: true,
            verificacionCorreoId: 'dddddddd-0000-4000-8000-0000000000a1',
          );
        },
      };

  for (final MapEntry(key: nombre, value: preparar) in estados.entries) {
    for (final MapEntry(key: tamano, value: tam) in tamanosDeCaptura.entries) {
      for (final (brillo, tema) in [
        (Brightness.light, 'claro'),
        (Brightness.dark, 'oscuro'),
      ]) {
        testWidgets('$nombre · $tamano · $tema', (t) async {
          final c = await montar(t, brillo, tam);
          await preparar(t, c);
          await t.pumpAndSettle();
          await fotoSinExigir(t, '$_salida/$nombre-$tamano-$tema.png');
          await t.pump(const Duration(seconds: 4));
        });
      }
    }
  }
}
