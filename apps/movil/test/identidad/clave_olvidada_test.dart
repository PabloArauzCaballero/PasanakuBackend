import 'dart:convert';

import 'package:aportaya_diseno/atomos/boton.dart';
import 'package:aportaya_diseno/atomos/campo_contrasena.dart';
import 'package:aportaya_diseno/tema.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:aportaya_movil/dominio/cliente.dart';
import 'package:aportaya_movil/navegacion/acceso_a_rutas.dart';
import 'package:aportaya_movil/pantallas/identidad/pantalla_clave_olvidada.dart';
import 'package:aportaya_movil/pantallas/identidad/pantalla_sesion.dart';
import 'package:aportaya_movil/proveedores/sesion.dart';
import 'package:dio/dio.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:go_router/go_router.dart';

import '../comun.dart';

/// CU-09 §4-§5 en la app. El servidor es un doble que guarda lo que se le mandó: acá se prueba qué
/// pide la pantalla, qué muestra y qué conserva. El recorrido con el servidor real va aparte.
class _Servidor extends Interceptor {
  final pedidos = <({String ruta, Map<String, dynamic> cuerpo})>[];

  /// Lo que responde el próximo pedido; sin nada, responde bien.
  final proximas = <Object>[];

  int espera = 120;
  Map<String, dynamic> get recibido => {
    'mensaje': 'Si ese dato tiene una cuenta…',
    'vigenciaSegundos': 900,
    'esperaParaReenviarSegundos': espera,
  };
  static const cambiada = {
    'sesionesCerradas': 2,
    'retirosDesde': '2026-12-26T14:30:00Z',
  };

  static Map<String, dynamic> _mapa(Object? cuerpo) =>
      (cuerpo is String ? jsonDecode(cuerpo) : cuerpo) as Map<String, dynamic>;

  @override
  void onRequest(RequestOptions o, RequestInterceptorHandler h) {
    pedidos.add((ruta: o.path, cuerpo: _mapa(o.data)));
    final confirma = o.path.endsWith('/confirmacion');
    if (proximas.isNotEmpty) {
      final p = proximas.removeAt(0);
      if (p is String) {
        return h.reject(
          DioException(
            requestOptions: o,
            type: DioExceptionType.badResponse,
            response: Response(
              requestOptions: o,
              statusCode: 422,
              data: {
                'codigo': p,
                'mensaje': 'x',
                'detalle': <String, dynamic>{},
                'trazaId': 'traza-clave',
              },
            ),
          ),
          true,
        );
      }
      return h.reject(
        DioException(requestOptions: o, type: DioExceptionType.connectionError),
        true,
      );
    }
    h.resolve(
      Response(
        requestOptions: o,
        statusCode: confirma ? 200 : 202,
        data: confirma ? cambiada : recibido,
      ),
      true,
    );
  }
}

void main() {
  late _Servidor servidor;

  Future<void> montar(
    WidgetTester tester, {
    String inicial = rutaDeClaveOlvidada,
  }) async {
    servidor = _Servidor();
    final (:dio, adaptador: _) = dioSimulado();
    dio.interceptors.insert(0, servidor);
    tester.view.physicalSize = const Size(360, 740);
    tester.view.devicePixelRatio = 1;
    addTearDown(tester.view.reset);
    final rutas = GoRouter(
      initialLocation: inicial,
      routes: [
        GoRoute(path: '/ingreso', builder: (_, _) => const PantallaDeSesion()),
        GoRoute(
          path: rutaDeClaveOlvidada,
          builder: (_, _) => const PantallaDeClaveOlvidada(),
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

  Boton boton(WidgetTester tester, String texto) =>
      tester.widget<Boton>(find.widgetWithText(Boton, texto));

  Future<void> tocar(WidgetTester tester, String texto) async {
    await tester.ensureVisible(find.text(texto));
    await tester.tap(find.text(texto));
    await tester.pump();
    await tester.pump(const Duration(milliseconds: 400));
  }

  Future<void> pedirCodigo(WidgetTester tester) async {
    await tester.enterText(find.byType(TextField).first, '60000001');
    await tester.pump();
    await tocar(tester, 'Pedir el código');
  }

  Future<void> completar(
    WidgetTester tester, {
    String codigo = '01234567',
    String clave = 'Turno4821Meta',
    String? repetida,
  }) async {
    final campos = find.byType(TextField);
    await tester.enterText(campos.at(0), codigo);
    await tester.enterText(campos.at(1), clave);
    await tester.enterText(campos.at(2), repetida ?? clave);
    await tester.pump();
  }

  testWidgets('feliz: del ingreso a la clave nueva, sin salir de la app', (
    tester,
  ) async {
    await montar(tester, inicial: '/ingreso');
    await tocar(tester, '¿Olvidaste tu contraseña?');
    await tester.pumpAndSettle();
    expect(find.text('Recuperar el acceso'), findsWidgets);
    expect(boton(tester, 'Pedir el código').onPressed, isNull);

    await pedirCodigo(tester);
    expect(servidor.pedidos.single.cuerpo['telefonoE164'], '+59160000001');
    expect(servidor.pedidos.single.cuerpo['correo'], isNull);
    expect(servidor.pedidos.single.cuerpo['huellaDispositivo'], isNotEmpty);
    // No afirma que la cuenta exista ni que el correo haya salido.
    expect(find.textContaining('Si ese dato tiene una cuenta'), findsOneWidget);

    expect(boton(tester, 'Cambiar mi contraseña').onPressed, isNull);
    await completar(tester);
    await tocar(tester, 'Cambiar mi contraseña');
    expect(servidor.pedidos.last.ruta, endsWith('/confirmacion'));
    expect(
      servidor.pedidos.last.cuerpo['pedidoId'],
      servidor.pedidos.first.cuerpo['pedidoId'],
    );
    expect(servidor.pedidos.last.cuerpo['codigo'], '01234567');

    expect(find.text('Tu contraseña cambió'), findsOneWidget);
    expect(find.textContaining('26 dic 2026, 10:30'), findsOneWidget);
    await tocar(tester, 'Ingresar');
    await tester.pumpAndSettle();
    expect(find.byKey(const Key('pantalla-de-ingreso')), findsOneWidget);
  });

  testWidgets('feliz: también con el correo', (tester) async {
    await montar(tester);
    await tocar(tester, 'Usar mi correo');
    await tester.enterText(find.byType(TextField).first, 'ana@ejemplo.test');
    await tester.pump();
    await tocar(tester, 'Pedir el código');
    expect(servidor.pedidos.single.cuerpo['correo'], 'ana@ejemplo.test');
    expect(servidor.pedidos.single.cuerpo['telefonoE164'], isNull);
  });

  testWidgets('peor caso: se corta la red; reintentar repite el MISMO pedido', (
    tester,
  ) async {
    await montar(tester);
    servidor.proximas.add(Object());
    await pedirCodigo(tester);
    expect(find.text('Pedir el código'), findsOneWidget);
    expect(find.text('60000001'), findsOneWidget);
    await tocar(tester, 'Pedir el código');
    expect(servidor.pedidos, hasLength(2));
    expect(
      servidor.pedidos[1].cuerpo['pedidoId'],
      servidor.pedidos[0].cuerpo['pedidoId'],
    );
    expect(find.text('Revisá tu correo'), findsOneWidget);
  });

  testWidgets('peor caso: el código no sirve; lo escrito se conserva', (
    tester,
  ) async {
    await montar(tester);
    await pedirCodigo(tester);
    await completar(tester);
    servidor.proximas.add('AP-CU09-04');
    await tocar(tester, 'Cambiar mi contraseña');
    expect(find.textContaining('Ese código no es correcto'), findsOneWidget);
    expect(find.text('01234567'), findsOneWidget);
    expect(boton(tester, 'Cambiar mi contraseña').onPressed, isNotNull);
    await tocar(tester, 'Cambiar mi contraseña');
    expect(find.text('Tu contraseña cambió'), findsOneWidget);
  });

  testWidgets('límite: la clave ya usada se explica en su campo', (
    tester,
  ) async {
    await montar(tester);
    await pedirCodigo(tester);
    await completar(tester);
    servidor.proximas.add('AP-CU09-03');
    await tocar(tester, 'Cambiar mi contraseña');
    expect(
      find.descendant(
        of: find.widgetWithText(CampoContrasena, 'Contraseña nueva'),
        matching: find.text('Ya usaste esa contraseña antes. Elegí una nueva.'),
      ),
      findsOneWidget,
    );
  });

  testWidgets('límite: 7 dígitos o claves distintas no dejan enviar', (
    tester,
  ) async {
    await montar(tester);
    await pedirCodigo(tester);
    await completar(tester, codigo: '0123456');
    expect(boton(tester, 'Cambiar mi contraseña').onPressed, isNull);
    await completar(tester, repetida: 'Turno4821Metas');
    expect(boton(tester, 'Cambiar mi contraseña').onPressed, isNull);
    expect(find.textContaining('No coincide con la de arriba'), findsOneWidget);
    await completar(tester);
    expect(boton(tester, 'Cambiar mi contraseña').onPressed, isNotNull);
  });

  testWidgets('límite: pedir otro código espera el plazo y es otro pedido', (
    tester,
  ) async {
    await montar(tester);
    await pedirCodigo(tester);
    expect(find.text('Pedir otro código'), findsNothing);
    expect(find.textContaining('Podés pedir otro código en'), findsOneWidget);

    // Con el plazo ya cumplido, el botón aparece y manda OTRO pedido.
    await tocar(tester, 'Usar otro celular o correo');
    servidor.espera = 0;
    await tocar(tester, 'Pedir el código');
    await tocar(tester, 'Pedir otro código');
    expect(find.textContaining('Pedimos otro código'), findsOneWidget);
    final ids = servidor.pedidos.map((p) => p.cuerpo['pedidoId']).toSet();
    expect(ids, hasLength(3));
    await completar(tester);
    await tocar(tester, 'Cambiar mi contraseña');
    expect(
      servidor.pedidos.last.cuerpo['pedidoId'],
      servidor.pedidos[2].cuerpo['pedidoId'],
    );
  });

  testWidgets(
    'límite: si el reenvío no se atendió, el código que ya había llegado sirve',
    (tester) async {
      await montar(tester);
      servidor.espera = 0;
      await pedirCodigo(tester);
      await tocar(tester, 'Pedir otro código');
      await completar(tester);
      servidor.proximas.add('AP-CU09-04');
      await tocar(tester, 'Cambiar mi contraseña');
      final ids = servidor.pedidos.map((p) => p.cuerpo['pedidoId']).toList();
      expect(ids, [ids[0], ids[1], ids[1], ids[0]]);
      expect(find.text('Tu contraseña cambió'), findsOneWidget);
    },
  );

  testWidgets('volver desde el código regresa al primer paso, no afuera', (
    tester,
  ) async {
    await montar(tester);
    await pedirCodigo(tester);
    await tocar(tester, 'Usar otro celular o correo');
    expect(find.text('Pedir el código'), findsOneWidget);
    expect(find.text('60000001'), findsOneWidget);
  });
}
