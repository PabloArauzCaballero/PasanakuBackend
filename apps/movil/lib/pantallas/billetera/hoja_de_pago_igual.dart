import 'package:aportaya_diseno/atomos/tono.dart';
import 'package:aportaya_diseno/dinero/formatear.dart';
import 'package:aportaya_diseno/moleculas/alerta.dart';
import 'package:aportaya_diseno/moleculas/fila_de_dato.dart';
import 'package:aportaya_diseno/moviles/hoja_de_confirmacion.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../dominio/pago_igual_reciente.dart';
import 'textos_de_pago_igual.dart';

/// Va antes de pedir el código de un pago, una transferencia o una compra. `true` = seguir: no hay
/// un pago igual reciente, o la persona dijo que es otro. Cerrar la hoja no sigue.
Future<bool> esOtroPago(
  BuildContext context,
  WidgetRef ref, {
  required String cuentaId,
  required String monto,
  required String moneda,
  ActoQueMuevePlata acto = ActoQueMuevePlata.pago,
  void Function(DateTime miradoEn)? alConfirmarQueEsOtro,
}) async {
  final hallado = await ref
      .read(buscadorDePagoIgualProvider.notifier)
      .buscar(cuentaId: cuentaId, monto: monto, moneda: moneda, acto: acto);
  if (hallado == null || !context.mounted) return false;
  if (hallado is SinPagoIgual) return true;
  final textos = acto == ActoQueMuevePlata.retiro
      ? TextosDePagoIgual.retiro
      : TextosDePagoIgual.pago;
  final importe = formatearMonto(monto: monto, moneda: moneda);
  final sigue = await HojaDeConfirmacion.mostrar<bool>(
    context,
    hoja: HojaDeConfirmacion(
      titulo: hallado is HayPagoIgual ? textos.titulo : textos.sinMirar,
      detalle: switch (hallado) {
        HayPagoIgual(:final glosa, :final hace) => Column(
          crossAxisAlignment: CrossAxisAlignment.stretch,
          children: [
            Alerta(
              titulo: textos.yaSalio(importe, hace),
              detalle: textos.siEsElMismo,
              tono: Tono.aviso,
            ),
            if (glosa != null) ...[
              const SizedBox(height: Espacio.s3),
              FilaDeDato(etiqueta: TextosDePagoIgual.movimiento, valor: glosa),
            ],
          ],
        ),
        _ => Alerta(titulo: textos.sinMirarDetalle, tono: Tono.aviso),
      },
      textoConfirmar: hallado is HayPagoIgual
          ? textos.esOtro
          : TextosDePagoIgual.seguirIgual,
      onConfirmar: () => Navigator.of(context).pop(true),
      onCancelar: () => Navigator.of(context).pop(false),
    ),
  );
  if (sigue == true && hallado is HayPagoIgual) {
    alConfirmarQueEsOtro?.call(hallado.miradoEn);
  }
  return sigue ?? false;
}

/// El servidor avisó que ya salió una igual A ESA persona (condición 286) y no movió nada.
Future<bool> esOtraTransferencia(
  BuildContext context, {
  required String monto,
  required String moneda,
  required String destinatario,
  required Duration? hace,
}) async {
  final sigue = await HojaDeConfirmacion.mostrar<bool>(
    context,
    hoja: HojaDeConfirmacion(
      titulo: TextosDePagoIgual.otraTransferencia,
      detalle: Alerta(
        titulo: TextosDePagoIgual.yaTransferiste(
          formatearMonto(monto: monto, moneda: moneda),
          destinatario,
          hace,
        ),
        detalle: TextosDePagoIgual.siEsLaMisma,
        tono: Tono.aviso,
      ),
      textoConfirmar: TextosDePagoIgual.esOtraTransferencia,
      onConfirmar: () => Navigator.of(context).pop(true),
      onCancelar: () => Navigator.of(context).pop(false),
    ),
  );
  return sigue ?? false;
}
