import 'package:aportaya_cliente_nucleofinanciero/aportaya_cliente_nucleofinanciero.dart'
    hide Importe;
import 'package:aportaya_movil/dominio/cliente.dart';
import 'package:aportaya_movil/dominio/cu10_recargar_saldo.dart';
import 'package:aportaya_movil/dominio/cu11_retirar_saldo.dart';
import 'package:aportaya_movil/dominio/cu12_transferir_saldo.dart';
import 'package:aportaya_movil/pantallas/alianzas/dominio/cu139_comprar_a_aliado.dart';
import 'package:aportaya_movil/pantallas/alianzas/dominio/mandar_compra.dart';
import 'package:aportaya_movil/pantallas/pasanaku/cobro/dominio/mi_cobro.dart'
    show Importe;
import 'package:aportaya_movil/pantallas/pasanaku/dominio/cu21_pagar_cuota_con_saldo.dart';
import 'package:aportaya_movil/proveedores/idempotencia.dart';
import 'package:dio/dio.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';

/// P1 de dinero (2026-12-25): soltar la clave cuando NO se sabe si la operación se hizo deja que
/// un segundo toque la repita. Las cinco operaciones que mueven plata, contra un DOBLE declarado
/// que siempre responde lo mismo: la clave se suelta solo con un rechazo que el contrato define.
const _cuenta = 'c0000000-0000-4000-8000-0000000000c1';
const _otro = '22222222-2222-4222-8222-222222222222';

DioException _rechazo(int estado, String codigo) {
  final pedido = RequestOptions(path: '/x');
  return DioException.badResponse(
    statusCode: estado,
    requestOptions: pedido,
    response: Response(
      requestOptions: pedido,
      statusCode: estado,
      data: {'codigo': codigo, 'mensaje': 'x', 'trazaId': 't'},
    ),
  );
}

typedef _Operacion = ({
  String nombre,
  String rechazo,
  Future<void> Function(ProviderContainer) hacer,
});

final _operaciones = <_Operacion>[
  (
    nombre: 'recarga',
    rechazo: 'AP-CU10-01',
    hacer: (c) => c
        .read(recargarSaldoProvider.notifier)
        .enviar(cuentaId: _cuenta, monto: '100.00'),
  ),
  (
    nombre: 'retiro',
    rechazo: 'AP-CU11-01',
    hacer: (c) => c
        .read(retirarSaldoProvider.notifier)
        .enviar(
          cuentaId: _cuenta,
          monto: '100.00',
          instrumentoDestinoId: _otro,
          evidenciaMfa: 'evidencia-sintetica',
        ),
  ),
  (
    nombre: 'transferencia',
    rechazo: 'AP-CU12-01',
    hacer: (c) => c
        .read(transferirSaldoProvider.notifier)
        .enviar(
          Transferencia(
            cuentaOrigenId: _cuenta,
            monto: '100.00',
            tipo: EntradaTransferenciaDestinoTipoEnum.ALIAS,
            valor: 'maria.lopez',
            concepto: 'Almuerzo',
          ),
          evidenciaMfa: 'evidencia-sintetica',
        ),
  ),
  (
    nombre: 'cuota',
    rechazo: 'AP-CU21-01',
    hacer: (c) => c
        .read(pagarCuotaConSaldoProvider(_otro).notifier)
        .pagar(
          pendiente: const Importe(monto: '100.00', moneda: 'BOB'),
          cuentaId: () async => _cuenta,
          confirmar: (_) async => 'evidencia-sintetica',
        ),
  ),
  (
    nombre: 'compra',
    rechazo: 'AP-CU139-03',
    hacer: (c) => c
        .read(comprarAAliadoProvider.notifier)
        .enviar(
          publicacionId: _otro,
          socioId: _otro,
          monto: '100.00',
          confirmar: (_) async => 'evidencia-sintetica',
        ),
  ),
];

void main() {
  Future<List<String>> dosIntentos(
    _Operacion o, {
    required int estado,
    String? codigo,
  }) async {
    final claves = <String>[];
    final dio = Dio(BaseOptions(baseUrl: 'http://api.invalid'))
      ..interceptors.add(
        InterceptorsWrapper(
          onRequest: (p, h) {
            if (p.method == 'GET') {
              return h.resolve(
                Response(
                  requestOptions: p,
                  statusCode: 200,
                  data: {
                    'cuentaId': _cuenta,
                    'moneda': 'BOB',
                    'estado': 'ACTIVA',
                  },
                ),
              );
            }
            if (p.path == '/billetera/compras/destino') {
              return h.resolve(
                Response(
                  requestOptions: p,
                  statusCode: 200,
                  data: {'destinoDeConfirmacion': _otro},
                ),
              );
            }
            claves.add(p.headers['Idempotency-Key'] as String);
            h.reject(
              DioException.badResponse(
                statusCode: estado,
                requestOptions: p,
                response: Response(
                  requestOptions: p,
                  statusCode: estado,
                  data: codigo == null
                      ? null
                      : {'codigo': codigo, 'mensaje': 'x', 'trazaId': 't'},
                ),
              ),
            );
          },
        ),
      );
    final c = ProviderContainer(
      retry: (_, _) => null,
      overrides: [
        dioProvider.overrideWithValue(dio),
        esperaDeLaCompraProvider.overrideWithValue(Duration.zero),
      ],
    );
    addTearDown(c.dispose);
    c
      ..listen(recargarSaldoProvider, (_, _) {})
      ..listen(retirarSaldoProvider, (_, _) {})
      ..listen(transferirSaldoProvider, (_, _) {})
      ..listen(pagarCuotaConSaldoProvider(_otro), (_, _) {})
      ..listen(comprarAAliadoProvider, (_, _) {});
    await pumpEventQueue();
    await o.hacer(c);
    await o.hacer(c);
    // La compra que «se está procesando» se vuelve a mandar sola, siempre con la misma clave.
    final porVez = o.nombre == 'compra' && codigo == 'AP-CU00-02'
        ? intentosDeLaCompra
        : 1;
    expect(claves, hasLength(2 * porVez), reason: o.nombre);
    if (porVez > 1) expect(claves.toSet(), hasLength(1));
    return [claves.first, claves.last];
  }

  // Rechazos de los contratos 3.0.0 (núcleo), 4.x (publicidad) y soporte, todos sin efecto.
  for (final (estado, codigo) in [
    (422, 'AP-CU13-12'),
    (422, 'AP-CU13-13'),
    (422, 'AP-CU139-06'),
    (422, 'AP-CU139-11'),
    (409, 'AP-CU160-01'),
  ]) {
    test('$codigo ($estado) es definitivo', () {
      expect(esRechazoDefinitivo(_rechazo(estado, codigo)), isTrue);
    });
  }

  test('un rechazo del desafío suelta la clave del desafío y ninguna otra', () {
    final c = ProviderContainer();
    addTearDown(c.dispose);
    final claves = c.read(idempotenciaProvider.notifier);
    final desafio = claves.claveDe('desafio');
    final pago = claves.claveDe('pago');
    final e = _rechazo(422, 'AP-CU04-04');
    claves
      ..trasElDesafio('desafio', e)
      ..trasElFallo('pago', e);
    expect(claves.claveDe('desafio'), isNot(desafio));
    expect(claves.claveDe('pago'), pago);
    final otro = claves.claveDe('desafio');
    claves.trasElDesafio('desafio', _rechazo(503, 'AP-GW-503'));
    expect(claves.claveDe('desafio'), otro);
  });

  for (final o in _operaciones) {
    group(o.nombre, () {
      test('correcto: un rechazo del contrato suelta la clave', () async {
        final claves = await dosIntentos(o, estado: 422, codigo: o.rechazo);
        expect(claves[0], isNot(claves[1]));
      });

      for (final (estado, codigo, que) in [
        (409, 'AP-CU00-02', 'la misma operación sigue en proceso'),
        (409, 'AP-CU00-01', 'la clave ya identifica otra operación'),
        (409, null, 'conflicto sin código'),
        (422, 'AP-XX99-99', 'un código que la app no conoce'),
        (422, 'AP-CU04-04', 'habla del código escrito, no de la operación'),
        (400, null, 'un 400 sin código'),
        (401, 'AP-SES-01', 'sesión vencida'),
        (403, 'AP-SEG-01', 'sin permiso'),
        (429, 'AP-LIM-01', 'demasiados pedidos'),
        (503, null, 'servidor caído'),
      ]) {
        test('duda: $estado ${codigo ?? ''} ($que) la conserva', () async {
          final claves = await dosIntentos(o, estado: estado, codigo: codigo);
          expect(claves[0], claves[1]);
        });
      }
    });
  }
}
