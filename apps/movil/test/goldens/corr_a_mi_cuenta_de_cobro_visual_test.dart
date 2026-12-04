import 'dart:async';

import 'package:aportaya_movil/pantallas/pasanaku/cobro/dominio/cobro_simulado.dart';
import 'package:aportaya_movil/pantallas/pasanaku/cobro/dominio/mi_cobro.dart';
import 'package:aportaya_movil/pantallas/pasanaku/cobro/dominio/proveedores_del_cobro.dart';
import 'package:aportaya_movil/pantallas/pasanaku/cobro/dominio/puerto_del_cobro.dart';
import 'package:aportaya_movil/pantallas/pasanaku/cobro/pantalla_mi_cuenta_de_cobro.dart';
import 'package:aportaya_movil/proveedores/sesion.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';

import '../comun.dart';
import 'cargar_fuentes_de_aplicacion.dart';

/// REV-A R-A-02/R-A-04 · «Mi cuenta de cobro»: goldens en 3 anchos × 2 temas (generados en
/// Linux, `pasanaku-flutter-linux:3.44.8`) y las guías de accesibilidad (contraste, área
/// táctil, etiqueta) en carga, vacío, pendiente, en espera, lista y error, en los dos temas.
/// Contra el DOBLE declarado del cobro (regla 65); datos SINTÉTICOS.
// REV-A R-A-14: en la carpeta versionada de goldens de la app (evidencia/**/*.png se ignora).
const _goldens = 'imagenes/corr_a_mi_cuenta_de_cobro/';
final _ahora = DateTime.utc(2026, 12, 1, 15);

/// La carga: una lectura que no termina mientras se mide.
class _SinRespuesta implements PuertoDelCobro {
  final _nunca = Completer<CuentaDestino?>();
  @override
  Future<CuentaDestino?> miCuenta() => _nunca.future;
  @override
  dynamic noSuchMethod(Invocation i) => super.noSuchMethod(i);
}

Future<void> _montar(
  WidgetTester tester,
  PuertoDelCobro puerto, {
  required Brightness brillo,
  required Size tamano,
  bool asentarLaPantalla = true,
}) async {
  tester.view.physicalSize = tamano;
  tester.view.devicePixelRatio = 1;
  addTearDown(tester.view.reset);
  final (:dio, adaptador: _) = dioSimulado();
  await tester.pumpWidget(
    conApp(
      const PantallaMiCuentaDeCobro(),
      dio: dio,
      brillo: brillo,
      movimientoReducido: true,
      extra: [
        puertoDelCobroProvider.overrideWithValue(puerto),
        relojDeSesionProvider.overrideWithValue(() => _ahora),
      ],
    ),
  );
  if (asentarLaPantalla) {
    await asentar(tester);
  } else {
    await tester.pump();
  }
}

String _tema(Brightness b) => b == Brightness.light ? 'claro' : 'oscuro';

void main() {
  setUpAll(cargarFuentesDeAplicacion);

  for (final brillo in [Brightness.light, Brightness.dark]) {
    for (final (ancho, alto) in [(360, 740), (768, 1024), (1280, 800)]) {
      testWidgets('en espera · ${_tema(brillo)} · $ancho dp', (tester) async {
        await _montar(
          tester,
          CobroSimulado(EscenarioDelCobro.netoCero, ahora: _ahora),
          brillo: brillo,
          tamano: Size(ancho.toDouble(), alto.toDouble()),
        );
        expect(find.text('Espera de seguridad'), findsOneWidget);
        expect(tester.takeException(), isNull);
        await expectLater(
          find.byType(PantallaMiCuentaDeCobro),
          matchesGoldenFile(
            '${_goldens}en-espera-${_tema(brillo)}-$ancho.png',
          ),
        );
      });
    }

    testWidgets('sin cuenta · ${_tema(brillo)} · 412 dp', (tester) async {
      await _montar(
        tester,
        CobroSimulado(EscenarioDelCobro.limite, ahora: _ahora),
        brillo: brillo,
        tamano: const Size(412, 1400),
      );
      expect(find.text('Guardar cuenta'), findsOneWidget);
      await expectLater(
        find.byType(PantallaMiCuentaDeCobro),
        matchesGoldenFile('${_goldens}sin-cuenta-${_tema(brillo)}-412.png'),
      );
    });

    group('accesibilidad · ${_tema(brillo)}', () {
      final estados = <String, PuertoDelCobro Function()>{
        'vacío (sin cuenta)': () =>
            CobroSimulado(EscenarioDelCobro.limite, ahora: _ahora),
        'pendiente': () =>
            CobroSimulado(EscenarioDelCobro.cuentaPendiente, ahora: _ahora),
        'en espera': () =>
            CobroSimulado(EscenarioDelCobro.netoCero, ahora: _ahora),
        'lista': () => CobroSimulado(EscenarioDelCobro.correcto, ahora: _ahora),
        'error': () => CobroSimulado(EscenarioDelCobro.invalido, ahora: _ahora),
      };
      for (final MapEntry(key: estado, value: puerto) in estados.entries) {
        testWidgets('$estado: contraste, área táctil y etiquetas', (
          tester,
        ) async {
          final manija = tester.ensureSemantics();
          await _montar(
            tester,
            puerto(),
            brillo: brillo,
            tamano: const Size(412, 1400),
          );
          await expectLater(tester, meetsGuideline(textContrastGuideline));
          await expectLater(tester, meetsGuideline(androidTapTargetGuideline));
          await expectLater(tester, meetsGuideline(labeledTapTargetGuideline));
          manija.dispose();
        });
      }

      testWidgets('carga: contraste y etiquetas', (tester) async {
        final manija = tester.ensureSemantics();
        await _montar(
          tester,
          _SinRespuesta(),
          brillo: brillo,
          tamano: const Size(412, 900),
          asentarLaPantalla: false,
        );
        await expectLater(tester, meetsGuideline(textContrastGuideline));
        await expectLater(tester, meetsGuideline(labeledTapTargetGuideline));
        manija.dispose();
      });
    });
  }
}
