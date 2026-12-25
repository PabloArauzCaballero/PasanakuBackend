import 'package:aportaya_cliente_publicidad/aportaya_cliente_publicidad.dart';
import 'package:dio/dio.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../dominio/operacion_a_confirmar.dart';
import '../../../dominio/cliente.dart';
import '../../../dominio/cu13_cuenta_propia.dart';
import '../../../dominio/cu13_consultar_saldo.dart';
import '../../../proveedores/idempotencia.dart';
import '../../../proveedores/sesion.dart';
import 'compra_en_duda.dart';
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

  /// La última evidencia, con la clave a la que está atada. Tras un corte de red se reintenta
  /// con las dos: si la compra ya se había hecho, el servidor la devuelve sin pedir otra
  /// confirmación. Solo en memoria.
  ({String clave, String evidencia})? _confirmada;

  @override
  Future<SalidaCompra?> build() async {
    ref.watch(generacionDeSesionProvider);
    return null;
  }

  Future<void> enviar({
    required String publicacionId,
    required String monto,
    required String socioId,
    required Future<String?> Function(OperacionAConfirmar operacion) confirmar,
    String? sucursalId,
    bool aunqueHayaOtra = false,
  }) async {
    if (state.isLoading) return;
    state = const AsyncLoading<SalidaCompra?>();
    final claves = ref.read(idempotenciaProvider.notifier);
    final enDuda = ref.read(comprasEnDudaProvider);
    final formulario = formularioDe(publicacionId);
    final contenido = '$monto|${sucursalId ?? ''}';
    // Hasta que la compra sale, ningún fallo dice nada de una que ya estaba en duda.
    var salio = false;
    try {
      final cuenta = await ref.read(cuentaPropiaProvider.future);
      if (cuenta == null) {
        state = AsyncError(const SinBilleteraActiva(), StackTrace.current);
        return;
      }
      if (await enDuda.leer(publicacionId) case final otra?) {
        // Con otra sucursal u otro precio sería una segunda compra: que lo sepa antes.
        if (otra.contenido != contenido && !aunqueHayaOtra) {
          state = AsyncError(const CompraSinConfirmar(), StackTrace.current);
          return;
        }
        // No se supo si se hizo: se retoma esa misma, aunque la app se haya cerrado.
        claves.restaurar(formulario, otra.clave, contenido: otra.contenido);
      }
      final clave = claves.claveDe(formulario, contenido: contenido);
      final previa = _confirmada;
      final evidencia = previa != null && previa.clave == clave
          ? previa.evidencia
          : await _confirmar(
              cuentaId: cuenta.cuentaId,
              publicacionId: publicacionId,
              socioId: socioId,
              monto: monto,
              clave: clave,
              confirmar: confirmar,
            );
      if (evidencia == null) {
        // Se arrepintió: no se compró nada y la hoja sigue con lo elegido.
        state = const AsyncData(null);
        return;
      }
      _confirmada = (clave: clave, evidencia: evidencia);
      await enDuda.guardar(publicacionId, (clave: clave, contenido: contenido));
      final entrada = EntradaCompra(
        publicacionId: publicacionId,
        cuentaBilleteraId: cuenta.cuentaId,
        montoEsperado: PrecioDelCatalogo(
          monto: monto,
          moneda: PrecioDelCatalogoMonedaEnum.BOB,
        ),
      );
      salio = true;
      final r = await ref
          .read(dioProvider)
          .post<Map<String, dynamic>>(
            '/publicidad/compras',
            data: {
              ...entrada.toJson(),
              'sucursalId': ?sucursalId,
              'evidenciaMfa': evidencia,
            },
            options: Options(headers: {'Idempotency-Key': clave}),
          );
      final compra = SalidaCompra.fromJson(r.data!);
      // Mientras se procesa, la clave se conserva: comprar de nuevo retoma esta misma compra.
      if (compra.estado != SalidaCompraEstadoEnum.PENDIENTE_RETENCION) {
        claves.cerrar(formulario);
        await enDuda.borrar(publicacionId);
        _confirmada = null;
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
      // Solo la respuesta a la compra, y solo si dice que no se hizo, cierra el intento: el
      // próximo lleva otra clave y otra confirmación. Cualquier otro fallo la deja en duda.
      if (salio && noSeHizoLaCompra(e)) {
        claves.cerrar(formulario);
        _confirmada = null;
        await enDuda.borrar(publicacionId);
      }
      state = AsyncError(errorDeLaTienda(e), StackTrace.current);
    }
  }

  /// Pregunta al servidor a qué se ata la confirmación (oferta y negocio reales) y la pide.
  Future<String?> _confirmar({
    required String cuentaId,
    required String publicacionId,
    required String socioId,
    required String monto,
    required String clave,
    required Future<String?> Function(OperacionAConfirmar operacion) confirmar,
  }) async {
    final r = await ref
        .read(dioProvider)
        .post<Map<String, dynamic>>(
          '/billetera/compras/destino',
          data: {'publicacionId': publicacionId, 'socioComercialId': socioId},
        );
    return confirmar(
      OperacionAConfirmar(
        proposito: PropositoDeConfirmacion.compra,
        cuentaBilleteraId: cuentaId,
        instrumentoDestinoId: r.data!['destinoDeConfirmacion'] as String,
        monto: monto,
        moneda: PrecioDelCatalogoMonedaEnum.BOB.value,
        claveIdempotencia: clave,
      ),
    );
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
