import 'package:aportaya_cliente_nucleofinanciero/aportaya_cliente_nucleofinanciero.dart';
import 'package:aportaya_diseno/atomos/monto.dart';
import 'package:aportaya_diseno/moleculas/alerta.dart';
import 'package:aportaya_diseno/moleculas/fila_de_dato.dart';
import 'package:aportaya_diseno/moviles/hoja_de_confirmacion.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';

import 'contacto_de_transferencia.dart';
import 'textos.dart';

/// H6.S1.M4 · la hoja que resume la transferencia antes de enviarla: a quién, cuánto y con qué
/// concepto. Devuelve `true` solo si la persona confirma; cerrar o tocar fuera devuelve `null`
/// y no se envía nada. El envío en sí (con su clave de idempotencia) sigue en el notifier.
Future<bool> confirmarTransferencia(
  BuildContext context, {
  required String monto,
  required String destino,
  required String concepto,
  required EntradaTransferenciaDestinoTipoEnum tipo,
  required String destinatario,
}) async {
  final confirmo = await HojaDeConfirmacion.mostrar<bool>(
    context,
    hoja: HojaDeConfirmacion(
      titulo: TextosBilletera.revisaAntesDeTransferir,
      detalle: _Resumen(
        monto: monto,
        destino: destino,
        concepto: concepto,
        tipo: tipo,
        destinatario: destinatario,
      ),
      textoConfirmar: TextosBilletera.confirmarTransferencia,
      onConfirmar: () => Navigator.of(context).pop(true),
      onCancelar: () => Navigator.of(context).pop(false),
    ),
  );
  return confirmo ?? false;
}

class _Resumen extends StatelessWidget {
  const _Resumen({
    required this.monto,
    required this.destino,
    required this.concepto,
    required this.tipo,
    required this.destinatario,
  });
  final String monto;
  final String destino;
  final String concepto;
  final EntradaTransferenciaDestinoTipoEnum tipo;

  /// La cuenta que recibe, enmascarada, como la dijo el servidor.
  final String destinatario;

  @override
  Widget build(BuildContext context) {
    return Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        Monto(
          monto: monto,
          moneda: 'BOB',
          etiqueta: TextosBilletera.resumenVasATransferir,
          estilo: Tipo.cifraGrande.copyWith(color: Tokens.of(context).text),
        ),
        const SizedBox(height: Espacio.s4),
        ContactoDeTransferencia(destino: destino, tipo: tipo),
        const SizedBox(height: Espacio.s2),
        FilaDeDato(
          etiqueta: TextosBilletera.resumenCuentaQueRecibe,
          valor: destinatario,
        ),
        FilaDeDato(etiqueta: TextosBilletera.resumenConcepto, valor: concepto),
        const SizedBox(height: Espacio.s3),
        const Alerta(titulo: TextosBilletera.resumenAvisoTransferencia),
      ],
    );
  }
}
