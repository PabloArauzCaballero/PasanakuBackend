import 'package:aportaya_cliente_publicidad/aportaya_cliente_publicidad.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../dominio/cliente.dart';
import '../../../dominio/cu13_cuenta_propia.dart';
import '../../../proveedores/idempotencia.dart';
import '../../../proveedores/sesion.dart';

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
      final r = await DefaultApi(ref.read(dioProvider)).comprarAAliado(
        idempotencyKey: claves.claveDe(formulario, contenido: monto),
        entradaCompra: EntradaCompra(
          publicacionId: publicacionId,
          cuentaBilleteraId: cuenta.cuentaId,
          montoEsperado: PrecioDelCatalogo(
            monto: monto,
            moneda: PrecioDelCatalogoMonedaEnum.BOB,
          ),
        ),
      );
      claves.cerrar(formulario);
      state = AsyncData(r.data);
    } catch (e) {
      claves.trasElFallo(formulario, e);
      state = AsyncError(errorDeDominio(e), StackTrace.current);
    }
  }
}

/// La billetera todavía no está activa: no es una falla del servidor, es un estado.
class SinBilleteraActiva implements Exception {
  const SinBilleteraActiva();
}

final comprarAAliadoProvider =
    AsyncNotifierProvider.autoDispose<ComprarAAliado, SalidaCompra?>(
      ComprarAAliado.new,
    );
