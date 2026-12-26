import 'package:aportaya_diseno/atomos/boton.dart';
import 'package:aportaya_diseno/atomos/campo_contrasena.dart';
import 'package:aportaya_movil/pantallas/identidad/pantalla_contrasena.dart';
import 'package:aportaya_movil/pantallas/identidad/textos_de_tramites.dart';
import 'package:aportaya_movil/proveedores/sesion.dart';
import 'package:dio/dio.dart';
import 'package:flutter/material.dart';
import 'package:flutter/rendering.dart' show RenderParagraph;
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:http_mock_adapter/http_mock_adapter.dart';

import '../capturas/ayudas_de_captura.dart' show cargarFuentesReales;
import '../comun.dart';

/// CU-09 · cambiar la clave desde el perfil. Antes el botón guardaba los campos en memoria y no
/// llamaba al servidor. Claves SINTÉTICAS; el servidor es un doble del contrato.
const _ruta = '/cuenta/clave';
const _actual = 'clave-de-antes-1';
const _nueva = 'clave-nueva-2026';

void main() {
  late DioAdapter servidor;
  late List<Object?> pedidos;

  Future<void> abrir(WidgetTester t) async {
    t.view.physicalSize = const Size(390, 900);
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
    await t.pumpWidget(conApp(const PantallaDeContrasena(), dio: dio));
    await asentar(t);
  }

  void responde(int estado, Object cuerpo) => servidor.onPost(
    _ruta,
    (s) => s.reply(estado, cuerpo),
    data: Matchers.any,
  );
  Map<String, Object?> rechazo(String codigo) => {
    'codigo': codigo,
    'mensaje': 'texto crudo del servidor',
    'trazaId': 't',
  };
  Future<void> escribir(WidgetTester t, String actual, String nueva) async {
    await t.enterText(find.byType(TextField).at(0), actual);
    await t.enterText(find.byType(TextField).at(1), nueva);
    await t.pump();
  }

  final guardar = find.widgetWithText(
    Boton,
    TextosDeTramites.contrasenaGuardar,
  );
  String? errorDe(WidgetTester t, int i) =>
      t.widget<CampoContrasena>(find.byType(CampoContrasena).at(i)).error;

  testWidgets('correcto: la manda al servidor y recién ahí dice que cambió', (
    t,
  ) async {
    await abrir(t);
    responde(200, {'sesionesCerradas': 1, 'cierraLaSesionActual': false});
    await escribir(t, _actual, _nueva);
    await t.tap(guardar);
    await asentar(t);
    expect(pedidos.length, 1);
    expect('${pedidos.single}', allOf(contains(_actual), contains(_nueva)));
    expect(find.text(TextosDeTramites.contrasenaLista), findsOneWidget);
    expect(find.byType(CampoContrasena), findsNothing);
  });

  testWidgets('límite: nueve caracteres no alcanzan, diez sí', (t) async {
    await abrir(t);
    await escribir(t, _actual, 'clave-123');
    expect(errorDe(t, 1), TextosDeTramites.contrasenaCorta);
    expect(t.widget<Boton>(guardar).onPressed, isNull);
    await escribir(t, _actual, 'clave-1234');
    expect(errorDe(t, 1), isNull);
    expect(t.widget<Boton>(guardar).onPressed, isNotNull);
  });

  testWidgets('límite: mientras se guarda no se manda otra vez', (t) async {
    await abrir(t);
    servidor.onPost(
      _ruta,
      (s) => s.reply(200, {
        'sesionesCerradas': 0,
        'cierraLaSesionActual': false,
      }, delay: const Duration(seconds: 1)),
      data: Matchers.any,
    );
    await escribir(t, _actual, _nueva);
    await t.tap(guardar);
    await t.pump(const Duration(milliseconds: 50));
    expect(t.widget<Boton>(guardar).onPressed, isNull);
    await t.tap(guardar, warnIfMissed: false);
    await t.pump(const Duration(seconds: 2));
    await asentar(t);
    expect(pedidos.length, 1);
  });

  testWidgets(
    'límite: a 360 y después de escribir, el resultado se ve entero',
    (t) async {
      await abrir(t);
      responde(200, {'sesionesCerradas': 1, 'cierraLaSesionActual': false});
      await conTeclado(t, () => escribir(t, _actual, _nueva));
      await t.tap(guardar);
      await asentar(t);
      expect(
        find.text(TextosDeTramites.contrasenaLista).hitTestable(),
        findsOneWidget,
      );
    },
  );

  testWidgets('límite: si también se cierra esta sesión, lo dice', (t) async {
    await abrir(t);
    responde(200, {'sesionesCerradas': 2, 'cierraLaSesionActual': true});
    await escribir(t, _actual, _nueva);
    await t.tap(guardar);
    await asentar(t);
    expect(
      find.text(TextosDeTramites.contrasenaListaCierraEsta),
      findsOneWidget,
    );
    expect(find.text(TextosDeTramites.contrasenaListaDetalle), findsNothing);
    expect(find.text(TextosDeTramites.contrasenaVolver), findsNothing);
    final sesion = ProviderScope.containerOf(
      t.element(find.byType(PantallaDeContrasena)),
    ).read(sesionProvider);
    await sesion.abrir(acceso: 'a', refresco: 'r');
    expect(sesion.activa, isTrue);
    await t.tap(find.text(TextosDeTramites.contrasenaVolverAEntrar));
    await asentar(t);
    expect(sesion.activa, isFalse, reason: 'el enrutador lleva al ingreso');
  });

  testWidgets('límite: a 320 con letra al doble, el error se lee entero', (
    t,
  ) async {
    await t.runAsync(cargarFuentesReales);
    await abrir(t);
    t.view.physicalSize = const Size(320, 1400);
    t.platformDispatcher.textScaleFactorTestValue = 2;
    addTearDown(t.platformDispatcher.clearTextScaleFactorTestValue);
    await asentar(t);
    responde(422, rechazo('AP-CU09-01'));
    await escribir(t, _actual, _nueva);
    await t.ensureVisible(guardar);
    await t.tap(guardar);
    await asentar(t);
    final texto = find.text(TextosDeTramites.contrasenaActualNoCoincide);
    expect(texto, findsOneWidget);
    expect(t.renderObject<RenderParagraph>(texto).didExceedMaxLines, isFalse);
  });

  for (final (desde, cuando) in [
    ('2026-12-26T01:30:00Z', 'desde el 25 dic 2026, 21:30 (La Paz)'),
    (null, 'más tarde'),
  ]) {
    testWidgets('inválido: demasiados intentos dice $cuando y da la salida', (
      t,
    ) async {
      await abrir(t);
      responde(422, {
        ...rechazo('AP-CU04-05'),
        'detalle': {'desde': ?desde},
      });
      await escribir(t, _actual, _nueva);
      await t.tap(guardar);
      await asentar(t);
      expect(find.textContaining('Volvé a intentar $cuando'), findsOneWidget);
      expect(
        find.text(TextosDeTramites.contrasenaEsperaDetalle),
        findsOneWidget,
      );
      expect(find.textContaining('bloquead'), findsNothing);
      expect(
        t.widget<TextField>(find.byType(TextField).at(1)).controller!.text,
        _nueva,
      );
    });
  }

  testWidgets('inválido: a 360 y después de escribir, el aviso se ve', (
    t,
  ) async {
    await abrir(t);
    responde(503, <String, Object?>{});
    await conTeclado(t, () => escribir(t, _actual, _nueva));
    await t.tap(guardar);
    await asentar(t);
    expect(
      find.text(TextosDeTramites.contrasenaEnDuda).hitTestable(),
      findsOneWidget,
    );
  });

  testWidgets('inválido: servidor ocupado dice que no se guardó', (t) async {
    await abrir(t);
    responde(503, rechazo('AP-CU04-16'));
    await escribir(t, _actual, _nueva);
    await t.tap(guardar);
    await asentar(t);
    expect(
      find.text(TextosDeTramites.contrasenaServidorOcupado),
      findsOneWidget,
    );
    expect(find.text(TextosDeTramites.contrasenaEnDuda), findsNothing);
    expect(
      t.widget<TextField>(find.byType(TextField).at(1)).controller!.text,
      _nueva,
    );
  });

  for (final (codigo, campo) in [
    ('AP-CU09-01', 0),
    ('AP-CU09-02', 1),
    ('AP-CU09-03', 1),
  ]) {
    testWidgets('inválido: $codigo se muestra en su campo y no borra nada', (
      t,
    ) async {
      await abrir(t);
      responde(422, rechazo(codigo));
      await escribir(t, _actual, _nueva);
      await t.tap(guardar);
      await asentar(t);
      expect(errorDe(t, campo), isNotNull);
      expect(errorDe(t, 1 - campo), isNull);
      expect(find.textContaining('texto crudo'), findsNothing);
      expect(
        t.widget<TextField>(find.byType(TextField).at(1)).controller!.text,
        _nueva,
      );
      await t.enterText(find.byType(TextField).at(campo), 'otra-clave-55');
      await t.pump();
      expect(errorDe(t, campo), isNull);
    });
  }

  testWidgets('inválido: sin respuesta no dice ni que cambió ni que no', (
    t,
  ) async {
    await abrir(t);
    servidor.onPost(
      _ruta,
      (s) => s.throws(
        0,
        DioException.connectionError(
          requestOptions: RequestOptions(path: _ruta),
          reason: 'corte',
        ),
      ),
      data: Matchers.any,
    );
    await escribir(t, _actual, _nueva);
    await t.tap(guardar);
    await asentar(t);
    expect(find.text(TextosDeTramites.contrasenaEnDuda), findsOneWidget);
    expect(find.text(TextosDeTramites.contrasenaLista), findsNothing);
  });
}
