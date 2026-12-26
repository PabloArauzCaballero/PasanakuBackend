import 'package:aportaya_diseno/organismos/estado_error.dart';
import 'package:aportaya_diseno/organismos/estado_vacio.dart';
import 'package:aportaya_diseno/tema.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';

/// Visto el 2026-12-25 en «Tus casos» con la app en la web: el vacío se dibujaba y un lector
/// de pantalla no encontraba nada para leer.
void main() {
  for (final (nombre, estado, texto) in [
    (
      'vacío',
      const EstadoVacio(titulo: 'No hay casos', mensaje: 'Acá los vas a ver.'),
      'No hay casos',
    ),
    (
      'error',
      EstadoError(error: Exception('x'), reintentar: () {}) as Widget,
      'Volver a intentar',
    ),
  ]) {
    for (final cuadros in [1, 60]) {
      testWidgets('el $nombre dentro de una lista se lee ($cuadros cuadros)', (
        tester,
      ) async {
        final s = tester.ensureSemantics();
        await tester.pumpWidget(
          MaterialApp(
            theme: temaDesde(Tokens.claro, Brightness.light),
            home: Scaffold(body: ListView(children: [estado])),
          ),
        );
        for (var i = 1; i < cuadros; i++) {
          await tester.pump(const Duration(milliseconds: 16));
        }
        expect(find.bySemanticsLabel(RegExp(texto)), findsOneWidget);
        s.dispose();
      });
    }
  }
}
