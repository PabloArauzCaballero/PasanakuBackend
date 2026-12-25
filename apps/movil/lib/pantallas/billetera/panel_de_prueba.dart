import 'package:aportaya_diseno/atomos/chip_estado.dart';
import 'package:aportaya_diseno/atomos/tono.dart';
import 'package:aportaya_diseno/moleculas/tarjeta.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';

import 'textos_de_prueba.dart';

/// Todo lo que se simula va adentro de esta tarjeta: el sello «Entorno de prueba», qué hace, que
/// no mueve dinero real, y las acciones. Quien la usa la dibuja **solo** detrás de
/// `pagosDePruebaCompilados`, para que en un build común no exista ni el texto.
class PanelDePrueba extends StatelessWidget {
  const PanelDePrueba({
    super.key,
    required this.detalle,
    required this.acciones,
  });
  final String detalle;
  final List<Widget> acciones;

  @override
  Widget build(BuildContext context) {
    final t = Tokens.of(context);
    return Tarjeta(
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.stretch,
        children: [
          const Align(
            alignment: Alignment.centerLeft,
            child: ChipEstado(texto: TextosDePrueba.entorno, tono: Tono.aviso),
          ),
          const SizedBox(height: Espacio.s2),
          Text(
            '$detalle ${TextosDePrueba.sinDinero}',
            style: Tipo.cuerpoChico.copyWith(color: t.text2),
          ),
          for (final accion in acciones) ...[
            const SizedBox(height: Espacio.s3),
            accion,
          ],
        ],
      ),
    );
  }
}
