import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';

import '../../dominio/cu12_cobro_por_qr.dart';
import 'textos_de_pago.dart';

/// Pagar con saldo es inmediato: se dice antes de autorizar.
class SePagaAlInstante extends StatelessWidget {
  const SePagaAlInstante({super.key});

  @override
  Widget build(BuildContext context) => Text(
    TextosDePago.seDebitaAlInstante,
    textAlign: TextAlign.center,
    style: Tipo.ayuda.copyWith(color: Tokens.of(context).text2),
  );
}

/// El destinatario en un renglón, para tenerlo junto al botón que autoriza.
class AQuienLePagas extends StatelessWidget {
  const AQuienLePagas({super.key, required this.cobro});
  final CobroLeido cobro;

  @override
  Widget build(BuildContext context) => Text(
    TextosDePago.pagasA(cobro.nombreDelNegocio, cobro.cuentaEnmascarada),
    textAlign: TextAlign.center,
    style: Tipo.etiqueta.copyWith(color: Tokens.of(context).text),
  );
}
