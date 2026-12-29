import 'dart:convert';

import 'package:aportaya_movil/dominio/cliente.dart';
import 'package:aportaya_movil/dominio/error_de_red.dart';
import 'package:aportaya_movil/pantallas/alianzas/dominio/compra_en_duda.dart';
import 'package:aportaya_movil/pantallas/alianzas/dominio/cu139_comprar_a_aliado.dart';
import 'package:aportaya_movil/pantallas/alianzas/dominio/mandar_compra.dart';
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
    Duration pasoDelReloj = Duration.zero,
  }) async {
    var intentos = 0;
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
      intentos++;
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
        esperaDeLaCompraProvider.overrideWithValue(Duration.zero),
        relojDeSesionProvider.overrideWithValue(
          () => ahora.add(despues + pasoDelReloj * intentos),
        ),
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

  for (final (estado, codigo) in const [
    (503, 'AP-CU00-03'), // otro servicio no respondió
    (503, 'AP-CU00-04'), // se venció el plazo y no se sabe cómo terminó
    (422, 'AP-CU999-99'), // uno que esta versión de la app no conoce
    (500, 'AP-INT-500'),
  ]) {
    test('inválido: $estado $codigo no es «no se hizo»: queda en duda y retoma '
        'la MISMA compra', () async {
      final almacen = AlmacenEnMemoria();
      final errores = <Object?>[];
      final primera = await comprar(
        almacen,
        estado: estado,
        codigo: codigo,
        errores: errores,
      );
      expect(primera, isNotNull);
      expect(errores.single, isNotNull);
      expect(await comprar(almacen, estado: 201), primera);
    });
  }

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
    expect(
      await comprar(almacen, estado: 201, despues: const Duration(days: 7)),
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

  test('límite: reintentar no renueva la fecha de la duda', () async {
    final almacen = AlmacenEnMemoria();
    final primera = await comprar(almacen, estado: 503);
    for (final dias in [2, 4, 6]) {
      final otra = await comprar(
        almacen,
        estado: 409,
        codigo: 'AP-CU00-01',
        despues: Duration(days: dias),
      );
      expect(otra, primera, reason: 'día $dias');
    }
    expect(
      await comprar(almacen, estado: 201, despues: const Duration(days: 8)),
      isNot(primera),
    );
  });

  ComprasEnDuda dudasA(AlmacenEnMemoria almacen, Duration despues) =>
      ComprasEnDuda(almacen, () async => 'persona-1', () => ahora.add(despues));

  test(
    'límite: lo que puede estar viajando se cuenta desde el último intento, no desde el primero',
    () async {
      final almacen = AlmacenEnMemoria();
      const dosMinutos = Duration(minutes: 2);
      await comprar(almacen, estado: 503);
      expect(await dudasA(almacen, dosMinutos).recienMandada(idDe(1)), isFalse);

      await comprar(almacen, estado: 503, despues: dosMinutos);
      expect(
        await dudasA(
          almacen,
          const Duration(seconds: 179),
        ).recienMandada(idDe(1)),
        isTrue,
        reason: 'el segundo pedido salió hace 59 segundos',
      );
      expect(
        await dudasA(
          almacen,
          const Duration(seconds: 180),
        ).recienMandada(idDe(1)),
        isFalse,
      );
    },
  );

  test(
    'límite: insistir sola mientras se procesa también cuenta como un intento nuevo',
    () async {
      final almacen = AlmacenEnMemoria();
      await comprar(
        almacen,
        estado: 409,
        codigo: 'AP-CU00-02',
        pasoDelReloj: const Duration(seconds: 5),
      );
      // El primero salió hace 80 segundos; el último, hace unos pocos.
      expect(
        await dudasA(
          almacen,
          const Duration(seconds: 80),
        ).recienMandada(idDe(1)),
        isTrue,
      );
    },
  );

  test(
    'inválido: sin la hora del último intento se supone en camino',
    () async {
      final almacen = AlmacenEnMemoria();
      await almacen.guardar(
        'compra.en-duda.${idDe(1)}',
        jsonEncode({
          'clave': 'c',
          'contenido': 'x',
          'persona': 'persona-1',
          'desde': ahora.toIso8601String(),
        }),
      );
      expect(
        await dudasA(almacen, const Duration(days: 1)).recienMandada(idDe(1)),
        isTrue,
      );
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
    expect(fallo, isA<CompraSinRespuesta>());
    expect(
      falloAlComprar(const FormatException('respuesta a medias')),
      isA<CompraSinRespuesta>(),
      reason: 'contestó que sí y no se pudo leer',
    );
  });

  test('límite: una respuesta ilegible no suelta la clave', () async {
    final almacen = AlmacenEnMemoria();
    final errores = <Object?>[];
    final primera = await comprar(
      almacen,
      estado: 201,
      compra: 'ALGO_QUE_NO_EXISTE',
      errores: errores,
    );
    expect(errores.single, isA<CompraSinRespuesta>());
    expect(await comprar(almacen, estado: 201), primera);
  });

  group('sin conexión antes de mandar la compra', () {
    final corte = DioException(
      requestOptions: RequestOptions(),
      error: ErrorDeRed(),
    );
    test('correcto: dice que no se hizo ni se movió plata', () async {
      final errores = <Object?>[];
      final clave = await comprar(
        AlmacenEnMemoria(),
        estado: 201,
        fallaElDesafio: corte,
        errores: errores,
      );
      expect(clave, isNull, reason: 'no salió ninguna compra');
      expect(errores.single, isA<CompraNoMandada>());
    });

    test('límite: con una anterior en duda no afirma que no se hizo', () async {
      final almacen = AlmacenEnMemoria();
      final primera = await comprar(almacen, estado: 503);
      final errores = <Object?>[];
      await comprar(
        almacen,
        estado: 201,
        fallaElDesafio: corte,
        errores: errores,
      );
      expect(errores.single, isA<CompraSinRespuesta>());
      expect(await comprar(almacen, estado: 201), primera);
    });

    test(
      'inválido: otro rechazo no se cuenta como falta de conexión',
      () async {
        final errores = <Object?>[];
        await comprar(
          AlmacenEnMemoria(),
          estado: 201,
          fallaElDestino: (422, 'AP-CU139-02'),
          errores: errores,
        );
        expect(errores.single, isNot(isA<CompraNoMandada>()));
        expect(errores.single, isNot(isA<CompraSinRespuesta>()));
      },
    );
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
