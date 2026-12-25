import 'package:aportaya_diseno/atomos/boton.dart';
import 'package:aportaya_diseno/atomos/boton_variante.dart';
import 'package:aportaya_diseno/atomos/monto.dart';
import 'package:aportaya_diseno/dinero/formatear.dart';
import 'package:aportaya_diseno/moleculas/tarjeta.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../dominio/cu13_consultar_saldo.dart';
import '../../dominio/cu13_cuenta_propia.dart';
import '../pasanaku/aporte/dominio/saldo_para_la_cuota.dart';
import '../pasanaku/cobro/dominio/mi_cobro.dart' show Importe;
import 'textos.dart';
import 'textos_de_pago.dart';

/// El saldo frente al pago: cuánto hay, cuánto queda o cuánto falta. La cuenta la hace
/// `saldoParaLaCuota` (en centavos, sin `double`), la misma que usa «Aportar».
class SaldoParaPagar extends StatelessWidget {
  const SaldoParaPagar({
    super.key,
    required this.estado,
    required this.alCargar,
    required this.alReintentar,
  });
  final SaldoParaLaCuota estado;
  final VoidCallback alCargar;
  final VoidCallback alReintentar;

  @override
  Widget build(BuildContext context) {
    final t = Tokens.of(context);
    final (Importe? disponible, String linea) = switch (estado) {
      SaldoLeyendo() => (null, TextosDePago.leyendoSaldo),
      SaldoNoLeido() => (null, TextosDePago.saldoNoLeido),
      BilleteraInactiva() => (null, TextosBilletera.billeteraInactiva),
      SaldoEnOtraMoneda(:final disponible) => (
        disponible,
        TextosDePago.otraMoneda,
      ),
      SaldoAlcanza(:final disponible, :final resto) => (
        disponible,
        TextosDePago.teQueda(_texto(resto)),
      ),
      SaldoNoAlcanza(:final disponible, :final falta) => (
        disponible,
        TextosDePago.teFalta(_texto(falta)),
      ),
    };
    return Tarjeta(
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.stretch,
        children: [
          if (disponible != null)
            Row(
              children: [
                Expanded(
                  child: Text(
                    TextosDePago.tuSaldo,
                    style: Tipo.cuerpo.copyWith(color: t.text2),
                  ),
                ),
                Monto(
                  monto: disponible.monto,
                  moneda: disponible.moneda,
                  etiqueta: TextosDePago.tuSaldo,
                  estilo: Tipo.cuerpoFuerte.copyWith(color: t.text),
                ),
              ],
            ),
          Text(
            linea,
            style: Tipo.cuerpoChico.copyWith(
              color: estado is SaldoNoAlcanza ? t.errTexto : t.text2,
            ),
          ),
          if (estado is SaldoNoAlcanza) ...[
            const SizedBox(height: Espacio.s3),
            Boton(
              key: const ValueKey('cargar-para-pagar'),
              texto: TextosDePago.cargarSaldo,
              variante: BotonVariante.secundario,
              expandido: true,
              onPressed: alCargar,
            ),
          ],
          if (estado is SaldoNoLeido) ...[
            const SizedBox(height: Espacio.s3),
            Boton(
              texto: TextosBilletera.reintentar,
              variante: BotonVariante.secundario,
              expandido: true,
              onPressed: alReintentar,
            ),
          ],
        ],
      ),
    );
  }
}

String _texto(Importe i) =>
    formatearMonto(monto: i.monto, moneda: i.moneda).replaceAll(' ', '\u00a0');

/// Por qué el saldo no deja pagar, o `null` si alcanza.
String? motivoDeSaldo(SaldoParaLaCuota saldo) => switch (saldo) {
  SaldoAlcanza() => null,
  SaldoLeyendo() => TextosDePago.motivoLeyendoSaldo,
  SaldoNoLeido() || BilleteraInactiva() => TextosDePago.motivoSinLeer,
  SaldoEnOtraMoneda() => TextosDePago.motivoOtraMoneda,
  SaldoNoAlcanza() => TextosDePago.motivoSinSaldo,
};

/// El saldo se vuelve a leer del servidor; nunca se suma en memoria.
void releerSaldoParaPagar(WidgetRef ref, String? cuentaId) {
  ref.invalidate(
    cuentaId == null ? cuentaPropiaProvider : saldoProvider(cuentaId),
  );
  ref.invalidate(billeteraParaPagarProvider);
}
