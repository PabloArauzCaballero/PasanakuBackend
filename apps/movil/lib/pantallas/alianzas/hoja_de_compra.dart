import 'package:aportaya_cliente_publicidad/aportaya_cliente_publicidad.dart';
import 'package:aportaya_diseno/atomos/monto.dart';
import 'package:aportaya_diseno/atomos/tono.dart';
import 'package:aportaya_diseno/errores.dart';
import 'package:aportaya_diseno/moleculas/alerta.dart';
import 'package:aportaya_diseno/moviles/hoja_de_confirmacion.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import 'dominio/cu139_comprar_a_aliado.dart';
import 'textos_de_la_tienda.dart';

/// La hoja que confirma una compra con saldo (CU-139): dice **qué**, **por cuánto** y qué
/// pasa con la plata (queda apartada hasta que el comercio entrega). Mientras la compra está
/// en curso el botón muestra «cargando» y no acepta otro toque (doble envío bloqueado); un
/// error se muestra en la misma hoja, con lo que pasó y qué hacer, sin perder la oferta.
class HojaDeCompra extends ConsumerWidget {
  const HojaDeCompra({super.key, required this.publicacion});
  final PublicacionDelCatalogo publicacion;

  static Future<void> mostrar(BuildContext context, PublicacionDelCatalogo p) =>
      HojaDeConfirmacion.mostrar<void>(
        context,
        hoja: HojaDeCompra(publicacion: p),
      );

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final compra = ref.watch(comprarAAliadoProvider);
    final t = Tokens.of(context);
    final p = publicacion;
    final hecha = compra.asData?.value;
    if (hecha != null) {
      return HojaDeConfirmacion(
        key: const ValueKey('compra-hecha'),
        titulo: TextosDeLaTienda.listoTitulo,
        detalle: Alerta(
          titulo: TextosDeLaTienda.listo(p.aliado.nombre),
          tono: Tono.ok,
        ),
        textoConfirmar: TextosDeLaTienda.entendido,
        onConfirmar: () => Navigator.of(context).maybePop(),
      );
    }
    final error = compra.hasError ? compra.error : null;
    return HojaDeConfirmacion(
      key: const ValueKey('compra-confirmar'),
      titulo: TextosDeLaTienda.confirmarTitulo,
      detalle: Column(
        crossAxisAlignment: CrossAxisAlignment.stretch,
        children: [
          Text(p.titulo, style: Tipo.cuerpo.copyWith(color: t.text)),
          Text(
            TextosDeLaTienda.de(p.aliado.nombre),
            style: Tipo.cuerpoChico.copyWith(color: t.text2),
          ),
          const SizedBox(height: Espacio.s2),
          Monto(
            monto: p.precio.monto,
            moneda: p.precio.moneda.value,
            etiqueta: TextosDeLaTienda.precio,
            estilo: Tipo.cifra.copyWith(color: t.text),
          ),
          const SizedBox(height: Espacio.s3),
          Text(
            TextosDeLaTienda.retencion(diasDeRetencionDeLaCompra),
            style: Tipo.cuerpoChico.copyWith(color: t.text2),
          ),
          if (error != null) ...[
            const SizedBox(height: Espacio.s3),
            Alerta(
              key: const ValueKey('compra-error'),
              titulo: _mensaje(error),
              tono: Tono.error,
            ),
          ],
        ],
      ),
      textoConfirmar: TextosDeLaTienda.confirmar,
      cargando: compra.isLoading,
      onConfirmar: compra.isLoading
          ? null
          : () => ref
                .read(comprarAAliadoProvider.notifier)
                .enviar(publicacionId: p.publicacionId, monto: p.precio.monto),
    );
  }

  static String _mensaje(Object error) => switch (error) {
    SinBilleteraActiva() => TextosDeLaTienda.sinBilletera,
    ErrorPresentable(:final mensaje) => mensaje,
    _ => 'No pudimos completar la compra. Probá de nuevo en un momento.',
  };
}
