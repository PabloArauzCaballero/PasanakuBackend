@Tags(['capturas'])
library;

import 'package:aportaya_diseno/tema.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:aportaya_movil/pantallas/notificaciones/dominio.dart';
import 'package:aportaya_movil/pantallas/notificaciones/pantalla_de_bandeja.dart';
import 'package:aportaya_movil/pantallas/notificaciones/proveedor_bandeja.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';

import '../ayudas_de_captura.dart';
import 'matriz.dart';

class _Bandeja extends BandejaNotificaciones {
  _Bandeja(this.avisos);
  final List<Notificacion> avisos;
  @override
  List<Notificacion> build() => avisos;
}

/// H6.S4.M4: la bandeja CON avisos (el arnés general no la llena: es un estado local).
/// Datos SINTÉTICOS. Captura la matriz de datos y de peor caso (300 avisos, título largo).
void main() {
  setUpAll(cargarFuentesReales);
  final hoy = DateTime.now();
  Notificacion aviso(
    int i,
    DateTime cuando, {
    bool leida = false,
    String? titulo,
  }) => Notificacion(
    id: 'a$i',
    titulo: titulo ?? 'Aviso sintético $i',
    detalle: 'Detalle del aviso sintético $i',
    cuando: cuando,
    tono: ['info', 'ok', 'aviso', 'error'][i % 4],
    leida: leida,
  );
  final datos = [
    aviso(1, hoy),
    aviso(2, hoy, leida: true),
    aviso(3, hoy.subtract(const Duration(days: 1))),
    aviso(4, hoy.subtract(const Duration(days: 1)), leida: true),
    aviso(5, DateTime(2026, 11, 3, 9), leida: true),
  ];
  final peor = [
    for (var i = 0; i < 300; i++)
      aviso(
        i,
        hoy.subtract(Duration(days: i ~/ 20)),
        leida: i % 3 == 0,
        titulo: i == 0
            ? 'Aviso con un título larguísimo que tiene que partirse en varias líneas sin romper la fila ni el encabezado del día'
            : null,
      ),
  ];

  for (final (estado, avisos) in [('datos', datos), ('peorCaso', peor)]) {
    for (final MapEntry(key: vp, value: tam) in viewportsDeCaptura.entries) {
      for (final MapEntry(key: tema, value: brillo) in temasDeCaptura.entries) {
        testWidgets('bandeja con avisos · $estado · $vp · $tema', (t) async {
          t.view.physicalSize = tam;
          t.view.devicePixelRatio = 1;
          addTearDown(t.view.reset);
          await t.pumpWidget(
            ProviderScope(
              overrides: [bandejaProvider.overrideWith(() => _Bandeja(avisos))],
              child: MaterialApp(
                debugShowCheckedModeBanner: false,
                theme: temaDesde(Tokens.claro, Brightness.light),
                darkTheme: temaDesde(Tokens.oscuro, Brightness.dark),
                themeMode: brillo == Brightness.dark
                    ? ThemeMode.dark
                    : ThemeMode.light,
                home: const PantallaDeBandeja(),
              ),
            ),
          );
          await t.pump(const Duration(seconds: 1));
          expect(t.takeException(), isNull);
          await expectLater(
            find.byType(MaterialApp),
            matchesGoldenFile(
              '../../../../../docs/trabajo/2026-10-21-rediseno-bancario/'
              'evidencia/despues/sistema/notificaciones-con-avisos__${estado}__${vp}__$tema.png',
            ),
          );
        });
      }
    }
  }
}
