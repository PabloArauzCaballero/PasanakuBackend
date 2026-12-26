import 'dart:convert';

import 'package:aportaya_diseno/atomos/boton.dart';
import 'package:aportaya_diseno/atomos/campo.dart';
import 'package:aportaya_movil/pantallas/identidad/pantalla_verificacion_profunda.dart';
import 'package:aportaya_movil/pantallas/identidad/textos_de_tramites.dart';
import 'package:aportaya_movil/proveedores/sesion.dart';
import 'package:dio/dio.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:http_mock_adapter/http_mock_adapter.dart';

import '../comun.dart';

/// CU-03 · la declaración de cargo público. Antes el botón la guardaba en memoria y no llamaba
/// al servidor. Datos SINTÉTICOS; el servidor es un doble del contrato.
const _persona = '11111111-1111-4111-8111-111111111111';
const _ruta = '/cumplimiento/usuarios/$_persona/pep';

String _token() {
  String parte(Object v) =>
      base64Url.encode(utf8.encode(jsonEncode(v))).replaceAll('=', '');
  return '${parte({'alg': 'none'})}.${parte({'sub': _persona})}.';
}

void main() {
  late DioAdapter servidor;
  late List<Object?> pedidos;

  Future<void> abrir(WidgetTester t, {bool conSesion = true}) async {
    t.view.physicalSize = const Size(390, 1100);
    t.view.devicePixelRatio = 1;
    addTearDown(t.view.reset);
    final (:dio, :adaptador) = dioSimulado();
    servidor = adaptador;
    pedidos = [];
    dio.interceptors.add(
      InterceptorsWrapper(
        onRequest: (o, h) {
          pedidos.add(o.data);
          h.next(o);
        },
      ),
    );
    final almacen = AlmacenEnMemoria();
    if (conSesion) {
      await Sesion(almacen).abrir(acceso: _token(), refresco: 'r');
    }
    await t.pumpWidget(
      conApp(
        const PantallaDeVerificacionProfunda(),
        dio: dio,
        almacen: almacen,
      ),
    );
    await asentar(t);
  }

  void responde(int estado, Object cuerpo, {Duration? demora}) =>
      servidor.onPost(
        _ruta,
        (s) => s.reply(estado, cuerpo, delay: demora),
        data: Matchers.any,
      );
  const registrada = {
    'declaracionId': '22222222-2222-4222-8222-222222222222',
    'exigeDiligenciaReforzada': true,
    'nivelRiesgo': 'ALTO',
  };
  final confirmar = find.widgetWithText(Boton, TextosDeTramites.pepConfirmar);
  bool activo(WidgetTester t) => t.widget<Boton>(confirmar).onPressed != null;
  Future<void> elegir(WidgetTester t, String opcion) async {
    await t.tap(find.text(opcion));
    await t.pump();
  }

  Future<void> llenarQueSi(WidgetTester t) async {
    await elegir(t, TextosDeTramites.pepSi);
    await t.enterText(find.byType(TextField).at(0), ' Cargo sintético ');
    await t.enterText(find.byType(TextField).at(1), 'Institución sintética');
    await t.pump();
  }

  testWidgets('correcto: «No» manda solo la respuesta y dice que se registró', (
    t,
  ) async {
    await abrir(t);
    expect(activo(t), isFalse);
    responde(201, registrada);
    await elegir(t, TextosDeTramites.pepNo);
    await t.tap(confirmar);
    await asentar(t);
    expect(pedidos.single, {'esPep': false});
    expect(find.text(TextosDeTramites.pepLista), findsOneWidget);
    expect(find.text(TextosDeTramites.pepListaDetalle), findsOneWidget);
  });

  testWidgets(
    'correcto: «Sí» manda el cargo y la institución, y nada de lo que '
    'dedujo el servidor llega a la pantalla',
    (t) async {
      await abrir(t);
      responde(201, registrada);
      await llenarQueSi(t);
      await t.tap(confirmar);
      await asentar(t);
      expect(pedidos.single, {
        'esPep': true,
        'cargo': 'Cargo sintético',
        'institucion': 'Institución sintética',
      });
      expect(find.text(TextosDeTramites.pepLista), findsOneWidget);
      expect(find.textContaining('ALTO'), findsNothing);
      expect(find.textContaining('riesgo'), findsNothing);
    },
  );

  testWidgets('límite: con «Sí» hacen falta los dos datos, y 120 letras', (
    t,
  ) async {
    await abrir(t);
    await elegir(t, TextosDeTramites.pepSi);
    expect(activo(t), isFalse);
    await t.enterText(find.byType(TextField).at(0), 'a' * 130);
    await t.enterText(find.byType(TextField).at(1), '   ');
    await t.pump();
    expect(activo(t), isFalse);
    expect(
      t.widget<TextField>(find.byType(TextField).at(0)).controller!.text.length,
      120,
    );
    await t.enterText(find.byType(TextField).at(1), 'b');
    await t.pump();
    expect(activo(t), isTrue);
  });

  testWidgets('límite: mientras se manda no se repite ni se corrige', (
    t,
  ) async {
    await abrir(t);
    responde(201, registrada, demora: const Duration(seconds: 1));
    await llenarQueSi(t);
    await t.tap(confirmar);
    await t.pump(const Duration(milliseconds: 50));
    expect(activo(t), isFalse);
    expect(t.widget<Campo>(find.byType(Campo).first).habilitado, isFalse);
    await t.tap(confirmar, warnIfMissed: false);
    await t.tap(find.text(TextosDeTramites.pepNo), warnIfMissed: false);
    await t.pump(const Duration(seconds: 2));
    await asentar(t);
    expect(pedidos.length, 1);
    expect(find.text(TextosDeTramites.pepLista), findsOneWidget);
  });

  testWidgets(
    'límite: a 360 y después de escribir, el resultado se ve entero',
    (t) async {
      await abrir(t);
      responde(201, registrada);
      await elegir(t, TextosDeTramites.pepSi);
      await conTeclado(t, () async {
        await t.enterText(find.byType(TextField).at(0), 'Cargo sintético');
        await t.enterText(
          find.byType(TextField).at(1),
          'Institución sintética',
        );
      });
      await t.tap(confirmar);
      await asentar(t);
      expect(
        find.text(TextosDeTramites.pepLista).hitTestable(),
        findsOneWidget,
      );
      expect(find.textContaining('Cumplimiento'), findsNothing);
    },
  );

  testWidgets('límite: alcanza con que el servidor diga cuál quedó', (t) async {
    await abrir(t);
    responde(201, {'declaracionId': registrada['declaracionId']});
    await elegir(t, TextosDeTramites.pepNo);
    await t.tap(confirmar);
    await asentar(t);
    expect(find.text(TextosDeTramites.pepLista), findsOneWidget);
  });

  testWidgets('inválido: a 360 y después de escribir, el aviso se ve', (
    t,
  ) async {
    await abrir(t);
    responde(503, <String, Object?>{});
    await elegir(t, TextosDeTramites.pepSi);
    await conTeclado(t, () async {
      await t.enterText(find.byType(TextField).at(0), 'Cargo sintético');
      await t.enterText(find.byType(TextField).at(1), 'Institución sintética');
    });
    await t.tap(confirmar);
    await asentar(t);
    expect(find.text(TextosDeTramites.pepEnDuda).hitTestable(), findsOneWidget);
  });

  testWidgets('límite: ya declarada, se puede declarar de nuevo en blanco', (
    t,
  ) async {
    await abrir(t);
    responde(201, registrada);
    await llenarQueSi(t);
    await t.tap(confirmar);
    await asentar(t);
    await t.tap(find.text(TextosDeTramites.pepOtraVez));
    await asentar(t);
    expect(activo(t), isFalse);
    expect(find.textContaining('sintétic'), findsNothing);
    await elegir(t, TextosDeTramites.pepNo);
    await t.tap(confirmar);
    await asentar(t);
    expect(pedidos.length, 2);
    expect(find.text(TextosDeTramites.pepLista), findsOneWidget);
  });

  testWidgets('inválido: un rechazo se dice en llano y no borra lo escrito', (
    t,
  ) async {
    await abrir(t);
    responde(422, {
      'codigo': 'AP-CU03-01',
      'mensaje': 'texto crudo del servidor',
      'trazaId': 't',
    });
    await llenarQueSi(t);
    await t.tap(confirmar);
    await asentar(t);
    expect(find.textContaining('texto crudo'), findsNothing);
    expect(find.textContaining('cargo y la institución'), findsWidgets);
    expect(find.text('Institución sintética'), findsOneWidget);
    expect(find.text(TextosDeTramites.pepLista), findsNothing);
  });

  for (final (nombre, estado) in [('sin conexión', 0), ('error 503', 503)]) {
    testWidgets('inválido: $nombre no dice que quedó registrada', (t) async {
      await abrir(t);
      estado == 0
          ? servidor.onPost(
              _ruta,
              (s) => s.throws(
                0,
                DioException.connectionError(
                  requestOptions: RequestOptions(path: _ruta),
                  reason: 'corte',
                ),
              ),
              data: Matchers.any,
            )
          : responde(estado, <String, Object?>{});
      await llenarQueSi(t);
      await t.tap(confirmar);
      await asentar(t);
      expect(find.text(TextosDeTramites.pepEnDuda), findsOneWidget);
      expect(find.text(TextosDeTramites.pepLista), findsNothing);
      expect(find.text('Institución sintética'), findsOneWidget);
      expect(activo(t), isTrue);
    });
  }

  testWidgets('inválido: sin sesión no se manda nada', (t) async {
    await abrir(t, conSesion: false);
    await elegir(t, TextosDeTramites.pepNo);
    await t.tap(confirmar);
    await asentar(t);
    expect(pedidos, isEmpty);
    expect(find.text(TextosDeTramites.pepSinSesion), findsOneWidget);
  });
}
