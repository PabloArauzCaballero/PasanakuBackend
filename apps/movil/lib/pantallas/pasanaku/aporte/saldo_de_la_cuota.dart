import 'package:aportaya_diseno/atomos/boton.dart';
import 'package:aportaya_diseno/atomos/boton_variante.dart';
import 'package:aportaya_diseno/atomos/monto.dart';
import 'package:aportaya_diseno/dinero/formatear.dart';
import 'package:aportaya_diseno/moleculas/tarjeta.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';

import '../../../dominio/cu13_consultar_saldo.dart';
import '../cobro/dominio/mi_cobro.dart' show Importe;
import 'dominio/saldo_para_la_cuota.dart';
import 'textos_del_aporte.dart';

/// R3-16: el saldo disponible de la billetera, cuánto queda después de pagar y, si no
/// alcanza, cuánto falta y «Recargar» (secundario: la acción principal es pagar).
class SaldoDeLaCuota extends ConsumerWidget {
  const SaldoDeLaCuota({super.key, required this.estado});
  final SaldoParaLaCuota estado;

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final t = Tokens.of(context);
    final nota = Tipo.cuerpoChico.copyWith(color: t.text2);
    final (Importe? disponible, String linea) = switch (estado) {
      SaldoLeyendo() => (null, TextosDelAporte.leyendoSaldo),
      SaldoNoLeido() => (null, TextosDelAporte.saldoNoLeido),
      BilleteraInactiva() => (null, TextosDelAporte.billeteraInactiva),
      SaldoEnOtraMoneda(:final disponible) => (
        disponible,
        TextosDelAporte.otraMoneda,
      ),
      SaldoAlcanza(:final disponible, :final resto) => (
        disponible,
        TextosDelAporte.teQueda(_texto(resto)),
      ),
      SaldoNoAlcanza(:final disponible, :final falta) => (
        disponible,
        TextosDelAporte.teFalta(_texto(falta)),
      ),
    };
    final faltante = estado;
    return Tarjeta(
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          if (disponible != null) ...[
            Text(TextosDelAporte.tuSaldo, style: nota),
            const SizedBox(height: Espacio.s1),
            Monto(
              monto: disponible.monto,
              moneda: disponible.moneda,
              etiqueta: TextosDelAporte.tuSaldo,
              estilo: Tipo.cifra.copyWith(color: t.text),
            ),
            const SizedBox(height: Espacio.s2),
          ],
          Text(linea, style: Tipo.cuerpo.copyWith(color: t.text)),
          if (faltante is SaldoNoAlcanza) ...[
            const SizedBox(height: Espacio.s3),
            Boton(
              key: const ValueKey('recargar-para-la-cuota'),
              texto: TextosDelAporte.recargar,
              variante: BotonVariante.secundario,
              expandido: true,
              onPressed: () async {
                await context.pushNamed(
                  'billetera.recargar',
                  queryParameters: {'cuenta': faltante.cuentaId},
                );
                // Al volver, el saldo se RELEE del servidor; no se suma en memoria.
                ref.invalidate(saldoProvider(faltante.cuentaId));
              },
            ),
          ],
        ],
      ),
    );
  }
}

String _texto(Importe i) =>
    formatearMonto(monto: i.monto, moneda: i.moneda).replaceAll(' ', ' ');
