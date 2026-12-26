import 'package:aportaya_cliente_nucleofinanciero/aportaya_cliente_nucleofinanciero.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../dominio/cliente.dart';
import '../proveedores/idempotencia.dart';
import '../proveedores/sesion.dart';
import 'cu11_cotizar_retiro.dart';
import 'cu11_mis_retiros.dart';
import 'cu11_segundo_factor_de_retiro.dart';
import 'cu13_consultar_saldo.dart';
import 'errores.dart';

/// CU-11 · retirar saldo (cash-out). Primero se retiene el saldo, después se instruye
/// el pago (lo hace el servidor, fuera de esta transacción): la app solo pide el
/// retiro con `factorMfa` ya capturado por el puerto de biometría/OTP del carril M1.
class RetirarSaldo extends AsyncNotifier<SalidaRetiro?> {
  static String formularioId(String cuentaId) => 'cu11-retiro-$cuentaId';

  /// Lo que define «este retiro»: lo comparten la cotización, el desafío y el envío.
  static String contenidoDe(String montoExacto, String instrumentoId) =>
      '$montoExacto|$instrumentoId';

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
    String? cotizacionId,
  }) async {
    if (state.isLoading) return;
    // La ligadura de la evidencia compara el texto: dos decimales, igual que en el desafío.
    final exacto = montoConDosDecimales(monto) ?? monto;
    state = const AsyncLoading<SalidaRetiro?>();
    final dio = ref.read(dioProvider);
    // Se libera al salir de la pantalla: lo global se toma antes de esperar.
    final idempotencia = ref.read(idempotenciaProvider.notifier);
    final factor = ref.read(segundoFactorDeRetiroProvider.notifier);
    final clave = idempotencia.claveDe(
      formularioId(cuentaId),
      contenido: contenidoDe(exacto, instrumentoDestinoId),
    );
    try {
      final r = await DefaultApi(dio).solicitarRetiro(
        idempotencyKey: clave,
        entradaRetiro: EntradaRetiro(
          cuentaBilleteraId: cuentaId,
          monto: Importe(monto: exacto, moneda: ImporteMonedaEnum.BOB),
          instrumentoDestinoId: instrumentoDestinoId,
          evidenciaMfa: evidenciaMfa,
          cotizacionId: cotizacionId,
        ),
      );
      idempotencia.cerrar(formularioId(cuentaId));
      factor.reiniciar();
      if (!ref.mounted) return;
      state = AsyncData(r.data);
      // El monto quedó retenido: el saldo se vuelve a LEER, no se resta en memoria.
      ref
        ..invalidate(saldoProvider(cuentaId))
        ..invalidate(movimientosBilleteraProvider(cuentaId))
        ..invalidate(misRetirosProvider(cuentaId));
    } catch (e) {
      // F1.L6.M12: un 4xx libera la clave (corregir y reenviar es otro intento);
      // un timeout o un 5xx la conserva (el reintento no duplica).
      idempotencia.trasElFallo(formularioId(cuentaId), e);
      // Un rechazo definitivo gastó o invalidó la evidencia (y liberó la clave a la que estaba ligada):
      // otro intento pide otro desafío. Un timeout o un 5xx la conservan para reenviar lo mismo.
      if (esRechazoDefinitivo(e)) {
        factor.descartarEvidencia();
      }
      if (!ref.mounted) return;
      if (esRechazoDefinitivo(e)) ref.invalidate(cotizarRetiroProvider);
      // Ya hay uno igual, quizás pedido desde otro teléfono: que se vea en la lista y en el saldo.
      if (errorDeDominio(e) case ErrorDeApi(codigo: 'AP-CU11-25')) {
        ref
          ..invalidate(saldoProvider(cuentaId))
          ..invalidate(movimientosBilleteraProvider(cuentaId))
          ..invalidate(misRetirosProvider(cuentaId));
      }
      state = AsyncError(errorDeDominio(e), StackTrace.current);
    }
  }
}

/// Se libera al salir de la pantalla: global, el retiro anterior reaparecía al volver a
/// «Retirar» y no había forma de pedir otro. La clave de idempotencia NO vive acá.
final retirarSaldoProvider =
    AsyncNotifierProvider.autoDispose<RetirarSaldo, SalidaRetiro?>(
      RetirarSaldo.new,
    );
