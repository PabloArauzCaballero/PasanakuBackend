import 'package:aportaya_diseno/tema.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:aportaya_movil/dominio/cliente.dart';
import 'package:aportaya_movil/dominio/errores.dart';
import 'package:aportaya_movil/pantallas/pasanaku/pantalla_invitar.dart';
import 'package:aportaya_movil/proveedores/sesion.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:go_router/go_router.dart';

import '../comun.dart';
import 'servidor_de_invitaciones.dart';

/// Condición 307: al llegar al tope de invitaciones por número (`AP-CU69-08`) la app lo explica,
/// conserva lo escrito y ofrece el enlace del grupo. El servidor es un doble declarado (regla 65).
const _telefono = '70000002';
const _nombre = 'Rosa';
const _titulo = 'Llegaste al límite por ahora';
const _limite = (422, 'AP-CU69-08');

void main() {
  test('el texto del código dice el plazo y que no se creó', () {
    final m = mensajeDe('AP-CU69-08', estado: 422);
    expect(m, contains('24 horas'));
    expect(m, contains('no se creó'));
  });

  testWidgets('correcto: explica el límite, no ofrece reintentar y conserva el '
      'número y el nombre', (tester) async {
    final servidor = ServidorDeInvitaciones(alInvitar: [_limite]);
    await _montar(tester, servidor);
    await _llenar(tester);
    await tocar(tester, 'Crear la invitación');

    expect(find.text(_titulo), findsOneWidget);
    expect(find.textContaining('cada 24 horas'), findsOneWidget);
    expect(find.text('Volver a intentar'), findsNothing);
    expect(find.text('Invitación creada'), findsNothing);
    expect(find.text(_telefono), findsOneWidget);
    expect(find.text(_nombre), findsWidgets);
    expect(servidor.telefonos, hasLength(1));
  });

  testWidgets('límite: va al enlace del grupo y al volver sigue lo escrito', (
    tester,
  ) async {
    await _montar(tester, ServidorDeInvitaciones(alInvitar: [_limite]));
    await _llenar(tester);
    await tocar(tester, 'Crear la invitación');
    await tocar(tester, 'Usar el enlace del grupo');
    expect(find.text('ENLACE ${ServidorDeInvitaciones.grupo}'), findsOneWidget);

    tester.state<NavigatorState>(find.byType(Navigator).first).pop();
    await tester.pumpAndSettle();
    expect(find.text(_telefono), findsOneWidget);
    expect(find.text(_nombre), findsWidgets);
  });

  testWidgets('límite: en un teléfono chico la salida queda a la vista', (
    tester,
  ) async {
    await _montar(tester, ServidorDeInvitaciones(alInvitar: [_limite]));
    tester.view.physicalSize = const Size(360, 640);
    await _llenar(tester);
    await tocar(tester, 'Crear la invitación');
    final salida = tester.getRect(find.text('Usar el enlace del grupo'));
    final pie = tester.getRect(find.text('Crear la invitación'));
    expect(salida.bottom, lessThan(pie.top));
  });

  testWidgets('inválido: otro rechazo no se presenta como el límite', (
    tester,
  ) async {
    await _montar(
      tester,
      ServidorDeInvitaciones(alInvitar: [(422, 'AP-CU69-01')]),
    );
    await _llenar(tester);
    await tocar(tester, 'Crear la invitación');
    expect(find.text(_titulo), findsNothing);
    expect(find.text('Usar el enlace del grupo'), findsNothing);
    expect(find.text(_telefono), findsOneWidget);
  });
}

Future<void> _llenar(WidgetTester tester) async {
  final campos = find.byType(EditableText);
  await tester.enterText(campos.at(0), _telefono);
  await tester.enterText(campos.at(1), _nombre);
  await tester.pumpAndSettle();
}

Future<void> _montar(
  WidgetTester tester,
  ServidorDeInvitaciones servidor,
) async {
  tester.view.physicalSize = const Size(400, 1800);
  tester.view.devicePixelRatio = 1;
  addTearDown(tester.view.reset);
  final (:dio, adaptador: _) = dioSimulado();
  dio.interceptors.add(servidor);
  final rutas = GoRouter(
    routes: [
      GoRoute(
        path: '/',
        builder: (_, _) =>
            const PantallaInvitar(grupoId: ServidorDeInvitaciones.grupo),
      ),
      GoRoute(
        path: '/pasanaku/grupos/:grupoId/invitar',
        builder: (_, s) =>
            Scaffold(body: Text('ENLACE ${s.pathParameters['grupoId']}')),
      ),
    ],
  );
  addTearDown(rutas.dispose);
  await tester.pumpWidget(
    ProviderScope(
      retry: (r, e) => null,
      overrides: [
        almacenSeguroProvider.overrideWithValue(AlmacenEnMemoria()),
        dioProvider.overrideWithValue(dio),
      ],
      child: MaterialApp.router(
        theme: temaDesde(Tokens.claro, Brightness.light),
        routerConfig: rutas,
      ),
    ),
  );
  await tester.pumpAndSettle();
}
