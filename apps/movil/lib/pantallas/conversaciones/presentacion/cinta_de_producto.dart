import 'package:aportaya_diseno/atomos/iconos_de_marca.dart';
import 'package:aportaya_diseno/atomos/monto.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';

import '../../alianzas/foto_de_la_oferta.dart';
import '../estado/producto_del_hilo.dart';
import '../textos.dart';

/// El producto del que se habla, fijo arriba del hilo: foto, precio y título. Tocarla abre la
/// ficha. Solo pinta lo que recibe.
class CintaDeProducto extends StatelessWidget {
  const CintaDeProducto({
    super.key,
    required this.producto,
    required this.alTocar,
  });
  final ProductoDelHilo producto;
  final VoidCallback alTocar;

  @override
  Widget build(BuildContext context) {
    final t = Tokens.of(context);
    final p = producto;
    return MergeSemantics(
      child: Semantics(
        button: true,
        hint: TextosDelChat.verElProducto,
        child: Material(
          color: t.surface,
          shape: Border(
            top: BorderSide(color: t.border, width: Borde.fino),
            bottom: BorderSide(color: t.border, width: Borde.fino),
          ),
          child: InkWell(
            key: const ValueKey('hilo-producto'),
            onTap: alTocar,
            child: Padding(
              padding: const EdgeInsets.symmetric(
                horizontal: Espacio.s4,
                vertical: Espacio.s2,
              ),
              child: Row(
                children: [
                  SizedBox(
                    width: Espacio.s7,
                    child: FotoDeLaOferta(
                      url: p.foto,
                      etiqueta: null,
                      radio: Radios.sm,
                    ),
                  ),
                  const SizedBox(width: Espacio.s3),
                  Expanded(
                    child: Column(
                      crossAxisAlignment: CrossAxisAlignment.start,
                      children: [
                        Monto(
                          monto: p.precio,
                          moneda: p.moneda,
                          estilo: Tipo.cuerpoFuerte.copyWith(color: t.text),
                        ),
                        Text(
                          p.titulo,
                          maxLines: 1,
                          overflow: TextOverflow.ellipsis,
                          style: Tipo.cuerpoChico.copyWith(color: t.text2),
                        ),
                      ],
                    ),
                  ),
                  Icon(
                    IconosDeMarca.siguiente,
                    size: Espacio.s5 - Espacio.s1,
                    color: t.text2,
                  ),
                ],
              ),
            ),
          ),
        ),
      ),
    );
  }
}
