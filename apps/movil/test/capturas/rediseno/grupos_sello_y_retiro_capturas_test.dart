@Tags(['capturas'])
library;

import 'package:aportaya_cliente_grupos/aportaya_cliente_grupos.dart'
    show SalidaRetiro, SalidaRetiroPosicionEnum;
import 'package:aportaya_cliente_transparencia/aportaya_cliente_transparencia.dart';
import 'package:aportaya_diseno/tema.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:aportaya_movil/pantallas/pasanaku/dominio/cu65_solicitar_retiro.dart';
import 'package:aportaya_movil/pantallas/pasanaku/dominio/cu73_verificar_transparencia.dart';
import 'package:aportaya_movil/pantallas/pasanaku/pantalla_retiro.dart';
import 'package:aportaya_movil/pantallas/pasanaku/pantalla_transparencia.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_riverpod/misc.dart' show Override;
import 'package:flutter_test/flutter_test.dart';

import '../ayudas_de_captura.dart';
import 'matriz.dart';

class _Retiro extends SolicitarRetiro {
  _Retiro(this.salida);
  final SalidaRetiro? salida;
  @override
  Future<SalidaRetiro?> build() async => salida;
}

/// H6.S2.M6 y H6.S2.M8: los estados con datos que el arnés general no llena (su contrato de
/// ejemplo trae cero bloques y no hay retiro enviado). Datos SINTÉTICOS.
void main() {
  setUpAll(cargarFuentesReales);
  final escenas = <String, (List<Override>, Widget, bool)>{
    'transparencia-integra': (
      [
        verificarCadenaProvider.overrideWith(
          (ref, id) async =>
              SalidaVerificacionCadena(integra: true, bloquesVerificados: 128),
        ),
      ],
      const PantallaTransparencia(grupoId: 'g'),
      false,
    ),
    'transparencia-rota': (
      [
        verificarCadenaProvider.overrideWith(
          (ref, id) async => SalidaVerificacionCadena(
            integra: false,
            bloquesVerificados: 40,
            primerBloqueFallido: 17,
            componenteFallido:
                SalidaVerificacionCadenaComponenteFallidoEnum.HASH_ANTERIOR,
          ),
        ),
      ],
      const PantallaTransparencia(grupoId: 'g'),
      false,
    ),
    'retiro-resultado-deuda': (
      [
        solicitarRetiroProvider.overrideWith(
          () => _Retiro(
            SalidaRetiro(
              solicitudId: 's',
              posicion: SalidaRetiroPosicionEnum.DEUDORA,
            ),
          ),
        ),
      ],
      const PantallaRetiro(grupoId: 'g', participanteId: 'p'),
      false,
    ),
    'retiro-hoja': (
      [solicitarRetiroProvider.overrideWith(() => _Retiro(null))],
      const PantallaRetiro(grupoId: 'g', participanteId: 'p'),
      true,
    ),
  };
  for (final MapEntry(key: nombre, value: (over, pantalla, hoja))
      in escenas.entries) {
    for (final MapEntry(key: vp, value: tam) in viewportsDeCaptura.entries) {
      for (final MapEntry(key: tema, value: brillo) in temasDeCaptura.entries) {
        testWidgets('$nombre · $vp · $tema', (t) async {
          t.view.physicalSize = tam;
          t.view.devicePixelRatio = 1;
          addTearDown(t.view.reset);
          await t.pumpWidget(
            ProviderScope(
              overrides: over,
              child: MaterialApp(
                debugShowCheckedModeBanner: false,
                theme: temaDesde(Tokens.claro, Brightness.light),
                darkTheme: temaDesde(Tokens.oscuro, Brightness.dark),
                themeMode: brillo == Brightness.dark
                    ? ThemeMode.dark
                    : ThemeMode.light,
                home: pantalla,
              ),
            ),
          );
          await t.pump(const Duration(seconds: 1));
          // La entrada del estado (fundido) arranca en el primer cuadro: segundo pump para verla entera.
          await t.pump(const Duration(seconds: 1));
          if (hoja) {
            await t.enterText(
              find.byType(TextField).first,
              'Me mudo de ciudad',
            );
            await t.pump();
            await t.tap(find.text('Solicitar el retiro'));
            await t.pump();
            await t.pump(const Duration(seconds: 1));
          }
          expect(t.takeException(), isNull);
          await expectLater(
            find.byType(MaterialApp),
            matchesGoldenFile(
              '../../../../../docs/trabajo/2026-10-21-rediseno-bancario/'
              'evidencia/despues-b/grupos/$nombre${'__'}$vp${'__'}$tema.png',
            ),
          );
        });
      }
    }
  }
}
