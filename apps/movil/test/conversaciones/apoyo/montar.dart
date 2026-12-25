import 'package:aportaya_diseno/tema.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:aportaya_movil/pantallas/conversaciones/estado/hilo.dart';
import 'package:aportaya_movil/pantallas/conversaciones/estado/proveedores.dart';
import 'package:aportaya_movil/proveedores/sesion.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_riverpod/misc.dart' show Override;
import 'package:flutter_test/flutter_test.dart';
import 'package:go_router/go_router.dart';

import '../../comun.dart';
import 'api_falsa.dart';

/// Monta una pantalla del chat con el tema real, un `GoRouter` mínimo y el doble
/// del REST (`ApiFalsa`, regla 65). Las rutas que no son del lote se marcan con un
/// texto («destino:/ruta») para poder afirmar adónde se navegó.
Widget montarChat(
  Widget pantalla, {
  required ApiFalsa api,
  Brightness brillo = Brightness.light,
  bool movimientoReducido = false,
  List<RouteBase> rutas = const [],
  List<Override> extra = const [],
}) {
  final router = GoRouter(
    routes: [
      GoRoute(path: '/', builder: (_, _) => pantalla),
      ...rutas,
      GoRoute(
        path: '/:a/:b',
        builder: (_, s) => Scaffold(body: Text('destino:${s.uri.path}')),
      ),
    ],
  );
  return ProviderScope(
    retry: (_, _) => null,
    overrides: [
      almacenSeguroProvider.overrideWithValue(AlmacenEnMemoria()),
      apiDeConversacionesProvider.overrideWithValue(api),
      // Sin socket en las pruebas de widget: el hilo en vivo se prueba en
      // `unidad/hilo_test.dart` y `unidad/canal_en_app_test.dart`.
      marcosEnVivoProvider.overrideWithValue(const Stream.empty()),
      ...extra,
    ],
    child: MaterialApp.router(
      routerConfig: router,
      theme: temaDesde(Tokens.claro, Brightness.light),
      darkTheme: temaDesde(Tokens.oscuro, Brightness.dark),
      themeMode: brillo == Brightness.dark ? ThemeMode.dark : ThemeMode.light,
      debugShowCheckedModeBanner: false,
      builder: (context, child) => MediaQuery(
        data: MediaQuery.of(
          context,
        ).copyWith(disableAnimations: movimientoReducido),
        child: child!,
      ),
    ),
  );
}

/// Teléfono chico (360×800) para las pruebas de widget.
void telefono(WidgetTester t) {
  t.view.physicalSize = const Size(360, 800);
  t.view.devicePixelRatio = 1;
  addTearDown(t.view.reset);
}
