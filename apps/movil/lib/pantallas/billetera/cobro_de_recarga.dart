import 'dart:async';

import 'package:aportaya_cliente_nucleofinanciero/aportaya_cliente_nucleofinanciero.dart'
    hide RecargaSinAcreditar;
import 'package:aportaya_diseno/moleculas/tarjeta.dart';
import 'package:aportaya_diseno/organismos/estado_error.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../dominio/cu10_pago_de_prueba.dart';
import '../../dominio/cu10_seguimiento_de_recarga.dart';
import '../../dominio/cu13_consultar_saldo.dart';
import '../../proveedores/haptica.dart';
import '../../proveedores/pagos_de_prueba.dart';
import 'acciones_del_cobro.dart';
import 'disposicion_del_cobro.dart';
import 'pasos_para_pagar.dart';
import 'recarga_acreditada.dart';
import 'recarga_cobrada.dart';
import 'recarga_sin_qr.dart';
import 'reanudar_al_volver.dart';
import 'resultado_de_recarga.dart';
import 'saldo_de_la_recarga.dart';
import 'tarjeta_del_qr.dart';
import 'textos.dart';

/// La orden de recarga, con su QR dinámico o sin él (condición 245). Arriba, la tarjeta protagonista (el estado del pago,
/// cuánto se acredita, el QR y cuánto falta para que venza); al lado o debajo, cómo pagar, el
/// saldo como dato secundario y la única acción del momento.
///
/// **El estado lo manda el servidor**: la pantalla sigue la orden (`seguimientoDeRecargaProvider`)
/// y pasa a «Acreditada», «Rechazada» o «Vencida» solo cuando el servidor lo dice (o cuando la
/// cuenta regresiva llega a cero); al acreditarse relee el saldo y los movimientos, nunca los
/// suma en memoria. Con un QR de PRUEBA (solo TEST) ofrece «Simular pago».
class CobroDeRecarga extends ConsumerStatefulWidget {
  const CobroDeRecarga({
    super.key,
    required this.orden,
    required this.cuentaId,
    required this.generarOtro,
  });
  final SalidaRecarga orden;
  final String cuentaId;

  /// «Generar otro QR»: la pantalla decide cómo empieza una recarga nueva.
  final VoidCallback generarOtro;

  @override
  ConsumerState<CobroDeRecarga> createState() => _CobroDeRecargaState();
}

class _CobroDeRecargaState extends ConsumerState<CobroDeRecarga> {
  bool _vencidaLocal = false;
  bool _exitoAnunciado = false;

  String get _ordenId => widget.orden.ordenRecargaId;

  void _pagar() {
    if (!pagosDePruebaCompilados) return;
    ref
        .read(pagarRecargaDePruebaProvider.notifier)
        .pagar(cuentaId: widget.cuentaId, ordenId: _ordenId);
  }

  void _alAcreditarse() {
    // El saldo y los movimientos se vuelven a LEER del servidor (regla 91.1.5).
    ref.invalidate(saldoProvider(widget.cuentaId));
    ref.invalidate(movimientosBilleteraProvider(widget.cuentaId));
    _anunciarExito();
  }

  /// Una sola vez por orden, venga la acreditación del pago de prueba o del seguimiento.
  void _anunciarExito() {
    if (_exitoAnunciado) return;
    _exitoAnunciado = true;
    unawaited(ref.read(hapticaProvider).exito().catchError((Object _) {}));
  }

  @override
  Widget build(BuildContext context) {
    ref.listen(seguimientoDeRecargaProvider(_ordenId), (anterior, siguiente) {
      if (RecargaCobrada.entroAlSaldo(siguiente.value) &&
          !RecargaCobrada.entroAlSaldo(anterior?.value)) {
        _alAcreditarse();
      }
    });
    ref.listen(pagarRecargaDePruebaProvider, (anterior, siguiente) {
      if (anterior?.value == null && siguiente.value != null) _anunciarExito();
    });
    final seguimiento = ref.watch(seguimientoDeRecargaProvider(_ordenId));
    final vigente = seguimiento.value ?? widget.orden;
    final sinQr = vigente.cobroQr == null;
    final pago = ref.watch(pagarRecargaDePruebaProvider);
    final acreditada = pago.value;
    final estado = vigente.estado;
    final acreditadaPorElBanco = estado == 'ACREDITADA' || acreditada != null;
    final vencida =
        estado == 'EXPIRADA' || (_vencidaLocal && estado == 'PENDIENTE');
    final cierre = switch (estado) {
      'RECHAZADA' => CierreDeRecarga.rechazada,
      'REVERSADA' => CierreDeRecarga.reversada,
      _ => vencida ? CierreDeRecarga.vencida : null,
    };
    final cerrada = cierre != null;
    final dePrueba =
        pagosDePruebaCompilados &&
        ref.watch(pagosDePruebaProvider) &&
        vigente.cobroQr?.origen == CobroQrRecargaOrigenEnum.PRUEBA;
    final simulable =
        dePrueba && !acreditadaPorElBanco && !cerrada && !pago.hasError;
    final hayAccion = AccionesDelCobro.hayAccion(
      acreditada: acreditadaPorElBanco,
      simulable: simulable,
    );
    final principal = acreditadaPorElBanco
        ? RecargaAcreditada(orden: vigente)
        : cierre != null
        ? RecargaSinAcreditar(
            cierre: cierre,
            sinQr: sinQr,
            generarOtro: widget.generarOtro,
          )
        : sinQr
        ? RecargaSinQr(
            orden: vigente,
            alVencer: () => setState(() => _vencidaLocal = true),
          )
        : TarjetaDelQr(
            orden: vigente,
            dePrueba: dePrueba,
            fallo: pago.hasError,
            alVencer: () => setState(() => _vencidaLocal = true),
          );
    final aviso = pago.hasError
        ? Tarjeta(
            relleno: false,
            child: EstadoError(error: pago.error!, reintentar: _pagar),
          )
        // Sin QR no hay nada más que mirar: si no se pudo preguntar, se dice y se puede repetir.
        : sinQr && !cerrada && seguimiento.hasError && !seguimiento.hasValue
        ? Tarjeta(
            relleno: false,
            child: EstadoError(
              error: seguimiento.error!,
              reintentar: () =>
                  ref.invalidate(seguimientoDeRecargaProvider(_ordenId)),
            ),
          )
        : null;
    return ReanudarAlVolver(
      alVolver: () =>
          ref.read(seguimientoDeRecargaProvider(_ordenId).notifier).reanudar(),
      child:
          RecargaCobrada.enLugarDe(vigente, widget.generarOtro) ??
          DisposicionDelCobro(
            principal: principal,
            aviso: aviso,
            secundario: [
              if (!acreditadaPorElBanco && !cerrada && !sinQr) ...[
                const PasosParaPagar(),
                const SizedBox(height: Espacio.s5),
              ],
              if (!cerrada)
                SaldoDeLaRecarga(
                  key: const ValueKey('saldo-de-la-recarga'),
                  cuentaId: widget.cuentaId,
                  saldoDespues: acreditada?.saldoDespues,
                ),
              if (!acreditadaPorElBanco &&
                  !cerrada &&
                  !sinQr &&
                  !dePrueba &&
                  !pago.hasError) ...[
                const SizedBox(height: Espacio.s3),
                Text(
                  TextosBilletera.recargaPendienteDetalle,
                  style: Tipo.cuerpoChico.copyWith(
                    color: Tokens.of(context).text2,
                  ),
                  textAlign: TextAlign.center,
                ),
              ],
            ],
            accion: hayAccion
                ? AccionesDelCobro(
                    acreditada: acreditadaPorElBanco,
                    simulable: simulable,
                    pagando: pago.isLoading,
                    pagar: _pagar,
                  )
                : null,
          ),
    );
  }
}
