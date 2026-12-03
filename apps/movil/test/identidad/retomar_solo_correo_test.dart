import 'package:aportaya_diseno/tema.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:aportaya_movil/dominio/cliente.dart';
import 'package:aportaya_movil/navegacion/rutas.dart';
import 'package:aportaya_movil/pantallas/identidad/continuar_alta.dart';
import 'package:aportaya_movil/pantallas/identidad/textos.dart';
import 'package:aportaya_movil/proveedores/sesion.dart';
import 'package:dio/dio.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:go_router/go_router.dart';
import 'package:http_mock_adapter/http_mock_adapter.dart';

import '../comun.dart';

/// Pedido de Pablo (2026-12-03): «necesito que con solo poner el correo te deje
/// continuar el proceso». El servidor está simulado con el adaptador de Dio (doble
/// declarado, regla 65): el contrato es `POST /usuarios/verificaciones/correo`.
const _correo = 'persona.sintetica@example.invalid';
const _id = 'dddddddd-0000-4000-8000-0000000000a1';

void main() {
  testWidgets('continuar: con solo el correo se pide el código', (
    tester,
  ) async {
    tester.view.physicalSize = const Size(1170, 2532);
    tester.view.devicePixelRatio = 3;
    addTearDown(tester.view.reset);
    final (:dio, :adaptador) = dioSimulado();
    var pedidosDeCodigo = 0;
    dio.interceptors.add(
      InterceptorsWrapper(
        onRequest: (o, h) {
          if (o.method == 'POST' &&
              o.path == '/usuarios/verificaciones/correo') {
            pedidosDeCodigo++;
          }
          h.next(o);
        },
      ),
    );
    adaptador.onPost(
      '/usuarios/verificaciones/correo',
      (s) => s.reply(202, {
        'verificacionId': _id,
        'destinoEnmascarado': 'pe***@example.invalid',
        'expiraEn': '2099-01-01T00:00:00Z',
      }),
      data: Matchers.any,
    );
    final sesion = await sesionAnonimaDePrueba();
    final router = crearEnrutador(sesion: sesion);
    await tester.pumpWidget(
      ProviderScope(
        overrides: [
          sesionProvider.overrideWithValue(sesion),
          almacenSeguroProvider.overrideWithValue(AlmacenEnMemoria()),
          dioProvider.overrideWithValue(dio),
        ],
        child: MaterialApp.router(
          theme: temaDesde(Tokens.claro, Brightness.light),
          routerConfig: router,
        ),
      ),
    );
    router.go(rutaContinuarAlta);
    await tester.pumpAndSettle();

    await tester.enterText(
      find.descendant(
        of: find.bySemanticsLabel(RegExp('^${TextosIdentidad.correo}')),
        matching: find.byType(TextField),
      ),
      _correo,
    );
    final boton = find.text(TextosIdentidad.continuar);
    await tester.ensureVisible(boton);
    await tester.tap(boton);
    await tester.pumpAndSettle();

    expect(pedidosDeCodigo, 1);
    expect((router as GoRouter).state.uri.toString(), rutaContinuarAlta);
  });
}
