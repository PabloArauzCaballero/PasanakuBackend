import 'dart:convert';

import 'package:dio/dio.dart';
import 'package:flutter_test/flutter_test.dart';

import '../comun.dart';

/// El servidor DOBLADO de la cuota (aportes 4.16.0): cobra una vez por clave, devuelve el original al repetir y, cuando le
/// preguntan por una clave, la cierra si no la tiene. Datos SINTÉTICOS.
const cuota = '68a98585-2854-4b71-80fd-5ef490fe60f6';
const _cuenta = '11111111-1111-4111-8111-111111111111';
const _ruta = '/aportes/obligaciones/$cuota/pago-con-saldo';
const _cierre = '$_ruta/claves/cierre';

class DobleDeCuota {
  final pagos = <String>[];
  final preguntas = <String>[];
  final cobradas = <String>{};
  final cerradas = <String>{};

  /// Qué pasa con cada pago, en orden: `null` contesta bien.
  List<String?> fallos = [];
  String estadoPago = 'ACREDITADO';
  bool procesando = false;

  void servidor(RequestOptions o, RequestInterceptorHandler h) {
    void ok(Object d, [int e = 200]) =>
        h.resolve(Response(requestOptions: o, statusCode: e, data: d));
    void no(int estado, String codigo) => h.reject(
      DioException.badResponse(
        statusCode: estado,
        requestOptions: o,
        response: Response(
          requestOptions: o,
          statusCode: estado,
          data: {'codigo': codigo, 'mensaje': 'crudo', 'trazaId': 't'},
        ),
      ),
      true,
    );
    void corte() => h.reject(
      DioException.connectionError(requestOptions: o, reason: 'corte'),
      true,
    );
    Map<String, dynamic> bs(String m) => {'monto': m, 'moneda': 'BOB'};
    final clave = '${o.headers['Idempotency-Key']}';
    switch (o.path) {
      case '/aportes/obligaciones/$cuota':
        ok({
          'obligacionId': cuota,
          'grupoId': '00000000-0000-4000-8000-0000000000f1',
          'periodoId': '00000000-0000-4000-8000-0000000000e1',
          'tipo': 'APORTE_PERIODICO',
          'pendiente': bs('500.00'),
          'estado': 'PENDIENTE',
          'vence': '2027-01-05',
        });
      case '/billetera/cuentas/propia':
        ok({'cuentaId': _cuenta, 'moneda': 'BOB', 'estado': 'ACTIVA'});
      case '/billetera/$_cuenta/saldo':
        ok({
          'cuentaId': _cuenta,
          'disponible': bs('900.00'),
          'retenido': bs('0.00'),
          'alCorteDe': '2026-12-26T12:00:00Z',
        });
      case _ruta:
        // Este acto no lleva código: el cuerpo sigue sin campos.
        expect(
          jsonDecode('${o.data is String ? o.data : jsonEncode(o.data)}'),
          isEmpty,
        );
        pagos.add(clave);
        final fallo = fallos.isEmpty ? null : fallos.removeAt(0);
        if (cerradas.contains(clave)) return no(409, 'AP-CU00-06');
        if (fallo == 'no llega') return corte();
        if (fallo != null && fallo != 'se pierde') return no(422, fallo);
        final esNuevo = cobradas.add(clave);
        if (fallo == 'se pierde') return corte();
        final original =
            ejemplo('aportes', 'pagarCuotaConSaldo', 'ok')['cuerpo']
                as Map<String, dynamic>;
        ok({...original, 'esNuevo': esNuevo}, esNuevo ? 201 : 200);
      case _cierre:
        preguntas.add(clave);
        if (procesando) return no(409, 'AP-CU00-02');
        if (cobradas.contains(clave)) {
          return ok({
            'resultado': 'HECHA',
            'pagoId': _cuenta,
            'estadoPago': estadoPago,
            'monto': bs('500.00'),
          });
        }
        cerradas.add(clave);
        ok({'resultado': 'CERRADA'});
      default:
        h.next(o);
    }
  }
}
