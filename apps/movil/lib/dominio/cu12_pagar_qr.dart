import 'package:aportaya_cliente_nucleofinanciero/aportaya_cliente_nucleofinanciero.dart';
import 'package:dio/dio.dart' show Options;
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../proveedores/idempotencia.dart';
import '../proveedores/sesion.dart';
import 'cliente.dart';
import 'cu10_seguimiento_de_recarga.dart' show ahoraProvider;
import 'cu11_estado_del_segundo_factor.dart' show montoConDosDecimales;
import 'cu11_retirar_saldo.dart' show RetirarSaldo;
import 'cu12_cobro_por_qr.dart';
import 'cu13_consultar_saldo.dart';
import 'operacion_en_duda.dart';
import 'operacion_sin_respuesta.dart';

/// Lo que se pagó, tal como lo confirmó el servidor.
class ComprobanteDePago {
  const ComprobanteDePago({
    required this.transaccionId,
    required this.monto,
    required this.moneda,
    required this.cuentaEnmascarada,
    required this.saldoDespues,
    this.pagadoEn,
    this.nombreDelNegocio,
    this.concepto,
  });

  final String transaccionId;
  final String monto;
  final String moneda;
  final String cuentaEnmascarada;
  final String saldoDespues;

  /// Cuándo se pagó, según el servidor.
  final DateTime? pagadoEn;
  final String? nombreDelNegocio;
  final String? concepto;
}

/// CU-12 · pagar un QR interno con el saldo. Se paga en el acto y una sola vez: la clave de
/// idempotencia es por QR + billetera + importe, así que un doble toque o un reintento tras
/// quedarse sin señal —aunque se salga y se vuelva a escanear— llevan la MISMA clave y el
/// servidor devuelve el mismo comprobante. Solo un rechazo
/// definitivo la libera (no se movió nada).
///
/// Siempre lleva la evidencia del segundo factor, ligada a ESTE pago (nucleo-financiero 3.0.0).
/// El cliente generado de esta rama todavía no trae `evidenciaMfa` ni `pagadoEn`: van a mano.
class PagarQr extends AsyncNotifier<ComprobanteDePago?> {
  static const ruta = '/billetera/qr/pagos';

  static String formularioId(String qrId, String cuentaId) =>
      'cu12-pago-qr-$qrId-$cuentaId';

  @override
  Future<ComprobanteDePago?> build() async {
    ref.watch(generacionDeSesionProvider);
    return null;
  }

  Future<void> pagar({
    required CobroLeido cobro,
    required String cuentaId,
    required String monto,
    required String evidenciaMfa,
  }) async {
    if (state.isLoading || state.value != null) return;
    final yaEnDuda = state.error is ErrorEnDuda;
    state = const AsyncLoading<ComprobanteDePago?>();
    final dio = ref.read(dioProvider);
    final ahora = ref.read(ahoraProvider);
    // La clave vive en un proveedor global: se cierra aunque la pantalla ya no esté.
    final idempotencia = ref.read(idempotenciaProvider.notifier);
    // El mismo texto que se ligó al código: dos decimales.
    final exacto = montoConDosDecimales(monto) ?? monto;
    final formulario = formularioId(cobro.qrId, cuentaId);
    final clave = idempotencia.claveDe(
      formulario,
      contenido: RetirarSaldo.contenidoDe(exacto, cobro.destinoDeConfirmacion),
    );
    final cuerpo = EntradaPagoQr(
      contenido: cobro.contenido,
      cuentaOrigenId: cuentaId,
      monto: Importe(
        monto: exacto,
        moneda: ImporteMonedaEnum.values.byName(cobro.moneda),
      ),
    ).toJson();
    final enDuda = ref.read(almacenDeOperacionEnDudaProvider);
    // Antes de mandarla: si la app se cierra en el medio, al volver se sabe qué comprobar.
    await enDuda.guardar(
      OperacionEnDuda(ruta: ruta, cuerpo: cuerpo, clave: clave, desde: ahora()),
    );
    try {
      final r = await dio.post<Map<String, dynamic>>(
        ruta,
        data: {...cuerpo, 'evidenciaMfa': evidenciaMfa},
        options: Options(headers: {'Idempotency-Key': clave}),
      );
      await enDuda.borrar();
      final p = SalidaPagoQr.fromJson(r.data!);
      idempotencia.cerrar(formulario);
      if (!ref.mounted) return;
      state = AsyncData(
        ComprobanteDePago(
          transaccionId: p.transaccionId,
          monto: p.monto.monto,
          moneda: p.monto.moneda.value,
          cuentaEnmascarada: p.destinatario,
          saldoDespues: p.saldoDespues.monto,
          pagadoEn: DateTime.tryParse('${r.data!['pagadoEn']}'),
          nombreDelNegocio:
              nombreDelNegocioDe(r.data!) ?? cobro.nombreDelNegocio,
          concepto: textoONada(p.concepto),
        ),
      );
      // El saldo y los movimientos se vuelven a LEER; nunca se restan en memoria.
      ref
        ..invalidate(saldoProvider(cuentaId))
        ..invalidate(movimientosBilleteraProvider(cuentaId));
    } catch (e) {
      idempotencia.trasElFallo(formulario, e);
      final error = errorDeOperacion(e, yaEnDuda: yaEnDuda);
      if (error is! ErrorEnDuda) await enDuda.borrar();
      if (!ref.mounted) return;
      state = AsyncError(error, StackTrace.current);
    }
  }
}

/// Se libera al salir de la pantalla: el próximo pago empieza sin el comprobante anterior.
final pagarQrProvider =
    AsyncNotifierProvider.autoDispose<PagarQr, ComprobanteDePago?>(PagarQr.new);
