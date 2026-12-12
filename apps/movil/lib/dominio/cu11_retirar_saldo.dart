import 'package:aportaya_cliente_nucleofinanciero/aportaya_cliente_nucleofinanciero.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../dominio/cliente.dart';
import '../proveedores/idempotencia.dart';
import '../proveedores/sesion.dart';
import 'cu11_segundo_factor_de_retiro.dart';

/// CU-11 · retirar saldo (cash-out). Primero se retiene el saldo, después se instruye
/// el pago (lo hace el servidor, fuera de esta transacción): la app solo pide el
/// retiro con `factorMfa` ya capturado por el puerto de biometría/OTP del carril M1.
class RetirarSaldo extends AsyncNotifier<SalidaRetiro?> {
  static String formularioId(String cuentaId) => 'cu11-retiro-$cuentaId';

  @override
  Future<SalidaRetiro?> build() async {
    ref.watch(generacionDeSesionProvider);
    return null;
  }

  Future<void> enviar({
    required String cuentaId,
    required String monto,
    required String instrumentoDestinoId,
    required String evidenciaMfa,
  }) async {
    if (state.isLoading) return;
    // La ligadura de la evidencia compara el texto: dos decimales, igual que en el desafío.
    final exacto = montoConDosDecimales(monto) ?? monto;
    state = const AsyncLoading<SalidaRetiro?>();
    final dio = ref.read(dioProvider);
    final clave = ref
        .read(idempotenciaProvider.notifier)
        .claveDe(
          formularioId(cuentaId),
          contenido: '$exacto|$instrumentoDestinoId',
        );
    try {
      final r = await DefaultApi(dio).solicitarRetiro(
        idempotencyKey: clave,
        entradaRetiro: EntradaRetiro(
          cuentaBilleteraId: cuentaId,
          monto: Importe(monto: exacto, moneda: ImporteMonedaEnum.BOB),
          instrumentoDestinoId: instrumentoDestinoId,
          evidenciaMfa: evidenciaMfa,
        ),
      );
      ref.read(idempotenciaProvider.notifier).cerrar(formularioId(cuentaId));
      ref.read(segundoFactorDeRetiroProvider.notifier).reiniciar();
      state = AsyncData(r.data);
    } catch (e) {
      // F1.L6.M12: un 4xx libera la clave (corregir y reenviar es otro intento);
      // un timeout o un 5xx la conserva (el reintento no duplica).
      ref
          .read(idempotenciaProvider.notifier)
          .trasElFallo(formularioId(cuentaId), e);
      // Un rechazo definitivo gastó o invalidó la evidencia (y liberó la clave a la que estaba ligada):
      // otro intento pide otro desafío. Un timeout o un 5xx la conservan para reenviar lo mismo.
      if (esRechazoDefinitivo(e)) {
        ref.read(segundoFactorDeRetiroProvider.notifier).descartarEvidencia();
      }
      state = AsyncError(errorDeDominio(e), StackTrace.current);
    }
  }
}

final retirarSaldoProvider = AsyncNotifierProvider<RetirarSaldo, SalidaRetiro?>(
  RetirarSaldo.new,
);
