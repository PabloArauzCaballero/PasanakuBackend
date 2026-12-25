import 'dart:convert';

import 'package:aportaya_movil/dominio/cliente.dart';
import 'package:aportaya_movil/pantallas/alianzas/dominio/cu139_comprar_a_aliado.dart';
import 'package:aportaya_movil/proveedores/sesion.dart';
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
  Future<String> comprar(
    AlmacenEnMemoria almacen, {
    required int estado,
    String compra = 'RETENIDA',
    String persona = 'persona-1',
    String monto = '85.00',
    Duration despues = Duration.zero,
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
      (_) => (200, {'destinoDeConfirmacion': idDe(0xd01)}),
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
          : (estado, rechazo(estado == 422 ? 'AP-CU139-04' : 'AP-CU139-09'));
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
          confirmar: (_) async => 'evidencia-secreta',
        );
    c.dispose();
    sesion.dispose();
    return clave!;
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
    'inválido: otro precio, otra persona o un rechazo llevan otra clave',
    () async {
      var almacen = AlmacenEnMemoria();
      var primera = await comprar(almacen, estado: 503);
      expect(
        await comprar(almacen, estado: 201, monto: '90.00'),
        isNot(primera),
      );
      almacen = AlmacenEnMemoria();
      primera = await comprar(almacen, estado: 503);
      expect(
        await comprar(almacen, estado: 201, persona: 'persona-2'),
        isNot(primera),
      );
      almacen = AlmacenEnMemoria();
      primera = await comprar(almacen, estado: 422);
      expect(await comprar(almacen, estado: 201), isNot(primera));
    },
  );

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
