import 'dart:convert';

import 'package:aportaya_movil/dominio/cliente.dart';
import 'package:aportaya_movil/dominio/error_de_red.dart';
import 'package:aportaya_movil/pantallas/alianzas/dominio/compra_en_duda.dart';
import 'package:aportaya_movil/pantallas/alianzas/dominio/cu139_comprar_a_aliado.dart';
import 'package:aportaya_movil/pantallas/alianzas/dominio/errores_de_la_tienda.dart';
import 'package:aportaya_movil/pantallas/alianzas/dominio/resultado_de_compra.dart';
import 'package:aportaya_movil/proveedores/sesion.dart';
import 'package:dio/dio.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';

import '../comun.dart';
import 'doble_de_la_tienda.dart';

/// H6.S1.M6 · la clave de una compra en duda sobrevive a cerrar la app (R2, P2). «Cerrar» es tirar
/// el contenedor y armar otro sobre el mismo almacén. El servidor es un DOBLE del contrato.
void main() {
  final ahora = DateTime.utc(2026, 12, 25, 12);

  String tokenDe(String persona) {
    String parte(Object o) =>
        base64Url.encode(utf8.encode(jsonEncode(o))).replaceAll('=', '');
    return '${parte({'alg': 'none'})}.${parte({'sub': persona})}.x';
  }

  /// Abre la app, compra una vez y la cierra. Devuelve la clave que viajó.
  Future<String?> comprar(
    AlmacenEnMemoria almacen, {
    required int estado,
    String compra = 'RETENIDA',
    String persona = 'persona-1',
    String monto = '85.00',
    Duration despues = Duration.zero,
    String? codigo,
    (int, String)? fallaElDestino,
    Object? fallaElDesafio,
    bool aunqueHayaOtra = false,
    List<Object?>? errores,
  }) async {
    final d = dioSimulado();
    d.adaptador.onGet(
      '/billetera/cuentas/propia',
      (s) => s.reply(200, {
        'cuentaId': idDe(0xc01),
        'moneda': 'BOB',
        'estado': 'ACTIVA',
      }),
      queryParameters: {'moneda': 'BOB'},
    );
    responderSegun(
      d.dio,
      '/billetera/compras/destino',
      metodo: 'POST',
      (_) => fallaElDestino == null
          ? (200, {'destinoDeConfirmacion': idDe(0xd01)})
          : (fallaElDestino.$1, rechazo(fallaElDestino.$2)),
    );
    String? clave;
    responderSegun(d.dio, '/publicidad/compras', metodo: 'POST', (o) {
      clave = o.headers['Idempotency-Key'] as String;
      return estado == 201
          ? (
              201,
              {
                'compraId': idDe(0x901),
                'publicacionId': idDe(1),
                'estado': compra,
                'monto': {'monto': monto, 'moneda': 'BOB'},
              },
            )
          : (estado, rechazo(codigo ?? 'AP-CU139-09'));
    });
    final sesion = Sesion(AlmacenEnMemoria(), () => ahora);
    await sesion.abrir(acceso: tokenDe(persona));
    final c = ProviderContainer(
      retry: (_, _) => null,
      overrides: [
        almacenSeguroProvider.overrideWithValue(almacen),
        dioProvider.overrideWithValue(d.dio),
        sesionProvider.overrideWithValue(sesion),
        relojDeSesionProvider.overrideWithValue(() => ahora.add(despues)),
      ],
    );
    c.listen(comprarAAliadoProvider, (_, _) {}, onError: (_, _) {});
    await c.read(comprarAAliadoProvider.future);
    await c
        .read(comprarAAliadoProvider.notifier)
        .enviar(
          publicacionId: idDe(1),
          socioId: socioA,
          monto: monto,
          aunqueHayaOtra: aunqueHayaOtra,
          confirmar: (_) async => fallaElDesafio == null
              ? 'evidencia-secreta'
              : throw fallaElDesafio,
        );
    errores?.add(c.read(comprarAAliadoProvider).error);
    c.dispose();
    sesion.dispose();
    return clave;
  }

  test(
    'correcto: sin respuesta y con la app cerrada, retoma la MISMA compra',
    () async {
      final almacen = AlmacenEnMemoria();
      final primera = await comprar(almacen, estado: 503);
      expect(await comprar(almacen, estado: 201), primera);
      expect(
        await comprar(almacen, estado: 201),
        isNot(primera),
        reason: 'ya se supo que se hizo: comprar otra vez es otra compra',
      );
    },
  );

  test('límite: mientras se procesa también se conserva', () async {
    final almacen = AlmacenEnMemoria();
    final primera = await comprar(
      almacen,
      estado: 201,
      compra: 'PENDIENTE_RETENCION',
    );
    expect(await comprar(almacen, estado: 201), primera);
  });

  test('límite: a los siete días ya no se retoma', () async {
    final almacen = AlmacenEnMemoria();
    final primera = await comprar(almacen, estado: 503);
    expect(
      await comprar(
        almacen,
        estado: 503,
        despues: const Duration(days: 6, hours: 23),
      ),
      primera,
    );
    // La anterior renovó la fecha: se cuentan siete días desde ahí.
    expect(
      await comprar(almacen, estado: 201, despues: const Duration(days: 14)),
      isNot(primera),
    );
  });

  test(
    'límite: otro precio con una en duda avisa antes; si insiste, es otra',
    () async {
      final almacen = AlmacenEnMemoria();
      final errores = <Object?>[];
      final primera = await comprar(almacen, estado: 503);
      expect(
        await comprar(almacen, estado: 201, monto: '90.00', errores: errores),
        isNull,
        reason: 'no sale ninguna compra',
      );
      expect(errores.single, isA<CompraSinConfirmar>());
      final otra = await comprar(
        almacen,
        estado: 201,
        monto: '90.00',
        aunqueHayaOtra: true,
      );
      expect(otra, allOf(isNotNull, isNot(primera)));
    },
  );

  // El servidor real compara el pedido entero: la misma clave con la evidencia nueva es otro pedido.
  test(
    'límite: ya se había hecho y la confirmación es otra, avisa y no queda trabada',
    () async {
      final almacen = AlmacenEnMemoria();
      final errores = <Object?>[];
      final primera = await comprar(almacen, estado: 503);
      final segunda = await comprar(
        almacen,
        estado: 409,
        codigo: 'AP-CU00-01',
        errores: errores,
      );
      expect(segunda, primera);
      expect(errores.single, isA<CompraSinConfirmar>());
      final otra = await comprar(almacen, estado: 201, aunqueHayaOtra: true);
      expect(otra, allOf(isNotNull, isNot(primera)));
    },
  );

  test('inválido: la duda de otra persona no se usa', () async {
    final almacen = AlmacenEnMemoria();
    final primera = await comprar(almacen, estado: 503);
    expect(
      await comprar(almacen, estado: 201, persona: 'persona-2'),
      isNot(primera),
    );
  });

  // Con esto el servidor dice que la compra NO se hizo: conservar la clave repetiría el mismo
  // rechazo para siempre (R2, P1-b).
  for (final codigo in [
    for (final n in ['01', '02', '03', '04', '05', '10', '11']) 'AP-CU139-$n',
    'AP-CU13-12',
    'AP-CU13-13',
  ]) {
    test('422 $codigo: el próximo intento lleva otra clave', () async {
      final almacen = AlmacenEnMemoria();
      final primera = await comprar(almacen, estado: 422, codigo: codigo);
      expect(await comprar(almacen, estado: 201), isNot(primera));
    });
  }

  // Esto no dice si la compra se hizo: soltar la clave compraría dos veces (R2, P1-a).
  for (final (estado, codigo) in [
    (401, 'AP-SES-01'),
    (403, 'AP-SEG-01'),
    (409, 'AP-CU00-01'),
    (409, 'AP-CU00-02'),
    (422, 'AP-CU139-08'),
    (422, 'AP-CU139-99'),
    (429, 'AP-LIM-01'),
  ]) {
    test('$estado $codigo en la compra: la conserva', () async {
      final almacen = AlmacenEnMemoria();
      final primera = await comprar(almacen, estado: estado, codigo: codigo);
      expect(primera, isNotNull);
      expect(await comprar(almacen, estado: 201), primera);
    });
  }

  group(
    'con una compra en duda, lo que falla antes de comprar no la borra',
    () {
      Future<void> probar({(int, String)? destino, Object? desafio}) async {
        final almacen = AlmacenEnMemoria();
        final primera = await comprar(almacen, estado: 503);
        expect(
          await comprar(
            almacen,
            estado: 201,
            fallaElDestino: destino,
            fallaElDesafio: desafio,
          ),
          isNull,
          reason: 'no llega a comprar',
        );
        expect(await comprar(almacen, estado: 201), primera);
      }

      for (final f in [
        (401, 'AP-SES-01'),
        (403, 'AP-SEG-01'),
        (422, 'AP-CU139-02'),
      ]) {
        test('el destino responde ${f.$1} ${f.$2}', () => probar(destino: f));
      }
      test(
        'el desafío responde 422 AP-CU04-04',
        () => probar(
          desafio: DioException.badResponse(
            statusCode: 422,
            requestOptions: RequestOptions(),
            response: Response(
              requestOptions: RequestOptions(),
              statusCode: 422,
              data: rechazo('AP-CU04-04'),
            ),
          ),
        ),
      );
    },
  );

  test('límite: si se corta la respuesta, no dice que nada pasó', () {
    final fallo = falloAlComprar(
      DioException(requestOptions: RequestOptions(), error: ErrorDeRed()),
    );
    expect(fallo, isA<ErrorDeLaTienda>());
    fallo as ErrorDeLaTienda;
    expect(fallo.mensaje, contains('no sabemos si la compra se hizo'));
    expect(fallo.sinConexion, isTrue);
  });

  test('inválido: algo ilegible guardado no impide comprar', () async {
    final almacen = AlmacenEnMemoria();
    await almacen.guardar('compra.en-duda.${idDe(1)}', '{roto');
    expect(await comprar(almacen, estado: 201), isNotEmpty);
  });

  test('la evidencia de la confirmación nunca se guarda', () async {
    final almacen = AlmacenEnMemoria();
    await comprar(almacen, estado: 503);
    final guardado = await almacen.leer('compra.en-duda.${idDe(1)}');
    expect(guardado, isNotNull);
    expect(guardado, isNot(contains('evidencia-secreta')));
  });
}
