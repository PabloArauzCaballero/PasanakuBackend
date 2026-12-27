import 'package:aportaya_diseno/atomos/boton.dart';
import 'package:aportaya_diseno/atomos/boton_variante.dart';
import 'package:aportaya_diseno/moleculas/fila_de_dato.dart';
import 'package:aportaya_diseno/moviles/mostrar_hoja_de_marca.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';
import 'package:go_router/go_router.dart';

import 'accesos_a_soporte.dart';

/// El detalle de un movimiento con la salida «Pedir ayuda»: abre el ticket ya enlazado.
/// A la URL va solo el identificador; ni el importe ni la glosa salen de la hoja (90.2.2).
Future<void> verMovimientoYPedirAyuda(
  BuildContext context, {
  required String movimientoId,
  required String concepto,
  required String importe,
  required String cuando,
}) async {
  final pedir = await mostrarHojaDeMarca<bool>(
    context,
    useSafeArea: true,
    builder: (hoja) => SafeArea(
      child: SingleChildScrollView(
        padding: const EdgeInsets.fromLTRB(
          Espacio.s4,
          0,
          Espacio.s4,
          Espacio.s4,
        ),
        child: Column(
          mainAxisSize: MainAxisSize.min,
          crossAxisAlignment: CrossAxisAlignment.stretch,
          children: [
            Semantics(
              header: true,
              child: Text(
                'Tu movimiento',
                style: Tipo.titulo3.copyWith(color: Tokens.of(hoja).text),
              ),
            ),
            const SizedBox(height: Espacio.s3),
            FilaDeDato(etiqueta: 'Concepto', valor: concepto),
            FilaDeDato(etiqueta: 'Importe', valor: importe),
            FilaDeDato(etiqueta: 'Fecha', valor: cuando),
            const SizedBox(height: Espacio.s4),
            Boton(
              texto: 'Pedir ayuda con este movimiento',
              variante: BotonVariante.primario,
              expandido: true,
              onPressed: () => Navigator.pop(hoja, true),
            ),
          ],
        ),
      ),
    ),
  );
  if (pedir != true || !context.mounted) return;
  await context.push(
    Uri(
      path: rutaNuevoTicket,
      queryParameters: {
        'referenciaTipo': 'MOVIMIENTO',
        'referenciaId': movimientoId,
      },
    ).toString(),
  );
}
