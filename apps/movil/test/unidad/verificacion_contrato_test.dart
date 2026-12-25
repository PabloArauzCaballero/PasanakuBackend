import 'dart:convert';
import 'dart:math';

import 'package:aportaya_diseno/tema.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:aportaya_movil/dominio/cliente.dart';
import 'package:aportaya_movil/dominio/verificacion_contrato.dart';
import 'package:aportaya_movil/pantallas/soporte/capa_de_aviso_de_contrato.dart';
import 'package:dio/dio.dart';
import 'package:flutter/material.dart';
import 'package:flutter/rendering.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';

/// Doble del gateway: contesta `/version` con el cuerpo dado.
class _Gateway implements HttpClientAdapter {
  _Gateway(this.cuerpo);
  final Map<String, Object?> cuerpo;

  @override
  Future<ResponseBody> fetch(RequestOptions options, _, _) async =>
      ResponseBody.fromString(
        jsonEncode(cuerpo),
        200,
        headers: {
          Headers.contentTypeHeader: [Headers.jsonContentType],
        },
      );

  @override
  void close({bool force = false}) {}
}

Future<void> _montar(
  WidgetTester tester,
  Map<String, Object?> cuerpo, {
  Uri? descarga,
  Future<bool> Function(Uri)? abrir,
  ThemeData? tema,
  Widget contenido = const Text('contenido'),
}) async {
  final dio = Dio(BaseOptions(baseUrl: 'http://gateway.test'))
    ..httpClientAdapter = _Gateway(cuerpo);
  await tester.pumpWidget(
    ProviderScope(
      overrides: [
        dioProvider.overrideWithValue(dio),
        direccionDeDescargaProvider.overrideWithValue(descarga),
        if (abrir != null) abrirDescargaProvider.overrideWithValue(abrir),
      ],
      child: MaterialApp(
        theme: tema,
        home: CapaDeAvisoDeContrato(child: contenido),
      ),
    ),
  );
  await tester.pumpAndSettle();
}

void main() {
  final aviso = find.textContaining('Hay una versión nueva de AportaYa');

  testWidgets(
    'el gateway pide otro contrato: avisa y deja seguir usando la app',
    (tester) async {
      await _montar(tester, {'servicio': 'gateway', 'contrato': 'otro'});
      expect(aviso, findsOneWidget);
      expect(find.text('contenido'), findsOneWidget);
    },
  );

  testWidgets('el mismo contrato, o un gateway que no lo dice: sin aviso', (
    tester,
  ) async {
    await _montar(tester, {'contrato': versionDeContratoCompilada});
    expect(aviso, findsNothing);
    await tester.pumpWidget(const SizedBox());
    await _montar(tester, {'servicio': 'gateway', 'estado': 'en linea'});
    expect(aviso, findsNothing);
  });

  final apk = Uri.parse('https://descarga.test/app');
  final boton = find.widgetWithText(TextButton, 'Actualizar');

  testWidgets('con dirección de descarga, el botón la abre', (tester) async {
    Uri? abierta;
    await _montar(
      tester,
      {'contrato': 'otro'},
      descarga: apk,
      abrir: (uri) async {
        abierta = uri;
        return true;
      },
    );
    expect(find.textContaining('Tocá «Actualizar»'), findsOneWidget);
    await tester.tap(boton);
    await tester.pumpAndSettle();
    expect(abierta, apk);
    expect(aviso, findsOneWidget);
    expect(find.text('contenido'), findsOneWidget);
  });

  testWidgets('si la descarga no abre, muestra la dirección y no tapa la app', (
    tester,
  ) async {
    for (final falla in <Future<bool> Function(Uri)>[
      (_) async => false,
      (_) async => throw StateError('sin navegador'),
    ]) {
      await _montar(tester, {'contrato': 'otro'}, descarga: apk, abrir: falla);
      await tester.tap(boton);
      await tester.pumpAndSettle();
      expect(find.textContaining('$apk'), findsOneWidget);
      expect(find.text('contenido'), findsOneWidget);
      await tester.pumpWidget(const SizedBox());
    }
  });

  testWidgets(
    'sin dirección de descarga no ofrece un botón que no lleva a nada',
    (tester) async {
      await _montar(tester, {'contrato': 'otro'});
      expect(aviso, findsOneWidget);
      expect(boton, findsNothing);
    },
  );

  testWidgets('con letra al 200 % en un teléfono angosto deja ver la app', (
    tester,
  ) async {
    tester.view.physicalSize = const Size(320, 480);
    tester.view.devicePixelRatio = 1;
    tester.platformDispatcher.textScaleFactorTestValue = 2;
    addTearDown(tester.view.reset);
    addTearDown(tester.platformDispatcher.clearTextScaleFactorTestValue);
    await _montar(
      tester,
      {'contrato': 'otro'},
      descarga: apk,
      abrir: (_) async => false,
    );
    await tester.ensureVisible(boton);
    await tester.tap(boton);
    await tester.pumpAndSettle();
    expect(find.textContaining('$apk'), findsOneWidget);
    expect(tester.getTopLeft(find.text('contenido')).dy, lessThan(480 / 2));
  });

  for (final (nombre, tema) in [
    ('claro', temaDesde(Tokens.claro, Brightness.light)),
    ('oscuro', temaDesde(Tokens.oscuro, Brightness.dark)),
  ]) {
    testWidgets('en $nombre, el aviso y el botón contrastan al menos 4,5', (
      tester,
    ) async {
      await _montar(tester, {'contrato': 'otro'}, descarga: apk, tema: tema);
      final fondo = tester
          .widget<Material>(
            find.ancestor(of: aviso, matching: find.byType(Material)).first,
          )
          .color!;
      expect(fondo.a, 1, reason: 'opaco: no depende de lo que haya detrás');
      for (final texto in [aviso, find.text('Actualizar')]) {
        final color = tester
            .renderObject<RenderParagraph>(
              find.descendant(of: texto, matching: find.byType(RichText)),
            )
            .text
            .style!
            .color!;
        final a = color.computeLuminance(), b = fondo.computeLuminance();
        expect(
          (max(a, b) + 0.05) / (min(a, b) + 0.05),
          greaterThanOrEqualTo(4.5),
        );
      }
    });
  }

  testWidgets('la muesca se cuenta una sola vez', (tester) async {
    tester.view.padding = const FakeViewPadding(top: 90);
    addTearDown(tester.view.reset);
    late double margen;
    final contenido = Builder(
      builder: (c) {
        margen = MediaQuery.paddingOf(c).top;
        return const Text('contenido');
      },
    );
    await _montar(tester, {'contrato': 'otro'}, contenido: contenido);
    expect(margen, 0);
    await tester.pumpWidget(const SizedBox());
    await _montar(tester, {
      'contrato': versionDeContratoCompilada,
    }, contenido: contenido);
    expect(margen, greaterThan(0));
  });
}
