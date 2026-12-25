import 'package:aportaya_diseno/atomos/tono.dart';
import 'package:aportaya_diseno/dinero/formatear.dart';
import 'package:aportaya_diseno/errores.dart';
import 'package:aportaya_diseno/moleculas/alerta.dart';
import 'package:aportaya_diseno/moviles/hoja_de_confirmacion.dart';
import 'package:aportaya_diseno/moviles/mostrar_snackbar.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import 'dominio/compra.dart';
import 'dominio/cu139_cancelar_compra.dart';
import 'mostrar_hoja.dart';
import 'textos_de_mis_compras.dart';

/// Confirma la cancelación de una compra: dice qué, cuánta plata vuelve y qué se pierde. Los dos
/// botones nombran su efecto («cancelar» a secas sería ambiguo acá). Un solo pedido en curso; el
/// error queda en la hoja.
class HojaDeCancelar extends ConsumerWidget {
  const HojaDeCancelar({super.key, required this.compra});
  final Compra compra;

  static Future<void> mostrar(BuildContext context, Compra c) =>
      mostrarHojaDeLaTienda<void>(context, HojaDeCancelar(compra: c));

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final t = Tokens.of(context);
    final c = compra.base;
    final envio = ref.watch(cancelarCompraProvider(c.compraId));
    ref.listen(cancelarCompraProvider(c.compraId), (_, ahora) {
      if (ahora.asData?.value == null) return;
      mostrarSnackbar(context, TextosDeMisCompras.cancelada);
      Navigator.of(context).pop();
    });
    final error = envio.hasError ? envio.error : null;
    return HojaDeConfirmacion(
      key: const ValueKey('cancelar-confirmar'),
      titulo: TextosDeMisCompras.cancelarTitulo,
      peligro: true,
      detalle: Column(
        crossAxisAlignment: CrossAxisAlignment.stretch,
        children: [
          Text(c.titulo, style: Tipo.cuerpoFuerte.copyWith(color: t.text)),
          const SizedBox(height: Espacio.s2),
          Text(
            TextosDeMisCompras.cancelarDetalle(
              formatearMonto(
                monto: c.monto.monto,
                moneda: c.monto.moneda.value,
              ),
            ),
            style: Tipo.cuerpo.copyWith(color: t.text2),
          ),
          if (error != null) ...[
            const SizedBox(height: Espacio.s3),
            Alerta(
              key: const ValueKey('cancelar-error'),
              titulo: error is ErrorPresentable
                  ? error.mensaje
                  : TextosDeMisCompras.cancelarFallo,
              tono: Tono.error,
            ),
          ],
        ],
      ),
      textoConfirmar: TextosDeMisCompras.cancelarConfirmar,
      textoCancelar: TextosDeMisCompras.cancelarNo,
      cargando: envio.isLoading,
      onConfirmar: envio.isLoading
          ? null
          : ref.read(cancelarCompraProvider(c.compraId).notifier).enviar,
    );
  }
}
