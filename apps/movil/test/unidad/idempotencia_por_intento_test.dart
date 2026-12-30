import 'dart:convert';
import 'dart:typed_data';

import 'package:dio/dio.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';

import 'package:aportaya_movil/dominio/cliente.dart';
import 'package:aportaya_movil/dominio/cu10_recargar_saldo.dart';
import 'package:aportaya_movil/dominio/rechazos_definitivos.dart';
import 'package:aportaya_movil/proveedores/idempotencia.dart';

/// DOBLE declarado del servidor de `nucleo-financiero` (regla 65): responde por
/// Idempotency-Key como promete el contrato. La misma clave devuelve la misma orden
/// sin crear otra; cada respuesta programada se consume en orden.
class _Servidor implements HttpClientAdapter {
  final claves = <String>[];
  final ordenesCreadas = <String>{};
  final respuestas = <Object>[]; // int (estado) o DioExceptionType

  @override
  Future<ResponseBody> fetch(
    RequestOptions options,
    Stream<Uint8List>? requestStream,
    Future<void>? cancelFuture,
  ) async {
    final clave = '${options.headers['Idempotency-Key']}';
    claves.add(clave);
    final siguiente = respuestas.isEmpty ? 201 : respuestas.removeAt(0);
    if (siguiente is DioExceptionType) {
      // Resultado desconocido: el servidor pudo haber procesado (lo registramos).
      ordenesCreadas.add(clave);
      throw DioException(requestOptions: options, type: siguiente);
    }
    final estado = siguiente as int;
    if (estado >= 200 && estado < 300) ordenesCreadas.add(clave);
    if (estado >= 500) ordenesCreadas.add(clave);
    final cuerpo = estado < 300
        ? {
            'ordenRecargaId':
                '00000000-0000-4000-8000-00000000000${ordenesCreadas.length}',
            'estado': 'PENDIENTE',
            'expiraEn': '2026-11-21T20:00:00Z',
            'acreditara': {'monto': '100.00', 'moneda': 'BOB'},
          }
        : {'codigo': 'AP-CU10-02', 'mensaje': 'Monto fuera de los límites.'};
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

const _cuenta = 'c0000000-0000-4000-8000-0000000000c1';

void main() {
  late _Servidor servidor;
  late ProviderContainer c;

  setUp(() async {
    servidor = _Servidor();
    final dio = Dio(BaseOptions(baseUrl: 'http://api.invalid'))
      ..httpClientAdapter = servidor;
    c = ProviderContainer(overrides: [dioProvider.overrideWithValue(dio)]);
    // El proveedor se libera sin quien lo escuche (CORR-A H1): acá lo escucha la prueba,
    // como lo escucha la pantalla mientras está abierta.
    c.listen(recargarSaldoProvider, (_, _) {});
    // El notifier construye en asíncrono; mientras tanto `enviar` se niega (isLoading).
    await c.read(recargarSaldoProvider.future);
  });
  tearDown(() => c.dispose());

  Future<void> recargar(String monto) => c
      .read(recargarSaldoProvider.notifier)
      .enviar(cuentaId: _cuenta, monto: monto);

  group('correcto', () {
    test(
      'el éxito cierra la clave: la próxima recarga es otra operación',
      () async {
        await recargar('100.00');
        await recargar('100.00');
        expect(servidor.claves, hasLength(2));
        expect(servidor.claves.toSet(), hasLength(2));
      },
    );
  });

  group('límite: resultado desconocido conserva la clave', () {
    test('una respuesta que llega tarde no cierra un intento posterior', () {
      final idempotencia = c.read(idempotenciaProvider.notifier);
      final primera = idempotencia.claveDe('f');
      idempotencia.cerrar('f');
      final segunda = idempotencia.claveDe('f');
      idempotencia.cerrar('f', clave: primera);
      expect(idempotencia.claveDe('f'), segunda);
      idempotencia.cerrar('f', clave: segunda);
      expect(c.read(idempotenciaProvider), isEmpty);
    });

    test(
      'timeout y reintento del mismo importe → misma clave, una sola orden',
      () async {
        servidor.respuestas.add(DioExceptionType.receiveTimeout);
        await recargar('100.00');
        expect(c.read(recargarSaldoProvider).hasError, isTrue);
        await recargar('100.00');
        expect(servidor.claves, hasLength(2));
        expect(servidor.claves[0], servidor.claves[1]);
        expect(servidor.ordenesCreadas, hasLength(1));
      },
    );

    test('un 503 también conserva la clave', () async {
      servidor.respuestas.add(503);
      await recargar('100.00');
      await recargar('100.00');
      expect(servidor.claves[0], servidor.claves[1]);
    });

    test('un 429 («probá de nuevo») conserva la clave', () async {
      servidor.respuestas.add(429);
      await recargar('100.00');
      await recargar('100.00');
      expect(servidor.claves[0], servidor.claves[1]);
    });
  });

  group('inválido: el rechazo definitivo libera la clave', () {
    test(
      '422 por importe, corrección y reenvío → se procesa con otra clave',
      () async {
        servidor.respuestas.add(422);
        await recargar('999999.00');
        expect(c.read(recargarSaldoProvider).hasError, isTrue);
        await recargar('100.00');
        expect(c.read(recargarSaldoProvider).value, isNotNull);
        expect(servidor.claves[0], isNot(servidor.claves[1]));
        expect(servidor.ordenesCreadas, hasLength(1));
      },
    );

    test(
      '422 y reenvío del MISMO contenido → clave nueva (la vieja se liberó)',
      () async {
        servidor.respuestas.add(422);
        await recargar('100.00');
        await recargar('100.00');
        expect(servidor.claves[0], isNot(servidor.claves[1]));
      },
    );
  });

  test(
    'esRechazoDefinitivo: solo un código que el contrato define, y nunca en un estado de «probá de nuevo»',
    () {
      DioException con(int? estado, [String? codigo]) => DioException(
        requestOptions: RequestOptions(),
        response: estado == null
            ? null
            : Response(
                requestOptions: RequestOptions(),
                statusCode: estado,
                data: {'codigo': ?codigo},
              ),
      );
      expect(esRechazoDefinitivo(con(422, 'AP-CU10-02')), isTrue);
      expect(esRechazoDefinitivo(con(400, 'AP-VAL-01')), isTrue);
      // De esa billetera no sale dinero por ahora: retirar, y apartar para gastar.
      expect(esRechazoDefinitivo(con(422, 'AP-CU11-22')), isTrue);
      expect(esRechazoDefinitivo(con(422, 'AP-CU13-20')), isTrue);
      expect(esRechazoDefinitivo(con(409, 'AP-CU141-01')), isTrue);
      for (final sinCodigo in [400, 404, 409, 422]) {
        expect(esRechazoDefinitivo(con(sinCodigo)), isFalse);
      }
      for (final duda in [401, 403, 408, 425, 429, 500, 503, null]) {
        expect(
          esRechazoDefinitivo(con(duda, 'AP-CU10-02')),
          isFalse,
          reason: '$duda',
        );
      }
      expect(esRechazoDefinitivo(StateError('x')), isFalse);
    },
  );

  test(
    'soltar la clave de «Crear grupo» al salir no toca la de un pago',
    () async {
      final claves = c.read(idempotenciaProvider.notifier);
      final grupo = claves.claveDe('cu20-crear-grupo');
      final pago = claves.claveDe('cu12-pago', contenido: '100.00');

      claves.cerrarAlSalir('cu20-crear-grupo');
      await pumpEventQueue();

      expect(claves.claveDe('cu12-pago', contenido: '100.00'), pago);
      expect(claves.claveDe('cu20-crear-grupo'), isNot(grupo));
    },
  );

  test(
    'AP-CU00-06, la clave cerrada, suelta la clave: no traba a la persona',
    () {
      expect(codigosDeRechazoDefinitivo, contains('AP-CU00-06'));
    },
  );

  test('AP-CU11-25 es un rechazo seguro: ese pedido no se hizo', () {
    expect(codigosDeRechazoDefinitivo, contains('AP-CU11-25'));
  });

  test('ningún código está a la vez entre los que resuelven y los que no', () {
    expect(
      codigosDeRechazoDefinitivo.intersection(codigosQueNoResuelven),
      isEmpty,
    );
    for (final hayOtra in [
      'AP-CU00-01',
      'AP-CU00-02',
      'AP-CU11-13',
      'AP-CU12-06',
      'AP-CU139-08',
      'AP-CU139-09',
    ]) {
      expect(codigosDeRechazoDefinitivo, isNot(contains(hayOtra)));
    }
  });
}
