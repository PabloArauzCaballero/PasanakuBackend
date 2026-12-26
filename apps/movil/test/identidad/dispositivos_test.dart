import 'package:aportaya_diseno/atomos/casilla.dart';
import 'package:aportaya_diseno/tema.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:aportaya_movil/pantallas/identidad/pantalla_dispositivos.dart';
import 'package:aportaya_movil/pantallas/identidad/textos_de_tramites.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:go_router/go_router.dart';

/// El aviso de un ingreso desconocido lleva acá: la pantalla tiene que dejar actuar.
void main() {
  Future<void> abrir(WidgetTester t) async {
    Widget doble(String n) => Scaffold(body: Text('destino $n'));
    final rutas = GoRouter(
      initialLocation: '/identidad/dispositivos',
      routes: [
        GoRoute(
          path: '/identidad/dispositivos',
          builder: (_, _) => const PantallaDeDispositivos(),
        ),
        GoRoute(
          path: '/identidad/contrasena',
          builder: (_, _) => doble('contraseña'),
        ),
        GoRoute(path: '/billetera/inicio', builder: (_, _) => doble('inicio')),
      ],
    );
    addTearDown(rutas.dispose);
    await t.pumpWidget(
      MaterialApp.router(
        theme: temaDesde(Tokens.claro, Brightness.light),
        routerConfig: rutas,
      ),
    );
    await t.pumpAndSettle();
  }

  testWidgets(
    'no pide confiar en el dispositivo: no se guardaba en ningún lado',
    (t) async {
      await abrir(t);
      expect(find.byType(Casilla), findsNothing);
      expect(find.text(TextosDeTramites.dispositivosSinLista), findsOneWidget);
    },
  );

  for (final (boton, destino) in [
    (TextosDeTramites.dispositivosCambiar, 'destino contraseña'),
    (TextosDeTramites.dispositivosSeguir, 'destino inicio'),
  ]) {
    testWidgets('«$boton» lleva a $destino', (t) async {
      await abrir(t);
      await t.tap(find.text(boton));
      await t.pumpAndSettle();
      expect(find.text(destino), findsOneWidget);
    });
  }
}
