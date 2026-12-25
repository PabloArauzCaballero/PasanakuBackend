import 'package:aportaya_diseno/atomos/iconos_de_marca.dart';
import 'package:aportaya_diseno/atomos/tono.dart';
import 'package:aportaya_diseno/moviles/celebracion_de_exito.dart';
import 'package:aportaya_diseno/organismos/estado_de_tramite.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';

import '../comun.dart';

/// H5.S2.M8: el éxito de un aporte dibuja el tilde; la pieza no es solo del alta.
void main() {
  testWidgets(
    'correcto: sin onCompleto se asienta y la marca queda en pantalla',
    (t) async {
      await t.pumpWidget(
        conTema(const CelebracionDeExito(etiqueta: 'Aporte registrado')),
      );
      expect(find.bySemanticsLabel('Aporte registrado'), findsOneWidget);
      await t.pumpAndSettle();
      expect(find.byType(CelebracionDeExito), findsOneWidget);
      expect(t.takeException(), isNull);
    },
  );

  testWidgets(
    'correcto: el tilde se dibuja de a poco: a mitad no está completo',
    (t) async {
      await t.pumpWidget(conTema(const CelebracionDeExito()));
      await t.pump();
      await t.pump(const Duration(milliseconds: 150));
      final pintor = t.widget<CustomPaint>(find.byType(CustomPaint)).painter!;
      // Misma pieza al final del recorrido: el pintor cambió, es decir, hubo trazo parcial.
      await t.pumpAndSettle();
      final final_ = t.widget<CustomPaint>(find.byType(CustomPaint)).painter!;
      expect(final_.shouldRepaint(pintor), isTrue);
    },
  );

  testWidgets(
    'límite: EstadoDeTramite con marca reemplaza el ícono, sin duplicar el título',
    (t) async {
      await t.pumpWidget(
        conTema(
          const EstadoDeTramite(
            icono: IconosDeMarca.tilde,
            tono: Tono.ok,
            titulo: 'Tu aporte quedó registrado',
            marca: CelebracionDeExito(),
          ),
        ),
      );
      await t.pumpAndSettle();
      expect(find.byIcon(IconosDeMarca.tilde), findsNothing);
      expect(find.byType(CelebracionDeExito), findsOneWidget);
      expect(find.text('Tu aporte quedó registrado'), findsOneWidget);
    },
  );

  testWidgets('límite: sin marca sigue pintando el ícono de siempre', (
    t,
  ) async {
    await t.pumpWidget(
      conTema(
        const EstadoDeTramite(
          icono: IconosDeMarca.tilde,
          tono: Tono.ok,
          titulo: 'Listo',
        ),
      ),
    );
    await t.pumpAndSettle();
    expect(find.byIcon(IconosDeMarca.tilde), findsOneWidget);
    expect(find.byType(CelebracionDeExito), findsNothing);
  });

  testWidgets('inválido: onCompleto que lanza no deja la animación colgada', (
    t,
  ) async {
    await t.pumpWidget(
      conTema(CelebracionDeExito(onCompleto: () => throw StateError('x'))),
    );
    await t.pumpAndSettle();
    expect(t.takeException(), isA<StateError>());
  });
}
