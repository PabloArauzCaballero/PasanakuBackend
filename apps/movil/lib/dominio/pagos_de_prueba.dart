import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:dio/dio.dart' show Options;

import '../proveedores/idempotencia.dart';
import '../proveedores/pagos_de_prueba.dart';
import 'cliente.dart';
import 'cu11_mis_retiros.dart';
import 'cu11_seguimiento_de_retiro.dart';
import 'errores.dart';

/// Lo que se puede simular en un ambiente de prueba además de la carga (`/pagos-de-prueba`,
/// nucleo-financiero 2.2.0). **Solo en builds con `PAGOS_DE_PRUEBA`**; y aun así decide el
/// servidor: donde no hay doble responde 404 y acá eso es `false` o `null`, no una falla.
class PagosDePrueba {
  PagosDePrueba(this._ref);
  final Ref _ref;

  /// El proveedor de PRUEBA paga (o rechaza) un retiro propio. Lo que sigue —asiento, devolución
  /// del saldo— es el camino de siempre del servidor.
  Future<bool> desembolsar(RetiroSeguido retiro, {required bool pagar}) async {
    if (!pagosDePruebaCompilados) return false;
    final resultado = pagar ? 'PAGADO' : 'RECHAZADO';
    final idempotencia = _ref.read(idempotenciaProvider.notifier);
    final formulario = 'desembolso-de-prueba-${retiro.ordenId}';
    try {
      final r = await _ref
          .read(dioProvider)
          .post<Map<String, dynamic>>(
            '/pagos-de-prueba/retiros/${retiro.ordenId}/desembolso',
            data: {'resultado': resultado},
            options: Options(
              headers: {
                'Idempotency-Key': idempotencia.claveDe(
                  formulario,
                  contenido: resultado,
                ),
              },
            ),
          );
      idempotencia.cerrar(formulario);
      _ref
          .read(seguimientoDeRetiroProvider(retiro).notifier)
          .recibir(RetiroPropio.desdeJson(r.data!));
      return true;
    } catch (e) {
      idempotencia.trasElFallo(formulario, e);
      return _sinDoble(e, si: false);
    }
  }

  /// El texto del QR de un negocio de prueba, por [monto] bolivianos: se paga como cualquier
  /// otro, sin atajos.
  Future<String?> qrDeNegocio(String monto) async {
    if (!pagosDePruebaCompilados) return null;
    try {
      final r = await _ref
          .read(dioProvider)
          .post<Map<String, dynamic>>(
            '/pagos-de-prueba/qr-de-negocio',
            data: {
              'monto': {'monto': monto, 'moneda': 'BOB'},
              'concepto': 'Compra de prueba',
            },
          );
      return r.data!['contenido'] as String;
    } catch (e) {
      return _sinDoble(e, si: null);
    }
  }

  T _sinDoble<T>(Object e, {required T si}) {
    final error = errorDeDominio(e);
    if (error is ErrorDeApi && error.estado == 404) return si;
    throw error;
  }
}

final pagosDePruebaDelServidorProvider = Provider<PagosDePrueba>(
  PagosDePrueba.new,
);
