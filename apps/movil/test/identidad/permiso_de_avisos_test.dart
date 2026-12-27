import 'dart:convert';

import 'package:aportaya_diseno/atomos/interruptor.dart';
import 'package:aportaya_movil/pantallas/identidad/pantalla_permiso_de_avisos.dart';
import 'package:aportaya_movil/pantallas/identidad/textos_del_permiso_de_avisos.dart';
import 'package:dio/dio.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';

import '../comun.dart';

const _ruta = '/identidad/permiso-de-avisos';
const _textoDelServidor = 'Texto sintético que manda el servidor.';

Map<String, Object> _permiso({required bool otorgado, String version = '1'}) =>
    {
      'otorgado': otorgado,
      'texto': _textoDelServidor,
      'versionTexto': version,
      if (otorgado) 'desde': '2026-12-25T15:00:00Z',
    };

/// Doble declarado del gateway: responde por método y anota lo que le llega.
class _Gateway implements HttpClientAdapter {
  final respuestas = <String, (int, Map<String, Object>)>{};
  final pedidos = <RequestOptions>[];

  @override
  Future<ResponseBody> fetch(RequestOptions o, _, _) async {
    pedidos.add(o);
    expect(o.path, _ruta);
    final (estado, cuerpo) = respuestas[o.method]!;
    return ResponseBody.fromString(
      jsonEncode(cuerpo),
      estado,
      headers: {
        Headers.contentTypeHeader: [Headers.jsonContentType],
      },
    );
  }

  @override
  void close({bool force = false}) {}
}

/// CU-181 · los tres niveles del contrato.
void main() {
  late Dio dio;
  late _Gateway servidor;

  setUp(() {
    dio = dioSimulado().dio;
    servidor = _Gateway();
    dio.httpClientAdapter = servidor;
  });

  void responde({required bool otorgado}) =>
      servidor.respuestas['GET'] = (200, _permiso(otorgado: otorgado));

  Future<void> abrir(WidgetTester tester) async {
    await tester.pumpWidget(
      conApp(
        const PantallaPermisoDeAvisos(),
        dio: dio,
        movimientoReducido: true,
      ),
    );
    await asentar(tester);
  }

  bool encendido(WidgetTester tester) =>
      tester.widget<Interruptor>(find.byType(Interruptor)).valor;

  Future<void> tocar(WidgetTester tester) async {
    await tester.tap(find.byType(Interruptor));
    await asentar(tester);
  }

  testWidgets('correcto: nace apagado, con el texto del servidor tal cual', (
    tester,
  ) async {
    responde(otorgado: false);
    await abrir(tester);
    expect(encendido(tester), isFalse);
    expect(find.text(_textoDelServidor), findsOneWidget);
    expect(find.text(TextosDelPermisoDeAvisos.loOtro), findsOneWidget);
  });

  testWidgets(
    'correcto: permitir manda la versión leída y una clave; retirar es el mismo toque',
    (tester) async {
      responde(otorgado: false);
      servidor.respuestas
        ..['PUT'] = (200, _permiso(otorgado: true))
        ..['DELETE'] = (200, _permiso(otorgado: false));
      await abrir(tester);

      await tocar(tester);
      expect(encendido(tester), isTrue);
      expect(find.text(TextosDelPermisoDeAvisos.guardadoSi), findsOneWidget);
      final put = servidor.pedidos.singleWhere((o) => o.method == 'PUT');
      expect(put.data.toString(), contains('1'));
      expect(put.headers['Idempotency-Key'], isNotNull);

      await tocar(tester);
      expect(encendido(tester), isFalse);
      expect(find.text(TextosDelPermisoDeAvisos.guardadoNo), findsOneWidget);
    },
  );

  testWidgets('límite: si falla, no se da por guardado y se dice', (
    tester,
  ) async {
    responde(otorgado: true);
    servidor.respuestas['DELETE'] = (503, {'codigo': 'AP-GW-503'});
    await abrir(tester);
    await tocar(tester);
    expect(encendido(tester), isTrue);
    expect(find.text(TextosDelPermisoDeAvisos.sinGuardar), findsOneWidget);
  });

  testWidgets('límite: si el texto cambió, no acepta por la persona', (
    tester,
  ) async {
    responde(otorgado: false);
    servidor.respuestas['PUT'] = (
      409,
      {'codigo': 'AP-CU181-02', 'mensaje': 'x', 'trazaId': 't-1'},
    );
    await abrir(tester);
    await tocar(tester);
    expect(encendido(tester), isFalse);
    expect(find.text(TextosDelPermisoDeAvisos.textoNuevo), findsOneWidget);
    expect(servidor.pedidos.where((o) => o.method == 'GET'), hasLength(2));
  });

  testWidgets('inválido: si no se puede leer, no muestra un interruptor', (
    tester,
  ) async {
    servidor.respuestas['GET'] = (500, {'codigo': 'AP-GEN-00'});
    await abrir(tester);
    expect(find.byType(Interruptor), findsNothing);
    expect(find.text('Volver a intentar'), findsOneWidget);
  });

  testWidgets('accesible: tamaño táctil, contraste y nombre en los dos temas', (
    tester,
  ) async {
    final semantica = tester.ensureSemantics();
    for (final brillo in Brightness.values) {
      responde(otorgado: true);
      await tester.pumpWidget(
        conApp(
          const PantallaPermisoDeAvisos(),
          dio: dio,
          brillo: brillo,
          movimientoReducido: true,
        ),
      );
      await asentar(tester);
      await expectLater(tester, meetsGuideline(androidTapTargetGuideline));
      await expectLater(tester, meetsGuideline(labeledTapTargetGuideline));
      await expectLater(tester, meetsGuideline(textContrastGuideline));
    }
    semantica.dispose();
  });
}
