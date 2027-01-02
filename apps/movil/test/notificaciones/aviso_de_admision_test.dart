import 'dart:convert';
import 'dart:io';

import 'package:aportaya_diseno/tema.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:aportaya_movil/dominio/cliente.dart';
import 'package:aportaya_movil/navegacion/rutas.dart';
import 'package:aportaya_movil/proveedores/sesion.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';

import '../comun.dart';
import 'bandeja_de_prueba.dart';

/// CU-68 en la app · los dos avisos del resultado, con el texto sembrado de verdad, y el
/// destino que les pone `notificaciones`, contra el enrutador real.
void main() {
  Map<String, String> sembrado(String plantilla) {
    final semilla = jsonDecode(
      File(
        '../../infra/seeders/minimos/15-eventos-y-plantillas.json',
      ).readAsStringSync(),
    );
    for (final bloque in semilla['bloques'] as List) {
      for (final fila in bloque['filas'] as List) {
        final referencia = fila['plantilla_id'];
        if (referencia is Map && referencia['codigo'] == plantilla) {
          return {
            'titulo': fila['asunto'] as String,
            'detalle': (fila['cuerpo'] as String).replaceAll(
              '{{grupo}}',
              'Los Pinos',
            ),
          };
        }
      }
    }
    throw StateError('sin plantilla $plantilla');
  }

  for (final plantilla in [
    'ADMISION_ACEPTADA_IN_APP',
    'ADMISION_NO_ACEPTADA_IN_APP',
  ]) {
    testWidgets('$plantilla: se lee entero y tocarlo abre los grupos', (
      t,
    ) async {
      t.view.physicalSize = const Size(360, 800);
      t.view.devicePixelRatio = 1;
      addTearDown(t.view.reset);
      final aviso = sembrado(plantilla);
      final servidor = ServidorDeAvisos()
        ..llega(1, DateTime.now(), ruta: '/pasanaku');
      servidor.avisos.single.addAll(aviso);
      final sesion = await sesionActivaDePrueba();
      final enrutador = crearEnrutador(
        inicial: '/notificaciones/bandeja',
        sesion: sesion,
      );
      addTearDown(enrutador.dispose);
      await t.pumpWidget(
        ProviderScope(
          retry: (_, _) => null,
          overrides: [
            dioProvider.overrideWithValue(
              dioSimulado().dio..httpClientAdapter = servidor,
            ),
            sesionProvider.overrideWith((ref) => sesion),
          ],
          child: MaterialApp.router(
            theme: temaDesde(Tokens.claro, Brightness.light),
            routerConfig: enrutador,
          ),
        ),
      );
      await asentar(t);

      expect(find.text(aviso['titulo']!), findsOneWidget);
      expect(find.text(aviso['detalle']!), findsOneWidget);
      expect(aviso['detalle'], contains('Los Pinos'));
      expect(t.takeException(), isNull);

      await t.tap(find.text(aviso['titulo']!));
      await t.pump();
      await t.pump(const Duration(seconds: 1));

      expect(
        enrutador.routerDelegate.currentConfiguration.last.matchedLocation,
        '/pasanaku/mi-estado',
      );
      expect(servidor.avisos.single['leido'], isTrue);
    });
  }
}
