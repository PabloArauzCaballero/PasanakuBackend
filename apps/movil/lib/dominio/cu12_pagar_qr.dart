import 'package:aportaya_cliente_nucleofinanciero/aportaya_cliente_nucleofinanciero.dart';
import 'package:dio/dio.dart' show Options;
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../proveedores/idempotencia.dart';
import '../proveedores/sesion.dart';
import 'cliente.dart';
import 'cu10_seguimiento_de_recarga.dart' show ahoraProvider;
import 'cu12_cobro_por_qr.dart';
import 'cu13_consultar_saldo.dart';

/// Lo que se pagó, tal como lo confirmó el servidor.
class ComprobanteDePago {
  const ComprobanteDePago({
    required this.transaccionId,
    required this.monto,
    required this.moneda,
    required this.cuentaEnmascarada,
    required this.saldoDespues,
    required this.recibidoEn,
    this.nombreDelNegocio,
    this.concepto,
  });

  final String transaccionId;
  final String monto;
  final String moneda;
  final String cuentaEnmascarada;
  final String saldoDespues;

  /// Cuándo recibió la confirmación este teléfono: el contrato no trae la hora del servidor.
  final DateTime recibidoEn;
  final String? nombreDelNegocio;
  final String? concepto;
}

/// CU-12 · pagar un QR interno con el saldo. Se paga en el acto y una sola vez: la clave de
/// idempotencia es por QR + billetera + importe, así que un doble toque o un reintento tras
/// quedarse sin señal —aunque se salga y se vuelva a escanear— llevan la MISMA clave y el
/// servidor devuelve el mismo comprobante. Un 4xx la libera (no se movió nada).
class PagarQr extends AsyncNotifier<ComprobanteDePago?> {
  static String formularioId(String qrId) => 'cu12-pago-qr-$qrId';

  @override
  Future<ComprobanteDePago?> build() async {
    ref.watch(generacionDeSesionProvider);
    return null;
  }

  Future<void> pagar({
    required CobroLeido cobro,
    required String cuentaId,
    required String monto,
  }) async {
    if (state.isLoading || state.value != null) return;
    state = const AsyncLoading<ComprobanteDePago?>();
    final dio = ref.read(dioProvider);
    final ahora = ref.read(ahoraProvider);
    // La clave vive en un proveedor global: se cierra aunque la pantalla ya no esté.
    final idempotencia = ref.read(idempotenciaProvider.notifier);
    final formulario = formularioId(cobro.qrId);
    final clave = idempotencia.claveDe(
      formulario,
      contenido: '$cuentaId|$monto|${cobro.moneda}',
    );
    try {
      final r = await dio.post<Map<String, dynamic>>(
        '/billetera/qr/pagos',
        data: EntradaPagoQr(
          contenido: cobro.contenido,
          cuentaOrigenId: cuentaId,
          monto: Importe(
            monto: monto,
            moneda: ImporteMonedaEnum.values.byName(cobro.moneda),
          ),
        ).toJson(),
        options: Options(headers: {'Idempotency-Key': clave}),
      );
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
          recibidoEn: ahora(),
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
      if (!ref.mounted) return;
      state = AsyncError(errorDeDominio(e), StackTrace.current);
    }
  }
}

/// Se libera al salir de la pantalla: el próximo pago empieza sin el comprobante anterior.
final pagarQrProvider =
    AsyncNotifierProvider.autoDispose<PagarQr, ComprobanteDePago?>(PagarQr.new);
