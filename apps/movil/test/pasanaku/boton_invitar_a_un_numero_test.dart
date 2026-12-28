import 'package:aportaya_diseno/tema.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:aportaya_movil/dominio/cliente.dart';
import 'package:aportaya_movil/pantallas/pasanaku/boton_invitar_a_un_numero.dart';
import 'package:aportaya_movil/proveedores/sesion.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:go_router/go_router.dart';

import '../comun.dart';
import 'servidor_de_invitaciones.dart';

/// El botón del grupo hacia «Invitar a un número». El servidor es un doble declarado.
const _boton = 'Invitar a un número';

Future<void> _montar(WidgetTester tester, ServidorDeInvitaciones s) async {
  final (:dio, adaptador: _) = dioSimulado();
  dio.interceptors.add(s);
  final rutas = GoRouter(
    routes: [
      GoRoute(
        path: '/',
        builder: (c, st) => const Scaffold(
          body: BotonInvitarAUnNumero(grupoId: ServidorDeInvitaciones.grupo),
        ),
      ),
      GoRoute(
        path: '/pasanaku/grupos/:grupoId/invitar/numero',
        builder: (c, st) => const Scaffold(body: Text('PANTALLA DEL NÚMERO')),
      ),
    ],
  );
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

void main() {
  testWidgets('correcto: quien puede invitar llega a la pantalla', (t) async {
    await _montar(t, ServidorDeInvitaciones());
    await tocar(t, _boton);
    expect(find.text('PANTALLA DEL NÚMERO'), findsOneWidget);
  });

  testWidgets('inválido: quien no administra no ve el botón', (t) async {
    await _montar(t, ServidorDeInvitaciones(alListar: [(422, 'AP-CU69-07')]));
    expect(find.text(_boton), findsNothing);
  });

  testWidgets('límite: si el servidor no contesta, no se ofrece', (t) async {
    await _montar(t, ServidorDeInvitaciones(alListar: [(503, '')]));
    expect(find.text(_boton), findsNothing);
  });
}
