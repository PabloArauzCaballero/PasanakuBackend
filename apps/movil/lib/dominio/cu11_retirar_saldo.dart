import 'package:aportaya_cliente_nucleofinanciero/aportaya_cliente_nucleofinanciero.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../dominio/cliente.dart';
import '../proveedores/idempotencia.dart';
import '../proveedores/sesion.dart';
import 'cu10_seguimiento_de_recarga.dart' show ahoraProvider;
import 'cu11_cotizar_retiro.dart';
import 'cu11_mis_retiros.dart';
import 'cu11_segundo_factor_de_retiro.dart';
import 'cu13_consultar_saldo.dart';
import 'errores.dart';
import 'operacion_en_duda.dart';
import 'operacion_sin_respuesta.dart';

/// CU-11 · retirar saldo (cash-out). Primero se retiene el saldo, después se instruye
/// el pago (lo hace el servidor, fuera de esta transacción): la app solo pide el
/// retiro con `factorMfa` ya capturado por el puerto de biometría/OTP del carril M1.
class RetirarSaldo extends AsyncNotifier<SalidaRetiro?> {
  static const ruta = '/billetera/retiros';

  static String formularioId(String cuentaId) => 'cu11-retiro-$cuentaId';

  /// Lo que define «este retiro»: lo comparten la cotización, el desafío y el envío.
  static String contenidoDe(String montoExacto, String instrumentoId) =>
      '$montoExacto|$instrumentoId';

  @override
  Future<SalidaRetiro?> build() async {
    ref.watch(generacionDeSesionProvider);
    _anotador = AnotadorDeOperacion(
      ref.watch(almacenDeOperacionEnDudaProvider),
    );
    ref.onDispose(_anotador.desistir);
    return null;
  }

  late AnotadorDeOperacion _anotador;

  /// Al pedir el código: si la app se cierra de golpe desde acá, al volver se comprueba.
  Future<void> anotar({
    required String cuentaId,
    required String monto,
    required String instrumentoDestinoId,
  }) => _anotador.anotar(
    _operacion(
      cuentaId,
      montoConDosDecimales(monto) ?? monto,
      instrumentoDestinoId,
      mandada: false,
    ),
  );

  Future<void> desistir() => _anotador.desistir();

  /// Lo que se guarda para reconocerlo: sin la evidencia.
  OperacionEnDuda _operacion(
    String cuentaId,
    String exacto,
    String instrumentoId, {
    required bool mandada,
  }) {
    final contenido = contenidoDe(exacto, instrumentoId);
    return OperacionEnDuda(
      ruta: ruta,
      cuerpo: {
        'cuentaBilleteraId': cuentaId,
        'monto': {'monto': exacto, 'moneda': ImporteMonedaEnum.BOB.value},
        'instrumentoDestinoId': instrumentoId,
      },
      clave: ref
          .read(idempotenciaProvider.notifier)
          .claveDe(formularioId(cuentaId), contenido: contenido),
      desde: ref.read(ahoraProvider)(),
      mandada: mandada,
      formularioId: formularioId(cuentaId),
      contenido: contenido,
    );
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
    final yaEnDuda = state.error is ErrorEnDuda;
    state = const AsyncLoading<SalidaRetiro?>();
    final dio = ref.read(dioProvider);
    // Se libera al salir de la pantalla: lo global se toma antes de esperar.
    final idempotencia = ref.read(idempotenciaProvider.notifier);
    final factor = ref.read(segundoFactorDeRetiroProvider.notifier);
    final anotador = _anotador;
    final o = _operacion(cuentaId, exacto, instrumentoDestinoId, mandada: true);
    await anotador.anotar(o);
    try {
      final r = await DefaultApi(dio).solicitarRetiro(
        idempotencyKey: o.clave,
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
      await anotador.resuelta(o);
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
      final error = errorDeOperacion(e, yaEnDuda: yaEnDuda);
      if (error is! ErrorEnDuda) await anotador.resuelta(o);
      if (!ref.mounted) return;
      if (esRechazoDefinitivo(e)) ref.invalidate(cotizarRetiroProvider);
      state = AsyncError(error, StackTrace.current);
      // Ya hay uno igual, quizás pedido desde otro teléfono: que se vea en la lista y en el saldo.
      if (error case ErrorDeApi(codigo: 'AP-CU11-25')) {
        ref
          ..invalidate(saldoProvider(cuentaId))
          ..invalidate(movimientosBilleteraProvider(cuentaId))
          ..invalidate(misRetirosProvider(cuentaId));
      }
    }
  }
}

/// Se libera al salir de la pantalla: global, el retiro anterior reaparecía al volver a
/// «Retirar» y no había forma de pedir otro. La clave de idempotencia NO vive acá.
final retirarSaldoProvider =
    AsyncNotifierProvider.autoDispose<RetirarSaldo, SalidaRetiro?>(
      RetirarSaldo.new,
    );
