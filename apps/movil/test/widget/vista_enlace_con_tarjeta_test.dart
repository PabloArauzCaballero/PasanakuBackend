import 'package:aportaya_diseno/organismos/tarjeta_de_invitacion.dart';
import 'package:aportaya_movil/pantallas/pasanaku/vista_enlace_del_grupo.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';

import '../comun.dart';

const _enlace = 'https://app.aportaya.example/unirse/ABC123';

Widget _vista({String? nombre, String? enlace = _enlace}) => conApp(
  Scaffold(body: SingleChildScrollView(child: _contenido(nombre, enlace))),
  dio: dioSimulado().dio,
);

Widget _contenido(String? nombre, String? enlace) => VistaEnlaceDelGrupo(
  nombre: nombre,
  enlace: enlace,
  expiraEn: null,
  trabajando: false,
  alCrear: () {},
  alCompartirQr: (_) {},
  alCompartirEnlace: (_) {},
  alCopiar: (_) {},
  alGenerarOtro: () {},
  alAnular: () {},
);

/// H7.S2.M2: el QR de «invitar» viaja dentro de la tarjeta de invitación con el nombre del grupo.
void main() {
  testWidgets(
    'correcto: con enlace y nombre, la tarjeta lleva el nombre y el QR',
    (t) async {
      await t.pumpWidget(_vista(nombre: 'Las Comadres'));
      expect(find.byType(TarjetaDeInvitacion), findsOneWidget);
      expect(find.text('Las Comadres'), findsOneWidget);
      expect(find.byKey(const ValueKey('qr-enlace-del-grupo')), findsOneWidget);
      expect(find.text('app.aportaya.example/unirse/ABC123'), findsOneWidget);
    },
  );

  testWidgets('límite: sin nombre la tarjeta sigue, sin inventar uno', (
    t,
  ) async {
    await t.pumpWidget(_vista());
    expect(find.byType(TarjetaDeInvitacion), findsOneWidget);
    expect(find.text('Te invito a mi pasanaku'), findsOneWidget);
  });

  testWidgets('inválido: sin enlace no hay tarjeta ni QR', (t) async {
    await t.pumpWidget(_vista(enlace: null, nombre: 'Las Comadres'));
    expect(find.byType(TarjetaDeInvitacion), findsNothing);
    expect(find.byKey(const ValueKey('qr-enlace-del-grupo')), findsNothing);
  });
}
