import 'package:aportaya_diseno/atomos/iconos_de_marca.dart';
import 'package:aportaya_diseno/errores.dart';
import 'package:aportaya_diseno/organismos/estado_error.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';

import '../comun.dart';

class _Falla implements ErrorPresentable {
  const _Falla({this.sinRed = false, this.traza});
  final bool sinRed;
  final String? traza;
  @override
  String get mensaje => sinRed
      ? 'Revisá tu conexión y volvé a intentar.'
      : 'No pudimos traer tus grupos.';
  @override
  String? get trazaId => traza;
  @override
  bool get sinConexion => sinRed;
}

/// H4.S3.M3: EstadoError con círculo, título, explicación y acción, igual que el vacío.
void main() {
  Widget estado(Object error, {Brightness brillo = Brightness.light}) =>
      conTema(
        EstadoError(error: error, reintentar: () {}),
        brillo: brillo,
      );

  for (final brillo in Brightness.values) {
    testWidgets(
      'error del sistema · ${brillo.name}: título, mensaje y acción',
      (tester) async {
        await tester.pumpWidget(
          estado(const _Falla(traza: 'ab12'), brillo: brillo),
        );
        await tester.pumpAndSettle();
        expect(find.text('No pudimos cargarlo'), findsOneWidget);
        expect(find.text('No pudimos traer tus grupos.'), findsOneWidget);
        expect(find.text('Referencia: ab12'), findsOneWidget);
        expect(find.text('Volver a intentar'), findsOneWidget);
        expect(find.byIcon(IconosDeMarca.falloDeCarga), findsOneWidget);
      },
    );

    testWidgets('sin conexión · ${brillo.name}: ícono y título propios', (
      tester,
    ) async {
      await tester.pumpWidget(
        estado(const _Falla(sinRed: true), brillo: brillo),
      );
      await tester.pumpAndSettle();
      expect(find.text('Sin conexión'), findsOneWidget);
      expect(find.byIcon(IconosDeMarca.sinConexion), findsOneWidget);
    });
  }

  testWidgets('un error crudo no se muestra: va el mensaje genérico', (
    tester,
  ) async {
    await tester.pumpWidget(
      estado(Exception('SQLSTATE[23505] duplicate key value')),
    );
    await tester.pumpAndSettle();
    expect(find.textContaining('SQLSTATE'), findsNothing);
    expect(find.textContaining('Algo salió mal'), findsOneWidget);
  });

  testWidgets('el título es un encabezado y se puede reemplazar', (
    tester,
  ) async {
    await tester.pumpWidget(
      conTema(
        EstadoError(
          error: const _Falla(),
          reintentar: () {},
          titulo: 'Tus grupos no cargaron',
        ),
      ),
    );
    await tester.pumpAndSettle();
    expect(find.text('Tus grupos no cargaron'), findsOneWidget);
    expect(find.text('No pudimos cargarlo'), findsNothing);
  });

  testWidgets('al 200 % no desborda', (tester) async {
    await tester.pumpWidget(
      conTema(
        EstadoError(
          error: _Falla(traza: 'x' * 40),
          reintentar: () {},
        ),
        escala: 2,
      ),
    );
    await tester.pumpAndSettle();
    expect(tester.takeException(), isNull);
  });
}
