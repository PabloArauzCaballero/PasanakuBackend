import 'package:aportaya_diseno/atomos/iconos_de_marca.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';

import 'dominio/cu139_comprar_a_aliado.dart';
import 'textos_de_la_tienda.dart';

/// Qué pasa con la plata de una compra, en pasos y antes de comprar: se aparta, se retira, y el
/// comercio cobra recién al confirmar la entrega. Decisión del usuario (2026-12-25): la compra
/// queda retenida hasta confirmar la entrega, y la app lo explica con claridad.
class CompraProtegida extends StatelessWidget {
  const CompraProtegida({super.key});

  @override
  Widget build(BuildContext context) {
    final t = Tokens.of(context);
    final pasos = [
      (IconosDeMarca.candado, TextosDeLaTienda.pasoAparta),
      (IconosDeMarca.inventario, TextosDeLaTienda.pasoRetira),
      (IconosDeMarca.tilde, TextosDeLaTienda.pasoCobra),
    ];
    return Container(
      padding: const EdgeInsets.all(Espacio.s4),
      decoration: BoxDecoration(
        color: t.brandBg,
        borderRadius: BorderRadius.circular(Radios.lg),
      ),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.stretch,
        children: [
          Semantics(
            header: true,
            child: Text(
              TextosDeLaTienda.protegidaTitulo,
              style: Tipo.cuerpoFuerte.copyWith(color: t.text),
            ),
          ),
          const SizedBox(height: Espacio.s3),
          for (final (icono, texto) in pasos)
            Padding(
              padding: const EdgeInsets.only(bottom: Espacio.s3),
              child: Row(
                crossAxisAlignment: CrossAxisAlignment.start,
                children: [
                  Icon(
                    icono,
                    size: Espacio.s5 - Espacio.s1,
                    color: t.brandTexto,
                  ),
                  const SizedBox(width: Espacio.s3),
                  Expanded(
                    child: Text(
                      texto,
                      style: Tipo.cuerpoChico.copyWith(color: t.text),
                    ),
                  ),
                ],
              ),
            ),
          Text(
            TextosDeLaTienda.siNoEntrega(diasDeRetencionDeLaCompra),
            style: Tipo.cuerpoChico.copyWith(color: t.text2),
          ),
        ],
      ),
    );
  }
}

/// Lo mismo en un párrafo, con el importe, para la hoja que confirma: ahí ya se decidió y lo que
/// falta es el botón a la vista.
class RetencionEnBreve extends StatelessWidget {
  const RetencionEnBreve({super.key, required this.importe});
  final String importe;

  @override
  Widget build(BuildContext context) {
    final t = Tokens.of(context);
    return Row(
      crossAxisAlignment: CrossAxisAlignment.start,
      children: [
        Icon(
          IconosDeMarca.candado,
          size: Espacio.s5 - Espacio.s1,
          color: t.brandTexto,
        ),
        const SizedBox(width: Espacio.s3),
        Expanded(
          child: Text(
            TextosDeLaTienda.retencion(importe, diasDeRetencionDeLaCompra),
            style: Tipo.cuerpoChico.copyWith(color: t.text2),
          ),
        ),
      ],
    );
  }
}
