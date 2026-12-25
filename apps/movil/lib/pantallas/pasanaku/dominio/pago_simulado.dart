import 'package:aportaya_cliente_aportes/aportaya_cliente_aportes.dart';
import 'package:dio/dio.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../dominio/cliente.dart';
import '../../../proveedores/pagos_de_prueba.dart';
import '../../../proveedores/sesion.dart';

/// EJEC-18 · ¿la orden de este pago está en la pasarela SIMULADA? Lo decide el SERVIDOR:
/// `consultarMiPagoSimulado` solo existe en local/test con la pasarela simulada; en
/// cualquier otro entorno la ruta no está (404) y acá eso es `null`: no hay botón. La
/// bandera de build `PAGOS_DE_PRUEBA` (FLUJO-QR-001) solo puede apagarlo, nunca
/// encenderlo: sin ella ni siquiera se pregunta.
///
/// El estado que se pinta es siempre el releído del servidor: «confirmado» solo cuando
/// CU-100 verificó la firma del aviso y lo dejó PROCESADO (regla 91.3.1).
class PagoSimuladoDelServidor extends AsyncNotifier<PagoSimulado?> {
  PagoSimuladoDelServidor(this.pagoId);
  final String pagoId;

  @override
  Future<PagoSimulado?> build() async {
    ref.watch(generacionDeSesionProvider);
    if (!pagosDePruebaCompilados || !ref.watch(pagosDePruebaProvider)) {
      return null;
    }
    try {
      final r = await DefaultApi(
        ref.read(dioProvider),
      ).consultarMiPagoSimulado(pagoId: pagoId);
      return r.data;
    } on DioException catch (e) {
      // Sin pasarela simulada, pago ajeno o sin orden del doble: no hay nada que simular.
      if (e.response?.statusCode == 404) return null;
      throw errorDeDominio(e);
    }
  }
}

final pagoSimuladoProvider =
    AsyncNotifierProvider.family<
      PagoSimuladoDelServidor,
      PagoSimulado?,
      String
    >(PagoSimuladoDelServidor.new);

/// «Simular pago recibido»: el servidor firma el aviso de ESA orden (su monto y su
/// moneda, nunca los del cliente) y lo entrega a CU-100 por el camino real. Repetir es
/// seguro: la clave de idempotencia es la de la orden y el segundo aviso vuelve
/// DUPLICADO. Después se relee el pago: la pantalla muestra lo que dice el servidor.
class SimularAvisoDePago extends AsyncNotifier<SalidaAvisoSimulado?> {
  SimularAvisoDePago(this.pagoId);
  final String pagoId;

  @override
  Future<SalidaAvisoSimulado?> build() async {
    ref.watch(generacionDeSesionProvider);
    return null;
  }

  Future<void> simular() async {
    if (state.isLoading) return; // el botón ya está bloqueado; refuerzo
    state = const AsyncLoading<SalidaAvisoSimulado?>();
    try {
      final r = await DefaultApi(
        ref.read(dioProvider),
      ).simularAvisoDeMiPago(pagoId: pagoId);
      state = AsyncData(r.data);
    } catch (e) {
      state = AsyncError(errorDeDominio(e), StackTrace.current);
    }
    ref.invalidate(pagoSimuladoProvider(pagoId));
  }
}

final simularAvisoDePagoProvider =
    AsyncNotifierProvider.family<
      SimularAvisoDePago,
      SalidaAvisoSimulado?,
      String
    >(SimularAvisoDePago.new);
