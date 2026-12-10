import 'package:aportaya_diseno/tema.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:aportaya_movil/dominio/cliente.dart';
import 'package:aportaya_movil/navegacion/invitacion_pendiente.dart';
import 'package:aportaya_movil/navegacion/retorno_de_invitacion.dart';
import 'package:aportaya_movil/pantallas/pasanaku/pantalla_unirse.dart';
import 'package:aportaya_movil/pantallas/pasanaku/pantalla_unirse_pendiente.dart';
import 'package:aportaya_movil/proveedores/sesion.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:go_router/go_router.dart';

import '../comun.dart';

/// SEG-005 (F1.L3.M09): el secreto de la invitación no viaja en la URL de ingreso.
const _codigo =
    '12345678-1234-4234-8234-123456789abc.'
    '0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef';

void main() {
  late AlmacenEnMemoria almacen;
  late List<String> visitadas;

  Future<void> montar(WidgetTester tester) async {
    almacen = AlmacenEnMemoria();
    visitadas = [];
    final (:dio, adaptador: _) = dioSimulado();
    final enrutador = GoRouter(
      initialLocation: '/pasanaku/unirse/$_codigo',
      observers: const [],
      routes: [
        GoRoute(
          path: '/pasanaku/unirse/pendiente',
          builder: (c, s) => const PantallaUnirsePendiente(),
        ),
        GoRoute(
          path: '/pasanaku/unirse/:codigo',
          builder: (c, s) =>
              PantallaUnirse(codigo: s.pathParameters['codigo']!),
        ),
        GoRoute(
          path: '/ingreso',
          builder: (c, s) {
            visitadas.add(s.uri.toString());
            return const Scaffold(body: Text('INGRESO'));
          },
        ),
        GoRoute(
          path: '/registro',
          builder: (c, s) {
            visitadas.add(s.uri.toString());
            return const Scaffold(body: Text('REGISTRO'));
          },
        ),
        GoRoute(
          path: '/billetera/inicio',
          builder: (c, s) => const Scaffold(body: Text('INICIO')),
        ),
      ],
    );
    await tester.pumpWidget(
      ProviderScope(
        retry: (r, e) => null,
        overrides: [
          almacenSeguroProvider.overrideWithValue(almacen),
          dioProvider.overrideWithValue(dio),
        ],
        child: MaterialApp.router(
          theme: temaDesde(Tokens.claro, Brightness.light),
          routerConfig: enrutador,
        ),
      ),
    );
    await asentar(tester);
  }

  testWidgets(
    'Ingresar guarda el código fuera de la URL y la URL no lo contiene',
    (tester) async {
      await montar(tester);
      await tester.tap(find.text('Ingresar'));
      await asentar(tester);
      expect(find.text('INGRESO'), findsOneWidget);
      expect(visitadas, hasLength(1));
      expect(visitadas.single, isNot(contains(_codigo)));
      expect(visitadas.single, isNot(contains('12345678')));
      expect(visitadas.single, contains('volver='));
      expect(await almacen.leer('invitacion-pendiente'), _codigo);
    },
  );

  testWidgets('Crear cuenta tampoco lleva el secreto en la URL', (
    tester,
  ) async {
    await montar(tester);
    await tester.tap(find.text('Crear cuenta'));
    await asentar(tester);
    expect(visitadas.single, isNot(contains(_codigo)));
    expect(await almacen.leer('invitacion-pendiente'), _codigo);
  });

  testWidgets('tras ingresar, el marcador recupera el código y lo olvida', (
    tester,
  ) async {
    await montar(tester);
    await almacen.guardar('invitacion-pendiente', _codigo);
    final contexto = tester.element(find.byType(Scaffold).first);
    GoRouter.of(contexto).go(rutaDeInvitacionPendiente);
    await asentar(tester);
    expect(await almacen.leer('invitacion-pendiente'), isNull);
    expect(find.byType(PantallaUnirse), findsOneWidget);
  });

  testWidgets('el marcador sin código guardado lleva al inicio (límite)', (
    tester,
  ) async {
    await montar(tester);
    final contexto = tester.element(find.byType(Scaffold).first);
    GoRouter.of(contexto).go(rutaDeInvitacionPendiente);
    await asentar(tester);
    expect(find.text('INICIO'), findsOneWidget);
  });

  test(
    'el marcador es un retorno válido y no deja pasar variantes (inválido)',
    () {
      expect(
        retornoDeInvitacion(rutaDeInvitacionPendiente),
        rutaDeInvitacionPendiente,
      );
      expect(retornoDeInvitacion('$rutaDeInvitacionPendiente?x=1'), isNull);
      expect(
        retornoDeInvitacion('https://o.example$rutaDeInvitacionPendiente'),
        isNull,
      );
      expect(retornoDeInvitacion('/pasanaku/unirse/pendiente/otro'), isNull);
    },
  );
}
