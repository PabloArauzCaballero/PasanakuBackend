import 'package:aportaya_diseno/atomos/esqueleto.dart';
import 'package:aportaya_diseno/moleculas/tarjeta.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';

/// La carga de «Mis compras», con la forma de lo que llega: tarjetas con su foto y sus renglones.
class EsqueletoDeMisCompras extends StatelessWidget {
  const EsqueletoDeMisCompras({super.key});

  @override
  Widget build(BuildContext context) => Column(
    children: [
      for (var i = 0; i < 3; i++)
        Padding(
          padding: const EdgeInsets.only(bottom: Espacio.s3),
          child: Tarjeta(
            nivel: NivelDeTarjeta.plana,
            child: Row(
              children: [
                Container(
                  width: Espacio.s7 + Espacio.s6,
                  height: Espacio.s7 + Espacio.s6,
                  decoration: BoxDecoration(
                    color: colorDeEsqueleto(context),
                    borderRadius: BorderRadius.circular(Radios.md),
                  ),
                ),
                const SizedBox(width: Espacio.s3),
                const Expanded(child: Esqueleto(alto: Espacio.s4)),
              ],
            ),
          ),
        ),
    ],
  );
}
