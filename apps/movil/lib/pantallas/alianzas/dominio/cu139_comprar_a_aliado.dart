import 'package:aportaya_cliente_publicidad/aportaya_cliente_publicidad.dart';
import 'package:dio/dio.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../dominio/cliente.dart';
import '../../../dominio/cu13_cuenta_propia.dart';
import '../../../dominio/cu13_consultar_saldo.dart';
import '../../../proveedores/idempotencia.dart';
import '../../../proveedores/sesion.dart';
import 'errores_de_la_tienda.dart';
import 'mis_compras.dart';

/// Los días que el saldo queda apartado (decisión de Pablo 2026-12-04, CORR-C H5). Es el
/// texto que se le muestra a la persona; el plazo que vale lo fija el servidor en `venceEn`.
const diasDeRetencionDeLaCompra = 7;

/// CU-139 · comprar una oferta de la tienda con el saldo (`POST /publicidad/compras`).
///
/// Una clave de idempotencia por **intento**, nombrada con la oferta y el precio que vio la
/// persona: si la red falla, el reintento reusa la clave y el servidor devuelve la misma
/// compra (no aparta el saldo dos veces). Un rechazo de regla (4xx) cierra el intento; un
/// timeout o un 5xx la conserva. Mientras la compra está en curso no se manda otra (doble
/// envío bloqueado aquí y en el botón).
class ComprarAAliado extends AsyncNotifier<SalidaCompra?> {
  static String formularioDe(String publicacionId) =>
      'cu139-comprar-$publicacionId';

  @override
  Future<SalidaCompra?> build() async {
    ref.watch(generacionDeSesionProvider);
    return null;
  }

  Future<void> enviar({
    required String publicacionId,
    required String monto,
    String? sucursalId,
  }) async {
    if (state.isLoading) return;
    state = const AsyncLoading<SalidaCompra?>();
    final claves = ref.read(idempotenciaProvider.notifier);
    final formulario = formularioDe(publicacionId);
    try {
      final cuenta = await ref.read(cuentaPropiaProvider.future);
      if (cuenta == null) {
        state = AsyncError(const SinBilleteraActiva(), StackTrace.current);
        return;
      }
      final entrada = EntradaCompra(
        publicacionId: publicacionId,
        cuentaBilleteraId: cuenta.cuentaId,
        montoEsperado: PrecioDelCatalogo(
          monto: monto,
          moneda: PrecioDelCatalogoMonedaEnum.BOB,
        ),
      );
      final r = await ref
          .read(dioProvider)
          .post<Map<String, dynamic>>(
            '/publicidad/compras',
            data: {...entrada.toJson(), 'sucursalId': ?sucursalId},
            options: Options(
              headers: {
                'Idempotency-Key': claves.claveDe(
                  formulario,
                  contenido: '$monto|${sucursalId ?? ''}',
                ),
              },
            ),
          );
      final compra = SalidaCompra.fromJson(r.data!);
      // Mientras se procesa, la clave se conserva: comprar de nuevo retoma esta misma compra.
      if (compra.estado != SalidaCompraEstadoEnum.PENDIENTE_RETENCION) {
        claves.cerrar(formulario);
      }
      // Repetir una clave devuelve la compra anterior con 201, sea cual sea su estado: un 201 no
      // quiere decir que se compró.
      final noSeCompro = mensajeSiNoSeCompro(compra.estado);
      state = noSeCompro == null
          ? AsyncData(compra)
          : AsyncError(
              ErrorDeLaTienda(mensaje: noSeCompro),
              StackTrace.current,
            );
      // La plata pasó de disponible a apartada, y hay una compra más.
      ref
        ..invalidate(saldoProvider)
        ..invalidate(misComprasProvider);
    } catch (e) {
      claves.trasElFallo(formulario, e);
      state = AsyncError(errorDeLaTienda(e), StackTrace.current);
    }
  }
}

/// Por qué un 201 no es una compra hecha, o `null` si la compra existe y sigue su camino.
String? mensajeSiNoSeCompro(SalidaCompraEstadoEnum estado) => switch (estado) {
  SalidaCompraEstadoEnum.RECHAZADA =>
    'No se pudo hacer la compra y no se movió plata. Revisá tu saldo disponible y probá de nuevo.',
  SalidaCompraEstadoEnum.LIBERADA =>
    'Esa compra ya se cerró y la plata volvió a tu saldo. Si todavía lo querés, comprá de nuevo.',
  SalidaCompraEstadoEnum.PENDIENTE_RETENCION ||
  SalidaCompraEstadoEnum.RETENIDA ||
  SalidaCompraEstadoEnum.ENTREGA_CONFIRMADA ||
  SalidaCompraEstadoEnum.PAGADA ||
  SalidaCompraEstadoEnum.PAGO_FALLIDO => null,
};

/// La billetera todavía no está activa: no es una falla del servidor, es un estado.
class SinBilleteraActiva implements Exception {
  const SinBilleteraActiva();
}

final comprarAAliadoProvider =
    AsyncNotifierProvider.autoDispose<ComprarAAliado, SalidaCompra?>(
      ComprarAAliado.new,
    );
