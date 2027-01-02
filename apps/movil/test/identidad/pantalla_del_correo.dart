import 'package:aportaya_diseno/tema.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:aportaya_movil/dominio/cliente.dart';
import 'package:aportaya_movil/pantallas/identidad/correo_de_la_cuenta.dart';
import 'package:aportaya_movil/pantallas/identidad/dominio/correo_del_perfil.dart';
import 'package:aportaya_movil/pantallas/identidad/pantalla_correo_de_cuenta.dart';
import 'package:aportaya_movil/pantallas/identidad/textos_del_correo.dart';
import 'package:aportaya_movil/proveedores/sesion.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:go_router/go_router.dart';

import '../comun.dart';
import 'servidor_del_correo.dart';

/// El doble de la prueba en curso: lo arma [abrir].
late ServidorDelCorreo servidor;

Future<void> abrir(
  WidgetTester tester, {
  String? correo,
  bool perfilCaido = false,
  Duration espera = const Duration(seconds: 60),
}) async {
  tester.view.physicalSize = const Size(1170, 2532);
  tester.view.devicePixelRatio = 3;
  addTearDown(tester.view.reset);
  servidor = ServidorDelCorreo()
    ..correo = correo
    ..fallaElPerfil = perfilCaido;
  final (:dio, adaptador: _) = dioSimulado();
  dio.httpClientAdapter = servidor;
  final sesion = await sesionActivaDePrueba();
  addTearDown(sesion.dispose);
  final rutas = GoRouter(
    routes: [
      GoRoute(
        path: '/',
        builder: (_, _) => const Scaffold(body: CorreoDeLaCuenta()),
      ),
      GoRoute(
        path: '/identidad/correo',
        builder: (_, _) => const PantallaCorreoDeCuenta(),
      ),
    ],
  );
  addTearDown(rutas.dispose);
  await tester.pumpWidget(
    ProviderScope(
      retry: (_, _) => null,
      overrides: [
        sesionProvider.overrideWithValue(sesion),
        almacenSeguroProvider.overrideWithValue(AlmacenEnMemoria()),
        dioProvider.overrideWithValue(dio),
        esperaParaOtroCorreoProvider.overrideWithValue(espera),
      ],
      child: MaterialApp.router(
        theme: temaDesde(Tokens.claro, Brightness.light),
        routerConfig: rutas,
      ),
    ),
  );
  await tester.pumpAndSettle();
}

Future<void> tocar(WidgetTester tester, String texto) async {
  final boton = find.text(texto).last;
  await tester.ensureVisible(boton);
  await tester.pumpAndSettle();
  await tester.tap(boton);
  await tester.pump(const Duration(milliseconds: 500));
  await tester.pump(const Duration(milliseconds: 500));
}

Future<void> pedirCodigo(WidgetTester tester) async {
  final campos = find.byType(TextField);
  await tester.enterText(campos.at(0), 'rosa@example.com');
  await tester.enterText(campos.at(1), 'Clave-sintetica-2027');
  await tester.pump();
  await tocar(tester, TextosDelCorreo.enviar);
}
