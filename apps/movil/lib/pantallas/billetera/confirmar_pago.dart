import 'package:aportaya_diseno/atomos/boton.dart';
import 'package:aportaya_diseno/atomos/boton_variante.dart';
import 'package:aportaya_diseno/atomos/campo_monto_grande.dart';
import 'package:aportaya_diseno/atomos/iconos_de_marca.dart';
import 'package:aportaya_diseno/dinero/formatear.dart';
import 'package:aportaya_diseno/moleculas/cuerpo_con_pie.dart';
import 'package:aportaya_diseno/organismos/estado_vacio.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';

import '../../dominio/cu12_cobro_por_qr.dart';
import '../../dominio/cu12_pagar_qr.dart';
import '../../dominio/cu13_consultar_saldo.dart';
import '../../dominio/cu13_cuenta_propia.dart';
import '../pasanaku/aporte/dominio/saldo_para_la_cuota.dart';
import '../pasanaku/cobro/dominio/mi_cobro.dart' show Importe;
import 'fallo_del_pago.dart';
import 'notas_del_pago.dart';
import 'saldo_para_pagar.dart';
import 'tarjeta_del_cobro.dart';
import 'textos_de_pago.dart';

/// Lo que se mira antes de autorizar: negocio, importe y saldo; y el botón que paga, con el
/// importe escrito. Cambiar el importe cambia el botón: nunca se paga otra cosa que la que dice.
class ConfirmarPago extends ConsumerStatefulWidget {
  const ConfirmarPago({
    super.key,
    required this.cobro,
    required this.alEscanearOtro,
  });
  final CobroLeido cobro;
  final VoidCallback alEscanearOtro;

  @override
  ConsumerState<ConfirmarPago> createState() => _ConfirmarPagoState();
}

class _ConfirmarPagoState extends ConsumerState<ConfirmarPago> {
  String? _escrito;
  bool _vencido = false;

  CobroLeido get _cobro => widget.cobro;

  /// El importe a pagar: el del QR, o el que se escribió (mayor que cero).
  String? get _monto {
    final m = _cobro.monto ?? _escrito;
    return m == null || centavosDe(m) <= 0 ? null : m;
  }

  Future<void> _cargar(String cuentaId) async {
    await context.pushNamed(
      'billetera.recargar',
      queryParameters: {'cuenta': cuentaId},
    );
    if (mounted) _releerSaldo(cuentaId);
  }

  void _releerSaldo(String? cuentaId) {
    if (cuentaId == null) {
      ref.invalidate(cuentaPropiaProvider);
    } else {
      ref.invalidate(saldoProvider(cuentaId));
    }
    ref.invalidate(billeteraParaPagarProvider);
  }

  @override
  Widget build(BuildContext context) {
    final pago = ref.watch(pagarQrProvider);
    final enDuda = pago.hasError && pagoEnDuda(pago.error!);
    // Con un pago en duda el cobro puede figurar vencido o usado justamente porque SALIÓ: lo que
    // corresponde es comprobarlo, no pedir otro QR.
    if (_vencido && !enDuda && !pago.isLoading) {
      return EstadoVacio(
        titulo: TextosDePago.vencido,
        mensaje: TextosDePago.vencidoDetalle,
        accion: Boton(
          texto: TextosDePago.escanearOtro,
          variante: BotonVariante.primario,
          onPressed: widget.alEscanearOtro,
        ),
      );
    }
    final monto = _monto;
    final billetera = ref.watch(billeteraParaPagarProvider);
    final saldo = saldoParaLaCuota(
      billetera,
      Importe(monto: monto ?? '0.00', moneda: _cobro.moneda),
    );
    // Comprobar un pago en duda no mira el saldo: si salió, ya puede no alcanzar.
    final motivo = enDuda
        ? null
        : monto == null
        ? TextosDePago.motivoSinImporte
        : switch (saldo) {
            SaldoAlcanza() => null,
            SaldoLeyendo() => TextosDePago.motivoLeyendoSaldo,
            SaldoNoLeido() || BilleteraInactiva() => TextosDePago.motivoSinLeer,
            SaldoEnOtraMoneda() => TextosDePago.motivoOtraMoneda,
            SaldoNoAlcanza() => TextosDePago.motivoSinSaldo,
          };
    final cuentaId =
        billetera.value?.cuentaId ??
        ref.watch(cuentaPropiaProvider).value?.cuentaId;
    return CuerpoConPie(
      relleno: const EdgeInsets.symmetric(vertical: Espacio.s2),
      cuerpo: [
        TarjetaDelCobro(
          cobro: _cobro,
          alVencer: () => setState(() => _vencido = true),
        ),
        const SizedBox(height: Espacio.s3),
        if (_cobro.monto == null) ...[
          IgnorePointer(
            // Con un pago en curso o en duda el importe no se toca: sería OTRO pago.
            ignoring: pago.isLoading || enDuda,
            child: CampoMontoGrande(
              etiqueta: TextosDePago.cuantoVasAPagar,
              ayuda: TextosDePago.importeLibre,
              moneda: _cobro.moneda,
              tecladoPropio: true,
              onChanged: (v) => setState(() => _escrito = v),
            ),
          ),
          const SizedBox(height: Espacio.s4),
        ],
        // Sin importe todavía no hay cuenta que hacer: «te queda» sería el saldo entero.
        if (monto != null || saldo is! SaldoAlcanza)
          SaldoParaPagar(
            estado: saldo,
            alCargar: () => _cargar(cuentaId!),
            alReintentar: () => _releerSaldo(cuentaId),
          ),
        // Con el importe a mano va acá y no en el pie: un pie que crece al escribir el primer
        // dígito deja la tecla «0» tapada.
        if (_cobro.monto == null) ...[
          const SizedBox(height: Espacio.s3),
          const SePagaAlInstante(),
        ],
      ],
      pie: Padding(
        padding: const EdgeInsets.symmetric(vertical: Espacio.s3),
        child: Column(
          mainAxisSize: MainAxisSize.min,
          crossAxisAlignment: CrossAxisAlignment.stretch,
          children: [
            if (pago.hasError) ...[
              FalloDelPago(error: pago.error!, enDuda: enDuda),
              const SizedBox(height: Espacio.s3),
            ] else if (_cobro.monto != null) ...[
              const SePagaAlInstante(),
              const SizedBox(height: Espacio.s2),
            ],
            // Con el teclado en pantalla la tarjeta del negocio se va para arriba: a quién se le
            // paga queda SIEMPRE junto al botón que autoriza.
            if (_cobro.monto == null) ...[
              AQuienLePagas(cobro: _cobro),
              const SizedBox(height: Espacio.s2),
            ],
            Boton(
              key: const ValueKey('pagar-qr'),
              texto: enDuda
                  ? TextosDePago.comprobar
                  : monto == null
                  ? TextosDePago.pagar
                  : TextosDePago.pagarImporte(
                      formatearMonto(monto: monto, moneda: _cobro.moneda),
                    ),
              icono: enDuda ? IconosDeMarca.reintentar : null,
              variante: BotonVariante.primario,
              expandido: true,
              cargando: pago.isLoading,
              motivoDeBloqueo: motivo,
              onPressed: motivo != null || cuentaId == null
                  ? null
                  : () => ref
                        .read(pagarQrProvider.notifier)
                        .pagar(
                          cobro: _cobro,
                          cuentaId: cuentaId,
                          monto: monto!,
                        ),
            ),
          ],
        ),
      ),
    );
  }
}
