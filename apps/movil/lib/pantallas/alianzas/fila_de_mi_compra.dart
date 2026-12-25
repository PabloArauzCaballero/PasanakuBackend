import 'package:aportaya_cliente_publicidad/aportaya_cliente_publicidad.dart';
import 'package:aportaya_diseno/atomos/boton.dart';
import 'package:aportaya_diseno/atomos/boton_variante.dart';
import 'package:aportaya_diseno/atomos/chip_estado.dart';
import 'package:aportaya_diseno/atomos/fecha.dart';
import 'package:aportaya_diseno/atomos/monto.dart';
import 'package:aportaya_diseno/atomos/tono.dart';
import 'package:aportaya_diseno/moleculas/tarjeta.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:aportaya_diseno/atomos/iconos_de_marca.dart';
import 'package:flutter/material.dart';

import 'dominio/mis_compras.dart';
import 'textos_de_la_tienda.dart';
import 'textos_de_mis_compras.dart';

/// Una compra en «Mis compras»: qué, a quién, cuánto, cuándo y en qué está (con texto, no
/// solo color). «Calificar» aparece SOLO si el servidor la marca calificable y está
/// entregada; el servidor lo vuelve a exigir al calificar (R-PUB-10). Solo pinta y avisa.
class FilaDeMiCompra extends StatelessWidget {
  const FilaDeMiCompra({
    super.key,
    required this.compra,
    required this.alCalificar,
    required this.alTocarSocio,
  });

  final MiCompra compra;
  final VoidCallback alCalificar;
  final VoidCallback alTocarSocio;

  static Tono tonoDe(MiCompraEstadoEnum e) => switch (e) {
    MiCompraEstadoEnum.ENTREGA_CONFIRMADA ||
    MiCompraEstadoEnum.PAGADA => Tono.ok,
    MiCompraEstadoEnum.RETENIDA ||
    MiCompraEstadoEnum.PENDIENTE_RETENCION => Tono.info,
    MiCompraEstadoEnum.PAGO_FALLIDO => Tono.aviso,
    MiCompraEstadoEnum.RECHAZADA || MiCompraEstadoEnum.LIBERADA => Tono.neutro,
  };

  /// Por qué no hay «Calificar»: ya la calificó, o todavía no se la entregaron.
  static String? _nota(MiCompra c) => c.resenaId != null
      ? TextosDeMisCompras.yaCalificaste
      : estaEntregada(c)
      ? null
      : TextosDeMisCompras.esperandoEntrega;

  @override
  Widget build(BuildContext context) {
    final t = Tokens.of(context);
    final c = compra;
    final calificable =
        c.puedeCalificar && estaEntregada(c) && c.resenaId == null;
    return Padding(
      padding: const EdgeInsets.only(bottom: Espacio.s3),
      child: Tarjeta(
        key: ValueKey('compra-${c.compraId}'),
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            Text(c.titulo, style: Tipo.cuerpoFuerte.copyWith(color: t.text)),
            const SizedBox(height: Espacio.s1),
            ChipEstado(
              texto: TextosDeMisCompras.estado(c.estado),
              tono: tonoDe(c.estado),
            ),
            Boton(
              key: ValueKey('compra-socio-${c.compraId}'),
              texto: TextosDeLaTienda.de(c.socio.nombre),
              variante: BotonVariante.enlace,
              onPressed: alTocarSocio,
            ),
            Row(
              children: [
                Monto(
                  monto: c.monto.monto,
                  moneda: c.monto.moneda.value,
                  etiqueta: TextosDeLaTienda.precio,
                  estilo: Tipo.cuerpoFuerte.copyWith(color: t.text),
                ),
                const Spacer(),
                Text(
                  Fecha.formatear(
                    c.creadaEn.toUtc().toIso8601String(),
                    conHora: false,
                  ),
                  style: Tipo.cuerpoChico.copyWith(color: t.text3),
                ),
              ],
            ),
            const SizedBox(height: Espacio.s2),
            if (calificable)
              Boton(
                key: ValueKey('compra-calificar-${c.compraId}'),
                texto: TextosDeMisCompras.calificar,
                icono: IconosDeMarca.estrella,
                variante: BotonVariante.primario,
                expandido: true,
                onPressed: alCalificar,
              )
            else if (_nota(c) case final nota?)
              Text(nota, style: Tipo.cuerpoChico.copyWith(color: t.text2)),
          ],
        ),
      ),
    );
  }
}
