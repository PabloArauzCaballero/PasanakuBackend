import 'package:aportaya_diseno/atomos/codigo_q_r.dart';
import 'package:aportaya_diseno/organismos/tarjeta_de_invitacion.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';

import '../comun.dart';

const _enlace = 'https://app.aportaya.example/unirse/ABC123?x=1';

Widget _tarjeta({String? nombre, String? resumen, String enlace = _enlace}) =>
    conTema(
      TarjetaDeInvitacion(nombre: nombre, resumen: resumen, enlace: enlace),
    );

/// H7.S2.M2: la tarjeta de invitación muestra nombre, QR y vista previa del enlace, sin inventar nada.
void main() {
  group('vistaPreviaDelEnlace', () {
    test('correcto: dominio y ruta, sin protocolo ni parámetros', () {
      expect(
        TarjetaDeInvitacion.vistaPreviaDelEnlace(_enlace),
        'app.aportaya.example/unirse/ABC123',
      );
    });
    test('límite: sin ruta queda solo el dominio', () {
      expect(
        TarjetaDeInvitacion.vistaPreviaDelEnlace(
          'https://app.aportaya.example/',
        ),
        'app.aportaya.example',
      );
    });
    test(
      'inválido: lo que no es un enlace web se muestra tal cual, nunca otro',
      () {
        expect(TarjetaDeInvitacion.vistaPreviaDelEnlace('ABC123'), 'ABC123');
        expect(TarjetaDeInvitacion.vistaPreviaDelEnlace(''), '');
      },
    );
  });

  testWidgets(
    'correcto: nombre, resumen, QR con el enlace completo y vista previa',
    (t) async {
      await t.pumpWidget(
        _tarjeta(nombre: 'Las Comadres', resumen: 'Bs 250 por período'),
      );
      expect(find.text('Las Comadres'), findsOneWidget);
      expect(find.text('Bs 250 por período'), findsOneWidget);
      expect(find.text('app.aportaya.example/unirse/ABC123'), findsOneWidget);
      // El QR codifica el enlace entero (con sus parámetros), no la vista previa.
      expect(t.widget<CodigoQR>(find.byType(CodigoQR)).contenido, _enlace);
    },
  );

  testWidgets('correcto: un solo nodo accesible que resume la tarjeta', (
    t,
  ) async {
    final semantica = t.ensureSemantics();
    await t.pumpWidget(_tarjeta(nombre: 'Las Comadres'));
    expect(
      find.bySemanticsLabel(
        RegExp(
          r'Te invito a mi pasanaku\. Las Comadres\. Enlace app\.aportaya\.example/unirse/ABC123',
        ),
      ),
      findsOneWidget,
    );
    semantica.dispose();
  });

  testWidgets('límite: sin nombre ni resumen no inventa ninguno', (t) async {
    await t.pumpWidget(_tarjeta());
    expect(find.text('Te invito a mi pasanaku'), findsOneWidget);
    expect(find.textContaining('Bs'), findsNothing);
  });

  testWidgets('límite: un nombre larguísimo se corta y no desborda', (t) async {
    t.view.physicalSize = const Size(320, 800);
    t.view.devicePixelRatio = 1;
    addTearDown(t.view.reset);
    await t.pumpWidget(_tarjeta(nombre: 'Pasanaku ' * 30));
    expect(t.takeException(), isNull);
  });

  for (final brillo in Brightness.values) {
    testWidgets('correcto: se arma en ${brillo.name}', (t) async {
      await t.pumpWidget(
        conTema(
          const TarjetaDeInvitacion(enlace: _enlace, nombre: 'X'),
          brillo: brillo,
        ),
      );
      expect(find.byType(TarjetaDeInvitacion), findsOneWidget);
    });
  }
}
