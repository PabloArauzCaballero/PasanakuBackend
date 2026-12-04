// REV-A R-A-03 · salir de «Recargar» con el pedido en vuelo. Base: la reproducción de la
// revisora (evidencia-rev/rev_a_salir_en_vuelo_test.dart.txt), sin el `print`.
import 'dart:async';
import 'dart:convert';
import 'dart:typed_data';

import 'package:dio/dio.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';

import 'package:aportaya_movil/dominio/cliente.dart';
import 'package:aportaya_movil/dominio/cu10_recargar_saldo.dart';
import 'package:aportaya_movil/proveedores/idempotencia.dart';

class _Servidor implements HttpClientAdapter {
  final claves = <String>[];
  Completer<void>? compuerta;
  @override
  Future<ResponseBody> fetch(
    RequestOptions o,
    Stream<Uint8List>? s,
    Future<void>? c,
  ) async {
    claves.add('${o.headers['Idempotency-Key']}');
    final g = compuerta;
    if (g != null) await g.future;
    return ResponseBody.fromString(
      jsonEncode({
        'ordenRecargaId': '00000000-0000-4000-8000-00000000000${claves.length}',
        'estado': 'PENDIENTE',
        'expiraEn': '2026-11-21T20:00:00Z',
        'acreditara': {'monto': '100.00', 'moneda': 'BOB'},
      }),
      201,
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
  test(
    'salir con la orden en vuelo cierra la clave igual: volver con el mismo importe es otra operación',
    () async {
      final servidor = _Servidor()..compuerta = Completer<void>();
      final dio = Dio(BaseOptions(baseUrl: 'http://api.invalid'))
        ..httpClientAdapter = servidor;
      final c = ProviderContainer(
        overrides: [dioProvider.overrideWithValue(dio)],
      );
      addTearDown(c.dispose);
      final sub = c.listen(recargarSaldoProvider, (_, _) {});
      await c.read(recargarSaldoProvider.future);
      Object? errorEnVuelo;
      final envio = c
          .read(recargarSaldoProvider.notifier)
          .enviar(cuentaId: _cuenta, monto: '100.00', medio: 'QR')
          .catchError((Object e) {
            errorEnVuelo = e;
          });
      // La persona sale de la pantalla con el pedido en vuelo.
      sub.close();
      await Future<void>.delayed(Duration.zero);
      await Future<void>.delayed(Duration.zero);
      servidor.compuerta!.complete();
      servidor.compuerta = null;
      await envio;
      final quedoClave = c
          .read(idempotenciaProvider)
          .containsKey(RecargarSaldo.formularioId(_cuenta));
      // Vuelve a «Recargar» y pide el mismo importe.
      c.listen(recargarSaldoProvider, (_, _) {});
      await c.read(recargarSaldoProvider.future);
      await c
          .read(recargarSaldoProvider.notifier)
          .enviar(cuentaId: _cuenta, monto: '100.00', medio: 'QR');
      expect(
        errorEnVuelo,
        isNull,
        reason: 'sin excepción por un Ref desmontado',
      );
      expect(
        quedoClave,
        isFalse,
        reason: 'la clave se cerró aunque no hubiera pantalla',
      );
      expect(
        servidor.claves.toSet(),
        hasLength(2),
        reason: 'la recarga nueva tiene que ser otra operación',
      );
    },
  );
}
