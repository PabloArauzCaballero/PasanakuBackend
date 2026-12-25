import 'package:aportaya_diseno/dinero/formatear.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';

import '../../dominio/cu10_seguimiento_de_recarga.dart' show ahoraProvider;
import '../../dominio/cu12_cobro_por_qr.dart';
import '../../dominio/cu12_pagar_qr.dart';
import '../../dominio/cu12_segundo_factor_de_pago.dart';
import 'notas_del_pago.dart';
import 'panel_del_segundo_factor.dart';
import 'textos_del_segundo_factor_de_retiro.dart';

/// ¿Va el paso del código? Mientras se abre, se escribe o se verifica, o si algo falló en él.
/// Ya verificado, lo que se ve es el pago.
bool pidiendoCodigo(EstadoDelSegundoFactor e) =>
    e.falla != null ||
    (e.fase != FaseDelSegundoFactor.reposo &&
        e.fase != FaseDelSegundoFactor.verificado);

/// El código que autoriza el pago, con a quién y cuánto a la vista (vinculación dinámica).
class CodigoDelPago extends ConsumerWidget {
  const CodigoDelPago({
    super.key,
    required this.cobro,
    required this.monto,
    required this.cuentaId,
    required this.pago,
    required this.alPedirOtro,
  });

  final CobroLeido cobro;
  final String monto;
  final String cuentaId;
  final PagoAConfirmar pago;
  final VoidCallback alPedirOtro;

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final ahora = ref.watch(ahoraProvider);
    final factor = ref.read(segundoFactorDePagoProvider(pago).notifier);
    return SingleChildScrollView(
      padding: const EdgeInsets.symmetric(vertical: Espacio.s2),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.stretch,
        children: [
          AQuienLePagas(cobro: cobro),
          const SizedBox(height: Espacio.s1),
          Text(
            formatearMonto(monto: monto, moneda: cobro.moneda),
            textAlign: TextAlign.center,
            style: Tipo.cifraGrande.copyWith(color: Tokens.of(context).text),
          ),
          const SizedBox(height: Espacio.s4),
          PanelDelSegundoFactor(
            estado: ref.watch(segundoFactorDePagoProvider(pago)),
            textos: TextosDeLoQueSeConfirma.pago,
            ahora: ahora,
            alConfirmar: (codigo) => factor.verificar(
              cuentaId: cuentaId,
              codigo: codigo,
              ahora: ahora(),
            ),
            alPedirOtroCodigo: alPedirOtro,
            alCambiarElRetiro: () {
              factor.reiniciar();
              ref.read(pagarQrProvider.notifier).desistir().ignore();
            },
            alActivarElFactor: () => context.push('/identidad/segundo-factor'),
          ),
        ],
      ),
    );
  }
}
