import 'dart:async';
import 'dart:convert';
import 'dart:typed_data';

import 'package:aportaya_diseno/tema.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:aportaya_movil/dominio/cliente.dart';
import 'package:aportaya_movil/dominio/cu15_descargar_extracto.dart';
import 'package:aportaya_movil/dominio/cu15_emitir_extracto.dart';
import 'package:aportaya_movil/dominio/errores.dart';
import 'package:aportaya_movil/dominio/puertos/entrega_de_archivo.dart';
import 'package:aportaya_movil/pantallas/billetera/descarga_del_extracto.dart';
import 'package:aportaya_movil/pantallas/billetera/textos_del_extracto.dart';
import 'package:aportaya_movil/proveedores/entrega_de_archivo.dart';
import 'package:aportaya_movil/proveedores/sesion.dart';
import '../comun.dart';
import 'package:dio/dio.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';

final _parametros = ParametrosExtracto(
  cuentaId: 'c1',
  desde: DateTime(2026, 11, 1),
  hasta: DateTime(2026, 11, 30),
);

class _Entrega implements EntregaDeArchivo {
  _Entrega({this.puede = true});
  final bool puede;
  final entregados = <(String, String, List<int>)>[];

  @override
  Future<bool> entregar({
    required String nombre,
    required String tipo,
    required Uint8List bytes,
  }) async {
    entregados.add((nombre, tipo, bytes));
    return puede;
  }

  @override
  Future<void> descartar() async {}
}

/// El servidor, del otro lado del cable: así se prueba también qué se le pide.
class _Servidor implements HttpClientAdapter {
  _Servidor(this.estado, this.cuerpo);
  final int estado;
  final List<int> cuerpo;
  RequestOptions? pedido;

  @override
  Future<ResponseBody> fetch(
    RequestOptions options,
    Stream<Uint8List>? requestStream,
    Future<void>? cancelFuture,
  ) async {
    pedido = options;
    return ResponseBody.fromBytes(cuerpo, estado);
  }

  @override
  void close({bool force = false}) {}
}

void main() {
  Future<void> montar(
    WidgetTester tester,
    _Entrega entrega,
    DescargarExtracto descargar,
  ) => tester.pumpWidget(
    ProviderScope(
      overrides: [
        entregaDeArchivoProvider.overrideWithValue(entrega),
        descargarExtractoProvider.overrideWithValue(descargar),
      ],
      child: MaterialApp(
        theme: temaDesde(Tokens.claro, Brightness.light),
        home: Scaffold(body: DescargaDelExtracto(parametros: _parametros)),
      ),
    ),
  );

  testWidgets('salir antes de que termine no pierde el archivo pedido', (
    tester,
  ) async {
    final entrega = _Entrega();
    final respuesta = Completer<Uint8List>();
    await montar(tester, entrega, (p, f) => respuesta.future);
    await tester.tap(find.text(TextosDelExtracto.descargarPdf));
    await tester.pump();

    // El mismo alcance de proveedores, ya sin la pantalla.
    await tester.pumpWidget(
      ProviderScope(
        overrides: [
          entregaDeArchivoProvider.overrideWithValue(entrega),
          descargarExtractoProvider.overrideWithValue(
            (p, f) => respuesta.future,
          ),
        ],
        child: const SizedBox(),
      ),
    );
    expect(find.byType(DescargaDelExtracto), findsNothing);
    respuesta.complete(Uint8List.fromList([1]));
    await tester.pump();
    await tester.pump();

    expect(entrega.entregados, hasLength(1));
  });

  testWidgets('si la sesión cambió mientras bajaba, no entrega el archivo', (
    tester,
  ) async {
    final entrega = _Entrega();
    final respuesta = Completer<Uint8List>();
    final sesion = Sesion(AlmacenEnMemoria());
    await tester.pumpWidget(
      ProviderScope(
        overrides: [
          sesionProvider.overrideWithValue(sesion),
          entregaDeArchivoProvider.overrideWithValue(entrega),
          descargarExtractoProvider.overrideWithValue(
            (p, f) => respuesta.future,
          ),
        ],
        child: MaterialApp(
          theme: temaDesde(Tokens.claro, Brightness.light),
          home: Scaffold(body: DescargaDelExtracto(parametros: _parametros)),
        ),
      ),
    );
    await sesion.abrir(acceso: 'una');
    await tester.tap(find.text(TextosDelExtracto.descargarPdf));
    await tester.pump();
    // Se cierra y entra otra persona antes de que llegue la respuesta.
    await sesion.cerrar();
    await sesion.abrir(acceso: 'otra');
    respuesta.complete(Uint8List.fromList([1]));
    await tester.pump();
    await tester.pump();

    expect(entrega.entregados, isEmpty);
  });

  testWidgets('baja el PDF una sola vez aunque se toque dos y lo entrega', (
    tester,
  ) async {
    final entrega = _Entrega();
    final respuesta = Completer<Uint8List>();
    var pedidos = 0;
    await montar(tester, entrega, (p, f) {
      pedidos++;
      return respuesta.future;
    });

    await tester.tap(find.text(TextosDelExtracto.descargarPdf));
    await tester.pump();
    await tester.tap(
      find.text(TextosDelExtracto.descargarPlanilla),
      warnIfMissed: false,
    );
    await tester.pump();
    respuesta.complete(Uint8List.fromList([1, 2]));
    await tester.pump();
    await tester.pump();

    expect(pedidos, 1);
    expect(
      entrega.entregados.single.$1,
      'extracto-aportaya-2026-11-01-a-2026-11-30.pdf',
    );
    expect(entrega.entregados.single.$2, 'application/pdf');
    expect(entrega.entregados.single.$3, [1, 2]);
    expect(find.text(TextosDelExtracto.descargaLista), findsOneWidget);
    await tester.pumpAndSettle(const Duration(seconds: 5));
  });

  testWidgets('cada rechazo dice qué hacer y deja volver a tocar', (
    tester,
  ) async {
    const casos = {
      'AP-CU15-02': TextosDelExtracto.extractoNoDisponible,
      'AP-CU15-04': TextosDelExtracto.extractoRangoInvalido,
      'AP-CU15-05': TextosDelExtracto.extractoMuyLargo,
      'AP-CU15-07': TextosDelExtracto.extractoOcupado,
      'AP-CU15-08': TextosDelExtracto.extractoSinNombre,
      'AP-CU15-09': TextosDelExtracto.extractoPorSoporte,
    };
    var codigo = '';
    final entrega = _Entrega();
    await montar(
      tester,
      entrega,
      (p, f) async =>
          throw ErrorDeApi(codigo: codigo, trazaId: 't', estado: 422),
    );
    for (final caso in casos.entries) {
      codigo = caso.key;
      await tester.tap(find.text(TextosDelExtracto.descargarPdf));
      await tester.pumpAndSettle();
      expect(find.text(caso.value), findsOneWidget, reason: caso.key);
    }
    await montar(
      tester,
      entrega,
      (p, f) async => throw ErrorDeApi(
        codigo: 'AP-CU15-10',
        trazaId: 't',
        estado: 422,
        fechaDelServidor: DateTime(2026, 12, 25),
      ),
    );
    await tester.tap(find.text(TextosDelExtracto.descargarPdf));
    await tester.pumpAndSettle();
    expect(find.textContaining('La abriste el 25/12/2026.'), findsOneWidget);
    expect(entrega.entregados, isEmpty);
  });

  testWidgets('si el equipo no puede abrirlo lo dice, y no canta victoria', (
    tester,
  ) async {
    await montar(tester, _Entrega(puede: false), (p, f) async => Uint8List(1));
    await tester.tap(find.text(TextosDelExtracto.descargarPlanilla));
    await tester.pumpAndSettle();
    expect(find.text(TextosDelExtracto.noSePudoEntregar), findsOneWidget);
    expect(find.text(TextosDelExtracto.descargaLista), findsNothing);
  });

  group('el pedido', () {
    Future<(ProviderContainer, _Servidor)> con(
      int estado,
      String cuerpo,
    ) async {
      final servidor = _Servidor(estado, utf8.encode(cuerpo));
      final sesion = Sesion(AlmacenEnMemoria(), DateTime.now);
      await sesion.hidratar();
      final dio = Dio(BaseOptions(baseUrl: 'https://pruebas.example/api/v1'))
        ..httpClientAdapter = servidor;
      instalarInterceptores(dio, sesion);
      final contenedor = ProviderContainer(
        overrides: [dioProvider.overrideWithValue(dio)],
      );
      addTearDown(contenedor.dispose);
      return (contenedor, servidor);
    }

    test('manda los días elegidos, sin hora ni corrimiento', () async {
      final (contenedor, servidor) = await con(200, 'a;b');
      final bytes = await contenedor.read(descargarExtractoProvider)(
        _parametros,
        FormatoDeExtracto.csv,
      );
      expect(utf8.decode(bytes), 'a;b');
      expect(servidor.pedido!.path, '/extractos');
      expect(servidor.pedido!.data, {
        'cuentaBilleteraId': 'c1',
        'desde': '2026-11-01',
        'hasta': '2026-11-30',
        'formato': 'CSV',
      });
    });

    test('lee el código del error aunque llegue como bytes', () async {
      final (contenedor, _) = await con(
        422,
        '{"codigo":"AP-CU15-05","mensaje":"x","trazaId":"t"}',
      );
      await expectLater(
        contenedor.read(descargarExtractoProvider)(
          _parametros,
          FormatoDeExtracto.pdf,
        ),
        throwsA(
          isA<ErrorDeApi>().having((e) => e.codigo, 'codigo', 'AP-CU15-05'),
        ),
      );
    });

    test('si la cuenta todavía no existía dice qué día se abrió', () async {
      for (final (detalle, mensaje) in const [
        (
          ',"detalle":{"abiertaEl":"2026-12-25"}',
          'Todavía no tenías cuenta en esas fechas. La abriste el 25/12/2026.',
        ),
        (
          '',
          'Todavía no tenías cuenta en esas fechas. Elegí un período más reciente.',
        ),
        (
          ',"detalle":{"abiertaEl":"ayer"}',
          'Todavía no tenías cuenta en esas fechas. Elegí un período más reciente.',
        ),
      ]) {
        final (contenedor, _) = await con(
          422,
          '{"codigo":"AP-CU15-10","mensaje":"x","trazaId":"t"$detalle}',
        );
        await expectLater(
          contenedor.read(descargarExtractoProvider)(
            _parametros,
            FormatoDeExtracto.pdf,
          ),
          throwsA(isA<ErrorDeApi>().having((e) => e.mensaje, 'texto', mensaje)),
        );
      }
    });
  });
}
