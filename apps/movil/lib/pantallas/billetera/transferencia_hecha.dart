import 'package:aportaya_cliente_nucleofinanciero/aportaya_cliente_nucleofinanciero.dart'
    show SalidaTransferencia;
import 'package:aportaya_diseno/atomos/boton.dart';
import 'package:aportaya_diseno/atomos/boton_variante.dart';
import 'package:aportaya_diseno/atomos/iconos_de_marca.dart';
import 'package:aportaya_diseno/atomos/monto.dart';
import 'package:aportaya_diseno/atomos/tono.dart';
import 'package:aportaya_diseno/moleculas/cuerpo_con_pie.dart';
import 'package:aportaya_diseno/organismos/estado_de_tramite.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';
import 'package:go_router/go_router.dart';

import 'textos.dart';
import 'textos_de_pago.dart';

/// La transferencia entre billeteras se asienta en el acto: el servidor devuelve el saldo que
/// quedó, y eso es lo que se muestra.
class TransferenciaHecha extends StatelessWidget {
  const TransferenciaHecha({super.key, required this.resultado});
  final SalidaTransferencia resultado;

  @override
  Widget build(BuildContext context) => CuerpoConPie(
    cuerpo: [
      EstadoDeTramite(
        icono: IconosDeMarca.tramiteListo,
        tono: Tono.ok,
        titulo: TextosBilletera.transferenciaHecha,
        extra: Monto(
          monto: resultado.saldoDespues.monto,
          moneda: resultado.saldoDespues.moneda.value,
          etiqueta: TextosBilletera.saldoDespues,
          estilo: Tipo.cifra.copyWith(color: Tokens.of(context).text),
        ),
        detalle: TextosBilletera.saldoDespues,
      ),
    ],
    pie: Padding(
      padding: const EdgeInsets.symmetric(vertical: Espacio.s2),
      child: Boton(
        texto: TextosDePago.listo,
        variante: BotonVariante.primario,
        expandido: true,
        onPressed: () => context.go('/billetera/inicio'),
      ),
    ),
  );
}
