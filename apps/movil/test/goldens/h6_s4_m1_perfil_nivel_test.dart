import 'package:aportaya_cliente_identidad/aportaya_cliente_identidad.dart';
import 'package:aportaya_movil/pantallas/identidad/dominio/kyc_del_titular.dart';
import 'package:aportaya_movil/pantallas/identidad/dominio/nivel_kyc_de_la_sesion.dart';
import 'package:aportaya_movil/pantallas/identidad/escalera_de_nivel_kyc.dart';
import 'package:aportaya_movil/pantallas/identidad/pantalla_perfil.dart';
import 'package:aportaya_movil/pantallas/identidad/textos_del_perfil.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/misc.dart' show Override;
import 'package:flutter_test/flutter_test.dart';

import '../comun.dart';
import 'cargar_fuentes_de_aplicacion.dart';

/// H6.S4.M1 — el nivel de verificación en el perfil, en la escalera de tres peldaños.
/// Datos sintéticos: ningún dato de una persona real.
final _expediente = EstadoDeVerificacion(
  verificacionId: '22222222-2222-4222-8222-222222222222',
  estado: EstadoDeVerificacionEstadoEnum.APROBADA,
  fotos: const [],
);

List<Override> _con(Future<NivelKycNivelEnum?> Function() nivel) => [
  kycDeLaSesionProvider.overrideWith((ref) async => _expediente),
  nivelKycDeLaSesionProvider.overrideWith((ref) => nivel()),
];

Future<void> _montar(
  WidgetTester tester,
  List<Override> extra, {
  Brightness brillo = Brightness.light,
  double ancho = 412,
}) async {
  tester.view.physicalSize = Size(ancho, 915);
  tester.view.devicePixelRatio = 1;
  tester.platformDispatcher.textScaleFactorTestValue = 1.3;
  addTearDown(tester.view.reset);
  addTearDown(tester.platformDispatcher.clearAllTestValues);
  final (:dio, :adaptador) = dioSimulado();
  adaptador.onGet(
    '/usuarios/yo/perfil',
    (s) => s.reply(200, {'correo': 'rosa@example.com'}),
  );
  await tester.pumpWidget(
    conApp(
      const PantallaDePerfil(),
      dio: dio,
      brillo: brillo,
      movimientoReducido: true,
      extra: extra,
    ),
  );
  await asentar(tester);
}

void main() {
  setUpAll(cargarFuentesDeAplicacion);

  group(
    'nivel KYC en el perfil (contrato: NINGUNO, BASICO, INTERMEDIO, COMPLETO)',
    () {
      testWidgets('correcto: intermedio dice «2 de 3» y cuál sigue', (t) async {
        await _montar(t, _con(() async => NivelKycNivelEnum.INTERMEDIO));
        expect(find.text('Nivel Intermedio · 2 de 3'), findsOneWidget);
        expect(find.text('El siguiente es Completo'), findsOneWidget);
        expect(t.takeException(), isNull);
      });

      testWidgets('límite: completo no tiene siguiente', (t) async {
        await _montar(t, _con(() async => NivelKycNivelEnum.COMPLETO));
        expect(find.text('Nivel Completo · 3 de 3'), findsOneWidget);
        expect(find.textContaining('El siguiente es'), findsNothing);
      });

      testWidgets('límite: ninguno lo dice y no llena ningún peldaño', (
        t,
      ) async {
        await _montar(t, _con(() async => NivelKycNivelEnum.NINGUNO));
        expect(
          find.text('Todavía no tenés un nivel de verificación'),
          findsOneWidget,
        );
        expect(find.text('El siguiente es Básico'), findsOneWidget);
      });

      testWidgets('inválido: si el servidor falla, lo dice y deja reintentar', (
        t,
      ) async {
        await _montar(t, _con(() async => throw Exception('503')));
        expect(find.text(TextosPerfil.nivelError), findsOneWidget);
        expect(find.byType(EscaleraDeNivelKyc), findsNothing);
        expect(find.text(TextosPerfil.identidadReintentar), findsOneWidget);
      });

      testWidgets('sin sesión (nivel nulo) no pinta la escalera', (t) async {
        await _montar(t, _con(() async => null));
        expect(find.byType(EscaleraDeNivelKyc), findsNothing);
      });
    },
  );

  for (final ancho in [360.0, 412.0, 600.0]) {
    for (final brillo in [Brightness.light, Brightness.dark]) {
      final tema = brillo == Brightness.light ? 'claro' : 'oscuro';
      testWidgets('golden perfil con nivel · $tema · ${ancho.toInt()} dp', (
        t,
      ) async {
        await _montar(
          t,
          _con(() async => NivelKycNivelEnum.INTERMEDIO),
          brillo: brillo,
          ancho: ancho,
        );
        await expectLater(
          find.byType(PantallaDePerfil),
          matchesGoldenFile(
            'goldens/h6-s4-m1-perfil-nivel-$tema-${ancho.toInt()}.png',
          ),
        );
      });
    }
  }
}
